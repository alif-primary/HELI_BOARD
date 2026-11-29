// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.bt

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.common.Constants
import java.util.concurrent.Executor

/**
 * Turns the phone into a Bluetooth HID keyboard so keystrokes can be typed on a paired
 * computer without any software running on that computer.
 *
 * The host sees a plain boot-protocol keyboard: 8 byte reports of the form
 * `[modifier][reserved][key1..key6]`.
 */
class BluetoothHidManager private constructor(private val context: Context) {

    companion object {
        private const val TAG = "HeliBoardHid"

        /** Boot keyboard reports are sent with report id 0. */
        const val REPORT_ID = 0

        /** Time the key is held down before the release report is sent. */
        private const val KEY_RELEASE_DELAY_MS = 12L

        /** Standard boot keyboard report descriptor. */
        private val KEYBOARD_REPORT_DESCRIPTOR: ByteArray = intArrayOf(
            0x05, 0x01,             // Usage Page (Generic Desktop)
            0x09, 0x06,             // Usage (Keyboard)
            0xA1, 0x01,             // Collection (Application)
            0x05, 0x07,             //   Usage Page (Key Codes)
            0x19, 0xE0,             //   Usage Minimum (224)
            0x29, 0xE7,             //   Usage Maximum (231)
            0x15, 0x00,             //   Logical Minimum (0)
            0x25, 0x01,             //   Logical Maximum (1)
            0x75, 0x01,             //   Report Size (1)
            0x95, 0x08,             //   Report Count (8)
            0x81, 0x02,             //   Input (Data, Variable, Absolute)  ; modifier byte
            0x95, 0x01,             //   Report Count (1)
            0x75, 0x08,             //   Report Size (8)
            0x81, 0x01,             //   Input (Constant)                 ; reserved byte
            0x95, 0x05,             //   Report Count (5)
            0x75, 0x01,             //   Report Size (1)
            0x05, 0x08,             //   Usage Page (LEDs)
            0x19, 0x01,             //   Usage Minimum (1)
            0x29, 0x05,             //   Usage Maximum (5)
            0x91, 0x02,             //   Output (Data, Variable, Absolute) ; LED report
            0x95, 0x01,             //   Report Count (1)
            0x75, 0x03,             //   Report Size (3)
            0x91, 0x01,             //   Output (Constant)                 ; LED padding
            0x95, 0x06,             //   Report Count (6)
            0x75, 0x08,             //   Report Size (8)
            0x15, 0x00,             //   Logical Minimum (0)
            0x25, 0x65,             //   Logical Maximum (101)
            0x05, 0x07,             //   Usage Page (Key Codes)
            0x19, 0x00,             //   Usage Minimum (0)
            0x29, 0x65,             //   Usage Maximum (101)
            0x81, 0x00,             //   Input (Data, Array)               ; key array (6 bytes)
            0xC0                    // End Collection
        ).map { it.toByte() }.toByteArray()

        @Volatile
        private var INSTANCE: BluetoothHidManager? = null

        @JvmStatic
        fun get(context: Context): BluetoothHidManager =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: BluetoothHidManager(context.applicationContext).also { INSTANCE = it }
            }

