package com.eoinknd16.nexus

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.eoinknd16.nexus.media.CatalogType
import com.eoinknd16.nexus.ui.LocalNav
import com.eoinknd16.nexus.ui.Routes
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.getValue
import androidx.navigation.compose.currentBackStackEntryAsState
import com.eoinknd16.nexus.ui.apps.AppDrawerScreen
import com.eoinknd16.nexus.ui.home.HomeScreen
import com.eoinknd16.nexus.ui.pc.PcScreen
import com.eoinknd16.nexus.ui.settings.AddonsScreen
import com.eoinknd16.nexus.ui.settings.CustomizeScreen
import com.eoinknd16.nexus.ui.settings.SettingsScreen
import com.eoinknd16.nexus.ui.theme.NexusTheme
import com.eoinknd16.nexus.ui.tv.DetailScreen
import com.eoinknd16.nexus.ui.tv.PlayerScreen
import com.eoinknd16.nexus.ui.tv.SearchScreen
import com.eoinknd16.nexus.ui.tv.TvScreen
import kotlinx.coroutines.flow.MutableSharedFlow

/** Screen-change animations, from Customise › Motion › Screen transition. */
object ScreenTransitions {
    fun enter(t: com.eoinknd16.nexus.look.ScreenTransition, ms: Int, pop: Boolean): EnterTransition {
        val spec = tween<Float>(ms)
        return when (t) {
            com.eoinknd16.nexus.look.ScreenTransition.Fade -> fadeIn(spec)
            com.eoinknd16.nexus.look.ScreenTransition.Scale -> fadeIn(spec) + scaleIn(spec, initialScale = if (pop) 1.04f else 0.94f)
            com.eoinknd16.nexus.look.ScreenTransition.Slide -> fadeIn(spec) + slideInHorizontally(tween(ms)) { w -> if (pop) -w / 3 else w / 3 }
            com.eoinknd16.nexus.look.ScreenTransition.Rise -> fadeIn(spec) + slideInVertically(tween(ms)) { h -> if (pop) -h / 6 else h / 6 }
            com.eoinknd16.nexus.look.ScreenTransition.Warp -> fadeIn(tween(ms / 2, delayMillis = ms / 4)) + scaleIn(tween(ms), initialScale = if (pop) 1.4f else 0.6f)
            com.eoinknd16.nexus.look.ScreenTransition.None -> EnterTransition.None
        }
    }

    fun exit(t: com.eoinknd16.nexus.look.ScreenTransition, ms: Int, pop: Boolean): ExitTransition {
        val spec = tween<Float>(ms)
        return when (t) {
            com.eoinknd16.nexus.look.ScreenTransition.Fade -> fadeOut(spec)
            com.eoinknd16.nexus.look.ScreenTransition.Scale -> fadeOut(spec) + scaleOut(spec, targetScale = if (pop) 0.94f else 1.04f)
            com.eoinknd16.nexus.look.ScreenTransition.Slide -> fadeOut(spec) + slideOutHorizontally(tween(ms)) { w -> if (pop) w / 3 else -w / 3 }
            com.eoinknd16.nexus.look.ScreenTransition.Rise -> fadeOut(spec) + slideOutVertically(tween(ms)) { h -> if (pop) h / 6 else -h / 6 }
            com.eoinknd16.nexus.look.ScreenTransition.Warp -> fadeOut(tween(ms / 2)) + scaleOut(tween(ms), targetScale = if (pop) 0.6f else 1.4f)
            com.eoinknd16.nexus.look.ScreenTransition.None -> ExitTransition.None
        }
    }
}

open class MainActivity : ComponentActivity() {

