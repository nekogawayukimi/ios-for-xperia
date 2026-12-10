package fr.librexperia.phone.ui.incall

import androidx.compose.foundation.clickable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role

/** Clic sans effet d'ondulation (style des cellules en verre). */
fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    this.clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)
