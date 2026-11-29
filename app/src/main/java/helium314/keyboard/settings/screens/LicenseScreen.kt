// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.R
import helium314.keyboard.latin.bt.LicenseSettings
import helium314.keyboard.settings.SearchSettingsScreen

@Composable
fun LicenseScreen(
    onClickBack: () -> Unit,
) {
    val ctx = LocalContext.current
    var key by remember { mutableStateOf(LicenseSettings.storedKey(ctx) ?: "") }
    var message by remember { mutableStateOf(if (LicenseSettings.isUnlocked(ctx)) "Unlocked" else "Locked") }
    SearchSettingsScreen(
        onClickBack = onClickBack,
        title = "License / Unlock",
        settings = emptyList(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Status: $message")
            OutlinedTextField(
                value = key,
                onValueChange = { key = it },
                label = { Text("License key (HELI-XXXX-XXXX-XXXX)") },
                modifier = Modifier.padding(top = 8.dp)
            )
            Button(
                onClick = {
                    if (LicenseSettings.unlock(ctx, key)) {
                        message = "Unlocked"
                    } else {
                        message = "Invalid key"
                    }
                },
                modifier = Modifier.padding(top = 8.dp)
            ) { Text("Activate") }
            Button(
                onClick = {
                    LicenseSettings.revoke(ctx)
                    key = ""
                    message = "Locked"
                },
                modifier = Modifier.padding(top = 8.dp)
            ) { Text("Revoke") }
        }
    }
}