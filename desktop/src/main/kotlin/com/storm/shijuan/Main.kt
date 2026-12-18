package com.storm.shijuan

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.DesktopBackDispatcher
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.DesktopConfiguration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.storm.shijuan.data.*
import com.storm.shijuan.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Dimension
import java.awt.GraphicsEnvironment

private fun isNiriSession(): Boolean {
    if (!System.getenv("NIRI_SOCKET").isNullOrBlank()) return true
    return System.getenv("XDG_CURRENT_DESKTOP")?.lowercase()?.contains("niri") == true
}

private fun applyNiriSimulatedSize(targetW: Int, targetH: Int) {
    Thread {
        runCatching {
            val winOut = ProcessBuilder("niri", "msg", "-j", "focused-window")
                .redirectErrorStream(true).start().inputStream.bufferedReader().readText()
            val winJson = org.json.JSONObject(winOut)
            val appId = winJson.optString("app_id", "")
            val title = winJson.optString("title", "")
            if (appId !in setOf("com-storm-shijuan-MainKt", "shijuan") && !title.contains("拾卷")) {
                return@runCatching
            }
            val outText = ProcessBuilder("niri", "msg", "-j", "focused-output")
                .redirectErrorStream(true).start().inputStream.bufferedReader().readText()
            val logical = org.json.JSONObject(outText).optJSONObject("logical")
            val outW = logical?.optInt("width", 2560) ?: 2560
            val outH = logical?.optInt("height", 1440) ?: 1440
            val w = targetW.coerceIn(DesktopUiConfig.MIN_SIM_WIDTH, (outW - 24).coerceAtLeast(DesktopUiConfig.MIN_SIM_WIDTH))
            val h = targetH.coerceIn(DesktopUiConfig.MIN_SIM_HEIGHT, (outH - 40).coerceAtLeast(DesktopUiConfig.MIN_SIM_HEIGHT))
            val winLayout = winJson.optJSONObject("layout")?.optJSONArray("window_size")
            val curW = winLayout?.optInt(0, 0) ?: 0
            val curH = winLayout?.optInt(1, 0) ?: 0
            if (curW >= outW - 2 && curH >= outH - 2) {
                ProcessBuilder("niri", "msg", "action", "fullscreen-window").start().waitFor()
            }
            ProcessBuilder("niri", "msg", "action", "move-window-to-floating").start().waitFor()
            ProcessBuilder("niri", "msg", "action", "set-window-width", w.toString()).start().waitFor()
            ProcessBuilder("niri", "msg", "action", "set-window-height", h.toString()).start().waitFor()
            ProcessBuilder("niri", "msg", "action", "center-window").start().waitFor()
        }
    }.start()
}

private fun isWaylandOrTilingSession(): Boolean {
    if (!System.getenv("WAYLAND_DISPLAY").isNullOrBlank()) return true
    if (System.getenv("XDG_SESSION_TYPE")?.equals("wayland", ignoreCase = true) == true) return true
    if (System.getenv("_JAVA_AWT_WM_NONREPARENTING") == "1") return true
    val desktop = System.getenv("XDG_CURRENT_DESKTOP")?.lowercase().orEmpty()
    return desktop in setOf("niri", "sway", "hyprland", "i3", "bspwm", "dwm", "awesome")
}

private fun computeInitialWindowSize(): DpSize {
    val bounds = runCatching {
        GraphicsEnvironment.getLocalGraphicsEnvironment()
            .defaultScreenDevice
            .defaultConfiguration
            .bounds
    }.getOrNull() ?: return DpSize(560.dp, 520.dp)

    val w = (bounds.width * 0.82f).toInt().coerceIn(480, 1120)
    val h = (bounds.height * 0.84f).toInt().coerceIn(460, 820)
    return DpSize(w.dp, h.dp)
}

private fun ensureLinuxXimEnv() {
    if (!System.getenv("XMODIFIERS").isNullOrBlank()) return
    if (System.getenv("DISPLAY").isNullOrBlank()) return
    if (System.getenv("SHIJUAN_IME_BOOTSTRAPPED") == "1") return

    val procCmd = runCatching { ProcessHandle.current().info().command().orElse("") }.getOrDefault("")
    if (!procCmd.endsWith("/shijuan")) return

    val hasFcitx = runCatching {
        java.io.File("/proc").listFiles()
            ?.any { dir ->
                dir.name.all { it.isDigit() } &&
                    runCatching { java.io.File(dir, "comm").readText().trim() }.getOrDefault("") in setOf("fcitx5", "fcitx")
            } == true
    }.getOrDefault(false)
    val xmod = if (hasFcitx) "@im=fcitx" else return

    runCatching {
        val args = ProcessHandle.current().info().arguments().orElse(emptyArray()).toList()
        val pb = ProcessBuilder(listOf(procCmd) + args)
        pb.environment()["XMODIFIERS"] = xmod
        pb.environment()["SHIJUAN_IME_BOOTSTRAPPED"] = "1"
        pb.inheritIO()
        val child = pb.start()
        kotlin.system.exitProcess(child.waitFor())
    }
}

