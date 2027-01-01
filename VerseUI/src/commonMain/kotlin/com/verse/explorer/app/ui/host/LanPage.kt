package com.verse.explorer.app.ui.host

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
import com.verse.explorer.app.ui.copyToClipboard
import com.verse.explorer.app.ui.openExternalUrl
import com.verse.explorer.app.ui.theme.VerseColors
import kotlinx.coroutines.delay

/** 左栏子页项：key 决定右侧内容，label 为导航文案 */
private data class LanSubPage(val key: String, val label: String)

private const val PAGE_TERRACOTTA = "terracotta"
private const val PAGE_REDSTONE = "redstone"
private const val PAGE_TUNNEL = "tunnel"
private const val PAGE_IP = "ip"
private const val PAGE_HELP = "help"

/** 陶瓦联机正文的子视图：主页 / 房主教程 / 房客教程 */
private const val SUB_MAIN = "main"
private const val SUB_HOST = "host"
private const val SUB_GUEST = "guest"

/**
 * 联机页：左侧 160dp 子页导航，右侧内容区。
 *
 * 子页是能力驱动的：
 * - 「陶瓦联机」仅当平台支持 Terracotta 时出现；
 * - 「红石联机」仅当平台支持 RedStone 中转隧道时出现；
 * - 「联机隧道」仅当平台支持 sculk（iroh/QUIC）P2P 隧道时出现；
 * - 「本机局域网IP」「使用说明」始终出现。
 *
 * 陶瓦 / 红石 / 隧道的真实实现在平台侧，页面只消费 [VerseLanProvider] 与
 * [VerseTerracottaProvider] / [VerseTunnelProvider] 给出的能力与状态。
 */
@Composable
fun VerseLanPage() {
    val lanService = VerseLanProvider.service
    val tunnelService = VerseTunnelProvider.service
    val pages = buildList {
        if (lanService?.supportsTerracotta() == true) add(LanSubPage(PAGE_TERRACOTTA, "陶瓦联机"))
        if (lanService?.supportsRedstone() == true) add(LanSubPage(PAGE_REDSTONE, "红石联机"))
        if (lanService?.supportsTunnel() == true) add(LanSubPage(PAGE_TUNNEL, "联机隧道"))
        add(LanSubPage(PAGE_IP, "本机局域网IP"))
        add(LanSubPage(PAGE_HELP, "使用说明"))
    }
    var page by remember { mutableIntStateOf(0) }
    // 服务可能晚于首帧注入，子页数量变化时把越界的选中项收回
    val current = pages[page.coerceIn(0, pages.lastIndex)]

    Row(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .width(160.dp)
                .fillMaxHeight()
                .background(VerseColors.PcBgSecondary)
                .verticalScroll(rememberScrollState())
                .padding(top = 56.dp, start = 8.dp, end = 8.dp)
        ) {
            pages.forEachIndexed { index, item ->
                val selected = current.key == item.key
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) VerseColors.PcAccent.copy(alpha = 0.1f) else Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .clickable { page = index }
                ) {
                    Text(
                        item.label,
                        fontSize = 14.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) VerseColors.PcAccent else VerseColors.PcTextMuted,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(VerseColors.PcBgPrimary)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 32.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (current.key) {
                PAGE_TERRACOTTA -> TerracottaContent()
                PAGE_REDSTONE -> RedStoneContent()
                PAGE_TUNNEL -> TunnelContent(tunnelService)
                PAGE_IP -> IpInfoContent(lanService)
                else -> HelpContent(lanService?.supportsTunnel() == true)
            }
        }
    }
}

// ==================== 陶瓦联机 ====================

