package io.github.davidx3d.clawdusage.ui

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.RangeSlider
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.davidx3d.clawdusage.R
import io.github.davidx3d.clawdusage.clawd.MascotDemoActs
import io.github.davidx3d.clawdusage.clawd.MascotMoods
import io.github.davidx3d.clawdusage.data.Lang
import io.github.davidx3d.clawdusage.data.PlaceProbe
import io.github.davidx3d.clawdusage.data.Prefs
import io.github.davidx3d.clawdusage.data.Refresher
import io.github.davidx3d.clawdusage.data.Snapshot
import io.github.davidx3d.clawdusage.sky.SkyPhases
import io.github.davidx3d.clawdusage.sky.WeatherKinds
import io.github.davidx3d.clawdusage.sky.weatherKind
import io.github.davidx3d.clawdusage.widget.LargeWidget
import io.github.davidx3d.clawdusage.widget.MediumWidget
import io.github.davidx3d.clawdusage.widget.RefreshWorker
import io.github.davidx3d.clawdusage.widget.SmallWidget
import io.github.davidx3d.clawdusage.widget.WidgetRender
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(Lang.ctx(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        RefreshWorker.schedule(this)
        CrashLog.install(this)
        CrashLog.showIfAny(this)
        setContent {
            val prefs = remember { Prefs(this) }
            var wallpaper by remember { mutableStateOf(prefs.wallpaperColors) }
            ClawdTheme(wallpaper) {
                MainScreen(onLanguage = { recreate() }, onWallpaper = { wallpaper = it })
            }
        }
    }
}