        /** Registers the HID profile again after a process restart if PC mode is enabled. */
        @JvmStatic
        fun startIfEnabled(context: Context) {
            if (PcModeSettings.isEnabled(context)) get(context).start()
        }
    }

    private val handler = Handler(Looper.getMainLooper())

    @Volatile
    private var adapter: BluetoothAdapter? = null

    @Volatile
    private var hidDevice: BluetoothHidDevice? = null

    @Volatile
    private var connectedDevice: BluetoothDevice? = null

    /** Registration with the local Bluetooth stack succeeded. */
    @Volatile
    var isRegistered: Boolean = false
        private set

    /** A host (the computer) is currently connected. */
    @Volatile
    var isConnected: Boolean = false
        private set

    /** Exposes the HID device proxy for external connection checks. */
    val hidDeviceProxy: BluetoothHidDevice? get() = hidDevice

    /** Last user facing status message, e.g. why HID is not available. */
    @Volatile
    var lastStatus: String? = null
        private set

    private fun hasBluetoothPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        else true

    /**
     * Registers the HID device profile so the phone can be paired as a keyboard.
     * Safe to call repeatedly; does nothing once registration is in flight.
     */
    @SuppressLint("MissingPermission")
    fun start() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            lastStatus = "Bluetooth HID needs Android 9 or newer"
            return
        }
        if (!hasBluetoothPermission()) {
            lastStatus = "Bluetooth permission not granted"
            return
        }
        if (hidDevice != null || adapter != null) return
        try {
            val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val btAdapter = manager?.adapter
            if (btAdapter == null) {
                lastStatus = "Bluetooth is not available"
                return
            }
            if (!btAdapter.isEnabled) {
                lastStatus = "Bluetooth is turned off"
                return
            }
            adapter = btAdapter
            // Advertise the phone as a HID keyboard peripheral so the host (Windows/macOS/Linux)
            // recognises the paired device as a keyboard and installs the HID driver. Without
            // this, some hosts keep treating the phone as a plain phone and never enumerate a
            // HID keyboard in Device Manager.
            try {
                val btClassCls = Class.forName("android.bluetooth.BluetoothClass")
                val ctor = btClassCls.getDeclaredConstructor(Int::class.javaPrimitiveType)
                ctor.isAccessible = true
                val keyboardClass = ctor.newInstance(0x0540)
                val method = btAdapter.javaClass.getMethod("setBluetoothClass", btClassCls)
                method.invoke(btAdapter, keyboardClass)
            } catch (e: Exception) {
                Log.w(TAG, "Cannot set Bluetooth device class to keyboard", e)
            }
            btAdapter.getProfileProxy(context, serviceListener, BluetoothProfile.HID_DEVICE)
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot start HID profile", e)
            lastStatus = "Bluetooth permission not granted"
        }
    }

    private val serviceListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (profile != BluetoothProfile.HID_DEVICE) return
            val hid = proxy as? BluetoothHidDevice ?: return
            hidDevice = hid
            registerApp(hid)
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile != BluetoothProfile.HID_DEVICE) return
            hidDevice = null
            connectedDevice = null
            isConnected = false
            isRegistered = false
        }
    }

    @SuppressLint("MissingPermission")
    private fun registerApp(hid: BluetoothHidDevice) {
        val sdp = BluetoothHidDeviceAppSdpSettings(
            "NativeBlueBoard BT Keyboard",
            "HeliBoard Bluetooth keyboard",
            "HeliBoard",
            BluetoothHidDevice.SUBCLASS1_KEYBOARD,
            KEYBOARD_REPORT_DESCRIPTOR
        )
        val executor = Executor { runnable -> handler.post(runnable) }
        try {
            val ok = hid.registerApp(sdp, null, null, executor, appCallback)
            if (!ok) {
                Log.w(TAG, "registerApp returned false")
                lastStatus = "HID registration was rejected"
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot register HID app", e)
            lastStatus = "Bluetooth permission not granted"
        } catch (e: Exception) {
            Log.w(TAG, "Cannot register HID app", e)
            lastStatus = "HID registration failed"
        }
    }

    private val appCallback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            isRegistered = registered
            if (registered) {
                lastStatus = null
                if (pluggedDevice != null) {
                    connectedDevice = pluggedDevice
                    isConnected = true
                } else {
                    // The host may have connected before registration completed; look for an
                    // already-connected HID host so keystrokes are not silently dropped.
                    val hid = hidDevice
                    val connected = hid?.connectedDevices
                    if (!connected.isNullOrEmpty()) {
                        connectedDevice = connected.first()
                        isConnected = true
                    }
                }
            } else {
                isConnected = false
                connectedDevice = null
                lastStatus = "HID registration was rejected"
            }
        }

        @SuppressLint("MissingPermission")
        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> {
                    connectedDevice = device
                    isConnected = true
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (connectedDevice?.address == device.address) {
                        connectedDevice = null
                        isConnected = false
                    }
                }
            }
        }
    }

    /** Sends a string as a sequence of HID keystrokes (for glide typing / autocorrect in PC mode). */
    @SuppressLint("MissingPermission")
    fun sendText(text: CharSequence) {
        var delay = 0L
        for (c in text) {
            val mapped = HidKeyMap.forChar(c)
            if (mapped != null) {
                val usage = mapped.first
                val modifiers = mapped.second
                handler.postDelayed({
                    sendUsage(usage, modifiers)
                }, delay)
                delay += KEY_RELEASE_DELAY_MS + 8L
            }
        }
    }

    /** Sends a single key press + release for a raw HID usage id. */
    @SuppressLint("MissingPermission")
    fun sendUsage(usage: Int, modifiers: Int) {
        val hid = hidDevice ?: return
        var device = connectedDevice
        if (device == null) {
            // Try to recover a connected host that was missed during registration.
            val connected = try { hid.connectedDevices } catch (e: SecurityException) { null }
            if (!connected.isNullOrEmpty()) {
                device = connected.first()
                connectedDevice = device
                isConnected = true
            }
        }
        if (device == null) return
        if (usage <= 0) return
        val down = byteArrayOf(
            modifiers.toByte(), 0x00,
            usage.toByte(), 0x00, 0x00, 0x00, 0x00, 0x00
        )
        val up = ByteArray(8)
        try {
            hid.sendReport(device, REPORT_ID, down)
            handler.postDelayed({
                try {
                    hid.sendReport(device, REPORT_ID, up)
                } catch (e: SecurityException) {
                    Log.w(TAG, "Cannot send release report", e)
                }
            }, KEY_RELEASE_DELAY_MS)
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot send key report", e)
        }
    }

    /**
     * Translates an IME key code into a HID report and sends it.
     *
     * @param shiftActive true when the on-screen keyboard is in a shifted state. HeliBoard keeps
     *  the key code lowercase and applies shift downstream, so it has to be passed in here.
     * @return true if the code was sent (or at least mapped), false if this key is not a
     *  character/action key and should keep its normal on-device behaviour (shift, layout
     *  switching, settings, ...).
     */
    fun sendCode(primaryCode: Int, metaState: Int, shiftActive: Boolean): Boolean {
        val mapped = mapCode(primaryCode) ?: return false
        var modifiers = modifiersFromMetaState(metaState)
        if (shiftActive) modifiers = modifiers or HidKeyMap.MOD_SHIFT
        sendUsage(mapped.first, modifiers or mapped.second)
        return true
    }

    private fun modifiersFromMetaState(metaState: Int): Int {
        var modifiers = 0
        if (metaState and KeyEvent.META_SHIFT_ON != 0) modifiers = modifiers or HidKeyMap.MOD_SHIFT
        if (metaState and KeyEvent.META_CTRL_ON != 0) modifiers = modifiers or HidKeyMap.MOD_CTRL
        if (metaState and KeyEvent.META_ALT_ON != 0) modifiers = modifiers or HidKeyMap.MOD_ALT
        if (metaState and KeyEvent.META_META_ON != 0) modifiers = modifiers or HidKeyMap.MOD_META
        return modifiers
    }

    /** Maps an IME code to (usage id, required modifiers), or null when not a typable key. */
    private fun mapCode(primaryCode: Int): Pair<Int, Int>? {
        if (primaryCode > 0) return HidKeyMap.forChar(primaryCode.toChar())
        return when (primaryCode) {
            KeyCode.DELETE -> HidKeyMap.USAGE_BACKSPACE to HidKeyMap.MOD_NONE
            KeyCode.SHIFT_ENTER -> HidKeyMap.USAGE_ENTER to HidKeyMap.MOD_NONE
            KeyCode.TAB -> HidKeyMap.USAGE_TAB to HidKeyMap.MOD_NONE
            KeyCode.ESCAPE -> HidKeyMap.USAGE_ESCAPE to HidKeyMap.MOD_NONE
            KeyCode.INSERT -> HidKeyMap.USAGE_INSERT to HidKeyMap.MOD_NONE
            KeyCode.ARROW_LEFT -> HidKeyMap.USAGE_LEFT to HidKeyMap.MOD_NONE
            KeyCode.ARROW_RIGHT -> HidKeyMap.USAGE_RIGHT to HidKeyMap.MOD_NONE
            KeyCode.ARROW_UP -> HidKeyMap.USAGE_UP to HidKeyMap.MOD_NONE
            KeyCode.ARROW_DOWN -> HidKeyMap.USAGE_DOWN to HidKeyMap.MOD_NONE
            KeyCode.MOVE_START_OF_LINE -> HidKeyMap.USAGE_HOME to HidKeyMap.MOD_NONE
            KeyCode.MOVE_END_OF_LINE -> HidKeyMap.USAGE_END to HidKeyMap.MOD_NONE
            KeyCode.PAGE_UP -> HidKeyMap.USAGE_PAGE_UP to HidKeyMap.MOD_NONE
            KeyCode.PAGE_DOWN -> HidKeyMap.USAGE_PAGE_DOWN to HidKeyMap.MOD_NONE
            KeyCode.F1 -> HidKeyMap.USAGE_F1 to HidKeyMap.MOD_NONE
            KeyCode.F2 -> HidKeyMap.USAGE_F2 to HidKeyMap.MOD_NONE
            KeyCode.F3 -> HidKeyMap.USAGE_F3 to HidKeyMap.MOD_NONE
            KeyCode.F4 -> HidKeyMap.USAGE_F4 to HidKeyMap.MOD_NONE
            KeyCode.F5 -> HidKeyMap.USAGE_F5 to HidKeyMap.MOD_NONE
            KeyCode.F6 -> HidKeyMap.USAGE_F6 to HidKeyMap.MOD_NONE
            KeyCode.F7 -> HidKeyMap.USAGE_F7 to HidKeyMap.MOD_NONE
            KeyCode.F8 -> HidKeyMap.USAGE_F8 to HidKeyMap.MOD_NONE
            KeyCode.F9 -> HidKeyMap.USAGE_F9 to HidKeyMap.MOD_NONE
            KeyCode.F10 -> HidKeyMap.USAGE_F10 to HidKeyMap.MOD_NONE
            KeyCode.F11 -> HidKeyMap.USAGE_F11 to HidKeyMap.MOD_NONE
            KeyCode.F12 -> HidKeyMap.USAGE_F12 to HidKeyMap.MOD_NONE
            KeyCode.UNDO -> (HidKeyMap.forChar('z')?.first ?: 0) to HidKeyMap.MOD_CTRL
            KeyCode.REDO -> (HidKeyMap.forChar('y')?.first ?: 0) to HidKeyMap.MOD_CTRL
            KeyCode.CLIPBOARD_COPY -> (HidKeyMap.forChar('c')?.first ?: 0) to HidKeyMap.MOD_CTRL
            KeyCode.CLIPBOARD_CUT -> (HidKeyMap.forChar('x')?.first ?: 0) to HidKeyMap.MOD_CTRL
            KeyCode.CLIPBOARD_PASTE -> (HidKeyMap.forChar('v')?.first ?: 0) to HidKeyMap.MOD_CTRL
            Constants.CODE_ENTER -> HidKeyMap.USAGE_ENTER to HidKeyMap.MOD_NONE
            Constants.CODE_TAB -> HidKeyMap.USAGE_TAB to HidKeyMap.MOD_NONE
            Constants.CODE_SPACE -> HidKeyMap.USAGE_SPACE to HidKeyMap.MOD_NONE
            else -> null
        }
    }

    /** Releases the profile proxy; the HID registration is dropped by the system. */
    fun stop() {
        val btAdapter = adapter ?: return
        val hid = hidDevice
        try {
            hid?.unregisterApp()
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot unregister HID app", e)
        }
        hidDevice = null
        connectedDevice = null
        isConnected = false
        isRegistered = false
        adapter = null
        try {
            val btClassCls = Class.forName("android.bluetooth.BluetoothClass")
            val ctor = btClassCls.getDeclaredConstructor(Int::class.javaPrimitiveType)
            ctor.isAccessible = true
            val phoneClass = ctor.newInstance(0x5A020C)
            val method = btAdapter.javaClass.getMethod("setBluetoothClass", btClassCls)
            method.invoke(btAdapter, phoneClass)
        } catch (e: Exception) {
            Log.w(TAG, "Cannot restore Bluetooth device class", e)
        }
        try {
            btAdapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, hid)
        } catch (e: Exception) {
            Log.w(TAG, "Cannot close HID profile proxy", e)
        }
    }
}

