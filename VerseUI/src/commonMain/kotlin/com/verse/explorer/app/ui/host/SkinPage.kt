package com.verse.explorer.app.ui.host

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
import com.verse.explorer.app.ui.resources.RemoteImageLoader
import com.verse.explorer.app.ui.theme.VerseColors

/** 皮肤库平台能力：当前账户 UUID、是否支持换肤、导入并上传皮肤 */
interface VerseSkinService {
    fun selectedAccountUuid(): String?
    fun canChangeSkin(): Boolean
    fun pickAndUploadSkin(onResult: (Boolean, String) -> Unit)
    fun openSkinLibrary()
}

object VerseSkinProvider {
    var service: VerseSkinService? = null
}

/**
 * 皮肤库：展示当前账户皮肤渲染图，支持导入 PNG 上传到微软账户，
 * 并提供皮肤站入口。离线账户只展示提示。
 */
@Composable
fun VerseSkinPage(onBack: () -> Unit) {
    val service = VerseSkinProvider.service
    var uuid by remember { mutableStateOf<String?>(null) }
    var online by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    var loading by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf<String?>(null) }
    var uploading by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        uuid = runCatching { service?.selectedAccountUuid() }.getOrNull()
        online = service?.let { runCatching { it.canChangeSkin() }.getOrDefault(false) } ?: false
        loading = false
    }
    LaunchedEffect(uuid) {
        val id = uuid
        preview = if (id.isNullOrBlank()) {
            null
        } else {
            runCatching {
                RemoteImageLoader.get("https://crafatar.com/renders/body/$id?overlay=true&scale=6")
                    ?: RemoteImageLoader.get("https://mc-heads.net/body/$id/180")
            }.getOrNull()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "皮肤库",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = VerseColors.PcTextPrimary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "查看当前账户皮肤，或导入 PNG 更换外观",
                    fontSize = 13.sp,
                    color = VerseColors.PcTextSecondary
                )
            }
            PcButton(
                text = "返回",
                onClick = onBack,
                variant = PcButtonVariant.OUTLINE
            )
        }
        Spacer(Modifier.height(16.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = VerseColors.PcBgCard
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Surface(
                    modifier = Modifier.size(120.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = VerseColors.PcBgTertiary
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        val bitmap = preview
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap,
                                contentDescription = "当前皮肤",
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                if (loading) "加载中…" else "暂无预览",
                                fontSize = 11.sp,
                                color = VerseColors.PcTextMuted
                            )
                        }
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        "当前皮肤",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = VerseColors.PcTextPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        when {
                            !online -> "离线账户不支持更换皮肤，登录微软账户后可用"
                            uuid.isNullOrBlank() -> "登录后重新进入本页可加载皮肤预览"
                            else -> "支持导入 64×64 或 64×32 的 PNG 皮肤"
                        },
                        fontSize = 12.sp,
                        color = VerseColors.PcTextMuted
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PcButton(
                            text = if (uploading) "上传中…" else "导入皮肤 PNG",
                            onClick = {
                                if (!uploading && online && service != null) {
                                    uploading = true
                                    status = null
                                    service?.pickAndUploadSkin { ok, message ->
                                        uploading = false
                                        status = message.ifBlank {
                                            if (ok) "皮肤已更新，重新进入游戏生效" else "上传失败"
                                        }
                                    }
                                }
                            },
                            variant = PcButtonVariant.PRIMARY,
                            enabled = online && !uploading && service != null
                        )
                        PcButton(
                            text = "打开皮肤站",
                            onClick = { service?.openSkinLibrary() },
                            variant = PcButtonVariant.OUTLINE
                        )
                    }
                    status?.let {
                        Spacer(Modifier.height(10.dp))
                        Text(it, fontSize = 12.sp, color = VerseColors.PcTextSecondary)
                    }
                }
            }
        }
    }
}