const val ORIGINAL_URL = "https://github.com/Enhed/clawd-usage-winwidget"
const val SOURCE_URL = "https://github.com/david-x3d/clawd-usage-android"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun MainScreen(onLanguage: () -> Unit, onWallpaper: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val scope = rememberCoroutineScope()
    var snap by remember { mutableStateOf(prefs.snapshot) }
    var rev by remember { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    var widgetJob by remember { mutableStateOf<Job?>(null) }

    fun refresh() {
        if (refreshing) return
        scope.launch {
            refreshing = true
            snap = withContext(Dispatchers.IO) { Refresher.refresh(ctx) }
            refreshing = false
            WidgetRender.updateAll(ctx, events = true)
        }
    }
    // Settings changed: redraw the preview now, the widgets a moment later.
    fun changed(refetch: Boolean = false) {
        rev++
        widgetJob?.cancel()
        widgetJob = scope.launch { delay(600); if (refetch) refresh() else WidgetRender.updateAll(ctx, events = false) }
    }

    val login = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        rev++; refresh()
    }
    val locPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) prefs.locationMode = "ip"
        changed(refetch = true)
    }

    // Like the desktop widget: a fresh /usage every minute while the window is open.
    LaunchedEffect(Unit) {
        while (true) {
            refresh()
            delay(60_000)
        }
    }

    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                subtitle = {
                    val at = snap.usage?.at
                    Text(if (at == null) stringResource(R.string.never_updated)
                    else stringResource(R.string.updated_at, SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(at))))
                },
                actions = {
                    if (refreshing) LoadingIndicator(Modifier.size(40.dp).padding(end = 8.dp))
                    else IconButton(onClick = { refresh() }) { Icon(Icons.Rounded.Refresh, stringResource(R.string.refresh)) }
                },
                scrollBehavior = scroll,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
    ) { pad ->
        LazyColumn(contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = 32.dp), modifier = Modifier.navigationBarsPadding()) {
            item { Preview(snap, rev, refreshing, onRefresh = { refresh() }) }
            item { Account(prefs, snap, rev, onSignIn = { login.launch(Intent(ctx, LoginActivity::class.java)) }, onChanged = { changed(refetch = true) }) }
            item {
                Location(prefs, snap, rev, onMode = { mode ->
                    prefs.locationMode = mode
                    if (mode == "gps" && !PlaceProbe.hasLocationPermission(ctx)) locPerm.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    else changed(refetch = true)
                }, onChanged = { changed(refetch = true) })
            }
            item { WidgetOptions(prefs, rev, onChanged = { changed() }) }
            item { Look(prefs, rev, onLanguage = onLanguage, onWallpaper = { prefs.wallpaperColors = it; onWallpaper(it); rev++ }) }
            item { Playground(prefs, rev, onChanged = { changed() }) }
            item { About() }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Preview(snap: Snapshot, rev: Int, refreshing: Boolean, onRefresh: () -> Unit) {
    val ctx = LocalContext.current
    Surface(
        shape = RoundedCornerShape(36.dp),
        color = MaterialTheme.colorScheme.surfaceBright,
        modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp)) {
            AndroidView(
                factory = { LiveCardView(it) },
                update = { v -> v.setSnapshot(snap); if (rev >= 0) v.reload() },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                stringResource(R.string.tap_clawd),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp, top = 10.dp),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            ) {
                FilledTonalButton(onClick = onRefresh, enabled = !refreshing, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Refresh, null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                    Text(stringResource(R.string.refresh))
                }
                var menu by remember { mutableStateOf(false) }
                Box(Modifier.weight(1f)) {
                    Button(onClick = { menu = true }, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Add, null, Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                        Text(stringResource(R.string.add_widget), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = RoundedCornerShape(20.dp)) {
                        for ((cls, label) in listOf(SmallWidget::class.java to R.string.size_small, MediumWidget::class.java to R.string.size_medium, LargeWidget::class.java to R.string.size_large)) {
                            DropdownMenuItem(text = { Text(stringResource(label)) }, leadingIcon = { Icon(Icons.Rounded.Widgets, null) }, onClick = {
                                menu = false
                                AppWidgetManager.getInstance(ctx).requestPinAppWidget(ComponentName(ctx, cls), null, null)
                            })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Account(prefs: Prefs, snap: Snapshot, rev: Int, onSignIn: () -> Unit, onChanged: () -> Unit) {
    var tokenDialog by remember { mutableStateOf(false) }
    val signedIn = remember(rev, snap) { prefs.authMode.isNotEmpty() }
    val acc = snap.account
    val items = ArrayList<@Composable (androidx.compose.material3.ListItemShapes) -> Unit>()
    if (signedIn) {
        val who = listOfNotNull(acc?.plan, acc?.email).joinToString(" · ")
        items += { sh ->
            ClickItem(sh, Icons.Rounded.Person, if (who.isNotEmpty()) stringResource(R.string.signed_in_as, who) else stringResource(R.string.signed_in),
                subtitle = when (snap.usageError) {
                    "auth" -> stringResource(R.string.err_auth)
                    "net" -> stringResource(R.string.err_net)
                    else -> null
                },
                shape = MaterialShapes.Sunny,
                trailing = {
                    TextButton(onClick = { prefs.signOut(); android.webkit.CookieManager.getInstance().removeAllCookies(null); onChanged() }) {
                        Icon(Icons.Rounded.Logout, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text(stringResource(R.string.sign_out))
                    }
                }) {}
        }
        if (snap.usageError == "auth") items += { sh -> ClickItem(sh, Icons.Rounded.Login, stringResource(R.string.sign_in_web), shape = MaterialShapes.Clover4Leaf, onClick = onSignIn) }
    } else {
        items += { sh -> ClickItem(sh, Icons.Rounded.Login, stringResource(R.string.sign_in_web), stringResource(R.string.sign_in_web_desc), shape = MaterialShapes.Clover4Leaf, onClick = onSignIn) }
        items += { sh -> ClickItem(sh, Icons.Rounded.Key, stringResource(R.string.sign_in_token), stringResource(R.string.sign_in_token_desc), shape = MaterialShapes.Pill) { tokenDialog = true } }
    }
    Group(stringResource(R.string.sec_account), items)

    if (tokenDialog) {
        var t by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { tokenDialog = false },
            icon = { Icon(Icons.Rounded.Key, null) },
            title = { Text(stringResource(R.string.sign_in_token)) },
            text = {
                Column {
                    Text(stringResource(R.string.sign_in_token_desc))
                    OutlinedTextField(t, { t = it.trim() }, singleLine = true, placeholder = { Text(stringResource(R.string.token_hint)) },
                        shape = RoundedCornerShape(16.dp), modifier = Modifier.padding(top = 12.dp).fillMaxWidth())
                }
            },
            confirmButton = {
                Button(enabled = t.length > 20, onClick = {
                    prefs.token = t; prefs.authMode = "token"; tokenDialog = false; onChanged()
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { tokenDialog = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Location(prefs: Prefs, snap: Snapshot, rev: Int, onMode: (String) -> Unit, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val mode = remember(rev) { prefs.locationMode }
    val modes = listOf("ip" to R.string.loc_ip, "gps" to R.string.loc_gps, "manual" to R.string.loc_manual)
    val items = ArrayList<@Composable (androidx.compose.material3.ListItemShapes) -> Unit>()
    items += { sh ->
        ContentItem(sh, Icons.Rounded.WbSunny, stringResource(R.string.sec_location), stringResource(R.string.loc_desc), shape = MaterialShapes.Sunny) {
            Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween), modifier = Modifier.fillMaxWidth()) {
                modes.forEachIndexed { i, (id, label) ->
                    ToggleButton(
                        checked = mode == id,
                        onCheckedChange = { onMode(id) },
                        shapes = when (i) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            modes.size - 1 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text(stringResource(label), maxLines = 1) }
                }
            }
            AnimatedVisibility(mode == "manual") {
                var lat by remember { mutableStateOf(prefs.manualLat) }
                var lon by remember { mutableStateOf(prefs.manualLon) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
                    OutlinedTextField(lat, { lat = it; prefs.manualLat = it; onChanged() }, label = { Text(stringResource(R.string.loc_lat)) },
                        singleLine = true, shape = RoundedCornerShape(16.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    OutlinedTextField(lon, { lon = it; prefs.manualLon = it; onChanged() }, label = { Text(stringResource(R.string.loc_lon)) },
                        singleLine = true, shape = RoundedCornerShape(16.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                }
            }
            val p = snap.place
            val w = snap.weather
            val now = if (p == null) stringResource(R.string.loc_unknown) else {
                val where = p.city ?: String.format(Locale.ROOT, "%.2f, %.2f", p.lat, p.lon)
                val wx = w?.let { val t = it.temp.roundToInt(); stringResource(R.string.weather_now, "${if (t > 0) "+" else ""}$t°", Lang.label(ctx, "wx." + weatherKind(it.code).id)) }
                stringResource(R.string.loc_now, listOfNotNull(where, wx).joinToString(" · "))
            }
            Text(now, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp))
        }
    }
    Group(stringResource(R.string.sec_location), items)
}

@Composable
private fun WidgetOptions(prefs: Prefs, rev: Int, onChanged: () -> Unit) {
    var r by remember { mutableIntStateOf(0) }
    val k = rev + r
    fun set(block: () -> Unit) { block(); r++; onChanged() }
    val items = ArrayList<@Composable (androidx.compose.material3.ListItemShapes) -> Unit>()
    items += { sh -> SwitchItem(sh, Icons.Rounded.Pets, stringResource(R.string.opt_mascot), stringResource(R.string.opt_mascot_desc), remember(k) { prefs.showMascot }, MaterialShapes.Clover4Leaf) { v -> set { prefs.showMascot = v } } }
    items += { sh -> SwitchItem(sh, Icons.Rounded.Cloud, stringResource(R.string.opt_sky), stringResource(R.string.opt_sky_desc), remember(k) { prefs.showSky }, MaterialShapes.Puffy) { v -> set { prefs.showSky = v } } }
    items += { sh -> SwitchItem(sh, Icons.Rounded.AutoAwesome, stringResource(R.string.opt_animate), stringResource(R.string.opt_animate_desc), remember(k) { prefs.animateWidgets }, MaterialShapes.SoftBurst) { v -> set { prefs.animateWidgets = v } } }
    items += { sh -> SwitchItem(sh, Icons.Rounded.Speed, stringResource(R.string.opt_activity), null, remember(k) { prefs.showActivity }, MaterialShapes.Cookie6Sided) { v -> set { prefs.showActivity = v } } }
    items += { sh -> SwitchItem(sh, Icons.Rounded.MonitorHeart, stringResource(R.string.opt_status), null, remember(k) { prefs.showStatus }, MaterialShapes.Cookie7Sided) { v -> set { prefs.showStatus = v } } }
    items += { sh -> SwitchItem(sh, Icons.Rounded.Person, stringResource(R.string.opt_account), null, remember(k) { prefs.showAccount }, MaterialShapes.Ghostish) { v -> set { prefs.showAccount = v } } }
    items += { sh -> SwitchItem(sh, Icons.Rounded.Schedule, stringResource(R.string.opt_clock), stringResource(R.string.opt_clock_desc), remember(k) { prefs.resetClock }, MaterialShapes.Cookie12Sided) { v -> set { prefs.resetClock = v } } }
    items += { sh ->
        ContentItem(sh, Icons.Rounded.Palette, stringResource(R.string.opt_thresholds), shape = MaterialShapes.Flower) {
            var warn by remember(k) { mutableFloatStateOf(prefs.warnPercent.toFloat()) }
            var crit by remember(k) { mutableFloatStateOf(prefs.critPercent.toFloat()) }
            Text(stringResource(R.string.opt_warn, warn.roundToInt()))
            Slider(warn, { warn = it }, valueRange = 10f..95f, onValueChangeFinished = { set { prefs.warnPercent = warn.roundToInt(); if (prefs.critPercent <= prefs.warnPercent) prefs.critPercent = (prefs.warnPercent + 5).coerceAtMost(100) } })
            Text(stringResource(R.string.opt_crit, crit.roundToInt()))
            Slider(crit, { crit = it }, valueRange = 15f..100f, onValueChangeFinished = { set { prefs.critPercent = crit.roundToInt().coerceAtLeast(prefs.warnPercent + 1) } })
        }
    }
    items += { sh ->
        // Working hours: the weekly even-pace tick moves only during them.
        ContentItem(sh, Icons.Rounded.Work, stringResource(R.string.opt_work), stringResource(R.string.opt_work_desc), shape = MaterialShapes.Cookie4Sided) {
            var range by remember(k) { mutableStateOf(prefs.workStartHour.toFloat()..prefs.workEndHour.toFloat()) }
            val a = range.start.roundToInt(); val b = range.endInclusive.roundToInt()
            Text(stringResource(R.string.opt_work_hours, "%02d:00".format(a), "%02d:00".format(b)))
            RangeSlider(range, { range = it }, valueRange = 0f..24f, steps = 23,
                onValueChangeFinished = { set { val s = range.start.roundToInt().coerceIn(0, 23); prefs.workStartHour = s; prefs.workEndHour = range.endInclusive.roundToInt().coerceIn(s + 1, 24) } })
            val days = remember(k) { prefs.workDays }
            val names = java.text.DateFormatSymbols.getInstance(LocalContext.current.resources.configuration.locales[0]).shortWeekdays
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                // Monday first; bit = Calendar.DAY_OF_WEEK - 1 (Sunday 0).
                for (dow in listOf(2, 3, 4, 5, 6, 7, 1)) {
                    val bit = 1 shl (dow - 1)
                    FilterChip(days and bit != 0, { set { prefs.workDays = days xor bit } }, { Text(names[dow]) })
                }
            }
        }
    }
    items += { sh ->
        val ctx = LocalContext.current
        ContentItem(sh, Icons.Rounded.Timer, stringResource(R.string.opt_refresh), shape = MaterialShapes.Arch) {
            val cur = remember(k) { prefs.refreshMinutes }
            val opts = listOf(15, 30, 60)
            Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween), modifier = Modifier.fillMaxWidth()) {
                opts.forEachIndexed { i, m ->
                    ToggleButton(
                        checked = cur == m,
                        onCheckedChange = { set { prefs.refreshMinutes = m; RefreshWorker.schedule(ctx, replace = true) } },
                        shapes = when (i) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            opts.size - 1 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text(stringResource(R.string.minutes, m)) }
                }
            }
        }
    }
    Group(stringResource(R.string.sec_widget), items)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Look(prefs: Prefs, rev: Int, onLanguage: () -> Unit, onWallpaper: (Boolean) -> Unit) {
    var sheet by remember { mutableStateOf(false) }
    val cur = remember(rev) { prefs.language }
    val curName = Lang.supported.firstOrNull { it.first == cur }?.second ?: stringResource(R.string.lang_system)
    val items = ArrayList<@Composable (androidx.compose.material3.ListItemShapes) -> Unit>()
    items += { sh -> ClickItem(sh, Icons.Rounded.Language, stringResource(R.string.sec_language), curName, MaterialShapes.Cookie4Sided) { sheet = true } }
    items += { sh -> SwitchItem(sh, Icons.Rounded.Wallpaper, stringResource(R.string.opt_wallpaper), stringResource(R.string.opt_wallpaper_desc), remember(rev) { prefs.wallpaperColors }, MaterialShapes.Gem) { onWallpaper(it) } }
    Group(stringResource(R.string.sec_look), items)

    if (sheet) {
        ModalBottomSheet(onDismissRequest = { sheet = false }) {
            val ctx = LocalContext.current
            val all = listOf("" to stringResource(R.string.lang_system)) + Lang.supported
            LazyColumn(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                items(all.size) { i ->
                    val (tag, name) = all[i]
                    SegmentedListItem(
                        onClick = {
                            prefs.language = tag
                            sheet = false
                            WidgetRender.updateAll(ctx, events = false)
                            onLanguage()
                        },
                        shapes = ListItemDefaults.segmentedShapes(index = i, count = all.size),
                        colors = segColors(),
                        leadingContent = { RadioButton(selected = tag == cur, onClick = null) },
                    ) { Text(name) }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Playground(prefs: Prefs, rev: Int, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    var r by remember { mutableIntStateOf(0) }
    val k = rev + r
    fun set(block: () -> Unit) { block(); r++; onChanged() }
    val items = ArrayList<@Composable (androidx.compose.material3.ListItemShapes) -> Unit>()
    items += { sh ->
        ContentItem(sh, Icons.Rounded.Pets, stringResource(R.string.dev_mood), stringResource(R.string.dev_desc), MaterialShapes.Clover8Leaf) {
            val cur = remember(k) { prefs.devMood }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(cur.isEmpty(), { set { prefs.devMood = "" } }, { Text(stringResource(R.string.dev_auto)) })
                for (m in MascotMoods) FilterChip(cur == m, { set { prefs.devMood = m } }, { Text(Lang.label(ctx, "mood.$m")) })
            }
        }
    }
    items += { sh ->
        ContentItem(sh, Icons.Rounded.PlayArrow, stringResource(R.string.dev_play), shape = MaterialShapes.Burst) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(false, { LiveCardView.sharedBrain()?.startDemo() }, { Text(stringResource(R.string.dev_demo)) }, leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(18.dp)) })
                for (a in MascotDemoActs) FilterChip(false, { LiveCardView.sharedBrain()?.let { b -> b.target = null; b.startAct(a) } }, { Text(Lang.label(ctx, "act.$a")) })
            }
        }
    }
    items += { sh ->
        ContentItem(sh, Icons.Rounded.Favorite, stringResource(R.string.dev_hearts), shape = MaterialShapes.Heart) {
            val cur = remember(k) { prefs.devHearts }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(cur < 0, { set { prefs.devHearts = -1 } }, { Text(stringResource(R.string.dev_auto)) })
                for (h in 6 downTo 0) FilterChip(cur == h, { set { prefs.devHearts = h } }, { Text(Lang.label(ctx, "health.$h")) })
            }
        }
    }
    items += { sh ->
        ContentItem(sh, Icons.Rounded.WbSunny, stringResource(R.string.dev_time), shape = MaterialShapes.VerySunny) {
            val cur = remember(k) { prefs.devPhase }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(cur.isEmpty(), { set { prefs.devPhase = "" } }, { Text(stringResource(R.string.dev_auto)) })
                for (p in SkyPhases) FilterChip(cur == p, { set { prefs.devPhase = p } }, { Text(Lang.label(ctx, "phase.$p")) })
            }
        }
    }
    items += { sh ->
        ContentItem(sh, Icons.Rounded.Cloud, stringResource(R.string.dev_weather), shape = MaterialShapes.Puffy) {
            val cur = remember(k) { prefs.devWeather }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(cur < 0, { set { prefs.devWeather = -1 } }, { Text(stringResource(R.string.dev_auto)) })
                for (w in WeatherKinds) {
                    val code = w.codes[w.codes.size / 2]
                    FilterChip(cur == code, { set { prefs.devWeather = code } }, { Text(Lang.label(ctx, "wx.${w.id}")) })
                }
            }
        }
    }
    Group(stringResource(R.string.sec_dev), items)
}

@Composable
private fun About() {
    val ctx = LocalContext.current
    fun open(url: String) = ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    val ver = remember { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "" }
    val items = ArrayList<@Composable (androidx.compose.material3.ListItemShapes) -> Unit>()
    items += { sh -> ClickItem(sh, Icons.Rounded.Favorite, stringResource(R.string.about_original), stringResource(R.string.about_port), MaterialShapes.Heart,
        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, stringResource(R.string.open_link)) }) { open(ORIGINAL_URL) } }
    items += { sh -> ClickItem(sh, Icons.Rounded.Code, stringResource(R.string.about_source), SOURCE_URL.removePrefix("https://"), MaterialShapes.Slanted,
        trailing = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, stringResource(R.string.open_link)) }) { open(SOURCE_URL) } }
    items += { sh -> ClickItem(sh, Icons.Rounded.Info, stringResource(R.string.version, ver), stringResource(R.string.about_note), MaterialShapes.Circle) {} }
    Group(stringResource(R.string.sec_about), items)
}
