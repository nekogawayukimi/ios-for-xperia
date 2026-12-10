package fr.librexperia.files.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.Settings
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import fr.librexperia.files.PreviewRequest
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.glass
import fr.librexperia.files.FilesViewModel
import fr.librexperia.files.core.FileKind
import fr.librexperia.files.core.Formats
import fr.librexperia.files.core.ZipTools
import fr.librexperia.files.data.FileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** Aperçu plein écran, avec balayage horizontal entre les fichiers de la liste d'origine. */
@Composable
fun PreviewScreen(vm: FilesViewModel, request: PreviewRequest, onClose: () -> Unit) {
    val context = LocalContext.current
    val dialogs = rememberItemDialogs()
    val items = request.items
    val pager = rememberPagerState(initialPage = request.index.coerceIn(0, (items.size - 1).coerceAtLeast(0))) { items.size }
    var chrome by remember { mutableStateOf(true) }
    var zoomed by remember { mutableStateOf(false) }
    LaunchedEffect(pager.settledPage) {
        zoomed = false
        val p = vm.preview
        if (p != null && p.items == items && p.index != pager.settledPage) vm.preview = p.copy(index = pager.settledPage)
        items.getOrNull(pager.settledPage)?.let { vm.recordOpened(it.path) }
    }
    val item = items.getOrNull(pager.currentPage.coerceAtMost(items.lastIndex)) ?: return
    val dark = item.kind == FileKind.Image || item.kind == FileKind.Video
    Box(Modifier.fillMaxSize().background(if (dark) Color.Black else Libre.colors.background)) {
        HorizontalPager(
            state = pager,
            userScrollEnabled = !zoomed,
            key = { items[it].path },
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val it = items[page]
            val active = page == pager.settledPage
            Box(Modifier.fillMaxSize()) {
                when (it.kind) {
                    FileKind.Image -> ImagePreview(it, onTap = { chrome = !chrome }, onZoom = { z -> if (active) zoomed = z })
                    FileKind.Pdf -> PdfPreview(it, onZoom = { z -> if (active) zoomed = z })
                    FileKind.Text -> TextPreview(it)
                    FileKind.Video, FileKind.Audio -> MediaPreview(it, active)
                    FileKind.Archive -> if (it.extension == "zip") ZipPreview(vm, it) else OtherPreview(vm, it)
                    FileKind.Apk -> ApkPreview(vm, it)
                    else -> OtherPreview(vm, it)
                }
            }
        }
        AnimatedVisibility(chrome, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
            Row(
                Modifier
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GlassIconButton(LibreIcons.Close, "Fermer", onClose)
                Column(
                    Modifier.weight(1f).glass(RoundedCornerShape(22.dp), barGlass()).padding(horizontal = 14.dp, vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(item.name, style = Libre.type.callout.copy(fontWeight = FontWeight.SemiBold), color = Libre.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        (if (items.size > 1) "${pager.currentPage + 1} sur ${items.size} · " else "") + Formats.size(item.size) + " · " + Formats.relative(item.modified),
                        style = Libre.type.caption, color = Libre.colors.textSecondary, maxLines = 1,
                    )
                }
                GlassIconButton(FilesIcons.MoreCircle, "Plus", { dialogs.menuFor = listOf(item) })
            }
        }
        AnimatedVisibility(chrome, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomCenter)) {
            SelectionBar(
                enabled = true,
                actions = listOf(
                    SelectionAction(FilesIcons.Share, "Partager") { shareFiles(context, vm, listOf(item)) },
                    SelectionAction(FilesIcons.Open, "Ouvrir avec") { openWith(context, vm, item) },
                    SelectionAction(FilesIcons.Tag, "Tags") { dialogs.tagging = listOf(item) },
                    SelectionAction(FilesIcons.Info, "Infos") { dialogs.info = item },
                    SelectionAction(FilesIcons.Trash, "Supprimer", destructive = true) { vm.moveToTrash(listOf(item)) },
                ),
            )
        }
    }
    ItemDialogsHost(vm, dialogs, showReveal = true)
}

@Composable
private fun Loading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Libre.colors.textSecondary) }
}

@Composable
private fun Failure(message: String) {
    Box(Modifier.fillMaxSize().padding(40.dp), contentAlignment = Alignment.Center) {
        Text(message, style = Libre.type.callout, color = Libre.colors.textSecondary, textAlign = TextAlign.Center)
    }
}