    private fun applyWallpaperWindow(b: com.eoinknd16.nexus.look.Backdrop) {
        val show = b.style == com.eoinknd16.nexus.look.BackdropStyle.Wallpaper
        val lp = window.attributes
        if (show) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
        } else {
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawableResource(R.color.nexus_void)
        }
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            val px = if (show) (b.wallpaperBlur * resources.displayMetrics.density).toInt().coerceIn(0, 150) else 0
            runCatching {
                if (px > 0) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                lp.blurBehindRadius = px
                window.attributes = lp
            }
        }
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        // A real remote press (not one sent from the phone): the phone uses this to tell which screen is in use.
        if (event.action == android.view.KeyEvent.ACTION_DOWN && event.deviceId != android.view.KeyCharacterMap.VIRTUAL_KEYBOARD) {
            com.eoinknd16.nexus.support.Support.lastInputAt = System.currentTimeMillis()
        }
        return super.dispatchKeyEvent(event)
    }

    /** Where this window is, so coming back to it puts the right theme back (sections share one look state). */
    private var currentRoute: String? = null
    private fun isMediaRoute(r: String?) = com.eoinknd16.nexus.ui.fx.TvMode.enabled || r == Routes.TV || r == Routes.DETAIL || r == Routes.SEARCH || r == Routes.PLAYER || r == Routes.LIVE || r == Routes.IPTV

    private var navRef: androidx.navigation.NavHostController? = null

    override fun onResume() {
        super.onResume()
        // If a hand-off screen is somehow still here, take it off so this window works again.
        navRef?.let { n -> n.currentDestination?.route?.let { r -> if (r != startRoute && SectionActivity.opensSeparately(r)) n.popBackStack() } }
        com.eoinknd16.nexus.look.LookState.setMedia(isMediaRoute(currentRoute ?: startRoute))
        // Wallpaper may have changed while we were away: re-read its colours.
        com.eoinknd16.nexus.look.WallpaperColours.load(this)
        com.eoinknd16.nexus.look.LookState.wallpaperChanged()
    }


    /** True when a move involves a screen that this window hands off to its own section. */
    private fun hops(from: androidx.navigation.NavBackStackEntry, to: androidx.navigation.NavBackStackEntry): Boolean {
        fun away(r: String?) = r != null && r != startRoute && SectionActivity.opensSeparately(r)
        return away(from.destination.route) || away(to.destination.route)
    }

    /** Where the app opens: the home screen here, the TV section in the Fire TV build. */
    protected open val startRoute: String = Routes.HOME


    /** Fires when the Home button is pressed while Nexus is already the
     * foreground home app -- Android delivers that as a new HOME intent. */
    private val homePressed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val openSpotify = MutableSharedFlow<Unit>(replay = 1, extraBufferCapacity = 1)
    /** nexus://markets: tapping a Markets notification. */
    private val openMarkets = MutableSharedFlow<Unit>(replay = 1, extraBufferCapacity = 1)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.data?.let { it.scheme == "nexus" && it.host == "spotify" } == true) openSpotify.tryEmit(Unit)
        if (intent?.data?.let { it.scheme == "nexus" && it.host == "markets" } == true) {
            if (savedInstanceState == null) openStockFrom(intent)
            openMarkets.tryEmit(Unit)
        }
        enableEdgeToEdge()
        setContent {
            // "My phone wallpaper" backdrop: let the real wallpaper show through the window (optionally blurred).
            val backdrop = com.eoinknd16.nexus.look.LookState.look.backdrop
            androidx.compose.runtime.LaunchedEffect(backdrop.style, backdrop.wallpaperBlur) { applyWallpaperWindow(backdrop) }
            NexusTheme {
                val nav = rememberNavController()
                navRef = nav
                // nexus://spotify (the "Back to Nexus" link after Spotify sign-in).
                LaunchedEffect(Unit) {
                    openSpotify.collect { if (nav.currentDestination?.route != Routes.SPOTIFY) nav.navigate(Routes.SPOTIFY) }
                }
                LaunchedEffect(Unit) {
                    openMarkets.collect {
                        if (nav.currentDestination?.route != Routes.MARKETS) nav.navigate(Routes.MARKETS)
                    }
                }
                // Remote support (Fire TV): track the screen, open what Eoin sends.
                LaunchedEffect(Unit) {
                    nav.addOnDestinationChangedListener { _, dest, args ->
                        // Movies & TV screens can wear their own theme.
                        val r = dest.route
                        currentRoute = r
                        com.eoinknd16.nexus.look.LookState.setMedia(isMediaRoute(r))
                        com.eoinknd16.nexus.support.Support.screen = (dest.route ?: "?") + (args?.getString("id")?.let { " $it" } ?: "")
                        // Big sections open as their own app in Recents, so the recents button switches between them.
                        if (r != null && r != startRoute && SectionActivity.opensSeparately(r)) {
                            SectionActivity.open(this@MainActivity, r)
                            window.decorView.post { if (nav.currentDestination?.route == r) nav.popBackStack() }
                        }
                    }
                    com.eoinknd16.nexus.support.Support.navigate.collect { nav.navigate(it) }
                }
                LaunchedEffect(Unit) {
                    homePressed.collect {
                        nav.popBackStack(startRoute, inclusive = false)
                    }
                }
                // Six themes: Movies & TV (or all of Fire TV) wears Nexus unless you picked another of the six.
                val cont = com.eoinknd16.nexus.ui.appContainer()
                val ctxApp = androidx.compose.ui.platform.LocalContext.current.applicationContext
                LaunchedEffect(Unit) { com.eoinknd16.nexus.ui.ThemeDefaults.ensure(cont, ctxApp) }
                com.eoinknd16.nexus.ui.fx.NeonClockDriver()
                val highRefresh = com.eoinknd16.nexus.look.LookState.look.motion.highRefreshRate
                LaunchedEffect(highRefresh) { applyRefreshRate(highRefresh) }
                val motion = com.eoinknd16.nexus.look.LookState.look.motion
                val t = if (motion.animations) motion.screenTransition else com.eoinknd16.nexus.look.ScreenTransition.None
                val ms = com.eoinknd16.nexus.ui.fx.nexusMs(320)
                CompositionLocalProvider(LocalNav provides nav) {
                    // Watch, Remote, Market and Devices share a bar along the bottom (phone only).
                    val tabEntry by nav.currentBackStackEntryAsState()
                    val tabRoute = tabEntry?.destination?.route
                    val showTabs = !com.eoinknd16.nexus.ui.fx.TvMode.enabled && tabRoute in com.eoinknd16.nexus.ui.TAB_ROUTES
                    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize()) {
                    androidx.compose.foundation.layout.Box(
                        androidx.compose.ui.Modifier.weight(1f).then(
                            if (showTabs) androidx.compose.ui.Modifier.consumeWindowInsets(androidx.compose.foundation.layout.WindowInsets.Companion.navigationBars) else androidx.compose.ui.Modifier,
                        ),
                    ) {
                    NavHost(
                        navController = nav,
                        startDestination = startRoute,
                        // A screen that opens as its own section is popped straight back off this window.
                        // Animating it in and out at the same time could leave an invisible screen stuck on
                        // top that swallowed every tap until Nexus was restarted, so those get no animation.
                        enterTransition = { if (hops(initialState, targetState)) androidx.compose.animation.EnterTransition.None else ScreenTransitions.enter(t, ms, pop = false) },
                        exitTransition = { if (hops(initialState, targetState)) androidx.compose.animation.ExitTransition.None else ScreenTransitions.exit(t, ms, pop = false) },
                        popEnterTransition = { if (hops(initialState, targetState)) androidx.compose.animation.EnterTransition.None else ScreenTransitions.enter(t, ms, pop = true) },
                        popExitTransition = { if (hops(initialState, targetState)) androidx.compose.animation.ExitTransition.None else ScreenTransitions.exit(t, ms, pop = true) },
                    ) {
                        composable(Routes.HOME) { androidx.compose.runtime.CompositionLocalProvider(com.eoinknd16.nexus.ui.fx.LocalClassicPanels provides true) { HomeScreen() } }
                        composable(Routes.APPS) { AppDrawerScreen() }
                        composable(Routes.TV) { TvScreen() }
                        composable(Routes.SEARCH) { SearchScreen() }
                        composable(
                            Routes.DETAIL,
                            arguments = listOf(
                                navArgument("type") { type = NavType.StringType },
                                navArgument("id") { type = NavType.StringType },
                            ),
                        ) { entry ->
                            val type = entry.arguments?.getString("type")?.takeIf { it.isNotBlank() }
                                ?.let(::CatalogType) ?: CatalogType.movie
                            DetailScreen(type = type, id = entry.arguments?.getString("id") ?: "")
                        }
                        composable(Routes.PLAYER) { PlayerScreen() }
                        composable(Routes.PC) { PcScreen() }
                        composable(Routes.SETTINGS) { com.eoinknd16.nexus.ui.settings.YouScreen() }
                        composable(Routes.SET_SECTION, arguments = listOf(navArgument("section") { type = NavType.StringType })) { e ->
                            com.eoinknd16.nexus.ui.settings.CustomizeScreen(initialSection = e.arguments?.getString("section"))
                        }
                        composable(Routes.SET_SEARCH, arguments = listOf(navArgument("q") { type = NavType.StringType })) { e ->
                            com.eoinknd16.nexus.ui.settings.CustomizeScreen(initialQuery = e.arguments?.getString("q") ?: "")
                        }
                        composable(Routes.ADDONS) { AddonsScreen() }
                        composable(Routes.CUSTOMIZE) { CustomizeScreen() }
                        composable(Routes.SPOTIFY) { com.eoinknd16.nexus.ui.spotify.SpotifyScreen() }
                        composable(Routes.SETUPS) { com.eoinknd16.nexus.ui.settings.SetupsScreen() }
                        composable(Routes.MARKETS) { com.eoinknd16.nexus.ui.markets.MarketsScreen() }
                        composable(Routes.FAMILY_TVS) { com.eoinknd16.nexus.ui.settings.FamilyTvsScreen() }
                        composable(Routes.IPTV) { com.eoinknd16.nexus.ui.tv.IptvSetupScreen() }
                        composable(Routes.LIVE) { com.eoinknd16.nexus.ui.tv.LivePlayerScreen() }
                        composable(Routes.THEMES) { com.eoinknd16.nexus.ui.settings.CommunityThemesScreen() }
                        composable(Routes.TV_REMOTE) { com.eoinknd16.nexus.ui.settings.TvRemoteScreen() }
                        composable(Routes.DEVICES) { com.eoinknd16.nexus.ui.DevicesScreen() }
                        composable(Routes.MARKET) { com.eoinknd16.nexus.ui.MarketScreen() }
                    }
                    }
                    if (showTabs) com.eoinknd16.nexus.ui.NexusTabBar(tabRoute)
                    }
                    // Mini player for whatever you sent to a TV / PC, over every screen but the player and remotes.
                    if (!com.eoinknd16.nexus.ui.fx.TvMode.enabled) {
                        val entry by nav.currentBackStackEntryAsState()
                        val r = entry?.destination?.route
                        if (r != Routes.PLAYER && r != Routes.LIVE && r != Routes.TV_REMOTE && r != Routes.PC) {
                            androidx.compose.foundation.layout.Box(
                                androidx.compose.ui.Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = if (showTabs) 80.dp else 0.dp),
                                contentAlignment = androidx.compose.ui.Alignment.BottomCenter,
                            ) { com.eoinknd16.nexus.ui.remote.NowPlayingBar() }
                        }
                    }
                    com.eoinknd16.nexus.ui.NightVeil()
                    com.eoinknd16.nexus.support.SupportMessage()
                    com.eoinknd16.nexus.ui.UndoBar()
                }
            }
        }
    }

    /**
     * Many phones run apps at 60Hz unless they ask for more. This picks the
     * display mode with the highest refresh rate at the current resolution
     * (90/120/144Hz) -- or hands the choice back to the system when off.
     */
    private fun applyRefreshRate(high: Boolean) {
        val display = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) display else @Suppress("DEPRECATION") windowManager.defaultDisplay
        display ?: return
        val current = display.mode
        val best = display.supportedModes
            .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
            .maxByOrNull { it.refreshRate } ?: return
        val params = window.attributes
        params.preferredDisplayModeId = if (high) best.modeId else 0
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            params.preferredRefreshRate = if (high) best.refreshRate else 0f
        }
        window.attributes = params
    }

    override fun onStart() {
        super.onStart()
        (application as NexusApp).container.widgets.startListening()
    }

    override fun onStop() {
        super.onStop()
        (application as NexusApp).container.widgets.stopListening()
    }

    @Deprecated("Widget configure results still arrive here (AppWidgetHost API).")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        (application as NexusApp).container.widgets.onActivityResult(requestCode, resultCode)
    }

    /** nexus://markets?stock=ABC (a sell alert) opens that stock's page. */
    private fun openStockFrom(intent: Intent) {
        intent.data?.getQueryParameter("stock")?.takeIf { it.isNotBlank() }?.let { (application as NexusApp).container.markets.openTicker.value = it }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.data?.let { it.scheme == "nexus" && it.host == "spotify" } == true) { openSpotify.tryEmit(Unit); return }
        if (intent.data?.let { it.scheme == "nexus" && it.host == "markets" } == true) { openStockFrom(intent); openMarkets.tryEmit(Unit); return }
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            homePressed.tryEmit(Unit)
            com.eoinknd16.nexus.look.HomePager.home()
            com.eoinknd16.nexus.ui.home.HomeDrawerHub.controller?.reset()
        }
    }
}