/** 陶瓦联机正文（含房主 / 房客教程子视图），与安卓原版逐字一致 */
@Composable
private fun TerracottaContent() {
    val service = VerseTerracottaProvider.service
    val lanService = VerseLanProvider.service
    var subView by remember { mutableStateOf(SUB_MAIN) }

    // 平台未接入陶瓦服务时，开关回落到联机服务的多人联机开关
    val readState: () -> VerseTerracottaUi = {
        service?.state() ?: VerseTerracottaUi(enabled = lanService?.isMultiplayerEnabled() ?: false)
    }
    var state by remember { mutableStateOf(readState()) }
    var showNoticeDialog by remember { mutableStateOf(false) }

    fun applyEnabled(enabled: Boolean) {
        if (service != null) service.setEnabled(enabled) else lanService?.setMultiplayerEnabled(enabled)
        state = readState()
    }

    when (subView) {
        SUB_HOST -> {
            TutorialTitle(text = TERRACOTTA_TUTORIAL_HOST_BTN, onBack = { subView = SUB_MAIN })
            TutorialTextView(TERRACOTTA_TUTORIAL_HOST)
        }

        SUB_GUEST -> {
            TutorialTitle(text = TERRACOTTA_TUTORIAL_GUEST_BTN, onBack = { subView = SUB_MAIN })
            TutorialTextView(TERRACOTTA_TUTORIAL_GUEST)
        }

        else -> {
            Text(
                "陶瓦联机",
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = VerseColors.PcTextPrimary
            )
            Spacer(Modifier.height(16.dp))
            TerracottaMainSettings(
                multiplayerEnabled = state.enabled,
                onSwitchChanged = { isChecked ->
                    when {
                        !isChecked -> applyEnabled(false)
                        // 已确认过当前版本的用户须知：直接启用
                        state.acceptedNoticeVersion >= state.noticeVersion -> applyEnabled(true)
                        else -> showNoticeDialog = true
                    }
                },
                onShowHostTutorial = { subView = SUB_HOST },
                onShowGuestTutorial = { subView = SUB_GUEST },
                onShareLog = { service?.shareLog() },
                onOpenHomepage = { service?.openHomepage() }
            )
        }
    }

    if (showNoticeDialog) {
        AlertDialog(
            onDismissRequest = { showNoticeDialog = false },
            title = {
                Text(
                    "用户须知",
                    color = VerseColors.PcTextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    TERRACOTTA_USER_NOTICE_CONFIRM,
                    fontSize = 12.sp,
                    color = VerseColors.PcTextSecondary
                )
            },
            confirmButton = {
                Text(
                    TERRACOTTA_CONFIRM_POSITIVE,
                    color = VerseColors.PcAccent,
                    modifier = Modifier
                        .padding(8.dp)
                        .clickable {
                            if (service != null) service.acceptNotice() else applyEnabled(true)
                            state = readState()
                            showNoticeDialog = false
                        }
                )
            },
            dismissButton = {
                Text(
                    TERRACOTTA_CONFIRM_NEGATIVE,
                    color = VerseColors.PcTextSecondary,
                    modifier = Modifier
                        .padding(8.dp)
                        .clickable { showNoticeDialog = false }
                )
            },
            containerColor = VerseColors.PcBgSecondary
        )
    }
}

/** 陶瓦联机主页的卡片组：开关 / 日志导出 / 两个教程入口 / 官网 */
@Composable
private fun TerracottaMainSettings(
    multiplayerEnabled: Boolean,
    onSwitchChanged: (Boolean) -> Unit,
    onShowHostTutorial: () -> Unit,
    onShowGuestTutorial: () -> Unit,
    onShareLog: () -> Unit,
    onOpenHomepage: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 启用多人联机
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = VerseColors.PcBgCard
        ) {
            Row(
                Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        TERRACOTTA_ABOUT,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = VerseColors.PcTextPrimary
                    )
                    Text(
                        TERRACOTTA_ENABLE,
                        fontSize = 11.sp,
                        color = VerseColors.PcTextSecondary
                    )
                }
                Switch(
                    checked = multiplayerEnabled,
                    onCheckedChange = onSwitchChanged,
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = VerseColors.PcGreen,
                        checkedThumbColor = VerseColors.PcAccentText,
                        checkedBorderColor = VerseColors.PcGreen,
                        checkedIconColor = VerseColors.PcAccentText,
                        // 未启用态：浅色轨道 + 深色圆球，避免白球在浅色模式下不可见
                        uncheckedThumbColor = VerseColors.PcTextSecondary,
                        uncheckedTrackColor = VerseColors.PcBgTertiary,
                        uncheckedBorderColor = VerseColors.PcBorder
                    )
                )
            }
        }

        if (multiplayerEnabled) {
            // 导出联机核心日志
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onShareLog),
                shape = RoundedCornerShape(12.dp),
                color = VerseColors.PcBgCard
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        TERRACOTTA_EXPORT_LOG,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = VerseColors.PcTextPrimary
                    )
                    Text(
                        TERRACOTTA_EXPORT_LOG_DESC,
                        fontSize = 11.sp,
                        color = VerseColors.PcTextSecondary
                    )
                }
            }
        }

        // 房主教程
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onShowHostTutorial),
            shape = RoundedCornerShape(12.dp),
            color = VerseColors.PcBgCard
        ) {
            Text(
                TERRACOTTA_TUTORIAL_HOST_BTN,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = VerseColors.PcTextPrimary,
                modifier = Modifier.padding(14.dp)
            )
        }

        // 房客教程
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onShowGuestTutorial),
            shape = RoundedCornerShape(12.dp),
            color = VerseColors.PcBgCard
        ) {
            Text(
                TERRACOTTA_TUTORIAL_GUEST_BTN,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = VerseColors.PcTextPrimary,
                modifier = Modifier.padding(14.dp)
            )
        }

        // 关于 EasyTier
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenHomepage),
            shape = RoundedCornerShape(12.dp),
            color = VerseColors.PcBgCard
        ) {
            Text(
                TERRACOTTA_ABOUT_EASYTIER,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = VerseColors.PcTextPrimary,
                modifier = Modifier.padding(14.dp)
            )
        }
    }
}