/** Image avec pincement pour zoomer et double appui (×1 / ×2,5). */
@Composable
private fun ImagePreview(item: FileItem, onTap: () -> Unit, onZoom: (Boolean) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val targetPx = with(density) { maxOf(maxWidth, maxHeight).toPx() * 1.6f }.toInt()
        val bmp by produceState<Result<ImageBitmap>?>(null, item.path) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val src = ImageDecoder.createSource(item.file)
                    ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                        val longest = maxOf(info.size.width, info.size.height)
                        if (longest > targetPx) decoder.setTargetSampleSize((longest / targetPx).coerceAtLeast(1))
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    }.asImageBitmap()
                }
            }
        }
        val zoom = remember(item.path) { ZoomState() }
        when (val r = bmp) {
            null -> Loading()
            else -> r.fold(
                onSuccess = { img ->
                    Image(
                        img, contentDescription = item.name, contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .pinchZoom(zoom, onZoomChange = onZoom)
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onTap = { onTap() },
                                    onDoubleTap = { tap ->
                                        if (zoom.zoomed) zoom.reset() else {
                                            zoom.scale = 2.5f
                                            zoom.apply(1f, Offset((size.width / 2f - tap.x) * 1.5f, (size.height / 2f - tap.y) * 1.5f), size.width, size.height)
                                        }
                                        onZoom(zoom.zoomed)
                                    },
                                )
                            }
                            .zoomLayer(zoom),
                    )
                },
                onFailure = { Failure("Impossible d'afficher cette image.") },
            )
        }
    }
}

/** PDF page par page (PdfRenderer d'Android), rendu à la largeur de l'écran. */
@Composable
private fun PdfPreview(item: FileItem, onZoom: (Boolean) -> Unit) {
    val state = remember(item.path) {
        runCatching {
            val pfd = ParcelFileDescriptor.open(item.file, ParcelFileDescriptor.MODE_READ_ONLY)
            pfd to PdfRenderer(pfd)
        }
    }
    val mutex = remember { Mutex() }
    DisposableEffect(item.path) {
        onDispose { state.getOrNull()?.let { (pfd, r) -> runCatching { r.close() }; runCatching { pfd.close() } } }
    }
    val renderer = state.getOrNull()?.second
    if (renderer == null) { Failure("Ce PDF est illisible ou protégé par un mot de passe."); return }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() * 1.5f }.toInt().coerceAtMost(2000)
        val zoom = remember(item.path) { ZoomState(maxScale = 4f) }
        LazyColumn(
            Modifier.fillMaxSize().background(Color(0xFF2A2B30)).pinchZoom(zoom, verticalScrollInside = true, onZoomChange = onZoom)
                .pointerInput(Unit) { detectTapGestures(onDoubleTap = { if (zoom.zoomed) zoom.reset() else zoom.scale = 2f; onZoom(zoom.zoomed) }) }
                .zoomLayer(zoom),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 110.dp, bottom = previewBottomSpace(), start = 10.dp, end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items((0 until renderer.pageCount).toList()) { index ->
                val page by produceState<ImageBitmap?>(null, index) {
                    value = withContext(Dispatchers.IO) {
                        mutex.withLock {
                            runCatching {
                                renderer.openPage(index).use { p ->
                                    val w = widthPx
                                    val h = (w.toFloat() * p.height / p.width).toInt().coerceAtLeast(1)
                                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                    bmp.eraseColor(android.graphics.Color.WHITE)
                                    p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                    bmp.asImageBitmap()
                                }
                            }.getOrNull()
                        }
                    }
                }
                val img = page
                if (img == null) {
                    Box(Modifier.fillMaxWidth().aspectRatio(0.707f).background(Color.White))
                } else {
                    Image(img, contentDescription = "Page ${index + 1}", modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)), contentScale = ContentScale.FillWidth)
                }
            }
            item {
                Text(
                    "${renderer.pageCount} page${if (renderer.pageCount > 1) "s" else ""}",
                    style = Libre.type.footnote, color = Color(0xFFB0B2BA), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Texte brut (512 Ko au plus), en police à chasse fixe. */
@Composable
private fun TextPreview(item: FileItem) {
    val text by produceState<String?>(null, item.path) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                item.file.inputStream().use { s ->
                    val buf = ByteArray(512 * 1024)
                    val n = s.read(buf).coerceAtLeast(0)
                    val t = String(buf, 0, n, Charsets.UTF_8)
                    if (item.size > n) "$t\n\n… (aperçu limité aux 512 premiers Ko)" else t
                }
            }.getOrElse { "Impossible de lire ce fichier." }
        }
    }
    val t = text
    if (t == null) { Loading(); return }
    Box(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState())
            .padding(top = 110.dp, bottom = previewBottomSpace(), start = 16.dp, end = 16.dp),
    ) {
        Text(t, style = Libre.type.footnote.copy(fontFamily = FontFamily.Monospace, fontSize = 12.5.sp, lineHeight = 18.sp), color = Libre.colors.textPrimary)
    }
}

/** Vidéo ou son : lecteur Android avec ses commandes. */
@Composable
private fun MediaPreview(item: FileItem, active: Boolean) {
    val audio = item.kind == FileKind.Audio
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (audio) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 160.dp)) {
                Box(Modifier.size(180.dp).clip(RoundedCornerShape(28.dp)).background(kindColor(FileKind.Audio)), contentAlignment = Alignment.Center) {
                    Icon(LibreIcons.Music, contentDescription = null, tint = Color.White, modifier = Modifier.size(90.dp))
                }
                Text(item.name, style = Libre.type.headline, color = Libre.colors.textPrimary, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp))
            }
        }
        if (!active) {
            if (!audio) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    FileIcon(item, 220.dp)
                    Icon(LibreIcons.Play, contentDescription = null, tint = Color.White, modifier = Modifier.size(56.dp))
                }
            }
            return@Box
        }
        AndroidView(
            factory = { ctx ->
                VideoView(ctx).apply {
                    val controller = MediaController(ctx)
                    controller.setAnchorView(this)
                    setMediaController(controller)
                    setVideoURI(Uri.fromFile(item.file))
                    setOnPreparedListener { start(); controller.show(0) }
                    setOnErrorListener { _, _, _ -> true }
                }
            },
            onRelease = { it.stopPlayback() },
            modifier = if (audio) Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(previewBottomSpace() + 50.dp).padding(bottom = previewBottomSpace()) else Modifier.fillMaxWidth(),
        )
    }
}

