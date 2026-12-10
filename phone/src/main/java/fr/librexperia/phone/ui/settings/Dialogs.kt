package fr.librexperia.phone.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fr.librexperia.design.Libre

/** Saisie d'un numéro (renvoi rapide, cible de renvoi…). */
@Composable
fun NumberDialog(
    title: String,
    message: String?,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    keyboard: KeyboardType = KeyboardType.Phone,
    confirmLabel: String = "OK",
) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Libre.colors.cell,
        title = { Text(title, style = Libre.type.headline, color = Libre.colors.textPrimary) },
        text = {
            Column {
                if (message != null) Text(message, style = Libre.type.callout, color = Libre.colors.textSecondary, modifier = Modifier.padding(bottom = 12.dp))
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    singleLine = keyboard == KeyboardType.Phone,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboard),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(value) }) { Text(confirmLabel, color = Libre.colors.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler", color = Libre.colors.accent) } },
    )
}
