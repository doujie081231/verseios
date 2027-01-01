package com.verse.explorer.app.ui.host

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
import com.verse.explorer.app.ui.theme.VerseColors
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** 下方安装流程卡片的数据快照（由 iOS 引擎状态映射而来） */
data class VerseInstallUiState(
    /** preparing / version / client / libraries / assets / files / done / failed */
    val stage: String = "preparing",
    val progress: Float = 0f,
    val downloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val speed: Long = 0L,
    val currentFile: String = "",
    val error: String? = null,
    val done: Boolean = false
)

private val StageOrange = Color(0xFFF59E0B)
private val StageGreen = Color(0xFF22C55E)
private val CheckGreen = Color(0xFF22C55E)
private val DoneTextGreen = Color(0xFF11AA66)
private val ConnectorGray = Color(0xFF9CA3AF)
private const val DOTS = 5

private data class StageUi(val key: String, val label: String, val color: Color)

private val installStages = listOf(
    StageUi("preparing", "准备安装", StageOrange),
    StageUi("version", "下载版本信息", StageGreen),
    StageUi("client", "下载游戏客户端", StageOrange),
    StageUi("libraries", "下载依赖库", StageGreen),
    StageUi("assets", "下载资源文件", StageOrange)
)

/** 各阶段在总进度中的区间（与 iOS 引擎的阶段推进近似对齐） */
private fun stageRange(key: String): Pair<Float, Float> = when (key) {
    "preparing" -> 0f to 0.02f
    "version" -> 0.02f to 0.08f
    "client" -> 0.08f to 0.22f
    "libraries" -> 0.22f to 0.7f
    "assets" -> 0.7f to 0.98f
    else -> 0f to 1f
}

private fun localStageProgress(state: VerseInstallUiState): Float {
    val (lo, hi) = stageRange(activeStageKey(state))
    if (hi <= lo) return state.progress.coerceIn(0f, 1f)
    return ((state.progress - lo) / (hi - lo)).coerceIn(0f, 1f)
}

private fun activeStageKey(state: VerseInstallUiState): String = when (state.stage) {
    "files", "downloading" -> "libraries"
    "done" -> "assets"
    "failed" -> "libraries"
    else -> state.stage
}

private fun activeStageIndex(state: VerseInstallUiState): Int {
    if (state.done) return installStages.lastIndex
    val idx = installStages.indexOfFirst { it.key == activeStageKey(state) }
    return if (idx >= 0) idx else 0
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> oneDecimal(bytes / (1024.0 * 1024 * 1024)) + " GB"
    bytes >= 1024L * 1024 -> oneDecimal(bytes / (1024.0 * 1024)) + " MB"
    bytes >= 1024L -> (bytes / 1024).toString() + " KB"
    else -> "$bytes B"
}

private fun oneDecimal(value: Double): String {
    val rounded = (value * 10).roundToInt() / 10.0
    return if (rounded == rounded.toLong().toDouble()) rounded.toLong().toString() else rounded.toString()
}

/**
 * 版本安装流程卡片（等价迁移自 Android 的 InstallFlowCard）：
 * 阶段逐步出现、3×3 像素方块呼吸、完成勾交叉淡入、连接点流动、波浪进度条、
 * 当前文件与下载速度、总进度，以及取消 / 重试 / 关闭操作。
 */
