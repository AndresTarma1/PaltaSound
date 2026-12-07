package example.nucleus.ui.components.dialogs

import example.nucleus.ui.components.common.PButton
import example.nucleus.ui.components.common.PButtonText

import androidx.compose.material3.AlertDialog
import example.nucleus.ui.components.glass.GlassAlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun DownloadConfirmationDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    GlassAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        title = { Text(stringResource(Res.string.download_confirm_title)) },
        text = { Text(stringResource(Res.string.download_confirm_message)) },
        confirmButton = {
            PButton(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text(stringResource(Res.string.download_confirm_delete))
            }
        },
        dismissButton = {
            PButtonText(onClick = onDismiss) {
                Text(stringResource(Res.string.cancel))
            }
        }
    )
}
