package com.verse.explorer.app.ui.resources

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.RoseLoader
import com.verse.explorer.app.ui.components.navButtonAvoid
import com.verse.explorer.app.ui.home.HomeVersionIcon
import com.verse.explorer.app.ui.home.HomeVersionKind
import com.verse.explorer.app.ui.home.HomeVersionUi
import com.verse.explorer.app.ui.theme.VerseColors

/** 版本详情展示模型 */
data class VersionDetailUi(
    val id: String,
    val typeLabel: String,
    val kind: HomeVersionKind,
    val releaseDate: String,
    val mainClass: String,
    val inheritsFrom: String?,
    val javaVersion: String?,
    val librariesCount: Int,
    val clientSizeText: String,
    val assetIndexId: String?
)

/** 版本详情页：返回按钮 + 版本信息列表 + 安装提示 */
@Composable
fun VersionDetailPage(
    detail: VersionDetailUi?,
    loading: Boolean,
    error: String?,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    installHint: String? = null,
    installLabel: String = "安装此版本",
    onInstall: (() -> Unit)? = null
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navButtonAvoid()
                .padding(start = 4.dp, top = 6.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = VerseColors.PcTextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = "版本详情",
                color = VerseColors.PcTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        when {
            loading && detail == null -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    RoseLoader(
                        modifier = Modifier.size(32.dp),
                        size = 32.dp,
                        color = VerseColors.PcAccent
                    )
                }
            }
            error != null && detail == null -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Outlined.CloudOff, null, Modifier.size(40.dp), VerseColors.PcTextMuted)
                        Text(error, fontSize = 13.sp, color = VerseColors.PcTextMuted)
                        OutlinedButton(
                            onClick = onRetry,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = VerseColors.PcAccent)
                        ) {
                            Icon(Icons.Outlined.Refresh, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("重试", fontSize = 13.sp)
                        }
                    }
                }
            }
            detail != null -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 16.dp)
                ) {
                    item {
                        VersionHeader(detail)
                    }
                    item {
                        Spacer(Modifier.height(10.dp))
                        InfoCard(detail)
                    }
                    if (installHint != null) {
                        item {
                            Spacer(Modifier.height(10.dp))
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                color = VerseColors.PcBgTertiary,
                                border = BorderStroke(1.dp, VerseColors.PcBorder)
                            ) {
                                Text(
                                    text = installHint,
                                    color = VerseColors.PcTextMuted,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                    if (onInstall != null) {
                        item {
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = onInstall,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = VerseColors.PcAccent,
                                    contentColor = VerseColors.PcAccentText
                                )
                            ) {
                                Text(installLabel, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VersionHeader(detail: VersionDetailUi) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = VerseColors.PcBgCard,
        border = BorderStroke(1.dp, VerseColors.PcBorder)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HomeVersionIcon(
                version = HomeVersionUi(
                    id = detail.id,
                    displayName = detail.id,
                    kind = detail.kind
                ),
                size = 56.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = detail.id,
                    color = VerseColors.PcTextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(3.dp),
                        color = VerseColors.PcAccent.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = detail.typeLabel,
                            fontSize = 9.sp,
                            color = VerseColors.PcAccent,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = detail.releaseDate,
                        color = VerseColors.PcTextMuted,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoCard(detail: VersionDetailUi) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = VerseColors.PcBgCard,
        border = BorderStroke(1.dp, VerseColors.PcBorder)
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            InfoRow("Java 版本", detail.javaVersion ?: "未知")
            InfoRow("主类", detail.mainClass.ifBlank { "未知" })
            InfoRow("依赖库", "${detail.librariesCount} 个")
            InfoRow("客户端", detail.clientSizeText)
            InfoRow("资源索引", detail.assetIndexId ?: "未知")
            if (detail.inheritsFrom != null) {
                InfoRow("继承版本", detail.inheritsFrom)
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = VerseColors.PcTextMuted,
            fontSize = 11.sp,
            modifier = Modifier.width(88.dp)
        )
        Text(
            text = value,
            color = VerseColors.PcTextSecondary,
            fontSize = 12.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}
