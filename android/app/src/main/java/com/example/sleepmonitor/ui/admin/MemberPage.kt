package com.example.sleepmonitor.ui.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sleepmonitor.ui.theme.*

// Loc danh sach theo nhom, ten va thu tu. Luu id de doc lai thanh vien sau khi tai moi.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MemberPage(data: Overview, group: Group, select: (Group) -> Unit, vm: AdminViewModel) {
    val expanded = data.device != null
    var query by rememberSaveable { mutableStateOf("") }
    var order by rememberSaveable { mutableStateOf(Order.NEWEST) }
    var sorting by remember { mutableStateOf(false) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var action by rememberSaveable { mutableStateOf<Action?>(null) }
    val member = data.members.find { it.id == selectedId }
    val visible =
        remember(query, order, group, data) {
            data.members.filtered(query, if (expanded) group else Group.ALL, order, data.now)
        }
    PageHeading("Tài khoản") {
        Button(
            {
                selectedId = null
                action = Action.CREATE
            },
            enabled = !vm.stale && !vm.busy,
            contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
            Icon(Icons.Outlined.PersonAdd, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Thêm")
        }
    }
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        query,
        { query = it },
        Modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = { Text("Tìm theo tên tài khoản") },
        leadingIcon = { Icon(Icons.Outlined.Search, null) },
        shape = RoundedCornerShape(18.dp),
        trailingIcon = {
            if (query.isNotEmpty())
                IconButton({ query = "" }) { Icon(Icons.Outlined.Close, "Xóa tìm kiếm") }
        },
    )
    if (expanded)
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Group.entries.forEach {
                FilterChip(
                    group == it,
                    { select(it) },
                    label = { Text(it.label) },
                    shape = CircleShape,
                )
            }
        }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            visible.size.toString() + " tài khoản",
            Modifier.weight(1f),
            color = Muted,
            fontSize = 13.sp,
        )
        Box {
            TextButton({ sorting = true }) {
                Icon(Icons.AutoMirrored.Outlined.Sort, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(order.label)
            }
            DropdownMenu(sorting, { sorting = false }) {
                val options = if (expanded) Order.entries else listOf(Order.NEWEST, Order.NAME)
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label) },
                        onClick = {
                            order = option
                            sorting = false
                        },
                    )
                }
            }
        }
    }
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 14.dp),
    ) {
        if (visible.isEmpty())
            item {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Symbol(Icons.Outlined.PersonSearch, Purple)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (data.members.isEmpty()) "Chưa có tài khoản"
                        else "Không có tài khoản phù hợp"
                    )
                    if (query.isNotEmpty() || group != Group.ALL) {
                        TextButton({
                            query = ""
                            select(Group.ALL)
                        }) {
                            Text("Xóa bộ lọc")
                        }
                    }
                }
            }
        items(visible, key = { it.id }) { item ->
            Surface(onClick = { selectedId = item.id }, shape = RoundedCornerShape(18.dp)) {
                Row(
                    Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Initials(item)
                    Column(Modifier.weight(1f)) {
                        Text(
                            item.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (expanded) {
                            Text(
                                when {
                                    item.locked -> "Đã khóa đăng nhập"
                                    item.sessions > 0 ->
                                        item.sessions.toString() + " phiên còn hiệu lực"
                                    item.lastLogin > 0 ->
                                        "Lần cuối " + timeText(item.lastLogin, "HH:mm dd/MM")
                                    else -> "Chưa ghi nhận đăng nhập"
                                },
                                color =
                                    if (item.locked) Amber
                                    else if (item.sessions > 0) Teal else Muted,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    Icon(
                        if (item.locked) Icons.Outlined.Lock else Icons.Outlined.ChevronRight,
                        null,
                        tint = Muted,
                    )
                }
            }
        }
    }
    if (action == null && member != null) {
        ModalBottomSheet(
            onDismissRequest = { selectedId = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            MemberDetails(member, expanded, !vm.busy && !vm.stale) { action = it }
        }
    }
    action?.let { choice ->
        if (member != null || choice == Action.CREATE) {
            ChangeDialog(
                choice,
                member,
                !vm.stale && !vm.busy,
                dismiss = { action = null },
                confirm = { name ->
                    action = null
                    selectedId = null
                    vm.change(choice, member, name)
                },
            )
        } else {
            LaunchedEffect(choice) {
                selectedId = null
                action = null
            }
        }
    }
}

@Composable
private fun Initials(member: Member) {
    val color =
        when {
            member.locked -> Amber
            member.sessions > 0 -> Teal
            else -> Purple
        }
    val names = member.name.split(' ').filter { it.isNotBlank() }
    val initials =
        if (names.size > 1) names.first().take(1) + names.last().take(1) else member.name.take(1)
    Box(
        Modifier.size(44.dp).background(color.copy(alpha = .14f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials.uppercase(), fontWeight = FontWeight.Bold, color = color, fontSize = 16.sp)
    }
}

@Composable
private fun MemberDetails(
    member: Member,
    expanded: Boolean,
    enabled: Boolean,
    choose: (Action) -> Unit,
) {
    Column(
        Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
            .padding(bottom = 20.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Initials(member)
            Column(Modifier.weight(1f)) {
                Text(member.name, style = MaterialTheme.typography.titleLarge)
                if (expanded)
                    Text(
                        if (member.locked) "Đã khóa đăng nhập"
                        else member.sessions.toString() + " phiên còn hiệu lực",
                        color = if (member.locked) Amber else Teal,
                    )
            }
        }
        if (expanded) {
            Spacer(Modifier.height(14.dp))
            Text("Ngày tạo · " + timeText(member.created), color = Muted, fontSize = 13.sp)
            Text(
                "Đăng nhập gần nhất · " + timeText(member.lastLogin),
                color = Muted,
                fontSize = 13.sp,
            )
        }
        HorizontalDivider(Modifier.padding(vertical = 14.dp), color = Border)
        val choices = buildList {
            if (expanded) add(Action.RENAME to Icons.Outlined.Edit)
            add(Action.RESET to Icons.Outlined.Key)
            if (expanded) {
                if (member.sessions > 0) add(Action.SIGN_OUT to Icons.AutoMirrored.Outlined.Logout)
                if (member.locked) add(Action.UNLOCK to Icons.Outlined.LockOpen)
                else add(Action.LOCK to Icons.Outlined.Lock)
            }
            add(Action.REVOKE to Icons.Outlined.PersonRemove)
        }
        choices.forEach { (choice, icon) ->
            val tint = if (choice == Action.REVOKE) Rose else Ink
            TextButton(
                { choose(choice) },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = tint),
            ) {
                Icon(icon, null, Modifier.size(22.dp))
                Spacer(Modifier.width(16.dp))
                Text(choice.label, Modifier.weight(1f), fontSize = 15.sp)
            }
        }
    }
}
