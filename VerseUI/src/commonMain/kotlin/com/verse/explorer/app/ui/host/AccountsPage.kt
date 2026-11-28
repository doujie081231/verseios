package com.verse.explorer.app.ui.host

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
import com.verse.explorer.app.ui.theme.VerseColors

/**
 * 账户页：与 Android 相同的卡片语言（PcBgCard + 圆角 16dp），
 * 列表展示已保存账户，支持新增离线账户与微软登录。
 */
@Composable
fun VerseAccountsPage() {
    val service = VerseAccountProvider.service
    var accounts by remember { mutableStateOf<List<VerseAccountUi>>(emptyList()) }
    var showAdd by remember { mutableStateOf(false) }
    var offlineName by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<VerseAccountUi?>(null) }
    var showSkins by remember { mutableStateOf(false) }

    if (showSkins) {
        VerseSkinPage(onBack = { showSkins = false })
        return
    }

    fun refresh() {
        accounts = runCatching { service?.list() ?: emptyList() }.getOrDefault(emptyList())
    }

    LaunchedEffect(Unit) { refresh() }

    if (service == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Text("账户", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = VerseColors.PcTextPrimary)
            Spacer(Modifier.height(4.dp))
            Text(
                "离线账户可直接进入游戏；微软账户可使用正版皮肤与服务器",
                fontSize = 13.sp,
                color = VerseColors.PcTextSecondary
            )
            Spacer(Modifier.height(16.dp))
            EmptyHint("当前平台暂未接入账户服务", Modifier.weight(1f))
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Text("账户", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = VerseColors.PcTextPrimary)
        Spacer(Modifier.height(4.dp))
        Text(
            "离线账户可直接进入游戏；微软账户可使用正版皮肤与服务器",
            fontSize = 13.sp,
            color = VerseColors.PcTextSecondary
        )
        Spacer(Modifier.height(16.dp))

        if (accounts.isEmpty()) {
            EmptyHint("还没有账户，先添加一个离线账户吧", Modifier.weight(1f))
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(accounts, key = { it.id }) { account ->
                    AccountCard(
                        account = account,
                        onSelect = {
                            if (!account.selected && !busy) {
                                busy = true
                                message = null
                                service.select(account.username) { ok, error ->
                                    busy = false
                                    message = if (ok) "已切换到 ${account.username}" else error
                                    refresh()
                                }
                            }
                        },
                        onDelete = { pendingDelete = account }
                    )
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
        }

        Spacer(Modifier.height(12.dp))
        message?.let {
            Text(it, fontSize = 12.sp, color = VerseColors.PcTextSecondary)
            Spacer(Modifier.height(8.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PcButton(
                text = "添加离线账户",
                onClick = {
                    offlineName = ""
                    showAdd = true
                },
                modifier = Modifier.weight(1f),
                variant = PcButtonVariant.OUTLINE,
                icon = Icons.Filled.Add
            )
            PcButton(
                text = if (busy) "登录中…" else "登录微软账户",
                onClick = {
                    if (!busy) {
                        busy = true
                        message = null
                        service.loginMicrosoft { ok, error ->
                            busy = false
                            message = if (ok) "微软账户登录成功" else error
                            refresh()
                        }
                    }
                },
                modifier = Modifier.weight(1f),
                enabled = !busy,
                icon = Icons.Filled.Person
            )
        }
        Spacer(Modifier.height(10.dp))
        PcButton(
            text = "皮肤库 / 更换皮肤",
            onClick = { showSkins = true },
            modifier = Modifier.fillMaxWidth(),
            variant = PcButtonVariant.OUTLINE
        )
    }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("添加离线账户", color = VerseColors.PcTextPrimary) },
            text = {
                Column {
                    Text(
                        "离线账户无需密码，名称 3-16 个字符",
                        fontSize = 12.sp,
                        color = VerseColors.PcTextSecondary
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = offlineName,
                        onValueChange = { offlineName = it.take(16) },
                        singleLine = true,
                        label = { Text("玩家名称") }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (offlineName.length < 3) {
                            message = "名称至少 3 个字符"
                        } else {
                            busy = true
                            service.createOffline(offlineName) { ok, error ->
                                busy = false
                                message = if (ok) "已添加离线账户 $offlineName" else error
                                showAdd = false
                                refresh()
                            }
                        }
                    }
                ) { Text("创建", color = VerseColors.PcAccent) }
            },
            dismissButton = {
                TextButton(onClick = { showAdd = false }) {
                    Text("取消", color = VerseColors.PcTextSecondary)
                }
            },
            containerColor = VerseColors.PcBgSecondary
        )
    }

    pendingDelete?.let { account ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除账户", color = VerseColors.PcTextPrimary) },
            text = {
                Text(
                    "确认删除「${account.username}」？该操作不可撤销。",
                    fontSize = 13.sp,
                    color = VerseColors.PcTextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        service.delete(account.username)
                        pendingDelete = null
                        refresh()
                    }
                ) { Text("删除", color = VerseColors.PcRed) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("取消", color = VerseColors.PcTextSecondary)
                }
            },
            containerColor = VerseColors.PcBgSecondary
        )
    }
}

@Composable
private fun AccountCard(
    account: VerseAccountUi,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect),
        shape = RoundedCornerShape(16.dp),
        color = VerseColors.PcBgCard
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(VerseColors.PcAccent.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    account.username.take(1).uppercase(),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = VerseColors.PcAccent
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        account.username,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = VerseColors.PcTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (account.selected) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = VerseColors.PcGreen,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    account.detail.ifBlank {
                        if (account.type == "microsoft") "微软账户" else "离线账户"
                    },
                    fontSize = 11.sp,
                    color = VerseColors.PcTextMuted
                )
            }
            Text(
                "删除",
                fontSize = 12.sp,
                color = VerseColors.PcRed,
                modifier = Modifier
                    .clickable(onClick = onDelete)
                    .padding(8.dp)
            )
        }
    }
}

@Composable
private fun EmptyHint(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 12.sp, color = VerseColors.PcTextMuted)
    }
}
