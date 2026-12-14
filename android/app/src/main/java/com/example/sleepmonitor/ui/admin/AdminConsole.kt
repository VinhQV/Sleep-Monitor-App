package com.example.sleepmonitor.ui.admin

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.sleepmonitor.data.RoomAccount
import com.example.sleepmonitor.domain.Connection
import com.example.sleepmonitor.ui.theme.*
import kotlinx.coroutines.delay

// Diem vao giao dien quan tri. AdminViewModel quan ly tai du lieu va thao tac tai khoan.
private enum class Tab(val label: String, val icon: ImageVector) {
    OVERVIEW("Tổng quan", Icons.Outlined.SpaceDashboard),
    MEMBERS("Tài khoản", Icons.Outlined.PeopleAlt),
    DEVICE("Thiết bị", Icons.Outlined.Router),
    EVENTS("Hoạt động", Icons.Outlined.History),
}

@Composable
fun AdminConsole(room: Connection? = null) {
    val vm: AdminViewModel = viewModel()
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("admin-server", Context.MODE_PRIVATE) }
    LaunchedEffect(room) { if (room != null) vm.useRoom(room) }
    val server = vm.server
    if (server == null) {
        if (room == null) Login(prefs.getString("url", "").orEmpty(), vm)
        return
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(server, lifecycle) {
        if (room == null) prefs.edit().putString("url", server).apply()
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                vm.refresh()
                delay(15000)
            }
        }
    }
    var tab by rememberSaveable { mutableStateOf(Tab.OVERVIEW) }
    var filter by rememberSaveable { mutableStateOf(Group.ALL) }
    var logout by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    LaunchedEffect(vm.notice) {
        vm.notice?.let {
            snackbar.showSnackbar(it)
            vm.notice = null
        }
    }
    BackHandler(tab != Tab.OVERVIEW) { tab = Tab.OVERVIEW }
    Scaffold(
        modifier = Modifier.imePadding(),
        containerColor = Background,
        contentColor = Ink,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column(Modifier.statusBarsPadding()) {
                Row(
                    Modifier.padding(start = 20.dp, end = 8.dp).heightIn(min = 68.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BrandMark()
                    Column(Modifier.weight(1f).padding(start = 11.dp)) {
                        Text("Sleep Admin", style = MaterialTheme.typography.titleLarge)
                        val last = vm.overview?.now
                        Text(
                            when {
                                vm.stale -> "Chưa đồng bộ"
                                last == null -> "Đang kết nối…"
                                else -> "Cập nhật " + timeText(last, "HH:mm:ss")
                            },
                            fontSize = 12.sp,
                            color = if (vm.stale) Amber else Muted,
                        )
                    }
                    IconButton(vm::refresh, enabled = !vm.busy) {
                        if (vm.busy)
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Outlined.Refresh, "Làm mới")
                    }
                    IconButton({ logout = true }, enabled = !vm.busy) {
                        Icon(Icons.AutoMirrored.Outlined.Logout, "Đăng xuất")
                    }
                }
                vm.error?.let { message ->
                    Row(
                        Modifier.fillMaxWidth()
                            .background(Rose.copy(alpha = .1f))
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            message,
                            Modifier.weight(1f),
                            color = Rose,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(vm::refresh, enabled = !vm.busy) { Text("Thử lại") }
                    }
                }
            }
        },
        bottomBar = {
            if (!typing)
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                ) {
                    Tab.entries.forEach { item ->
                        NavigationBarItem(
                            selected = tab == item,
                            onClick = { tab = item },
                            icon = { Icon(item.icon, null) },
                            label = { Text(item.label, fontSize = 11.sp, maxLines = 1) },
                            colors =
                                NavigationBarItemDefaults.colors(
                                    indicatorColor = Lavender,
                                    selectedIconColor = Purple,
                                    selectedTextColor = Purple,
                                    unselectedIconColor = Muted,
                                    unselectedTextColor = Muted,
                                ),
                        )
                    }
                }
        },
    ) { padding ->
        val data = vm.overview
        Box(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            if (data != null) {
                val openGroup = { group: Group ->
                    filter = group
                    tab = Tab.MEMBERS
                }
                Column(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
                    if (data.device == null) {
                        Text(
                            "Máy chủ cũ chỉ hỗ trợ quản lý tài khoản cơ bản. Cập nhật backend để xem tổng quan.",
                            color = Amber,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    when (tab) {
                        Tab.OVERVIEW ->
                            OverviewPage(
                                data,
                                vm.stale,
                                openGroup,
                                { tab = Tab.DEVICE },
                                { tab = Tab.EVENTS },
                            )
                        Tab.MEMBERS -> MemberPage(data, filter, { filter = it }, vm)
                        Tab.DEVICE -> DevicePage(data.device, server, vm.stale)
                        Tab.EVENTS -> EventPage(data.events)
                    }
                }
            } else if (vm.busy) CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
    }
    vm.issued?.let { IssuedDialog(it) { vm.issued = null } }
    if (logout) {
        AlertDialog(
            onDismissRequest = { logout = false },
            title = { Text("Đăng xuất Admin?") },
            text = { Text("Bạn sẽ cần mã Admin để quản trị lại máy chủ này.") },
            confirmButton = {
                TextButton(
                    {
                        logout = false
                        vm.clear()
                        if (room != null) RoomAccount.logout(context)
                    },
                    enabled = !vm.busy,
                ) {
                    Text("Đăng xuất")
                }
            },
            dismissButton = { TextButton({ logout = false }) { Text("Hủy") } },
        )
    }
}

@Composable
private fun BrandMark(size: Int = 40) {
    Box(
        Modifier.size(size.dp)
            .background(
                Brush.linearGradient(listOf(Color(0xFF8878F7), Color(0xFF5143C0))),
                RoundedCornerShape((size * .34f).dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Outlined.NightlightRound,
            null,
            Modifier.size((size * .66f).dp),
            tint = Color.White,
        )
        Icon(
            Icons.Outlined.AutoAwesome,
            null,
            Modifier.size((size * .32f).dp).offset(x = (size * .15f).dp, y = (-size * .12f).dp),
            tint = Color(0xFFA2FCEA),
        )
    }
}

@Composable
private fun Login(initial: String, vm: AdminViewModel) {
    var url by rememberSaveable { mutableStateOf(initial) }
    var code by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Lavender, Background, Background)))
            .systemBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 500.dp).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            BrandMark(60)
            Text("Sleep Admin", style = MaterialTheme.typography.headlineLarge)
            OutlinedTextField(
                url,
                { url = it },
                Modifier.fillMaxWidth(),
                label = { Text("Địa chỉ máy chủ") },
                leadingIcon = { Icon(Icons.Outlined.Dns, null) },
                shape = RoundedCornerShape(16.dp),
                placeholder = { Text("http://192.168.1.20:8080") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
            OutlinedTextField(
                code,
                { code = it },
                Modifier.fillMaxWidth(),
                label = { Text("Mã Admin") },
                leadingIcon = { Icon(Icons.Outlined.Lock, null) },
                shape = RoundedCornerShape(16.dp),
                singleLine = true,
                visualTransformation =
                    if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton({ visible = !visible }) {
                        Icon(
                            if (visible) Icons.Outlined.VisibilityOff
                            else Icons.Outlined.Visibility,
                            if (visible) "Ẩn mã" else "Hiện mã",
                        )
                    }
                },
            )
            vm.error?.let { Text(it, color = Rose) }
            Button(
                { vm.login(url, code) },
                Modifier.fillMaxWidth().heightIn(min = 54.dp),
                enabled = !vm.busy && code.isNotBlank() && url.isNotBlank(),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(
                    if (vm.busy) "Đang kết nối…" else "Đăng nhập",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                "Mã Admin nằm trong tệp Ma-Admin.txt ở thư mục dữ liệu của máy chủ.",
                style = MaterialTheme.typography.bodyMedium,
                color = Muted,
            )
        }
    }
}
