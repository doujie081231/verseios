package com.verse.explorer.app.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.data.MousePointerSetting
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
import com.verse.explorer.app.ui.components.PcCard
import com.verse.explorer.app.ui.theme.VerseColors

/**
 * 设置页「控制设置」里的鼠标指针外形卡（平台插槽）。
 *
 * 指针图像是位图资源、需要系统选择器，所以留在安卓壳里；共享页只负责把它插到
 * 「控制设置」子页的对应位置。
 */
@Composable
fun AndroidMousePointerSection() {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var importShape by remember { mutableStateOf<MousePointerSetting.Shape?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val shape = importShape
        importShape = null
        if (uri == null || shape == null) return@rememberLauncherForActivityResult
        val ok = MousePointerSetting.importImage(context, shape, uri)
        Toast.makeText(
            context,
            if (ok) "指针图片已导入" else "指针图片导入失败",
            Toast.LENGTH_SHORT
        ).show()
        if (ok) refresh++
    }

    MousePointerCard(
        refreshed = refresh,
        onClickImport = { shape ->
            importShape = shape
            picker.launch("image/*")
        }
    )
}

/**
 * 设置页「关于」子页的平台扩展内容：致谢 / 开源许可 / 安装包校验（`AboutContent`）
 * 加上安卓独有的「动效实验室」入口。这些依赖平台图片资源与独立 Activity。
 */
@Composable
fun AndroidAboutExtras() {
    val context = LocalContext.current
    AboutContent()

    Spacer(Modifier.height(16.dp))
    PcCard(title = "动效实验室") {
        Column {
            Text(
                text = "查看已接入的 UI 动效组件（骨架屏、模糊、彩带、拖拽排序、共享元素转场、Lottie）",
                fontSize = 11.sp,
                color = VerseColors.PcTextMuted
            )
            Spacer(Modifier.height(10.dp))
            PcButton(
                text = "打开动效实验室",
                onClick = { com.verse.explorer.app.ui.lab.EffectsLabActivity.start(context) },
                variant = PcButtonVariant.OUTLINE,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
    Spacer(Modifier.height(8.dp))
}
