package com.verse.explorer.app.ui.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.RoseLoader
import com.verse.explorer.app.ui.components.VerseProgressBar
import com.verse.explorer.app.ui.theme.VerseColors

/**
 * 引擎安装 / 启动进度遮罩。
 *
 * 只在原生引擎（Amethyst）执行安装或等待 JIT 时覆盖在启动器页面上；
 * 游戏启动后由原生 Surface 接管窗口，本遮罩随 Compose 一起退出。
 * 进度条与下载弹窗共用 [VerseProgressBar]（跟随用户的进度条样式设置）。
 */
@Composable
fun EngineLaunchOverlay(
    state: String,
    message: String?,
    progress: Float
) {
    val title = when (state) {
        "preparing" -> "正在准备游戏文件"
        "downloading" -> "正在下载游戏文件"
        "installed" -> "安装完成"
        "error" -> "安装失败"
        "launching" -> "正在启动游戏"
        "waiting_jit" -> "等待 JIT 启用"
        else -> "正在启动游戏"
    }
    val fraction = progress.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = fraction,
        animationSpec = tween(320, easing = FastOutSlowInEasing),
        label = "engineProgress"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(340.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(VerseColors.PcBgCard)
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (state != "installed" && state != "error") {
                RoseLoader(size = 34.dp)
                Spacer(Modifier.height(12.dp))
            }
            Text(
                text = title,
                color = VerseColors.PcTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(12.dp))
            if (state != "waiting_jit" && state != "error") {
                VerseProgressBar(
                    progress = animated,
                    modifier = Modifier.fillMaxWidth(),
                    height = 8.dp,
                    color = VerseColors.PcAccent,
                    trackColor = VerseColors.PcBgActive
                )
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "${(animated * 100).toInt()}%",
                        color = VerseColors.PcTextSecondary,
                        fontSize = 11.sp
                    )
                    Spacer(Modifier.weight(1f))
                    message?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            text = it,
                            color = VerseColors.PcTextMuted,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else if (state == "error") {
                message?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = it,
                        color = VerseColors.PcRed,
                        fontSize = 11.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                message?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = it,
                        color = VerseColors.PcTextMuted,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "请在弹出的工具中为 Verse 开启 JIT，完成后会自动继续",
                    color = VerseColors.PcTextMuted,
                    fontSize = 10.sp
                )
            }
        }
    }
}
