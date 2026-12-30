package com.verse.explorer.app.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.verse.explorer.app.ui.theme.VerseColors

/**
 * 存档图标：读取存档目录里的 icon.png（level.dat 里没有图标时回落到文件夹图标）。
 *
 * 存档页已收编到共享层（`VerseUI` 的 `WorldsPage`），共享层不做位图解码，
 * 所以这里以「图标插槽」的形式保留原生的解码实现。
 */
@Composable
internal fun WorldIcon(iconPath: String?) {
    val bitmap = remember(iconPath) {
        iconPath?.let { path ->
            runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
        }
    }
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(bitmap = bitmap, contentDescription = null, modifier = Modifier.size(38.dp))
        } else {
            Icon(
                modifier = Modifier.size(22.dp),
                imageVector = Icons.Outlined.Folder,
                contentDescription = null,
                tint = VerseColors.PcTextMuted
            )
        }
    }
}