/** USB HID usage ids for a boot keyboard, plus the ASCII to usage translation. */
object HidKeyMap {
    const val MOD_NONE = 0x00
    const val MOD_CTRL = 0x01
    const val MOD_SHIFT = 0x02
    const val MOD_ALT = 0x04
    const val MOD_META = 0x08

    const val USAGE_ENTER = 0x28
    const val USAGE_ESCAPE = 0x29
    const val USAGE_BACKSPACE = 0x2A
    const val USAGE_TAB = 0x2B
    const val USAGE_SPACE = 0x2C
    const val USAGE_HOME = 0x4A
    const val USAGE_PAGE_UP = 0x4B
    const val USAGE_DELETE = 0x4C
    const val USAGE_END = 0x4D
    const val USAGE_PAGE_DOWN = 0x4E
    const val USAGE_RIGHT = 0x4F
    const val USAGE_LEFT = 0x50
    const val USAGE_DOWN = 0x51
    const val USAGE_UP = 0x52
    const val USAGE_INSERT = 0x49
    const val USAGE_F1 = 0x3A
    const val USAGE_F2 = 0x3B
    const val USAGE_F3 = 0x3C
    const val USAGE_F4 = 0x3D
    const val USAGE_F5 = 0x3E
    const val USAGE_F6 = 0x3F
    const val USAGE_F7 = 0x40
    const val USAGE_F8 = 0x41
    const val USAGE_F9 = 0x42
    const val USAGE_F10 = 0x43
    const val USAGE_F11 = 0x44
    const val USAGE_F12 = 0x45

