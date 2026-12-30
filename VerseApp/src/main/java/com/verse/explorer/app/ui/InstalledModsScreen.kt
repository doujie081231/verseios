package com.verse.explorer.app.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.tungsten.fclcore.game.DefaultGameRepository
import com.tungsten.fclcore.mod.ModLoaderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile

/**
 * 模组页的平台支撑（页面本身已收编到共享层 `VerseUI` 的 `InstalledModsPage`）：
 * - [VerseRunGameRepository]：把 FCL 的仓库运行目录固定成 Verse 的版本隔离语义
 * - [ModIconBox]：从模组包里解出图标位图（共享层不做位图解码，作图标插槽）
 * - [loaderLabel]：加载器枚举 → 展示名
 *
 * 模组扫描、解析、冲突与更新检查都在 `host/AndroidHostServices.kt` 的服务里完成。
 */

/**
 * 运行目录按 Verse 版本隔离语义（usesGlobal || isolateGameDir → versions/<id>/）固定，
 * 不随版本 json 内的目录类型配置漂移。
 */
internal class VerseRunGameRepository(base: File, private val runDir: File) :
    DefaultGameRepository(base) {
    override fun getRunDirectory(id: String): File = runDir
}

/** 模组图标：优先读取模组包内 logoPath 指向的位图，未加载/失败时显示灰色底图 */
@Composable
internal fun ModIconBox(modFile: java.nio.file.Path, logoPath: String?) {
    var bitmap by remember(modFile.toString(), logoPath) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(modFile, logoPath) {
        if (!logoPath.isNullOrBlank()) {
            bitmap = withContext(Dispatchers.IO) { readModIcon(modFile, logoPath) }
        }
    }
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(com.verse.explorer.app.ui.theme.VerseColors.PcBgTertiary),
        contentAlignment = Alignment.Center
    ) {
        bitmap?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                modifier = Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)),
                contentScale = ContentScale.Crop
            )
        }
    }
}

/** 从模组压缩包内按元数据声明的路径解出图标位图（仅读，不解压整个包） */
private fun readModIcon(modFile: java.nio.file.Path, logoPath: String): ImageBitmap? {
    return runCatching {
        val cleanPath = logoPath.trim().removePrefix("/")
        if (cleanPath.isBlank()) return@runCatching null
        ZipFile(modFile.toFile()).use { zip ->
            val entry = zip.getEntry(cleanPath)
                ?: zip.entries().asSequence().firstOrNull {
                    it.name.equals(cleanPath, ignoreCase = true) || it.name.endsWith("/$cleanPath")
                }
                ?: return@runCatching null
            zip.getInputStream(entry).use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
        }
    }.getOrNull()
}

// 整合包内元数据缺失的 mod（无 fabric.mod.json/mods.toml 等）会让 FCL 的
// LocalModFile 字段（Java 平台类型）返回 null，加载器/版本/作者一律按可空处理
internal fun loaderLabel(type: ModLoaderType?): String = when (type) {
    ModLoaderType.FORGE -> "Forge"
    ModLoaderType.NEO_FORGED -> "NeoForge"
    ModLoaderType.FABRIC -> "Fabric"
    ModLoaderType.QUILT -> "Quilt"
    ModLoaderType.LITE_LOADER -> "LiteLoader"
    ModLoaderType.PACK -> "数据包"
    ModLoaderType.CLEANROOM -> "Cleanroom"
    ModLoaderType.UNKNOWN -> "未知"
    null -> "未知"
}
