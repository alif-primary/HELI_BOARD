# HeliBoard + Bluetooth HID Keyboard

> A fork of [HeliBoard](https://github.com/HeliBorg/HeliBoard) that turns your Android phone into a **Bluetooth keyboard for your PC** — no software needed on the computer.

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android%209%2B-blue" alt="Android 9+">
  <img src="https://img.shields.io/badge/License-GPL--3.0-green" alt="GPL-3.0">
  <img src="https://img.shields.io/badge/Based%20on-HeliBoard%204.3--beta2-orange" alt="HeliBoard 4.3-beta2">
</p>

## What's New

This fork adds a **Phone / PC mode toggle** to HeliBoard. When in **PC mode**, every keystroke is sent to a paired computer as a standard Bluetooth HID keyboard report — the PC sees a plain USB-style keyboard, no drivers or apps required.

### Features

- **Phone / PC mode toggle** — tap the `PC` key on the keyboard to switch. In Phone mode, keys type normally on the phone. In PC mode, keys are sent to the paired computer.
- **Bluetooth HID Device profile** — uses Android's built-in `BluetoothHidDevice` (API 28+). The PC sees "HeliBoard Keyboard" as a standard HID keyboard.
- **Connection status indicator** — the PC key shows `PC` (off), `PC ✓` (connected), or `PC…` (not connected).
- **Special keys panel** — a dedicated panel with ESC, Tab, Ctrl, Alt, Win/Meta, Fn, Home, End, Page Up/Down, Insert, Delete, arrow keys, undo/redo/copy/paste, and an alpha key to return.
- **Modifier press-and-hold** — Ctrl, Alt, Win, and Fn support tap (one-shot) and long-press (lock) like the Shift key.
- **Glide typing in PC mode** — swipe to type words; they're sent as HID keystrokes to the PC.
- **Clipboard history in PC mode** — tap a clip to type its contents on the PC.
- **No PC software** — works with any OS that supports Bluetooth HID keyboards (Windows, macOS, Linux, Android TV, etc.).

### Screenshots

| Phone Mode | PC Mode | Special Keys Panel |
|---|---|---|
| *(keyboard types on phone)* | *(keyboard sends to PC)* | *(ESC, Ctrl, Alt, arrows, etc.)* |

## Requirements

- **Phone:** Android 9+ (API 28+) with Bluetooth
- **PC:** Any device with Bluetooth that supports HID keyboards (Windows, macOS, Linux)
- **No root required**

## Build

### Prerequisites
- Android SDK (API 34+)
- JDK 17 (Eclipse Adoptium recommended)
- Gradle 8+

### Build APK
```bash
# Set JAVA_HOME
export JAVA_HOME="/path/to/jdk-17"

# Build debug APK
./gradlew assembleDebug

# Output: app/build/outputs/apk/debug/HeliBoard_4.3-beta2-debug.apk
```

### Install
```bash
adb install -r app/build/outputs/apk/debug/HeliBoard_4.3-beta2-debug.apk
```

## Setup & Pairing

### 1. Install & Enable IME
1. Install the APK on your phone
2. Go to **Settings → System → Languages & input → On-screen keyboard → Manage keyboards**
3. Enable **HeliBoard debug**
4. Select HeliBoard as your default keyboard

### 2. Enable PC Mode
1. Open any text field to show the keyboard
2. Tap the **`PC`** key (bottom functional row)
3. A toast shows: *"PC mode on. Pair this phone as a keyboard on your computer."*
4. The PC key label changes to `PC…` (not connected) or `PC ✓` (connected)

### 3. Pair with Windows
1. On Windows: **Settings → Bluetooth & devices → Add device → Bluetooth**
2. Select **"Poco X3 Pro"** (or your phone's Bluetooth name)
3. Confirm the pairing code on both devices
4. Windows installs a HID keyboard driver — "Poco X3 Pro" appears under **Device Manager → Keyboards**

### 4. Type on PC
- With PC mode enabled and connected, type on the phone keyboard → keystrokes appear on the PC
- Tap `PC` again to switch back to Phone mode

## Special Keys Panel
Tap the **`special`** key (next to `PC` on the bottom row) to access:
- **Modifiers:** Ctrl, Alt, Win/Meta, Fn (tap = one-shot, long-press = lock)
- **Navigation:** Home, End, Page Up, Page Down, Insert, Delete
- **Arrows:** Left, Up, Right, Down (plus Full Left/Right for line start/end)
- **Editing:** Undo, Redo, Copy, Paste
- **Other:** ESC, Tab, Space, Delete, Alpha (return to alphabet keyboard)

## Glide Typing
1. HeliBoard Settings → **Advanced** → **"Load gesture library"**
2. After loading, **"Gesture Typing"** appears in main settings
3. Toggle **Gesture input** ON
4. In PC mode, glided words are sent as HID keystrokes

## Clipboard History
1. HeliBoard Settings → **Clipboard history** → toggle **Enable clipboard history** ON
2. Tap the clipboard icon on the keyboard to open the history panel
3. In PC mode, tapping a clip types its contents on the PC

## Troubleshooting

| Issue | Solution |
|---|---|
| PC key shows `PC…` (not connected) | Re-pair from Windows: remove old bond → add device → "Poco X3 Pro" |
| Keystrokes not reaching PC | Tap PC key off and on to re-register HID. Check Windows Device Manager for HID keyboard. |
| "PC mode unavailable" toast | Check Bluetooth is on and `BLUETOOTH_CONNECT` permission is granted |
| Special panel not showing | Make sure you're on the alphabet keyboard, then tap `special` |
| Gesture typing not in settings | Load gesture library first: Settings → Advanced → Load gesture library |

## Architecture

```
Phone (Android)                          PC (Windows/Mac/Linux)
┌─────────────────────┐                  ┌─────────────────────┐
│  HeliBoard IME      │                  │                     │
│  ┌───────────────┐  │   Bluetooth HID  │  ┌───────────────┐  │
│  │ Keyboard UI   │──┼──────────────────┼──│  HID Keyboard │  │
│  │ PC Mode Toggle│  │   (BR/EDR)       │  │  Driver       │  │
│  │ Special Panel │  │                  │  │               │  │
│  └───────────────┘  │                  │  └───────────────┘  │
│  BluetoothHidManager│                  │                     │
│  (BluetoothHidDevice)│                  │  No software needed │
└─────────────────────┘                  └─────────────────────┘
```

## Credits

- Based on [HeliBoard](https://github.com/HeliBorg/HeliBoard) by helium314 (GPL-3.0)
- Original AOSP/OpenBoard keyboard code (Apache 2.0)
- Bluetooth HID implementation added in this fork

## License

This project is licensed under **GPL-3.0** (same as HeliBoard). See [LICENSE](LICENSE) for details.

The underlying AOSP/OpenBoard code is licensed under Apache 2.0 (see [LICENSE-Apache-2.0](LICENSE-Apache-2.0)).
