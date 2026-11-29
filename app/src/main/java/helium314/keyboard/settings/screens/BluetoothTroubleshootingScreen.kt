// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.R
import helium314.keyboard.latin.bt.BluetoothHidManager
import helium314.keyboard.latin.bt.PcModeSettings
import helium314.keyboard.settings.SearchSettingsScreen

@Composable
fun BluetoothTroubleshootingScreen(
    onClickBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val hid = BluetoothHidManager.get(ctx)
    var status by remember { mutableStateOf(hid.lastStatus ?: "OK") }
    SearchSettingsScreen(
        onClickBack = onClickBack,
        title = "Bluetooth troubleshooting",
        settings = emptyList(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Registered: ${hid.isRegistered}")
            Text("Connected: ${hid.isConnected}")
            Text("PC mode enabled: ${PcModeSettings.isEnabled(ctx)}")
            Text("Status: $status")
            Button(onClick = {
                hid.start()
                status = hid.lastStatus ?: "OK"
            }) { Text("Re-register HID") }
            Button(onClick = {
                hid.stop()
                hid.start()
                status = hid.lastStatus ?: "OK"
            }) { Text("Restart HID") }
            Button(onClick = {
                ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            }) { Text("Open Bluetooth settings") }
        }
    }
}