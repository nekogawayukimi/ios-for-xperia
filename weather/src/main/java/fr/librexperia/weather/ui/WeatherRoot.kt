package fr.librexperia.weather.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.LibreMotion
import fr.librexperia.design.glass
import fr.librexperia.design.rememberReduceMotion
import fr.librexperia.weather.data.Place
import fr.librexperia.weather.data.TemperatureUnit

/** Navigation de l'app : pages des villes ⇄ liste des villes, aperçu d'une ville cherchée. */
@Composable
fun WeatherRoot(vm: WeatherViewModel) {
    val placesOrNull by vm.places.collectAsStateWithLifecycle()
    val places = placesOrNull ?: run {
        Box(Modifier.fillMaxSize().background(Color.Black))
        return
    }
    val forecasts by vm.forecasts.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val errors by vm.errors.collectAsStateWithLifecycle()
    val unit by vm.unit.collectAsStateWithLifecycle()
    val alerts by vm.alerts.collectAsStateWithLifecycle()
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()
    val search by vm.search.collectAsStateWithLifecycle()
    val preview by vm.preview.collectAsStateWithLifecycle()
    val locating by vm.locating.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val reduce = rememberReduceMotion()
    var lastPreview by remember { mutableStateOf<Place?>(null) }
    if (preview != null) lastPreview = preview

    var showList by rememberSaveable { mutableStateOf(places.isEmpty()) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var askedOnce by rememberSaveable { mutableStateOf(false) }
    var hasLocation by rememberSaveable { mutableStateOf(vm.hasLocationPermission()) }

    LaunchedEffect(places.isEmpty()) { if (places.isEmpty()) showList = true }

    // Icônes de la barre d'état : claires sur le ciel, sombres sur la liste en mode clair.
    val view = LocalView.current
    val lightBars = showList && preview == null && !Libre.colors.isDark
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = lightBars
        controller.isAppearanceLightNavigationBars = lightBars
    }

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val granted = result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocation = granted || vm.hasLocationPermission()
        vm.onLocationPermission(hasLocation)
    }
    fun askLocation() {
        if (vm.hasLocationPermission()) {
            hasLocation = true
            vm.onLocationPermission(true)
        } else if (askedOnce) {
            // Refus définitif possible : on ouvre la fiche de l'app dans les réglages.
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } else {
            askedOnce = true
            permissions.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.POST_NOTIFICATIONS))
        }
    }
    // Premier lancement : proposer la position (et les notifications d'alertes).
    LaunchedEffect(Unit) {
        if (places.isEmpty() && !vm.hasLocationPermission() && !askedOnce) askLocation()
    }

    BackHandler(enabled = preview != null) { vm.closePreview() }
    BackHandler(enabled = preview == null && showList && places.isNotEmpty()) {
        vm.setQuery("")
        showList = false
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AnimatedContent(
            targetState = showList,
            transitionSpec = {
                val spec: FiniteAnimationSpec<Float> = if (reduce) tween(150) else LibreMotion.zoom()
                if (targetState) {
                    (fadeIn(tween(220)) + scaleIn(spec, initialScale = 1.08f)) togetherWith (fadeOut(tween(180)) + scaleOut(spec, targetScale = 0.92f))
                } else {
                    (fadeIn(tween(220)) + scaleIn(spec, initialScale = 0.92f)) togetherWith (fadeOut(tween(180)) + scaleOut(spec, targetScale = 1.08f))
                }
            },
            label = "nav",
        ) { list ->
            if (list) {
                CityListScreen(
                    places = places,
                    forecasts = forecasts,
                    unit = unit,
                    search = search,
                    canUseLocation = hasLocation,
                    locating = locating,
                    alerts = alerts,
                    themeMode = themeMode,
                    onQuery = vm::setQuery,
                    onPickResult = vm::openPreview,
                    onOpen = { i ->
                        page = i
                        vm.setQuery("")
                        showList = false
                    },
                    onRemove = vm::remove,
                    onMove = vm::move,
                    onUseLocation = ::askLocation,
                    onUnit = vm::setUnit,
                    onAlerts = { on ->
                        vm.setAlerts(on)
                        if (on && !askedOnce) {
                            askedOnce = true
                            permissions.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                        }
                    },
                    onTheme = vm::setTheme,
                )
            } else {
                CityPager(
                    places = places,
                    initialPage = page.coerceIn(0, (places.size - 1).coerceAtLeast(0)),
                    onPage = { page = it },
                    forecastFor = { forecasts[it.id] },
                    loadingFor = { it.id in loading },
                    errorFor = { it.id in errors },
                    unit = unit,
                    onRefresh = vm::refresh,
                    onOpenList = { showList = true },
                )
            }
        }

        AnimatedVisibility(
            visible = preview != null,
            enter = slideInVertically(if (reduce) tween(150) else LibreMotion.panel<IntOffset>()) { it } + fadeIn(),
            exit = slideOutVertically(if (reduce) tween(150) else LibreMotion.panel<IntOffset>()) { it } + fadeOut(),
        ) {
            lastPreview?.let { p ->
                PreviewSheet(
                    place = p,
                    alreadyAdded = places.any { it.id == p.id },
                    vm = vm,
                    unit = unit,
                    loading = p.id in loading,
                    error = p.id in errors,
                )
            }
        }
    }
}