/** 教程子页标题行：标题 + 返回陶瓦联机 */
@Composable
private fun TutorialTitle(text: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            color = VerseColors.PcTextPrimary
        )
        Spacer(Modifier.weight(1f))
        Text(
            "返回陶瓦联机",
            fontSize = 12.sp,
            color = VerseColors.PcAccent,
            modifier = Modifier
                .padding(8.dp)
                .clickable(onClick = onBack)
        )
    }
    Spacer(Modifier.height(16.dp))
}

/** 教程长文本卡片 */
@Composable
private fun TutorialTextView(content: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = VerseColors.PcBgCard
    ) {
        Text(
            content,
            fontSize = 13.sp,
            lineHeight = 20.sp,
            color = VerseColors.PcTextPrimary,
            modifier = Modifier.padding(16.dp)
        )
    }
}

// ==================== 红石联机 ====================

/**
 * 红石联机（RedStone 中转隧道）：启动器侧仅作引导，隧道创建/管理在
 * 游戏内控制面板右栏完成（进游戏后可用）；此处不提供启动器侧创建入口。
 */
@Composable
private fun RedStoneContent() {
    Text(
        "红石联机",
        fontSize = 22.sp,
        fontWeight = FontWeight.SemiBold,
        color = VerseColors.PcTextPrimary
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = VerseColors.PcBgCard
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "请在进入游戏后使用",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = VerseColors.PcAccent
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "红石联机隧道在游戏内创建与管理：进入游戏后打开右侧控制面板，在「红石联机」中创建隧道并获取联机地址。",
                fontSize = 13.sp,
                lineHeight = 20.sp,
                color = VerseColors.PcTextSecondary
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "使用步骤：",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = VerseColors.PcTextPrimary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "1. 进入游戏，在存档暂停菜单中「对局域网开放」；\n" +
                    "2. 打开控制面板右栏的「红石联机」；\n" +
                    "3. 选择中转节点并创建隧道，得到联机地址；\n" +
                    "4. 好友在多人游戏中直接连接该地址（无需安装任何东西）。",
                fontSize = 12.sp,
                lineHeight = 19.sp,
                color = VerseColors.PcTextSecondary
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "仅支持 Java 版，中转走 TCP。",
                fontSize = 11.sp,
                color = VerseColors.PcTextMuted
            )
        }
    }
}

// ==================== 联机隧道 ====================

