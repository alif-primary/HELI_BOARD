// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.bt

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * Simple license-key based unlock for Pro features (clipboard history, F-keys, etc.).
 * Validation is client-side and therefore bypassable; acceptable for a personal fork.
 */
object LicenseSettings {
    private const val PREFS = "license_prefs"
    private const val KEY_UNLOCKED = "unlocked"
    private const val KEY_STORED = "license_key"

    // Secret used for the checksum. Keep in sync with your key generator.
    private const val SECRET = "heliboard-pro-2026"

    fun isUnlocked(context: Context): Boolean =
        prefs(context).getBoolean(KEY_UNLOCKED, false)

    fun storedKey(context: Context): String? = prefs(context).getString(KEY_STORED, null)

    fun unlock(context: Context, key: String): Boolean {
        if (!validate(key)) return false
        prefs(context).edit {
            putBoolean(KEY_UNLOCKED, true)
            putString(KEY_STORED, key.trim().uppercase())
        }
        return true
    }

    fun revoke(context: Context) {
        prefs(context).edit {
            putBoolean(KEY_UNLOCKED, false)
            remove(KEY_STORED)
        }
    }

    fun validate(key: String): Boolean {
        val k = key.trim().uppercase()
        if (!k.matches(Regex("HELI-[A-Z0-9]{4}-[A-Z0-9]{4}-[A-Z0-9]{4}"))) return false
        // Checksum: last 4 chars must equal a simple hash of the first 3 groups + secret.
        val parts = k.split("-")
        val payload = parts[0] + parts[1] + parts[2] + parts[3] + SECRET
        val expected = checksum(payload)
        return parts[3] == expected
    }

    private fun checksum(s: String): String {
        var h = 0
        for (c in s) h = (h * 31 + c.code) and 0x7FFFFFFF
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val out = StringBuilder(4)
        var v = h
        repeat(4) {
            out.append(chars[v % chars.length])
            v /= chars.length
        }
        return out.toString()
    }

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}