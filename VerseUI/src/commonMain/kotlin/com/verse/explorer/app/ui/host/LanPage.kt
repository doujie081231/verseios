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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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

/**
 * 联机页：左侧 160dp 子页导航。
 * 「联机隧道」基于 sculk（iroh/QUIC）P2P 隧道：房主建房得到联机码，
 * 房客输入联机码后在本地开监听端口，游戏内直接连接 127.0.0.1:25565。
 */
@Composable
fun VerseLanPage() {
    val lanService = VerseLanProvider.service
    val tunnelService = VerseTunnelProvider.service
    var page by remember { mutableIntStateOf(0) }
    val pages = listOf("联机隧道", "本机局域网IP", "使用说明")

    Row(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .width(160.dp)
                .fillMaxHeight()
                .background(VerseColors.PcBgSecondary)
                .verticalScroll(rememberScrollState())
                .padding(top = 56.dp, start = 8.dp, end = 8.dp)
        ) {
            pages.forEachIndexed { index, label ->
                val selected = page == index
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) VerseColors.PcAccent.copy(alpha = 0.1f) else Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .clickable { page = index }
                ) {
                    Text(
                        label,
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
            when (page) {
                0 -> TunnelContent(tunnelService)
                1 -> IpInfoContent(lanService)
                else -> TunnelHelpContent()
            }
        }
    }
}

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

@Composable
private fun TunnelHelpContent() {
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
        }
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { openExternalUrl("https://github.com/KercyDing/sculk") },
        shape = RoundedCornerShape(12.dp),
        color = VerseColors.PcBgCard
    ) {
        Text(
            "了解隧道内核（sculk / iroh）",
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = VerseColors.PcTextPrimary,
            modifier = Modifier.padding(14.dp)
        )
    }
}
