package com.verse.explorer.app.ui.host

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
import com.verse.explorer.app.ui.components.VerseProgressBar
import com.verse.explorer.app.ui.resources.RemoteImageLoader
import com.verse.explorer.app.ui.theme.VerseColors

/**
 * 资源下载 / 安装弹窗：与 Android 下载弹窗一致的淡入 + 缩放 + 上滑动画，
 * 进度条走全局 [VerseProgressBar]（跟随用户的进度条样式设置）。
 *
 * progress 为 null 表示总量未知，使用不确定进度动画。
 */
@Composable
fun DownloadPopup(
    visible: Boolean,
    title: String,
    stateLabel: String,
    iconUrl: String? = null,
    progress: Float? = null,
    status: String? = null,
    error: String? = null,
    done: Boolean = false,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) + scaleIn(tween(220), initialScale = 0.92f) +
            slideInVertically(tween(220)) { it / 12 },
        exit = fadeOut(tween(140)) + scaleOut(tween(160), targetScale = 0.94f) +
            slideOutVertically(tween(160)) { it / 12 }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(VerseColors.PcBgPrimary.copy(alpha = 0.55f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (done || error != null) onDismiss()
                },
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .width(340.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(VerseColors.PcBgCard)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(VerseColors.PcBgTertiary),
                        contentAlignment = Alignment.Center
                    ) {
                        val icon = rememberRemoteIcon(iconUrl)
                        if (icon != null) {
                            Image(
                                bitmap = icon,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                Icons.Outlined.CloudDownload,
                                contentDescription = null,
                                tint = VerseColors.PcTextMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = VerseColors.PcTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            stateLabel,
                            fontSize = 11.sp,
                            color = when {
                                error != null -> VerseColors.PcRed
                                done -> VerseColors.PcGreen
                                else -> VerseColors.PcTextMuted
                            }
                        )
                    }
                    if (done) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = VerseColors.PcGreen,
                            modifier = Modifier.size(20.dp)
                        )
                    } else if (error != null) {
                        Icon(
                            Icons.Filled.Error,
                            contentDescription = null,
                            tint = VerseColors.PcRed,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                if (error == null && !done) {
                    val animated by animateFloatAsState(
                        targetValue = progress ?: 0f,
                        animationSpec = tween(300, easing = FastOutSlowInEasing),
                        label = "downloadPopupProgress"
                    )
                    VerseProgressBar(
                        progress = if (progress == null) null else animated,
                        modifier = Modifier.fillMaxWidth(),
                        height = 8.dp,
                        color = VerseColors.PcAccent,
                        trackColor = VerseColors.PcBgActive
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (progress != null && progress >= 0f) {
                            Text(
                                "${(animated * 100).toInt()}%",
                                fontSize = 11.sp,
                                color = VerseColors.PcTextSecondary
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        status?.takeIf { it.isNotBlank() }?.let {
                            Text(
                                it,
                                fontSize = 10.sp,
                                color = VerseColors.PcTextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (error != null) {
                    Text(
                        error,
                        fontSize = 12.sp,
                        color = VerseColors.PcRed,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (status != null && status.isNotBlank() && (done || progress == null)) {
                    Text(
                        status,
                        fontSize = 11.sp,
                        color = VerseColors.PcTextSecondary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (done || error != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        PcButton(
                            text = if (error != null) "关闭" else "完成",
                            onClick = onDismiss,
                            variant = if (error != null) PcButtonVariant.OUTLINE
                            else PcButtonVariant.PRIMARY
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberRemoteIcon(url: String?): ImageBitmap? {
    var icon by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) {
        icon = if (url.isNullOrBlank()) {
            null
        } else {
            runCatching { RemoteImageLoader.get(url) }.getOrNull()
        }
    }
    return icon
}