fun main() {
    ensureLinuxXimEnv()
    if (System.getProperty("skiko.renderApi") == null) {
        System.setProperty("skiko.renderApi", System.getenv("SKIKO_RENDER_API") ?: "SOFTWARE")
    }
    application {
        val desktopContext = remember { Context() }
        val store = remember {
            DesktopUiConfig.init(desktopContext)
            Store(desktopContext).also { s ->
                DevLog.init(desktopContext, s.isDevModeEnabled)
                ComicImages.loader(desktopContext)
            }
        }
        val windowState = rememberWindowState(size = computeInitialWindowSize())
        val useUndecorated = remember { isWaylandOrTilingSession() }
        val inNiri = remember { isNiriSession() }
        var floatingCycleStep by remember { mutableIntStateOf(0) } // 0=half, 1=full, 2=sim

        val applySimulatedMode = remember(windowState, inNiri) {
            {
                val w = DesktopUiConfig.simWidth
                val h = DesktopUiConfig.simHeight
                if (inNiri) {
                    applyNiriSimulatedSize(w, h)
                } else {
                    val bounds = runCatching {
                        GraphicsEnvironment.getLocalGraphicsEnvironment()
                            .defaultScreenDevice.defaultConfiguration.bounds
                    }.getOrNull()
                    val cw = if (bounds != null) w.coerceAtMost((bounds.width - 24).coerceAtLeast(DesktopUiConfig.MIN_SIM_WIDTH)) else w
                    val ch = if (bounds != null) h.coerceAtMost((bounds.height - 48).coerceAtLeast(DesktopUiConfig.MIN_SIM_HEIGHT)) else h
                    windowState.placement = WindowPlacement.Floating
                    windowState.size = DpSize(cw.dp, ch.dp)
                    windowState.position = WindowPosition.Aligned(Alignment.Center)
                    floatingCycleStep = 2
                }
            }
        }

        DisposableEffect(applySimulatedMode) {
            DesktopUiConfig.onApplySimWindowMode = applySimulatedMode
            onDispose {
                if (DesktopUiConfig.onApplySimWindowMode === applySimulatedMode) {
                    DesktopUiConfig.onApplySimWindowMode = null
                }
            }
        }

        Window(
            onCloseRequest = ::exitApplication,
            state = windowState,
            title = "拾卷 · Shijuan",
            undecorated = useUndecorated,
            onKeyEvent = { ev ->
                if (ev.type == KeyEventType.KeyDown) {
                    when {
                        ev.isCtrlPressed && (ev.key == Key.Equals || ev.key == Key.NumPadAdd) -> {
                            DesktopUiConfig.setUiScale(DesktopUiConfig.uiScale + 0.05f)
                            true
                        }
                        ev.isCtrlPressed && (ev.key == Key.Minus || ev.key == Key.NumPadSubtract) -> {
                            DesktopUiConfig.setUiScale(DesktopUiConfig.uiScale - 0.05f)
                            true
                        }
                        ev.isCtrlPressed && (ev.key == Key.Zero || ev.key == Key.NumPad0) -> {
                            DesktopUiConfig.resetUiScale()
                            true
                        }
                        !inNiri && ev.isMetaPressed && ev.key == Key.F && DesktopUiConfig.winFCycleEnabled -> {
                            val next = (floatingCycleStep + 1) % 3
                            floatingCycleStep = next
                            val bounds = runCatching {
                                GraphicsEnvironment.getLocalGraphicsEnvironment()
                                    .defaultScreenDevice.defaultConfiguration.bounds
                            }.getOrNull()
                            when (next) {
                                0 -> {
                                    windowState.placement = WindowPlacement.Floating
                                    val hw = ((bounds?.width ?: 1280) * 0.5f).toInt().coerceAtLeast(360)
                                    val hh = ((bounds?.height ?: 820) * 0.92f).toInt().coerceAtLeast(480)
                                    windowState.size = DpSize(hw.dp, hh.dp)
                                    windowState.position = WindowPosition.Aligned(Alignment.Center)
                                }
                                1 -> {
                                    windowState.placement = WindowPlacement.Maximized
                                }
                                else -> applySimulatedMode()
                            }
                            true
                        }
                        ev.key == Key.Escape -> DesktopBackDispatcher.dispatch()
                        ev.key == Key.F11 -> {
                            windowState.placement = if (windowState.placement == WindowPlacement.Fullscreen) {
                                WindowPlacement.Floating
                            } else {
                                WindowPlacement.Fullscreen
                            }
                            true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            },
        ) {
            LaunchedEffect(window, useUndecorated) {
                window.minimumSize = Dimension(220, 300)
                if (useUndecorated) {
                    window.undecoratedResizerThickness = 4.dp
                }
            }
            val baseDensity = LocalDensity.current

            BoxWithConstraints(Modifier.fillMaxSize()) {
                val rawW = maxWidth.value
                val rawH = maxHeight.value
                val autoNarrow = DesktopUiConfig.autoNarrowScale
                val userScale = DesktopUiConfig.uiScale
                val autoScale = remember(rawW, rawH, autoNarrow) {
                    if (!autoNarrow) {
                        1.0f
                    } else {
                        val wScale = if (rawW < 450f) (rawW / 450f).coerceAtLeast(0.62f) else 1.0f
                        val hScale = if (rawH < 560f) (rawH / 560f).coerceAtLeast(0.68f) else 1.0f
                        minOf(wScale, hScale)
                    }
                }
                val targetScale = (autoScale * userScale).coerceIn(0.60f, 1.65f)
                val effectiveScale by animateFloatAsState(
                    targetValue = targetScale,
                    animationSpec = spring(
                        dampingRatio = 0.90f,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    label = "effectiveScale",
                )
                val fontScaleFactor = DesktopUiConfig.fontScale
                val effectiveDensity = remember(baseDensity, effectiveScale, fontScaleFactor) {
                    Density(
                        density = baseDensity.density * effectiveScale,
                        fontScale = baseDensity.fontScale * fontScaleFactor,
                    )
                }
                val dynamicConfig = remember(rawW, rawH, targetScale) {
                    DesktopConfiguration(
                        screenWidthDp = (rawW / targetScale).toInt().coerceAtLeast(240),
                        screenHeightDp = (rawH / targetScale).toInt().coerceAtLeast(300),
                    )
                }
                CompositionLocalProvider(
                    LocalContext provides desktopContext,
                    LocalDensity provides effectiveDensity,
                    LocalConfiguration provides dynamicConfig,
                ) {
                    val style = store.currentThemeStyle
                    val mode = store.currentThemeMode
                    val customSeedColor = store.customThemeSeedColor
                    val followSystemM3 = store.isFollowSystemM3
                    val systemDark = rememberSystemDarkTheme()
                    val dark = when (mode) {
                        1 -> false
                        2 -> true
                        else -> systemDark
                    }
                    val isLiquidGlass = store.isLiquidGlassEnabled
                    val isEinkMode = store.isEinkModeEnabled
                    val isEinkDark = store.isEinkDarkBackground
                    val isM3Expressive = store.isM3ExpressiveEnabled
                    val isMd2Mode = store.isMd2Enabled
                    ShijuanTheme(
                        style = style,
                        dark = dark,
                        customSeedColor = customSeedColor,
                        followSystemM3 = followSystemM3,
                        isLiquidGlass = isLiquidGlass,
                        isEinkMode = isEinkMode,
                        isEinkDark = isEinkDark,
                        isM3Expressive = isM3Expressive,
                        isMd2Mode = isMd2Mode,
                    ) {
                        LiquidGlassAtmosphere(modifier = Modifier.fillMaxSize(), enabled = isLiquidGlass && !isEinkMode) {
                            ShijuanApp(store)
                        }
                    }
                }
            }
        }
    }
}

/** 侧边栏导航：书架（综合默认首页） / 小说 / 漫画 */
enum class Section(val label: String, val desc: String, val icon: ImageVector) {
    Shelf("书架", "综合书架 本地导入 畅读", Icons.Rounded.CollectionsBookmark),
    Novel("小说", "多源搜索 极速聚合", Icons.Rounded.Book),
    Comic("漫画", "动漫屋 漫画人 极速聚合", Icons.Rounded.PhotoLibrary),
    JM("JM源", "JMcomic 禁漫 单源独享", Icons.Rounded.AutoAwesome),
}

sealed class Route {
    data object Main : Route()
    data object Search : Route()
    data class Sources(val fromSettings: Boolean = false) : Route()
    data object Settings : Route()
    data object Theme : Route()
    data object About : Route()
    data object ExperimentalSettings : Route()
    data object LocalTtsModels : Route()
    data class Cache(val fromSettings: Boolean = false) : Route()
    data class Network(val fromSettings: Boolean = true) : Route()
    /** 自定义书源编辑；id 为 null 表示新建 */
    data class CustomSourceEdit(val id: String? = null, val fromSettings: Boolean = false) : Route()
    data class Detail(val book: Book, val fromSearch: Boolean = false) : Route()
    data class Reader(val book: Book, val chapters: List<Chapter>, val index: Int, val initialPage: Int = 0, val fromSearch: Boolean = false) : Route()
    data class ComicDetail(val comic: Comic, val fromCache: Boolean = false) : Route()
    data class ComicRead(
        val comic: Comic,
        val chapters: List<ComicChapter>,
        val index: Int,
        val initialPage: Int = 0,
        val fromCache: Boolean = false,
    ) : Route()
}

private fun routeDepth(r: Route): Int = when (r) {
    is Route.Main -> 0
    is Route.Search -> 1
    is Route.Settings -> 1
    is Route.Theme -> 2
    is Route.About -> 2
    is Route.ExperimentalSettings -> 2
    is Route.LocalTtsModels -> 2
    is Route.Detail -> 1
    is Route.ComicDetail -> if (r.fromCache) 3 else 1
    is Route.Cache -> if (r.fromSettings) 2 else 1
    is Route.Network -> if (r.fromSettings) 2 else 1
    is Route.Sources -> if (r.fromSettings) 2 else 1
    is Route.Reader -> 2
    is Route.ComicRead -> if (r.fromCache) 4 else 2
    is Route.CustomSourceEdit -> if (r.fromSettings) 3 else 2
}

@Composable
fun ShijuanApp(store: Store) {
    val ctx = LocalContext.current
    remember { ComicDownloader.init(ctx.applicationContext, store); 0 }
    remember { NovelDownloader.init(ctx.applicationContext, store); 0 }
    remember { Offline.init(ctx.applicationContext) }
    // 自定义书源：启动时从本地读出来注册，跟内置源一起参与搜索
    remember { CustomSources.init(ctx.applicationContext, store); 0 }
    remember { BookRepo.init(store); 0 }
    // 恢复已持久化的各站点凭证（包含 Cloudflare 质询通过后的凭据）
    remember {
        val saved = store.allSavedCookies()
        for ((host, cookies) in saved) {
            Net.syncCookies(host, cookies)
        }
        0
    }
    val online by Offline.online.collectAsState()
    var route by remember { mutableStateOf<Route>(Route.Main) }
    val searchState = remember { SearchState() }
    val comicSearchState = remember { ComicSearchState() }
    val shelf = remember(store.shelfTick) { store.shelf() }
    var enabled by remember { mutableStateOf(store.enabledSources()) }
    var isJmEnabled by remember { mutableStateOf(store.isJmEnabled()) }
    val records = remember(store.shelfTick) { store.records() }
    val comicShelf = remember(store.comicTick) { store.comicShelf() }
    val comicRecords = remember(store.comicTick) { store.comicRecords() }

    // 离线也保留全部书架与最近阅读条目（JM 漫画永不在书架显示）
    val shelfShown = remember(shelf) { shelf }
    val recordsShown = remember(records) { records }
    val comicShelfShown = remember(comicShelf) {
        comicShelf.filter { it.sourceId != "jm" }
    }
    val comicRecordsShown = remember(comicRecords) {
        comicRecords.filter { it.comic.sourceId != "jm" }
    }

    val refreshShelf = {
        store.notifyShelfChanged()
    }

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val uiScope = rememberCoroutineScope()
    var section by remember { mutableStateOf(Section.Shelf) }

    LaunchedEffect(Unit) {
        refreshShelf()
    }

    BackHandler(enabled = route !is Route.Main || section != Section.Shelf) {
        if (route !is Route.Main) {
            route = when (val r = route) {
                is Route.ComicRead -> Route.ComicDetail(r.comic, r.fromCache)
                is Route.Reader -> Route.Detail(r.book, r.fromSearch)
                is Route.Detail -> Route.Main
                is Route.ComicDetail -> if (r.fromCache) Route.Cache(fromSettings = true) else Route.Main
                is Route.CustomSourceEdit -> Route.Sources(fromSettings = r.fromSettings)
                is Route.Sources -> if (r.fromSettings) Route.Settings else Route.Main
                is Route.Network -> if (r.fromSettings) Route.Settings else Route.Main
                is Route.Cache -> if (r.fromSettings) Route.Settings else Route.Main
                is Route.About -> Route.Settings
                is Route.Theme -> Route.Settings
                is Route.ExperimentalSettings -> Route.Settings
                is Route.LocalTtsModels -> Route.Settings
                is Route.Settings -> Route.Main
                else -> Route.Main
            }
        } else if (section != Section.Shelf) {
            section = Section.Shelf
        }
    }
    var activeUpdateInfo by remember { mutableStateOf<ReleaseInfo?>(null) }
    val openDrawer = { uiScope.launch { drawerState.open() }; Unit }

    // 启动时还原持久化的各站 Cookie（如文库通过凭证、Cloudflare 验证通过凭据）
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val saved = store.allSavedCookies()
            saved.forEach { (host, cookies) ->
                Net.syncCookies(host, cookies)
            }
        }
    }

    // 启动自动检查更新：仅检查 Linux 端专属 Release（linux-v* / .deb / .AppImage），与 Android 端隔离
    LaunchedEffect(Unit) {
        if (store.autoCheckUpdate()) {
            kotlinx.coroutines.delay(1000)
            UpdateManager.checkUpdate().onSuccess { info ->
                if (info.hasUpdate && info.versionName != store.ignoredUpdateVersion()) {
                    activeUpdateInfo = info
                }
            }
        }
    }

    if (activeUpdateInfo != null) {
        UpdateDialog(
            info = activeUpdateInfo!!,
            onDismissRequest = { activeUpdateInfo = null },
            onIgnoreVersion = { ver ->
                store.setIgnoredUpdateVersion(ver)
                activeUpdateInfo = null
            }
        )
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        // 主界面允许从屏幕左边缘轻划拉出侧边栏
        gesturesEnabled = route is Route.Main,
        drawerContent = {
            SectionDrawer(
                current = section,
                showJm = isJmEnabled,
                onPick = { s ->
                    section = s
                    route = Route.Main
                    uiScope.launch { drawerState.close() }
                },
                onOpenCache = {
                    route = Route.Cache()
                    uiScope.launch { drawerState.close() }
                },
                onOpenSettings = {
                    route = Route.Settings
                    uiScope.launch { drawerState.close() }
                },
            )
        },
    ) {
        val showOfflineBar = !online && route !is Route.Reader && route !is Route.ComicRead
        Column(
            Modifier
                .fillMaxSize()
                .then(
                    if (showOfflineBar) Modifier.consumeWindowInsets(WindowInsets.statusBars)
                    else Modifier
                )
        ) {
            if (showOfflineBar) {
                OfflineBar(onRetry = { Offline.refresh(ctx.applicationContext) })
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(if (LocalLiquidGlassEnabled.current) Color.Transparent else MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.TopCenter,
            ) {
                val isLiquidGlass = LocalLiquidGlassEnabled.current
                val isEinkMode = LocalEinkMode.current
                val isMiuixStyle = LocalAppThemeStyle.current == AppThemeStyle.MiuiX
                val smoothEasing = remember(isMiuixStyle) {
                    if (isMiuixStyle) top.yukonga.miuix.kmp.anim.DecelerateEasing(1.5f)
                    else CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
                }
                val screenWidthDp = LocalConfiguration.current.screenWidthDp
                val contentMaxWidth by animateDpAsState(
                    targetValue = when {
                        route is Route.ComicRead -> 2400.dp
                        route is Route.Reader -> 960.dp
                        screenWidthDp <= 1320 -> 1320.dp
                        else -> 1040.dp
                    },
                    animationSpec = spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow),
                    label = "contentMaxWidth",
                )
                AnimatedContent(
                    targetState = route,
                    modifier = Modifier
                        .widthIn(max = contentMaxWidth)
                        .fillMaxSize()
                        .background(if (isLiquidGlass) Color.Transparent else MaterialTheme.colorScheme.background),
                    transitionSpec = {
                        if (isEinkMode) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            val initialDepth = routeDepth(initialState)
                            val targetDepth = routeDepth(targetState)
                            val enterDur = if (isMiuixStyle) 280 else 340
                            val exitDur = if (isMiuixStyle) 220 else 260
                            if (targetDepth > initialDepth) {
                                (slideInHorizontally(tween(enterDur, easing = smoothEasing)) { fullWidth -> fullWidth } +
                                    fadeIn(tween(enterDur / 2, easing = LinearOutSlowInEasing))) togetherWith
                                    (slideOutHorizontally(tween(enterDur, easing = smoothEasing)) { fullWidth -> -fullWidth / 5 } +
                                        fadeOut(tween(exitDur, easing = LinearOutSlowInEasing)) +
                                        scaleOut(tween(enterDur, easing = smoothEasing), targetScale = 0.97f))
                            } else if (targetDepth < initialDepth) {
                                (slideInHorizontally(tween(enterDur, easing = smoothEasing)) { fullWidth -> -fullWidth / 5 } +
                                    fadeIn(tween(enterDur, easing = LinearOutSlowInEasing)) +
                                    scaleIn(tween(enterDur, easing = smoothEasing), initialScale = 0.97f)) togetherWith
                                    (slideOutHorizontally(tween(enterDur, easing = smoothEasing)) { fullWidth -> fullWidth } +
                                        fadeOut(tween(exitDur, easing = LinearOutSlowInEasing)))
                            } else {
                                (slideInHorizontally(tween(enterDur, easing = smoothEasing)) { fullWidth -> fullWidth / 5 } +
                                    fadeIn(tween(enterDur, easing = smoothEasing))) togetherWith
                                    (slideOutHorizontally(tween(exitDur, easing = smoothEasing)) { fullWidth -> -fullWidth / 5 } +
                                        fadeOut(tween(exitDur, easing = smoothEasing)))
                            }
                        }
                    },
                    label = "route",
                ) { r ->
                    androidx.compose.material3.Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        when (r) {
                        is Route.Main -> AnimatedContent(
                            targetState = section,
                            transitionSpec = {
                                if (isEinkMode) {
                                    EnterTransition.None togetherWith ExitTransition.None
                                } else {
                                    val enterDur = if (isMiuixStyle) 260 else 310
                                    val exitDur = if (isMiuixStyle) 200 else 240
                                    if (targetState.ordinal > initialState.ordinal) {
                                        (slideInHorizontally(tween(enterDur, easing = smoothEasing)) { fullWidth -> fullWidth / 3 } +
                                            fadeIn(tween(enterDur, easing = LinearOutSlowInEasing))) togetherWith
                                            (slideOutHorizontally(tween(exitDur, easing = smoothEasing)) { fullWidth -> -fullWidth / 4 } +
                                                fadeOut(tween(exitDur, easing = LinearOutSlowInEasing)))
                                    } else {
                                        (slideInHorizontally(tween(enterDur, easing = smoothEasing)) { fullWidth -> -fullWidth / 3 } +
                                            fadeIn(tween(enterDur, easing = LinearOutSlowInEasing))) togetherWith
                                            (slideOutHorizontally(tween(exitDur, easing = smoothEasing)) { fullWidth -> fullWidth / 4 } +
                                                fadeOut(tween(exitDur, easing = LinearOutSlowInEasing)))
                                    }
                                }
                            },
                            label = "section",
                        ) { sec ->
                            when (sec) {
                                Section.Shelf -> ShelfScreen(
                                    store = store,
                                    shelf = shelfShown,
                                    records = recordsShown,
                                    comicShelf = comicShelfShown,
                                    comicRecords = comicRecordsShown,
                                    onOpenNovel = { item -> route = Route.Detail(item.book, fromSearch = false) },
                                    onRemoveNovel = { item ->
                                        store.removeFromShelf(item.book.url, item.book.sourceId)
                                        refreshShelf()
                                    },
                                    onOpenNovelRecord = { rec -> route = Route.Detail(rec.book, fromSearch = false) },
                                    onRemoveNovelRecord = { book ->
                                        store.removeRecord(book)
                                        refreshShelf()
                                    },
                                    onBrowseNovel = {
                                        section = Section.Novel
                                    },
                                    onOpenComic = { c -> route = Route.ComicDetail(c) },
                                    onRemoveComic = { c ->
                                        store.removeComicFromShelf(c)
                                        refreshShelf()
                                    },
                                    onOpenComicRecord = { rec -> route = Route.ComicDetail(rec.comic) },
                                    onBrowseComic = {
                                        section = Section.Comic
                                    },
                                    onOpenDrawer = openDrawer,
                                    onOpenSettings = { route = Route.Settings },
                                    offline = !online,
                                    onImportSuccess = { refreshShelf() },
                                )
                                Section.Novel -> SearchScreen(
                                    store = store,
                                    enabled = enabled,
                                    onOpenBook = { route = Route.Detail(it, fromSearch = true) },
                                    onOpenDrawer = openDrawer,
                                    onBack = null,
                                    searchState = searchState,
                                )
                                Section.Comic -> ComicScreen(
                                    store = store,
                                    onOpen = { route = Route.ComicDetail(it) },
                                    onOpenDrawer = openDrawer,
                                    offline = !online,
                                    onOpenCache = { route = Route.Cache() },
                                    state = comicSearchState,
                                )
                                Section.JM -> JmComicScreen(
                                    store = store,
                                    onOpen = { route = Route.ComicDetail(it) },
                                    onOpenDrawer = openDrawer,
                                )
                            }
                        }

                        is Route.Search -> SearchScreen(
                            store = store,
                            enabled = enabled,
                            onOpenBook = { route = Route.Detail(it, fromSearch = true) },
                            onOpenDrawer = openDrawer,
                            onBack = { route = Route.Main },
                            searchState = searchState,
                        )

                        is Route.Sources -> SourcesScreen(
                            store = store,
                            enabled = enabled,
                            onToggle = { id, on -> enabled = store.setSourceEnabled(id, on) },
                            onOpenDrawer = openDrawer,
                            onBack = { route = if (r.fromSettings) Route.Settings else Route.Main },
                            onAddSource = { route = Route.CustomSourceEdit(null, fromSettings = r.fromSettings) },
                            onEditSource = { src -> route = Route.CustomSourceEdit(src.id, fromSettings = r.fromSettings) },
                        )

                        is Route.Theme -> ThemeSettingsScreen(store = store, onBack = { route = Route.Settings })

                        is Route.About -> AboutScreen(
                            jmEnabled = isJmEnabled,
                            onJmEnabledChanged = { enabled ->
                                store.setJmEnabled(enabled)
                                isJmEnabled = enabled
                                if (!enabled && section == Section.JM) section = Section.Shelf
                            },
                            onBack = { route = Route.Settings },
                        )

                        is Route.ExperimentalSettings -> ExperimentalSettingsScreen(
                            store = store,
                            onBack = { route = Route.Settings },
                        )

                        is Route.LocalTtsModels -> LocalTtsModelsScreen(
                            store = store,
                            onBack = { route = Route.Settings },
                        )

                        is Route.Settings -> SettingsScreen(
                            store = store,
                            onBack = {
                                route = Route.Main
                            },
                            onOpenNetwork = { route = Route.Network(fromSettings = true) },
                            onOpenCache = { route = Route.Cache(fromSettings = true) },
                            onOpenSources = { route = Route.Sources(fromSettings = true) },
                            onOpenTheme = { route = Route.Theme },
                            onOpenAbout = { route = Route.About },
                            onOpenExperimentalSettings = { route = Route.ExperimentalSettings },
                            onOpenLocalTtsModels = { route = Route.LocalTtsModels },
                            jmEnabled = isJmEnabled,
                            onJmEnabledChanged = { enabled ->
                                store.setJmEnabled(enabled)
                                isJmEnabled = enabled
                                if (!enabled && section == Section.JM) section = Section.Shelf
                            },
                            onShowUpdate = { activeUpdateInfo = it },
                        )

                        is Route.Cache -> CacheScreen(
                            store = store,
                            onBack = { route = if (r.fromSettings) Route.Settings else Route.Main },
                            onOpenComic = { c -> route = Route.ComicDetail(c, fromCache = r.fromSettings) },
                            onOpenNovel = { b -> route = Route.Detail(b, fromSearch = false) },
                        )

                        is Route.Network -> NetworkScreen(
                            store = store,
                            onBack = { route = if (r.fromSettings) Route.Settings else Route.Main },
                        )

                        is Route.CustomSourceEdit -> CustomSourceEditScreen(
                            initial = r.id?.let { Sources.byId(it) },
                            onBack = { route = Route.Sources(fromSettings = r.fromSettings) },
                            onSaved = {
                                enabled = store.enabledSources()
                                route = Route.Sources(fromSettings = r.fromSettings)
                            },
                            onDeleted = {
                                enabled = store.enabledSources()
                                route = Route.Sources(fromSettings = r.fromSettings)
                            },
                        )

                        is Route.Detail -> DetailScreen(
                            book = r.book,
                            store = store,
                            onBack = { route = Route.Main },
                            onRead = { book, chapters, idx, initPage ->
                                route = Route.Reader(book, chapters, idx, initPage, fromSearch = r.fromSearch)
                            },
                            onShelfChanged = { refreshShelf() },
                        )

                        is Route.Reader -> ReaderScreen(
                            book = r.book,
                            chapters = r.chapters,
                            startIndex = r.index,
                            initialPage = r.initialPage,
                            store = store,
                            onBack = { route = Route.Detail(r.book, fromSearch = r.fromSearch) },
                            onSwitchBook = { other -> route = Route.Detail(other, fromSearch = r.fromSearch) },
                            onProgress = { ci, cn, p, page, total ->
                                store.updateProgress(r.book, ci, cn, p, page, total)
                                refreshShelf()
                            },
                        )

                        is Route.ComicDetail -> ComicDetailScreen(
                            comic = r.comic,
                            store = store,
                            onBack = { route = if (r.fromCache) Route.Cache(fromSettings = true) else Route.Main },
                            onRead = { c, chs, idx, initPage -> route = Route.ComicRead(c, chs, idx, initPage, fromCache = r.fromCache) },
                            onShelfChanged = { refreshShelf() },
                            onSearchSimilar = { kw ->
                                comicSearchState.query = kw
                                comicSearchState.fromRank = false
                                comicSearchState.searchToken++
                                comicSearchState.tab = 0
                                section = Section.Comic
                                route = Route.Main
                            },
                        )

                        is Route.ComicRead -> ComicReaderScreen(
                            comic = r.comic,
                            chapters = r.chapters,
                            startIndex = r.index,
                            store = store,
                            onBack = { route = Route.ComicDetail(r.comic, fromCache = r.fromCache) },
                            initialPage = r.initialPage,
                        )
                    }
                    }
                }
            }
        }
    }
}