@Composable
private fun TunnelContent(service: VerseTunnelService?) {
    var state by remember { mutableStateOf(service?.state() ?: VerseTunnelState()) }
    var hostPort by remember { mutableStateOf("25565") }
    var joinCode by remember { mutableStateOf("") }
    var tip by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(service) {
        while (true) {
            state = runCatching { service?.state() }.getOrNull() ?: VerseTunnelState()
            delay(1200)
        }
    }

    val busy = state.phase == "starting" || state.phase == "stopping"

    Text(
        "联机隧道",
        fontSize = 22.sp,
        fontWeight = FontWeight.SemiBold,
        color = VerseColors.PcTextPrimary
    )
    Text(
        "跨网络 P2P 直连，无法直连时自动经公共中继；双方都需要使用 Verse 的隧道联机",
        fontSize = 11.sp,
        color = VerseColors.PcTextMuted
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = VerseColors.PcBgCard
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    tunnelStatusLabel(state),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (state.phase == "active") VerseColors.PcGreen else VerseColors.PcTextPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (state.peers > 0) {
                    Text(
                        "${state.peers} 人在线",
                        fontSize = 11.sp,
                        color = VerseColors.PcGreen
                    )
                }
            }
            if (state.error.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(state.error, fontSize = 12.sp, color = VerseColors.PcRed)
            }
            if (state.logs.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                state.logs.takeLast(3).forEach { line ->
                    Text(
                        line,
                        fontSize = 11.sp,
                        color = VerseColors.PcTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
            if (state.phase != "idle") {
                Spacer(Modifier.height(10.dp))
                PcButton(
                    text = if (state.phase == "stopping") "正在停止…" else "停止隧道",
                    onClick = { service?.stop() },
                    variant = PcButtonVariant.OUTLINE,
                    enabled = !busy
                )
            }
        }
    }

    if (state.mode == "host" && state.uri.isNotBlank()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = VerseColors.PcBgCard
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(
                    "联机码 · 发给好友",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = VerseColors.PcTextPrimary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    state.uri,
                    fontSize = 11.sp,
                    color = VerseColors.PcTextSecondary,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PcButton(
                        text = "复制联机码",
                        onClick = {
                            copyToClipboard(state.uri)
                            tip = "联机码已复制"
                        }
                    )
                    PcButton(
                        text = "分享",
                        onClick = {
                            copyToClipboard(state.uri)
                            tip = "已复制，可粘贴到聊天软件发送"
                        },
                        variant = PcButtonVariant.OUTLINE
                    )
                }
            }
        }
    }

    if (state.mode == "join" && state.localAddress.isNotBlank()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = VerseColors.PcBgCard
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(
                    "进入游戏 → 多人游戏 → 直接连接",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = VerseColors.PcTextPrimary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    state.localAddress,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = VerseColors.PcAccent
                )
                Spacer(Modifier.height(8.dp))
                PcButton(
                    text = "复制地址",
                    onClick = {
                        copyToClipboard(state.localAddress)
                        tip = "地址已复制"
                    },
                    variant = PcButtonVariant.OUTLINE
                )
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = VerseColors.PcBgCard
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                "创建隧道（房主）",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = VerseColors.PcTextPrimary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "先在游戏里「对局域网开放」并记下端口，再在这里创建隧道",
                fontSize = 11.sp,
                color = VerseColors.PcTextMuted
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = hostPort,
                onValueChange = { hostPort = it.filter { ch -> ch.isDigit() }.take(5) },
                label = { Text("游戏端口") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            PcButton(
                text = if (state.phase == "starting" && state.mode == "host") "正在创建…" else "创建隧道",
                onClick = {
                    val port = hostPort.toIntOrNull()
                    if (port == null || port !in 1..65535) {
                        tip = "端口无效"
                    } else {
                        tip = null
                        service?.startHost(port)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = state.phase == "idle" && service != null
            )
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = VerseColors.PcBgCard
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                "加入隧道（房客）",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = VerseColors.PcTextPrimary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "粘贴好友发来的联机码，加入后按上方地址连接",
                fontSize = 11.sp,
                color = VerseColors.PcTextMuted
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = joinCode,
                onValueChange = { joinCode = it.trim() },
                label = { Text("联机码") },
                placeholder = { Text("sculk://join/v1/…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            PcButton(
                text = if (state.phase == "starting" && state.mode == "join") "正在连接…" else "加入隧道",
                onClick = {
                    if (joinCode.isNotBlank()) {
                        tip = null
                        service?.startJoin(joinCode.trim(), 25565)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = state.phase == "idle" && joinCode.isNotBlank() && service != null
            )
        }
    }

    tip?.let {
        Text(it, fontSize = 12.sp, color = VerseColors.PcGreen)
    }
    if (service == null) {
        Text("当前平台暂未接入联机隧道", fontSize = 12.sp, color = VerseColors.PcTextMuted)
    }
}

private fun tunnelStatusLabel(state: VerseTunnelState): String = when {
    state.phase == "idle" -> "未启动"
    state.phase == "starting" && state.mode == "join" -> "正在连接房主…"
    state.phase == "starting" -> "正在创建隧道…"
    state.phase == "active" && state.mode == "host" -> "隧道已开启"
    state.phase == "active" -> "隧道已连接"
    state.phase == "stopping" -> "正在关闭…"
    else -> state.phase
}

// ==================== 本机局域网IP ====================

@Composable
private fun IpInfoContent(service: VerseLanService?) {
    val ips = remember { runCatching { service?.localIps() ?: emptyList() }.getOrDefault(emptyList()) }
    Text(
        "本机局域网IP",
        fontSize = 22.sp,
        fontWeight = FontWeight.SemiBold,
        color = VerseColors.PcTextPrimary
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = VerseColors.PcBgCard
    ) {
        Column(Modifier.padding(14.dp)) {
            if (ips.isEmpty()) {
                Text("未检测到局域网IP", fontSize = 12.sp, color = VerseColors.PcTextMuted)
            } else {
                ips.forEach { ip ->
                    Text(
                        ip,
                        fontSize = 13.sp,
                        color = VerseColors.PcTextSecondary,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { copyToClipboard(ip) }
                            .padding(vertical = 3.dp)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "点击地址可复制；同一局域网内好友可直连这个地址",
                    fontSize = 11.sp,
                    color = VerseColors.PcTextMuted
                )
            }
        }
    }
}

// ==================== 使用说明 ====================

/**
 * 使用说明：支持隧道时给出隧道的房主 / 房客流程；
 * 只有局域网能力（无隧道实现）时给出局域网直连流程。
 */
@Composable
private fun HelpContent(supportsTunnel: Boolean) {
    Text(
        "使用说明",
        fontSize = 22.sp,
        fontWeight = FontWeight.SemiBold,
        color = VerseColors.PcTextPrimary
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = VerseColors.PcBgCard
    ) {
        Column(Modifier.padding(16.dp)) {
            if (supportsTunnel) {
                Text(
                    "房主",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = VerseColors.PcAccent
                )
                Text(
                    "1. 启动游戏并进入存档，按 Esc 选择「对局域网开放」；\n" +
                        "2. 记下聊天栏提示的端口（例如 54321）；\n" +
                        "3. 回到「联机隧道」输入该端口并创建隧道；\n" +
                        "4. 把生成的 sculk:// 联机码发给好友。",
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = VerseColors.PcTextSecondary
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "房客",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = VerseColors.PcAccent
                )
                Text(
                    "1. 在「联机隧道」粘贴联机码并加入；\n" +
                        "2. 等待状态变为「隧道已连接」；\n" +
                        "3. 进入游戏 → 多人游戏 → 直接连接，输入页面显示的本地地址。",
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = VerseColors.PcTextSecondary
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "隧道优先尝试 P2P 直连，受网络限制时自动经公共中继转发；" +
                        "公共中继的带宽与延迟不受本应用控制，联机卡顿时可更换网络后重试。",
                    fontSize = 11.sp,
                    lineHeight = 18.sp,
                    color = VerseColors.PcTextMuted
                )
            } else {
                Text(
                    "房主",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = VerseColors.PcAccent
                )
                Text(
                    "1. 启动游戏并进入存档，按 Esc 选择「对局域网开放」；\n" +
                        "2. 记下聊天栏提示的端口（例如 54321）；\n" +
                        "3. 在「本机局域网IP」页找到本机的局域网地址；\n" +
                        "4. 把「地址:端口」发给同一局域网内的好友。",
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = VerseColors.PcTextSecondary
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "房客",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = VerseColors.PcAccent
                )
                Text(
                    "1. 确认与房主连接同一个局域网（同一 Wi-Fi）；\n" +
                        "2. 进入游戏 → 多人游戏 → 直接连接，输入房主给的「地址:端口」。",
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = VerseColors.PcTextSecondary
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "跨网络联机请使用页面里的其它联机方式；局域网直连的稳定性取决于本地网络。",
                    fontSize = 11.sp,
                    lineHeight = 18.sp,
                    color = VerseColors.PcTextMuted
                )
            }
        }
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                runCatching {
                    if (supportsTunnel) {
                        openExternalUrl("https://github.com/KercyDing/sculk")
                    } else {
                        openExternalUrl("https://easytier.cn/")
                    }
                }
            },
        shape = RoundedCornerShape(12.dp),
        color = VerseColors.PcBgCard
    ) {
        Text(
            if (supportsTunnel) "了解隧道内核（sculk / iroh）" else "了解陶瓦联机内核（EasyTier）",
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = VerseColors.PcTextPrimary,
            modifier = Modifier.padding(14.dp)
        )
    }
}

// ==================== 文案常量 ====================

// 与安卓 TerracottaTexts 逐字一致
private const val TERRACOTTA_ABOUT = "Terracotta | 陶瓦联机"
private const val TERRACOTTA_ENABLE = "启用多人联机"
private const val TERRACOTTA_EXPORT_LOG = "导出联机核心日志"
private const val TERRACOTTA_EXPORT_LOG_DESC = "为分析错误提供更多信息"
private const val TERRACOTTA_TUTORIAL_HOST_BTN = "房主教程"
private const val TERRACOTTA_TUTORIAL_GUEST_BTN = "房客教程"
private const val TERRACOTTA_ABOUT_EASYTIER = "关于 EasyTier"
private const val TERRACOTTA_CONFIRM_POSITIVE = "确定"
private const val TERRACOTTA_CONFIRM_NEGATIVE = "取消"

private const val TERRACOTTA_USER_NOTICE_CONFIRM =
    "用户须知\n\n陶瓦联机是第三方开源自由软件，您在使用过程中所遇到的问题请通过相关渠道进行反馈。\n" +
        "陶瓦联机使用 P2P 技术，联机成功后房间内用户之间将直接连接，不会使用第三方服务器对您的流量进行转发。" +
        "最终联机体验和参与联机者的网络情况有较大关系。\n" +
        "在多人联机全过程中，您必须严格遵守您所在国家与地区的全部法律法规。"

private const val TERRACOTTA_TUTORIAL_HOST =
    "房主使用方法：\n\n" +
        " - 在启动器多人联机主页阅读用户须知后启用联机功能\n" +
        " - 启动游戏，在游戏内的「联机」按钮中打开联机菜单\n" +
        " - 点击「我想当房主」，扫描游戏端口\n" +
        " - 进入存档，在游戏暂停菜单中打开「对局域网开放」选项\n" +
        " - 若弹出提示要求申请 VPN 权限，请授予，否则无法正常使用\n" +
        " - 稍等片刻将自动复制邀请码，若没有自动复制，也可以前往联机菜单复制\n" +
        " - 将邀请码发送给你的伙伴\n\n" +
        "注意事项：\n\n" +
        " - 该软件支持离线账户\n" +
        " - 该软件支持与 HMCL 和 PCL CE 等支持 Scaffolding 协议的软件互联"

private const val TERRACOTTA_TUTORIAL_GUEST =
    "房客使用方法：\n\n" +
        " - 在启动器多人联机主页阅读用户须知后启用联机功能\n" +
        " - 启动游戏，在游戏内的「联机」按钮中打开联机菜单\n" +
        " - 点击「我想当房客」，在输入框内输入房主提供的邀请码，并耐心等待\n" +
        " - 若弹出提示要求申请 VPN 权限，请授予，否则无法正常使用\n" +
        " - 显示已加入房间后，在游戏主界面选择多人游戏并刷新，双击进入陶瓦联机大厅\n\n" +
        "注意事项：\n\n" +
        " - 该软件支持离线账户\n" +
        " - 该软件支持与 HMCL 和 PCL CE 等支持 Scaffolding 协议的软件互联\n" +
        " - 使用备用服务器地址加入游戏时，不支持离线账户，自行解决"