/** Bas de l'aperçu : barre d'actions flottante (64 dp + marges) et barre de navigation d'Android. */
@Composable
private fun previewBottomSpace(): androidx.compose.ui.unit.Dp =
    SelectionBarSpace + 16.dp + androidx.compose.foundation.layout.WindowInsets.navigationBars
        .asPaddingValues().calculateBottomPadding()

/** Contenu d'une archive ZIP et bouton « Décompresser ». */
@Composable
private fun ZipPreview(vm: FilesViewModel, item: FileItem) {
    val entries by produceState<Result<List<ZipTools.Entry>>?>(null, item.path) {
        value = withContext(Dispatchers.IO) { runCatching { ZipTools.list(item.file) } }
    }
    val r = entries ?: run { Loading(); return }
    val list = r.getOrNull() ?: run { Failure("Cette archive est endommagée ou chiffrée."); return }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 110.dp, bottom = previewBottomSpace())) {
        item {
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DocumentGlyph(FileKind.Archive, 72.dp, 90.dp)
                Text("${list.count { !it.isDir }} fichiers · ${Formats.size(list.sumOf { it.size.coerceAtLeast(0) })} une fois décompressés", style = Libre.type.footnote, color = Libre.colors.textSecondary)
                PrimaryButton("Décompresser", FilesIcons.Unzip) { vm.extract(item) }
            }
        }
        val files = list.filter { !it.isDir }
        items(files.take(500)) { e ->
            FileCellRow(
                title = e.name.substringAfterLast('/'),
                subtitle = e.name.substringBeforeLast('/', "").ifEmpty { null },
                value = Formats.size(e.size.coerceAtLeast(0)),
                leading = { DocumentGlyph(FileKind.of(e.name), 26.dp, 32.dp) },
                dividerInset = 54.dp,
            )
        }
    }
}

private data class Apk(val label: String, val pkg: String, val version: String, val icon: ImageBitmap?)

/** APK : nom, version et installation en un geste. */
@Composable
private fun ApkPreview(vm: FilesViewModel, item: FileItem) {
    val context = LocalContext.current
    val apk by produceState<Apk?>(null, item.path) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val pm = context.packageManager
                val info = pm.getPackageArchiveInfo(item.path, 0)!!
                val app = info.applicationInfo!!
                app.sourceDir = item.path
                app.publicSourceDir = item.path
                Apk(app.loadLabel(pm).toString(), info.packageName, info.versionName ?: "?", app.loadIcon(pm).toBitmap(192, 192).asImageBitmap())
            }.getOrElse { Apk(item.name, "", "?", null) }
        }
    }
    val a = apk ?: run { Loading(); return }
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        if (a.icon != null) Image(a.icon, contentDescription = null, modifier = Modifier.size(96.dp)) else DocumentGlyph(FileKind.Apk, 76.dp, 96.dp)
        Text(a.label, style = Libre.type.title, color = Libre.colors.textPrimary, textAlign = TextAlign.Center)
        Text(
            listOf("Version ${a.version}", a.pkg, Formats.size(item.size)).filter { it.isNotBlank() }.joinToString(" · "),
            style = Libre.type.footnote, color = Libre.colors.textSecondary, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        PrimaryButton("Installer", FilesIcons.Install) {
            val pm = context.packageManager
            if (!pm.canRequestPackageInstalls()) {
                vm.toast("Autorisez Fichiers à installer des applis, puis touchez à nouveau « Installer ».")
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            } else {
                runCatching { context.startActivity(vm.repo.viewIntent(item.file)) }.onFailure { vm.toast("L'installateur d'Android est indisponible.") }
            }
        }
    }
}

/** Fichier sans aperçu intégré : icône, infos et « Ouvrir avec ». */
@Composable
private fun OtherPreview(vm: FilesViewModel, item: FileItem) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        DocumentGlyph(item.kind, 84.dp, 106.dp)
        Text(item.name, style = Libre.type.headline, color = Libre.colors.textPrimary, textAlign = TextAlign.Center)
        Text("${item.kind.label} · ${Formats.size(item.size)}", style = Libre.type.footnote, color = Libre.colors.textSecondary)
        Spacer(Modifier.height(8.dp))
        PrimaryButton("Ouvrir avec une autre app", FilesIcons.Open) { openWith(context, vm, item) }
    }
}

@Composable
fun PrimaryButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    Row(
        Modifier.height(46.dp).clip(CircleShape).background(Libre.colors.accent).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
        Text(text, style = Libre.type.bodyStrong, color = Color.White)
    }
}