/** 断网时的常驻提示条：说清楚现在是离线、能看到什么，并给一个手动重测 */
@Composable
private fun OfflineBar(onRetry: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer) {
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "📴 离线模式，只显示本机已存内容",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRetry, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text("重新检测", fontSize = 12.sp)
            }
        }
    }
}

/**
 * 侧边栏：小说 / 漫画模式切换、缓存、设置。
 */
@Composable
private fun SectionDrawer(
    current: Section,
    showJm: Boolean = false,
    onPick: (Section) -> Unit,
    onOpenCache: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    val isMiuix = LocalAppThemeStyle.current == AppThemeStyle.MiuiX
    val isMd2 = LocalMd2Mode.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val sections = if (showJm) Section.entries else Section.entries.filter { it != Section.JM }
    val cfg = LocalConfiguration.current
    val drawerWidth = (cfg.screenWidthDp * 0.84f).dp.coerceIn(220.dp, 312.dp)
    val compactHeight = cfg.screenHeightDp < 540
    val itemVPad = if (compactHeight) 12.dp else 16.dp
    ModalDrawerSheet(
        drawerShape = if (isMd2) RoundedCornerShape(0.dp) else RoundedCornerShape(topEnd = 26.dp, bottomEnd = 26.dp),
        modifier = Modifier.width(drawerWidth),
    ) {
        Column(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                if (isMd2) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isDark) Color(0xFF212121) else MaterialTheme.colorScheme.primary)
                            .statusBarsPadding()
                            .padding(start = 24.dp, end = 20.dp, top = if (compactHeight) 16.dp else 22.dp, bottom = if (compactHeight) 14.dp else 18.dp)
                    ) {
                        Text(
                            "拾卷",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "看小说，也看漫画",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                } else {
                    Spacer(Modifier.statusBarsPadding())
                    Spacer(Modifier.height(if (compactHeight) 10.dp else 14.dp))
                    Column(Modifier.padding(start = 28.dp, end = 20.dp)) {
                        Text(
                            "拾卷",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "看小说，也看漫画",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(if (compactHeight) 10.dp else 16.dp))
                }

                sections.forEach { s ->
                    val on = s == current
                    val itemShape = if (isMd2) RoundedCornerShape(0.dp) else RoundedCornerShape(16.dp)
                    val itemBg = when {
                        !on -> Color.Transparent
                        isMd2 -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                    }
                    Row(
                        modifier = Modifier
                            .padding(horizontal = if (isMd2) 0.dp else 14.dp, vertical = if (isMd2) 0.dp else 3.dp)
                            .fillMaxWidth()
                            .clip(itemShape)
                            .background(itemBg)
                            .clickable { onPick(s) }
                            .padding(horizontal = if (isMd2) 24.dp else 16.dp, vertical = itemVPad),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = s.icon,
                            contentDescription = s.label,
                            tint = if (on) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(16.dp))
                        Text(
                            text = s.label,
                            fontSize = 18.sp,
                            fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        if (on && !isMd2) {
                            if (isMiuix) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "已选择",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            } else {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                HorizontalDivider(Modifier.padding(horizontal = if (isMd2) 0.dp else 24.dp))
                Spacer(Modifier.height(8.dp))

                // 下载入口
                Row(
                    modifier = Modifier
                        .padding(horizontal = if (isMd2) 0.dp else 14.dp, vertical = if (isMd2) 0.dp else 3.dp)
                        .fillMaxWidth()
                        .clip(if (isMd2) RoundedCornerShape(0.dp) else RoundedCornerShape(16.dp))
                        .clickable { onOpenCache() }
                        .padding(horizontal = if (isMd2) 24.dp else 16.dp, vertical = itemVPad),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = "下载",
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(16.dp))
                    Text(
                        text = "下载",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            HorizontalDivider(Modifier.padding(horizontal = if (isMd2) 0.dp else 24.dp))
            Spacer(Modifier.height(6.dp))

            // 设置入口：固定在抽屉底部，避免矮窗口或展开 JM 入口时被挤出可视范围
            Row(
                modifier = Modifier
                    .padding(horizontal = if (isMd2) 0.dp else 14.dp, vertical = if (isMd2) 0.dp else 3.dp)
                    .fillMaxWidth()
                    .clip(if (isMd2) RoundedCornerShape(0.dp) else RoundedCornerShape(16.dp))
                    .clickable { onOpenSettings() }
                    .padding(horizontal = if (isMd2) 24.dp else 16.dp, vertical = itemVPad),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "设置",
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(16.dp))
                Text(
                    text = "设置",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.navigationBarsPadding())
            Spacer(Modifier.height(6.dp))
        }
    }
}