/** Hauteur de la barre du bas (points des pages, liste), hors barre de navigation d'Android. */
private val WeatherBarHeight = 56.dp

@Composable
private fun CityPager(
    places: List<Place>,
    initialPage: Int,
    onPage: (Int) -> Unit,
    forecastFor: (Place) -> fr.librexperia.weather.data.Forecast?,
    loadingFor: (Place) -> Boolean,
    errorFor: (Place) -> Boolean,
    unit: TemperatureUnit,
    onRefresh: (Place) -> Unit,
    onOpenList: () -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = initialPage) { places.size }
    LaunchedEffect(pagerState) { snapshotFlow { pagerState.currentPage }.collect { onPage(it) } }
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val bottom = insets.calculateBottomPadding()

    Box(Modifier.fillMaxSize()) {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { places[it].id }) { i ->
            val place = places[i]
            CityPage(
                place = place,
                forecast = forecastFor(place),
                unit = unit,
                loading = loadingFor(place),
                error = errorFor(place),
                onRefresh = { onRefresh(place) },
                topInset = insets.calculateTopPadding(),
                bottomPadding = bottom + WeatherBarHeight,
            )
        }

        // Barre du bas en verre : points des pages et accès à la liste.
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .glass(RoundedCornerShape(0.dp), GlassStyle.onWallpaper(alpha = 0.12f))
                .padding(bottom = bottom)
                .height(WeatherBarHeight)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(Modifier.size(48.dp))
            Row(
                Modifier.semantics { contentDescription = "Ville ${pagerState.currentPage + 1} sur ${places.size}" },
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                places.forEachIndexed { i, p ->
                    val active = i == pagerState.currentPage
                    val tint = Color.White.copy(alpha = if (active) 1f else 0.45f)
                    if (p.isCurrentLocation) {
                        Icon(LibreIcons.Pin, contentDescription = null, tint = tint, modifier = Modifier.size(11.dp))
                    } else {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(tint))
                    }
                }
            }
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "Liste des villes", onClick = onOpenList),
                contentAlignment = Alignment.Center,
            ) {
                Icon(LibreIcons.Grid, contentDescription = "Liste des villes", tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
private fun PreviewSheet(
    place: Place,
    alreadyAdded: Boolean,
    vm: WeatherViewModel,
    unit: TemperatureUnit,
    loading: Boolean,
    error: Boolean,
) {
    val forecasts by vm.forecasts.collectAsStateWithLifecycle()
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    Box(Modifier.fillMaxSize().padding(top = insets.calculateTopPadding() + 8.dp).clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))) {
        CityPage(
            place = place,
            forecast = forecasts[place.id],
            unit = unit,
            loading = loading,
            error = error,
            onRefresh = { vm.refresh(place) },
            topInset = 40.dp,
            bottomPadding = insets.calculateBottomPadding(),
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SheetButton("Annuler", bold = false) { vm.closePreview() }
            if (!alreadyAdded) SheetButton("Ajouter", bold = true) { vm.addPreview() }
        }
    }
}

@Composable
private fun SheetButton(text: String, bold: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .glass(CircleShape, GlassStyle.onWallpaper(alpha = 0.18f))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            text,
            style = Libre.type.body.copy(fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium),
            color = Color.White,
        )
    }
}