@Composable
fun VerseInstallFlowCard(
    state: VerseInstallUiState,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    /** 右上角「最小化下载」：安装进行中才显示；null（默认）表示该平台没有下载小窗 */
    onMinimize: (() -> Unit)? = null
) {
    val failed = state.stage == "failed" || state.error != null
    val allDone = state.done
    val activeIndex = activeStageIndex(state)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VerseColors.PcBgPrimary.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = VerseColors.PcBgCard,
            modifier = Modifier
                .width(360.dp)
                .heightIn(max = 520.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = when {
                            failed -> "安装失败"
                            allDone -> "安装完成"
                            else -> "正在安装"
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = when {
                            failed -> VerseColors.PcRed
                            allDone -> DoneTextGreen
                            else -> VerseColors.PcTextMuted
                        },
                        modifier = Modifier.weight(1f)
                    )
                    // 最小化下载：与安卓原版一致，只在安装进行中显示
                    if (!failed && !allDone && onMinimize != null) {
                        IconButton(onClick = onMinimize, modifier = Modifier.size(24.dp)) {
                            Icon(
                                Icons.Filled.KeyboardArrowDown,
                                contentDescription = "最小化下载",
                                tint = VerseColors.PcTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    for (i in 0..activeIndex) {
                        val stage = installStages[i]
                        val done = allDone || i < activeIndex
                        val active = !failed && !allDone && i == activeIndex
                        InstallStageRow(
                            label = stage.label,
                            color = stage.color,
                            done = done,
                            active = active,
                            localProgress = if (active) localStageProgress(state) else 0f,
                            subText = if (active) state.currentFile else "",
                            showDots = active && i < installStages.lastIndex,
                            speed = state.speed,
                            downloaded = state.downloaded,
                            totalBytes = state.totalBytes
                        )
                        if (i < activeIndex && i < installStages.lastIndex) {
                            Spacer(Modifier.height(6.dp))
                        }
                    }

                    if (failed) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = state.error ?: "安装失败，请检查网络后重试",
                            fontSize = 12.sp,
                            color = VerseColors.PcRed,
                            maxLines = 3
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "总进度",
                        fontSize = 11.sp,
                        color = VerseColors.PcTextMuted,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    WaveProgressBar(
                        progress = state.progress,
                        color = VerseColors.PcAccent,
                        modifier = Modifier.weight(1f).height(8.dp)
                    )
                    Text(
                        " ${(state.progress.coerceIn(0f, 1f) * 100).toInt()}%",
                        fontSize = 11.sp,
                        color = VerseColors.PcAccent,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (failed) {
                        TextButton(onClick = onRetry) {
                            Text("重试下载", color = VerseColors.PcAccent, fontSize = 13.sp)
                        }
                    }
                    if (!allDone) {
                        TextButton(onClick = if (failed) onDismiss else onCancel) {
                            Text(
                                if (failed) "关闭" else "取消下载",
                                color = VerseColors.PcRed,
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        PcButton(
                            text = "完成",
                            onClick = onDismiss,
                            variant = PcButtonVariant.PRIMARY
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InstallStageRow(
    label: String,
    color: Color,
    done: Boolean,
    active: Boolean,
    localProgress: Float,
    subText: String,
    showDots: Boolean,
    speed: Long,
    downloaded: Long,
    totalBytes: Long
) {
    val textColor by animateColorAsState(
        targetValue = when {
            done -> DoneTextGreen
            active -> VerseColors.PcTextPrimary
            else -> VerseColors.PcTextSecondary
        },
        animationSpec = tween(durationMillis = if (done) 600 else 350, delayMillis = if (done) 500 else 0),
        label = "installStageTextColor"
    )
    val textAlpha by animateFloatAsState(
        targetValue = if (active || done) 1f else 0f,
        animationSpec = tween(400),
        label = "installStageTextAlpha"
    )

    val cubeAlpha = remember { Animatable(1f) }
    val checkAlpha = remember { Animatable(0f) }
    LaunchedEffect(done) {
        if (done) {
            checkAlpha.animateTo(0f, tween(1))
            cubeAlpha.animateTo(0f, tween(340, easing = EaseInOut))
            checkAlpha.animateTo(1f, tween(300, delayMillis = 160, easing = EaseInOut))
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                if (cubeAlpha.value > 0.01f) {
                    PixelCubeLoading(
                        color = color,
                        modifier = Modifier.graphicsLayer {
                            alpha = cubeAlpha.value
                            scaleX = 0.55f + 0.45f * cubeAlpha.value
                            scaleY = 0.55f + 0.45f * cubeAlpha.value
                        }
                    )
                }
                if (checkAlpha.value > 0.01f) {
                    DoneIcon(alpha = checkAlpha.value)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    fontSize = 15.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium,
                    color = textColor,
                    maxLines = 1,
                    modifier = Modifier.alpha(textAlpha)
                )
                if (active) {
                    Spacer(Modifier.height(6.dp))
                    WaveProgressBar(
                        progress = localProgress,
                        color = color,
                        modifier = Modifier.fillMaxWidth().height(5.dp)
                    )
                    if (subText.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = subText,
                            fontSize = 10.sp,
                            color = VerseColors.PcTextMuted,
                            maxLines = 1
                        )
                    }
                    if (downloaded > 0 || speed > 0) {
                        Spacer(Modifier.height(3.dp))
                        val sizePart = "已下载 ${formatBytes(downloaded)}" +
                            if (totalBytes > 0) " / ${formatBytes(totalBytes)}" else ""
                        val speedPart = if (speed > 0) " · ${formatBytes(speed)}/s" else ""
                        Text(
                            text = sizePart + speedPart,
                            fontSize = 10.sp,
                            color = VerseColors.PcTextMuted,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        if (showDots) {
            Spacer(Modifier.height(6.dp))
            ConnectorDots(modifier = Modifier.padding(start = 14.dp))
        }
    }
}

@Composable
private fun PixelCubeLoading(color: Color, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "installCubeBreath")
    val phase = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
        label = "installCubePhase"
    )
    val p = phase.value
    Box(modifier = modifier.size(16.dp), contentAlignment = Alignment.Center) {
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            repeat(3) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                    repeat(3) { col ->
                        val idx = row * 3 + col
                        val angle = (p + idx * 42f) * (PI.toFloat() / 180f)
                        val alpha = 0.32f + 0.68f * ((sin(angle) + 1f) / 2f)
                        Box(
                            Modifier
                                .size(4.dp)
                                .clip(RoundedCornerShape(1.dp))
                                .background(color.copy(alpha = alpha))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DoneIcon(alpha: Float) {
    Canvas(modifier = Modifier.size(16.dp).graphicsLayer { this.alpha = alpha }) {
        val stroke = 2.2.dp.toPx()
        val path = Path().apply {
            moveTo(size.width * 0.12f, size.height * 0.55f)
            lineTo(size.width * 0.40f, size.height * 0.80f)
            lineTo(size.width * 0.90f, size.height * 0.16f)
        }
        drawPath(path = path, color = CheckGreen, style = Stroke(width = stroke, cap = StrokeCap.Round))
    }
}

@Composable
private fun ConnectorDots(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "installDotsFlow")
    val phase = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
        label = "installDotsPhase"
    )
    val p = phase.value
    val drift = (sin((p * 2f) * (PI.toFloat() / 180f)) + 1f) / 2f * 1.5f
    Canvas(modifier = modifier.size(width = 6.dp, height = 46.dp)) {
        val dotR = 1.5.dp.toPx()
        val spacing = (size.height - dotR * 2) / DOTS
        repeat(DOTS) { i ->
            val a = 0.18f + 0.82f * ((sin((p + i * 30f) * (PI.toFloat() / 180f)) + 1f) / 2f)
            val y = dotR + i * spacing + drift * ((i % 3) + 1) * 0.6f
            drawCircle(
                color = ConnectorGray.copy(alpha = a),
                radius = dotR,
                center = androidx.compose.ui.geometry.Offset(size.width / 2f, y)
            )
        }
    }
}

@Composable
private fun WaveProgressBar(progress: Float, color: Color, modifier: Modifier = Modifier) {
    val phase = rememberInfiniteTransition(label = "installWavePhase").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Restart),
        label = "installWave"
    )
    Canvas(modifier = modifier.clip(RoundedCornerShape(999.dp))) {
        val w = size.width
        val h = size.height
        val filled = progress.coerceIn(0f, 1f) * w
        val t = phase.value
        if (filled > 0f) {
            val points = 40
            val waveH = h * 0.9f
            val thickness = 1.4.dp.toPx()
            for (i in 0 until points) {
                val x = i * filled / points
                val y = h / 2 +
                    sin((x / 6f) + t * 0.12f) * waveH * 0.35f +
                    sin((x / 3f) + t * 0.2f) * waveH * 0.18f
                drawLine(
                    color = color,
                    start = androidx.compose.ui.geometry.Offset(x, y),
                    end = androidx.compose.ui.geometry.Offset(x, y + thickness * 2),
                    strokeWidth = thickness,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}
