package com.example.sleepmonitor

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.*
import com.example.sleepmonitor.alarm.*
import com.example.sleepmonitor.audio.*
import com.example.sleepmonitor.domain.AppearanceMode
import com.example.sleepmonitor.ui.chat.*
import com.example.sleepmonitor.ui.components.*
import com.example.sleepmonitor.ui.environment.*
import com.example.sleepmonitor.ui.history.*
import com.example.sleepmonitor.ui.home.*
import com.example.sleepmonitor.ui.settings.*
import com.example.sleepmonitor.ui.sleep.*
import com.example.sleepmonitor.ui.stats.*
import com.example.sleepmonitor.ui.theme.*
import com.example.sleepmonitor.viewmodel.*

// Moi tab co mot route. NavHost ben duoi noi route voi man hinh va su kien tu ViewModel.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepApp(
    vm: SleepViewModel,
    chat: ChatViewModel,
    reminderTarget: String? = null,
    consumeReminder: () -> Unit = {},
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val snack = remember { SnackbarHostState() }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: "home"
    val motion = LocalMotionEnabled.current
    val dark = LocalDarkTheme.current
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val tabs =
        listOf(
            Triple("home", "Tổng quan", Icons.Outlined.Home),
            Triple("sleep", "Ghi ngủ", Icons.Outlined.Bedtime),
            Triple("history", "Lịch sử", Icons.Outlined.History),
            Triple("stats", "Thống kê", Icons.Outlined.BarChart),
        )
    fun openTab(destination: String) {
        if (nav.currentDestination?.route == destination) return
        if (destination == "home") {
            // Tab trang chu luon o day ngan xep. Khoi phuc ca nhanh cu co the mo lai man con.
            // Vi du, tu tro ly vao lich su roi bam Tong quan phai quay ve trang chu.
            if (!nav.popBackStack("home", inclusive = false, saveState = true)) {
                nav.navigate("home") { launchSingleTop = true }
            }
        } else
            nav.navigate(destination) {
                popUpTo("home") { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
    }
    fun open(destination: String) {
        if (tabs.any { it.first == destination }) openTab(destination)
        else nav.navigate(destination) { launchSingleTop = true }
    }
    // Khi mo app tu thong bao, NavHost co the chua tao man hinh dau tien.
    // Doi den khi co man hinh roi moi dieu huong va danh dau su kien da xu ly.
    if (entry != null) {
        LaunchedEffect(reminderTarget) {
            reminderTarget?.let { target ->
                if (target.startsWith("rate:")) vm.openRating(target.removePrefix("rate:"))
                else open(if (target in listOf("sleep", "music", "alarms")) target else "home")
                consumeReminder()
            }
        }
        LaunchedEffect(state.savedId) {
            state.savedId?.let { id ->
                nav.navigate("detail/$id") {
                    popUpTo("home")
                    launchSingleTop = true
                }
                vm.consumeSaved()
            }
        }
    }
    LaunchedEffect(state.notice) {
        if (state.notice.isNotEmpty()) {
            snack.showSnackbar(state.notice)
            vm.dismissNotice()
        }
    }
    val backdrop = rememberGraphicsLayer()
    val scene = remember(backdrop) { GlassScene(backdrop) }
    CompositionLocalProvider(LocalGlassScene provides scene) {
        Box(Modifier.fillMaxSize()) {
            GlassAtmosphere(Modifier.matchParentSize(), scene)
            Scaffold(
                containerColor = Color.Transparent,
                contentColor = Ink,
                topBar = {
                    SleepToolbar(
                        route,
                        tabs.any { it.first == route },
                        { nav.popBackStack() },
                        { vm.appearance(if (dark) AppearanceMode.LIGHT else AppearanceMode.DARK) },
                        { open("settings") },
                    )
                },
                bottomBar = {
                    Column {
                        SnackbarHost(snack) {
                            Snackbar(
                                it,
                                containerColor = CardRaised,
                                contentColor = Ink,
                                actionColor = Purple,
                            )
                        }
                        if (!keyboard) {
                            if (route != "music") MiniPlayer { open("music") }
                            if (tabs.any { it.first == route })
                                SleepDock(route, ::openTab, { open("chat") })
                        }
                    }
                },
            ) { padding ->
                NavHost(
                    nav,
                    startDestination = "home",
                    Modifier.padding(padding).consumeWindowInsets(padding),
                    enterTransition = {
                        fadeIn(tween(if (motion) 380 else 0)) +
                            slideInHorizontally(tween(if (motion) 380 else 0)) { it / 18 }
                    },
                    exitTransition = { fadeOut(tween(if (motion) 160 else 0)) },
                    popEnterTransition = { fadeIn(tween(if (motion) 320 else 0)) },
                    popExitTransition = {
                        fadeOut(tween(if (motion) 160 else 0)) +
                            slideOutHorizontally(tween(if (motion) 260 else 0)) { it / 18 }
                    },
                ) {
                    composable("home") {
                        HomeScreen(
                            state,
                            vm::startSleep,
                            vm::wakeUp,
                            environment = { open("env") },
                            review = vm::openRating,
                            history = { open("history") },
                            statistics = { open("stats") },
                            music = { open("music") },
                            alarms = { open("alarms") },
                        )
                    }
                    composable("music") { MusicScreen() }
                    composable("alarms") { AlarmScreen(state.connection.demo) }
                    composable("sleep") { SleepEntry(null, vm::saveManual) }
                    composable("env") { EnvironmentScreen(state, vm::lamp) }
                    composable("stats") { StatisticsScreen(state, vm) { open("atlas") } }
                    composable("atlas") {
                        SleepAtlasScreen(state.sessions, state.connection.demo) {
                            open("detail/$it")
                        }
                    }
                    composable("history") {
                        HistoryScreen(state.sessions, { open("detail/$it") }, { open("sleep") })
                    }
                    composable("settings") {
                        SettingsScreen(
                            state,
                            vm::connect,
                            vm::saveSettings,
                            vm::reloadServer,
                            vm::motion,
                            vm::appearance,
                            { open("env") },
                            { open("chat") },
                            vm::personalizeAi,
                            vm::configureRfid,
                        )
                    }
                    composable("chat") {
                        val chatState by chat.state.collectAsStateWithLifecycle()
                        LaunchedEffect(state.connection) {
                            chat.bind(state.connection)
                            chat.refreshStatus()
                        }
                        ChatScreen(state, chatState, chat) { open(it) }
                    }
                    composable("detail/{id}") { entry ->
                        val id = entry.arguments?.getString("id") ?: ""
                        LaunchedEffect(id) { vm.detail(id) }
                        DetailScreen(
                            id,
                            state,
                            { open("edit/$id") },
                            {
                                vm.deleteSession(id)
                                nav.popBackStack()
                            },
                        )
                    }
                    composable("edit/{id}") { entry ->
                        val id = entry.arguments?.getString("id")
                        val s = state.sessions.find { it.id == id }
                        SleepEntry(s, vm::saveManual)
                    }
                }
            }
        }
    }
    state.ratingId?.let { id ->
        state.sessions
            .find { it.id == id }
            ?.let { s ->
                RatingDialog(s, vm::closeRating) { q, n, i, count -> vm.rate(id, q, n, i, count) }
            }
    }
}
