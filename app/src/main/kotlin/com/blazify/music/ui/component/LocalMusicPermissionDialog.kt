package com.blazify.music.ui.component

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import com.blazify.music.R

@Composable
fun LocalMusicPermissionDialog(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.local_music)) },
        text = { Text(stringResource(R.string.local_music_permission)) },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    try {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                "package:${context.packageName}".toUri(),
                            ),
                        )
                    } catch (_: Exception) {
                        Toast.makeText(context, R.string.open_app_settings_error, Toast.LENGTH_LONG).show()
                    }
                },
            ) {
                Text(stringResource(R.string.update_allow_installs_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
