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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.copyToClipboard
import com.verse.explorer.app.ui.openExternalUrl
import com.verse.explorer.app.ui.theme.VerseColors

/**
 * 联机页：左侧 160dp 子页导航（与设置页一致），
 * 包含陶瓦联机开关与教程、红石联机说明、本机局域网 IP。
 */
@Composable
fun VerseLanPage() {
    val service = VerseLanProvider.service
    var page by remember { mutableIntStateOf(0) }
    val pages = listOf("陶瓦联机", "红石联机", "本机局域网IP")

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
                0 -> TerracottaContent(service)
                1 -> RedStoneContent()
                else -> IpInfoContent(service)
            }
        }
    }
}

@Composable
private fun TerracottaContent(service: VerseLanService?) {
    var enabled by remember {
        mutableStateOf(service?.let { runCatching { it.isMultiplayerEnabled() }.getOrDefault(false) } ?: false)
    }
    var subView by remember { mutableStateOf("main") }

    when (subView) {
        "host" -> {
            TutorialTitle("房主教程") { subView = "main" }
            TutorialCard(HOST_TUTORIAL)
        }
        "guest" -> {
            TutorialTitle("房客教程") { subView = "main" }
            TutorialCard(GUEST_TUTORIAL)
        }
        else -> {
            Text(
                "陶瓦联机",
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = VerseColors.PcTextPrimary
            )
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
                            "关于多人联机",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = VerseColors.PcTextPrimary
                        )
                        Text(
                            "启用后可在游戏内直接创建或加入联机房间",
                            fontSize = 11.sp,
                            color = VerseColors.PcTextSecondary
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = {
                            enabled = it
                            service?.setMultiplayerEnabled(it)
                        },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = VerseColors.PcGreen,
                            checkedThumbColor = VerseColors.PcAccentText,
                            checkedBorderColor = VerseColors.PcGreen,
                            checkedIconColor = VerseColors.PcAccentText,
                            uncheckedThumbColor = VerseColors.PcTextSecondary,
                            uncheckedTrackColor = VerseColors.PcBgTertiary,
                            uncheckedBorderColor = VerseColors.PcBorder
                        )
                    )
                }
            }

            if (enabled) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { service?.shareLog() },
                    shape = RoundedCornerShape(12.dp),
                    color = VerseColors.PcBgCard
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(
                            "导出联机核心日志",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = VerseColors.PcTextPrimary
                        )
                        Text(
                            "联机失败时导出日志以便排查",
                            fontSize = 11.sp,
                            color = VerseColors.PcTextSecondary
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { subView = "host" },
                shape = RoundedCornerShape(12.dp),
                color = VerseColors.PcBgCard
            ) {
                Text(
                    "房主教程",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = VerseColors.PcTextPrimary,
                    modifier = Modifier.padding(14.dp)
                )
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { subView = "guest" },
                shape = RoundedCornerShape(12.dp),
                color = VerseColors.PcBgCard
            ) {
                Text(
                    "房客教程",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = VerseColors.PcTextPrimary,
                    modifier = Modifier.padding(14.dp)
                )
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { openExternalUrl("https://easytier.cn/") },
                shape = RoundedCornerShape(12.dp),
                color = VerseColors.PcBgCard
            ) {
                Text(
                    "关于 EasyTier",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = VerseColors.PcTextPrimary,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    }
}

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
                    "4. 好友在多人游戏中直接连接该地址。",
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
                    "点击地址可复制；确保设备与好友处于同一局域网或联机房间",
                    fontSize = 11.sp,
                    color = VerseColors.PcTextMuted
                )
            }
        }
    }
}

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
}

@Composable
private fun TutorialCard(content: String) {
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

private const val HOST_TUTORIAL =
    "1. 在联机页启用多人联机；\n" +
        "2. 进入游戏，打开存档，按暂停菜单选择「对局域网开放」；\n" +
        "3. 记下游戏提示的端口号；\n" +
        "4. 回到联机页创建房间，把房间号发给好友。"

private const val GUEST_TUTORIAL =
    "1. 在联机页启用多人联机；\n" +
        "2. 向房主索取房间号；\n" +
        "3. 进入游戏「多人游戏」→「添加服务器」，输入房主提供的地址；\n" +
        "4. 加入服务器即可一起游玩。"
