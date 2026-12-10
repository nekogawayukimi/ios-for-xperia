package fr.librexperia.messages.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.librexperia.design.Libre
import fr.librexperia.design.glass
import fr.librexperia.messages.data.ContactSuggestion
import fr.librexperia.messages.data.Participant
import fr.librexperia.messages.util.PhoneNumbers

/** « Nouveau message » : choix des destinataires puis saisie. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewMessageScreen(
    recipients: List<Participant>,
    onRecipients: (List<Participant>) -> Unit,
    suggest: suspend (String) -> List<ContactSuggestion>,
    onCancel: () -> Unit,
    composer: @Composable () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var suggestions by remember { mutableStateOf(emptyList<ContactSuggestion>()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(query) { suggestions = if (query.isBlank()) emptyList() else suggest(query) }
    LaunchedEffect(Unit) { if (recipients.isEmpty()) runCatching { focus.requestFocus() } }

    fun add(p: Participant) {
        if (recipients.none { PhoneNumbers.same(it.address, p.address) }) onRecipients(recipients + p)
        query = ""
    }
    val typedNumber = query.trim().takeIf { q -> q.count { it.isDigit() } >= 3 && q.all { it.isDigit() || it in "+ .-()" } || q.contains('@') }

    Column(Modifier.fillMaxSize().background(Libre.colors.background).windowInsetsPadding(WindowInsets.navigationBars).imePadding()) {
        Column(
            Modifier
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(12.dp)
                .fillMaxWidth()
                .glass(RoundedCornerShape(26.dp), barGlass())
                .padding(bottom = 6.dp),
        ) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("Nouveau message", style = Libre.type.headline, color = Libre.colors.textPrimary, modifier = Modifier.align(Alignment.Center))
                Text("Annuler", style = Libre.type.body, color = Libre.colors.accent, modifier = Modifier.align(Alignment.CenterEnd).clickable(onClick = onCancel))
            }
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("À :", style = Libre.type.body, color = Libre.colors.textSecondary)
                recipients.forEach { p ->
                    Text(
                        p.displayName,
                        style = Libre.type.callout.copy(fontWeight = FontWeight.Medium),
                        color = Libre.colors.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .widthIn(max = 220.dp)
                            .clip(CircleShape)
                            .background(Libre.colors.accent.copy(alpha = 0.16f))
                            .clickable { onRecipients(recipients - p) }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = Libre.type.body.copy(color = Libre.colors.textPrimary),
                    cursorBrush = SolidColor(Libre.colors.accent),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { typedNumber?.let { add(Participant(PhoneNumbers.normalize(it))) } }),
                    modifier = Modifier.widthIn(min = 80.dp).padding(vertical = 4.dp).focusRequester(focus),
                )
            }
        }

        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            if (typedNumber != null) {
                item {
                    SuggestionRow(Participant(PhoneNumbers.normalize(typedNumber)), "Utiliser ${PhoneNumbers.display(typedNumber)}", null) {
                        add(Participant(PhoneNumbers.normalize(typedNumber)))
                    }
                }
            }
            items(suggestions, key = { it.contactId.toString() + it.number }) { s ->
                val p = Participant(s.number, s.name, s.photoUri, s.contactId)
                SuggestionRow(p, s.name, "${s.label} ${PhoneNumbers.display(s.number)}") { add(p) }
            }
        }
        composer()
    }
}

@Composable
private fun SuggestionRow(p: Participant, title: String, subtitle: String?, onClick: () -> Unit) = Column {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(p, 38.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(title, style = Libre.type.bodyStrong, color = Libre.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = Libre.type.footnote, color = Libre.colors.textSecondary, maxLines = 1)
        }
    }
    Box(Modifier.padding(start = 70.dp).fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
}