    /** Characters that live on the shifted plane of a US layout. */
    private val SHIFTED_CHARS = mapOf(
        '!' to 0x1E, '@' to 0x1F, '#' to 0x20, '$' to 0x21, '%' to 0x22, '^' to 0x23,
        '&' to 0x24, '*' to 0x25, '(' to 0x26, ')' to 0x27,
        '_' to 0x2D, '+' to 0x2E, '{' to 0x2F, '}' to 0x30, '|' to 0x31,
        ':' to 0x33, '"' to 0x34, '~' to 0x35, '<' to 0x36, '>' to 0x37, '?' to 0x38
    )

    private fun unshiftedUsage(c: Char): Int? = when (c) {
        in 'a'..'z' -> 0x04 + (c - 'a')
        in 'A'..'Z' -> 0x04 + (c - 'A')
        in '1'..'9' -> 0x1E + (c - '1')
        '0' -> 0x27
        ' ' -> USAGE_SPACE
        '\n', '\r' -> USAGE_ENTER
        '\t' -> USAGE_TAB
        '\b' -> USAGE_BACKSPACE
        '-' -> 0x2D
        '=' -> 0x2E
        '[' -> 0x2F
        ']' -> 0x30
        '\\' -> 0x31
        ';' -> 0x33
        '\'' -> 0x34
        '`' -> 0x35
        ',' -> 0x36
        '.' -> 0x37
        '/' -> 0x38
        else -> null
    }

    /** @return usage id and required modifiers, or null if the character cannot be typed. */
    fun forChar(c: Char): Pair<Int, Int>? {
        SHIFTED_CHARS[c]?.let { return it to MOD_SHIFT }
        val usage = unshiftedUsage(c) ?: return null
        val needsShift = if (c in 'A'..'Z') MOD_SHIFT else MOD_NONE
        return usage to needsShift
    }
}
