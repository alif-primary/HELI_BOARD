// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.bt

import android.content.Context
import androidx.core.content.edit
import helium314.keyboard.latin.utils.prefs

/**
 * Persisted Phone / PC mode switch.
 *
 * When enabled, typed keys are sent to the paired computer as Bluetooth HID reports
 * instead of being committed to the focused text field on the phone.
 */
object PcModeSettings {
    private const val PREF_PC_MODE_ENABLED = "pc_mode_enabled"

    @JvmStatic
    fun isEnabled(context: Context): Boolean =
        context.prefs().getBoolean(PREF_PC_MODE_ENABLED, false)

    @JvmStatic
    fun setEnabled(context: Context, enabled: Boolean) =
        context.prefs().edit { putBoolean(PREF_PC_MODE_ENABLED, enabled) }
}