/** Fire TV / Android TV entry point: opens straight into the TV section. */
class TvActivity : MainActivity() {
    override val startRoute: String = Routes.TV
}


/**
 * One of Nexus's big sections (Movies & TV, Remote, Settings, Markets…) running as its own task, with
 * its own card in Recents. Re-opening a section brings its existing card back where you left it.
 */
class SectionActivity : MainActivity() {
    override val startRoute: String get() = intent?.data?.host?.let { SECTIONS[it]?.let { _ -> it } } ?: Routes.TV

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val label = SECTIONS[startRoute] ?: "Nexus"
        @Suppress("DEPRECATION")
        setTaskDescription(android.app.ActivityManager.TaskDescription("Nexus · $label"))
    }

    // Back from the first screen leaves the section waiting in Recents instead of closing it.
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (!onBackPressedDispatcher.hasEnabledCallbacks()) moveTaskToBack(true) else @Suppress("DEPRECATION") super.onBackPressed()
    }

    companion object {
        val SECTIONS = linkedMapOf(
            Routes.TV to "Movies & TV", Routes.TV_REMOTE to "Remote", Routes.SETTINGS to "You", Routes.CUSTOMIZE to "Settings",
            Routes.MARKETS to "Markets", Routes.PC to "PC remote", Routes.FAMILY_TVS to "Family TVs", Routes.SPOTIFY to "Spotify", Routes.THEMES to "Themes", Routes.DEVICES to "Devices", Routes.MARKET to "Market",
        )
        fun opensSeparately(route: String) = !com.eoinknd16.nexus.ui.fx.TvMode.enabled && route in SECTIONS
        fun open(context: android.content.Context, route: String) {
            context.startActivity(
                Intent(context, SectionActivity::class.java)
                    .setData(android.net.Uri.parse("nexus-section://" + route))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT),
            )
        }
    }
}
