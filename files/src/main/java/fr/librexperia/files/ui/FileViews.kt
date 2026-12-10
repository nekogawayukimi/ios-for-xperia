@file:OptIn(ExperimentalFoundationApi::class)

package fr.librexperia.files.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.design.Libre
import fr.librexperia.files.core.FileKind
import fr.librexperia.files.core.Formats
import fr.librexperia.files.data.FileItem
import fr.librexperia.files.data.TagStore
import fr.librexperia.files.data.Thumbnails

/** Couleur du badge selon la famille de fichier. */
fun kindColor(kind: FileKind): Color = when (kind) {
    FileKind.Folder -> Color(0xFF3D8BFF)
    FileKind.Image -> Color(0xFFAF6BF2)
    FileKind.Video -> Color(0xFFEF5DA8)
    FileKind.Audio -> Color(0xFFFF7A45)
    FileKind.Pdf -> Color(0xFFEB3B3B)
    FileKind.Document -> Color(0xFF2F7BF6)
    FileKind.Spreadsheet -> Color(0xFF2EA866)
    FileKind.Presentation -> Color(0xFFF08A24)
    FileKind.Text -> Color(0xFF6E7380)
    FileKind.Archive -> Color(0xFF8D7B68)
    FileKind.Apk -> Color(0xFF34C77B)
    FileKind.Other -> Color(0xFF8E8F98)
}

@Composable
fun rememberThumbnail(item: FileItem): ImageBitmap? {
    if (!Thumbnails.supports(item.kind)) return null
    val context = LocalContext.current
    var bmp by remember(item.path, item.modified) { mutableStateOf(Thumbnails.cached(item)) }
    LaunchedEffect(item.path, item.modified) {
        if (bmp == null) bmp = Thumbnails.load(context, item)
    }
    return bmp
}

/** Icône d'un élément : dossier bleu, vignette, ou feuille avec badge coloré. */
@Composable
fun FileIcon(item: FileItem, size: Dp) {
    if (item.isDir) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Icon(FilesIcons.FolderFilled, contentDescription = null, tint = Color(0xFF2C64D8), modifier = Modifier.size(size))
            Icon(FilesIcons.Browse, contentDescription = null, tint = Color(0xFF5B9DFF), modifier = Modifier.size(size))
        }
        return
    }
    val thumb = rememberThumbnail(item)
    val w = size * 0.8f
    val h = size
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        if (thumb != null) {
            val ratio = thumb.width.toFloat() / thumb.height.coerceAtLeast(1)
            val (tw, th) = if (ratio >= 1f) size to size / ratio else size * ratio to size
            Image(
                thumb, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.width(tw).height(th).clip(RoundedCornerShape(size * 0.08f))
                    .border(0.5.dp, Libre.colors.separator, RoundedCornerShape(size * 0.08f)),
            )
            if (item.kind == FileKind.Video) {
                Box(
                    Modifier.align(Alignment.BottomStart).padding(size * 0.06f).clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 4.dp, vertical = 1.dp),
                ) { Text("▶", color = Color.White, fontSize = (size.value * 0.13f).sp) }
            }
        } else {
            DocumentGlyph(item.kind, w, h)
        }
    }
}

/** Feuille claire avec coin plié et badge de type (PDF, DOC, ZIP…). */
@Composable
fun DocumentGlyph(kind: FileKind, w: Dp, h: Dp) {
    val badge = kind.badge
    Box(
        Modifier.width(w).height(h).clip(RoundedCornerShape(w * 0.12f)).background(Color(0xFFF2F3F7)),
        contentAlignment = Alignment.BottomCenter,
    ) {
        // Lignes de texte suggérées.
        Column(Modifier.align(Alignment.TopStart).padding(start = w * 0.16f, top = h * 0.16f, end = w * 0.16f), verticalArrangement = Arrangement.spacedBy(h * 0.06f)) {
            repeat(3) { i ->
                Box(Modifier.fillMaxWidth(if (i == 2) 0.6f else 1f).height((h * 0.035f).coerceAtLeast(1.dp)).clip(RoundedCornerShape(1.dp)).background(Color(0xFFC9CBD3)))
            }
        }
        if (badge.isNotEmpty()) {
            Box(
                Modifier.padding(bottom = h * 0.1f).clip(RoundedCornerShape(3.dp)).background(kindColor(kind)).padding(horizontal = w * 0.07f, vertical = 1.dp),
            ) {
                Text(badge, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (w.value * 0.2f).coerceIn(6f, 13f).sp, maxLines = 1)
            }
        }
    }
}

fun subtitleFor(item: FileItem, withDate: Boolean = true): String = when {
    item.isDir -> if (item.childCount >= 0) Formats.itemCount(item.childCount) else "Dossier"
    withDate -> "${Formats.relative(item.modified)} · ${Formats.size(item.size)}"
    else -> Formats.size(item.size)
}

@Composable
private fun TagDots(tags: List<TagStore.Tag>) {
    if (tags.isEmpty()) return
    Row(horizontalArrangement = Arrangement.spacedBy((-3).dp)) {
        tags.take(4).forEach { TagDot(it.color, 9.dp, Modifier.border(1.dp, Libre.colors.background, androidx.compose.foundation.shape.CircleShape)) }
    }
}

/** Cellule de grille (3 colonnes) façon maquette « Dossier en grille ». */
@Composable
fun FileGridCell(
    item: FileItem,
    tags: List<TagStore.Tag>,
    selecting: Boolean,
    selected: Boolean,
    dimmed: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .width(110.dp)
            .alpha(if (dimmed) 0.45f else 1f)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) Libre.colors.accent.copy(alpha = 0.16f) else Color.Transparent)
            .combinedClickable(interaction, indication = null, role = Role.Button, onLongClick = onLongClick, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.size(width = 88.dp, height = 72.dp), contentAlignment = Alignment.Center) {
            FileIcon(item, 68.dp)
            if (selecting) SelectionMark(selected, Modifier.align(Alignment.BottomEnd), 22.dp)
        }
        Text(
            item.name, style = Libre.type.footnote.copy(fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, lineHeight = 15.sp),
            color = Libre.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TagDots(tags)
            Text(subtitleFor(item, withDate = false), style = Libre.type.caption.copy(fontWeight = FontWeight.Normal), color = Libre.colors.textSecondary, maxLines = 1)
        }
    }
}

/** Ligne de liste : icône, nom, date et taille, tags. */
@Composable
fun FileListRow(
    item: FileItem,
    tags: List<TagStore.Tag>,
    selecting: Boolean,
    selected: Boolean,
    dimmed: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    subtitle: String = subtitleFor(item),
    divider: Boolean = true,
) {
    Box(Modifier.alpha(if (dimmed) 0.45f else 1f)) {
        FileCellRow(
            title = item.name,
            subtitle = subtitle,
            leading = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (selecting) SelectionMark(selected)
                    FileIcon(item, 40.dp)
                }
            },
            trailing = { TagDots(tags) },
            chevron = item.isDir && !selecting,
            divider = divider,
            dividerInset = if (selecting) 100.dp else 66.dp,
            selected = selected,
            onLongClick = onLongClick,
            onClick = onClick,
        )
    }
}

@Composable
fun FillBox(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize()) { content() }
