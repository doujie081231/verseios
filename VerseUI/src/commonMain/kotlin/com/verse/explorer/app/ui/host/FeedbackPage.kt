package com.verse.explorer.app.ui.host

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.PageHeader
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
import com.verse.explorer.app.ui.components.PcCard
import com.verse.explorer.app.ui.components.RoseLoader
import com.verse.explorer.app.ui.theme.VerseColors
import kotlinx.coroutines.launch

/** 自动收集的一条日志（只暴露名称/大小，提交时由平台层重新读取） */
data class VerseFeedbackLog(val name: String, val size: Long)

/** 问题反馈平台能力：环境信息 / 验证码 / 日志采集 / 截图选择 / 提交 */
interface VerseFeedbackService {
    fun envRows(): List<Pair<String, String>>
    suspend fun fetchCaptcha(): Pair<String, String>
    suspend fun fetchSignKey(): String
    suspend fun collectLogs(category: String): List<VerseFeedbackLog>
    fun pickMedia(onPicked: (List<Pair<String, ByteArray>>) -> Unit)
    suspend fun submit(
        captchaId: String,
        captchaInput: String,
        category: String,
        categoryLabel: String,
        title: String,
        description: String,
        contact: String,
        env: String,
        logs: List<VerseFeedbackLog>,
        media: List<Pair<String, ByteArray>>
    ): String?
    fun openSite()
}

object VerseFeedbackProvider {
    var service: VerseFeedbackService? = null
}

private data class FeedbackType(val id: String, val title: String, val desc: String, val icon: ImageVector)
private data class FeedbackCategory(val id: String, val title: String, val desc: String, val icon: ImageVector)

/**
 * 问题反馈页（与 Android 同一套表单与提交流程）：
 * 反馈类型 / 问题分类 / 标题与描述 / 联系方式 / 自动日志 / 截图 / 环境信息 / 验证码 / 提交。
 */
@Composable
fun VerseFeedbackPage() {
    val service = VerseFeedbackProvider.service
    val scope = rememberCoroutineScope()

    val types = listOf(
        FeedbackType("bug", "问题反馈", "崩溃、报错、功能异常", Icons.Filled.BugReport),
        FeedbackType("feature", "功能建议", "希望增加或改进的功能", Icons.Filled.Lightbulb),
        FeedbackType("other", "其他", "使用体验、咨询等", Icons.Filled.Chat)
    )
    val categories = listOf(
        FeedbackCategory("launch", "启动问题", "启动失败、崩溃、闪退", Icons.Filled.PlayArrow),
        FeedbackCategory("download", "下载问题", "资源下载慢、卡住、校验失败", Icons.Filled.Download),
        FeedbackCategory("other", "其他", "功能建议、体验优化等", Icons.Filled.Info)
    )

    var selectedType by remember { mutableStateOf("bug") }
    var selectedCategory by remember { mutableStateOf("launch") }
    var title by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var includeEnv by remember { mutableStateOf(true) }
    var submitting by remember { mutableStateOf(false) }
    var submitError by remember { mutableStateOf<String?>(null) }

    var captchaId by remember { mutableStateOf("") }
    var captchaSvg by remember { mutableStateOf("") }
    var captchaInput by remember { mutableStateOf("") }
    var signKey by remember { mutableStateOf("") }
    var captchaLoading by remember { mutableStateOf(true) }

    var logs by remember { mutableStateOf<List<VerseFeedbackLog>>(emptyList()) }
    var logsLoading by remember { mutableStateOf(false) }
    var media by remember { mutableStateOf<List<Pair<String, ByteArray>>>(emptyList()) }

    fun refreshCaptcha() {
        val svc = service ?: return
        captchaLoading = true
        scope.launch {
            runCatching { svc.fetchCaptcha() }
                .onSuccess {
                    captchaId = it.first
                    captchaSvg = it.second
                    captchaInput = ""
                }
                .onFailure {
                    captchaId = ""
                    captchaSvg = ""
                }
            captchaLoading = false
            if (signKey.isBlank()) {
                runCatching { svc.fetchSignKey() }.onSuccess { signKey = it }
            }
        }
    }

    fun scanLogs() {
        val svc = service ?: return
        logsLoading = true
        logs = emptyList()
        scope.launch {
            logs = runCatching { svc.collectLogs(selectedCategory) }.getOrDefault(emptyList())
            logsLoading = false
        }
    }

    LaunchedEffect(Unit) {
        refreshCaptcha()
        scanLogs()
    }

    val envRows = remember { runCatching { service?.envRows() }.getOrNull().orEmpty() }

    fun resetForm() {
        title = ""
        detail = ""
        contact = ""
        media = emptyList()
        captchaInput = ""
        submitError = null
        refreshCaptcha()
        scanLogs()
    }

    fun submit() {
        val svc = service ?: return
        if (submitting) return
        if (title.trim().length < 4) {
            submitError = "标题太短，请至少填写 4 个字"
            return
        }
        if (detail.trim().length < 10) {
            submitError = "描述太短，请至少填写 10 个字"
            return
        }
        if (captchaInput.trim().isBlank()) {
            submitError = "请完成人机验证"
            return
        }
        if (captchaId.isBlank() || signKey.isBlank()) {
            submitError = "验证码与签名信息尚未就绪，请稍后重试"
            refreshCaptcha()
            return
        }
        val categoryLabel = when (selectedCategory) {
            "launch" -> "启动问题"
            "download" -> "下载问题"
            else -> "其他"
        }
        val envText = if (includeEnv) envRows.joinToString("；") { (k, v) -> "$k：$v" } else ""
        submitting = true
        submitError = null
        scope.launch {
            val result = runCatching {
                svc.submit(
                    captchaId = captchaId,
                    captchaInput = captchaInput.trim(),
                    category = selectedCategory,
                    categoryLabel = categoryLabel,
                    title = title.trim(),
                    description = detail.trim(),
                    contact = contact.trim(),
                    env = envText,
                    logs = logs,
                    media = media
                )
            }.getOrElse { "提交失败：${it.message}" }
            submitting = false
            if (result == null) {
                resetForm()
                submitError = "反馈已提交，感谢你的反馈！"
            } else {
                submitError = result
                if (result.contains("验证码")) refreshCaptcha()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
            .padding(top = 16.dp, bottom = 12.dp)
    ) {
        PageHeader(title = "问题反馈") {
            PcButton(
                text = "访问官网",
                onClick = { service?.openSite() },
                variant = PcButtonVariant.SECONDARY,
                icon = Icons.Filled.OpenInNew
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                PcCard(title = "反馈类型") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        types.forEach { type ->
                            val active = selectedType == type.id
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (active) VerseColors.PcAccent.copy(alpha = 0.1f) else VerseColors.PcBgTertiary,
                                border = BorderStroke(1.dp, if (active) VerseColors.PcAccent else VerseColors.PcBorder),
                                modifier = Modifier.weight(1f).clickable { selectedType = type.id }
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        type.icon, null,
                                        tint = if (active) VerseColors.PcAccent else VerseColors.PcTextSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        type.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                        color = if (active) VerseColors.PcAccent else VerseColors.PcTextPrimary
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(type.desc, fontSize = 10.sp, color = VerseColors.PcTextMuted, maxLines = 2)
                                }
                            }
                        }
                    }
                }
            }

            item {
                PcCard(title = "问题分类") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            categories.forEach { cat ->
                                val active = selectedCategory == cat.id
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (active) VerseColors.PcAccent.copy(alpha = 0.1f) else VerseColors.PcBgTertiary,
                                    border = BorderStroke(1.dp, if (active) VerseColors.PcAccent else VerseColors.PcBorder),
                                    modifier = Modifier.weight(1f).clickable {
                                        selectedCategory = cat.id
                                        scanLogs()
                                    }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            cat.icon, null,
                                            tint = if (active) VerseColors.PcAccent else VerseColors.PcTextSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            cat.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                            color = if (active) VerseColors.PcAccent else VerseColors.PcTextPrimary
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            cat.desc, fontSize = 10.sp, color = VerseColors.PcTextMuted,
                                            maxLines = 2, textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            "选择分类后将自动附带对应日志，请先复现问题再上传",
                            fontSize = 11.sp, color = VerseColors.PcTextMuted
                        )
                    }
                }
            }

            item {
                PcCard(title = "反馈内容") {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("标题 *", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = VerseColors.PcTextSecondary)
                        OutlinedTextField(
                            value = title,
                            onValueChange = { if (it.length <= 50) title = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("一句话概括你遇到的问题", fontSize = 13.sp, color = VerseColors.PcTextMuted) },
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp)
                        )
                        Text("详细描述 *", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = VerseColors.PcTextSecondary)
                        OutlinedTextField(
                            value = detail,
                            onValueChange = { if (it.length <= 2000) detail = it },
                            modifier = Modifier.fillMaxWidth().height(112.dp),
                            placeholder = {
                                Text(
                                    "请描述复现步骤、期望结果与实际结果，越具体越容易定位",
                                    fontSize = 13.sp, color = VerseColors.PcTextMuted
                                )
                            },
                            shape = RoundedCornerShape(8.dp)
                        )
                        Text(
                            "${detail.length} / 2000",
                            fontSize = 11.sp, color = VerseColors.PcTextMuted,
                            modifier = Modifier.align(Alignment.End)
                        )
                        Text("联系方式（选填）", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = VerseColors.PcTextSecondary)
                        OutlinedTextField(
                            value = contact,
                            onValueChange = { if (it.length <= 80) contact = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("邮箱 / QQ，便于我们回复你", fontSize = 13.sp, color = VerseColors.PcTextMuted) },
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp)
                        )
                        Text("不填也能提交，但可能无法收到处理结果", fontSize = 11.sp, color = VerseColors.PcTextMuted)
                    }
                }
            }

            item {
                PcCard(title = "日志附件") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        when {
                            selectedCategory == "other" -> Text(
                                "「其他」分类无需收集日志，可直接补充截图或描述",
                                fontSize = 12.sp, color = VerseColors.PcTextMuted
                            )
                            logsLoading -> Text("正在扫描日志...", fontSize = 12.sp, color = VerseColors.PcAccent)
                            logs.isEmpty() -> Text(
                                if (selectedCategory == "launch") "未找到启动日志（可能尚未复现过启动问题）"
                                else "未找到下载日志（可能尚未复现过下载问题）",
                                fontSize = 12.sp, color = VerseColors.PcTextMuted
                            )
                            else -> {
                                logs.take(8).forEach { log ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(VerseColors.PcBgTertiary)
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Filled.Description, null,
                                            tint = VerseColors.PcAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            log.name,
                                            fontSize = 12.sp, color = VerseColors.PcTextPrimary, maxLines = 1,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(formatSize(log.size), fontSize = 10.sp, color = VerseColors.PcTextMuted)
                                    }
                                }
                                Text(
                                    "已自动收集 ${logs.size} 个日志文件（随反馈一并提交）",
                                    fontSize = 11.sp, color = VerseColors.PcTextMuted
                                )
                            }
                        }
                        Text(
                            "提交前请一定先复现问题，确保日志已记录到本次异常，再上传",
                            fontSize = 11.sp, color = VerseColors.PcRed
                        )
                    }
                }
            }

            item {
                PcCard(title = "截图或视频") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = VerseColors.PcBgTertiary,
                            border = BorderStroke(1.dp, VerseColors.PcBorder),
                            modifier = Modifier.fillMaxWidth().clickable {
                                service?.pickMedia { picked -> media = (media + picked).take(10) }
                            }
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    Icons.Filled.Image, null,
                                    tint = VerseColors.PcTextMuted,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "点击选择截图或视频",
                                    fontSize = 13.sp, fontWeight = FontWeight.Medium, color = VerseColors.PcTextSecondary
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "支持图片、视频，最多 10 个，单个不超过 20 MB",
                                    fontSize = 11.sp, color = VerseColors.PcTextMuted
                                )
                            }
                        }
                        media.forEachIndexed { index, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(VerseColors.PcBgTertiary)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.Image, null,
                                    tint = VerseColors.PcTextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    item.first,
                                    fontSize = 12.sp, color = VerseColors.PcTextPrimary, maxLines = 1,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    formatSize(item.second.size.toLong()),
                                    fontSize = 11.sp, color = VerseColors.PcTextMuted
                                )
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    Icons.Filled.Close, "移除",
                                    tint = VerseColors.PcTextMuted,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable { media = media.filterIndexed { i, _ -> i != index } }
                                )
                            }
                        }
                    }
                }
            }

            item {
                PcCard(title = "环境信息") {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { includeEnv = !includeEnv },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "随反馈一并提交（推荐）",
                            fontSize = 13.sp, color = VerseColors.PcTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            if (includeEnv) "已开启" else "已关闭",
                            fontSize = 11.sp,
                            color = if (includeEnv) VerseColors.PcAccent else VerseColors.PcTextMuted
                        )
                    }
                    Text(
                        "包含启动器版本、系统与 Java 信息，有助于快速定位问题",
                        fontSize = 11.sp, color = VerseColors.PcTextMuted
                    )
                    Spacer(Modifier.height(8.dp))
                    envRows.forEach { (key, value) ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(key, fontSize = 12.sp, color = VerseColors.PcTextSecondary, modifier = Modifier.width(96.dp))
                            Text(value, fontSize = 12.sp, color = VerseColors.PcTextPrimary, maxLines = 1)
                        }
                    }
                }
            }

            item {
                PcCard(title = "人机验证") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 132.dp, height = 44.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(VerseColors.PcBgTertiary)
                                    .clickable { refreshCaptcha() },
                                contentAlignment = Alignment.Center
                            ) {
                                when {
                                    captchaLoading -> RoseLoader(size = 16.dp, color = VerseColors.PcAccent)
                                    captchaSvg.isNotBlank() -> CaptchaSvgView(svg = captchaSvg)
                                    else -> Text("点击重试", fontSize = 10.sp, color = VerseColors.PcRed)
                                }
                            }
                            OutlinedTextField(
                                value = captchaInput,
                                onValueChange = { if (it.length <= 4) captchaInput = it },
                                modifier = Modifier.weight(1f),
                                placeholder = { Text("输入 4 位验证码", fontSize = 13.sp, color = VerseColors.PcTextMuted) },
                                singleLine = true,
                                shape = RoundedCornerShape(8.dp)
                            )
                            PcButton(text = "刷新", onClick = { refreshCaptcha() }, variant = PcButtonVariant.OUTLINE)
                        }
                        Text("看不清？点击验证码图片换一张", fontSize = 11.sp, color = VerseColors.PcTextMuted)
                    }
                }
            }

            item {
                PcCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        submitError?.let {
                            Text(
                                it,
                                fontSize = 11.sp,
                                color = if (it.startsWith("反馈已提交")) VerseColors.PcGreen else VerseColors.PcRed
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "请务必先复现问题再上传",
                                fontSize = 11.sp, color = VerseColors.PcTextMuted,
                                modifier = Modifier.weight(1f)
                            )
                            PcButton(
                                text = "重置",
                                onClick = { resetForm() },
                                variant = PcButtonVariant.OUTLINE,
                                modifier = Modifier.padding(end = 10.dp)
                            )
                            PcButton(
                                text = if (submitting) "提交中..." else "提交反馈",
                                onClick = { submit() },
                                variant = PcButtonVariant.PRIMARY,
                                enabled = !submitting
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

/**
 * 站点验证码 SVG 的轻量渲染：只支持服务端实际使用的 rect / line / text，
 * 避免引入完整的 SVG 解析器（iOS 端没有现成实现）。
 */
@Composable
fun CaptchaSvgView(svg: String, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val rects = remember(svg) { parseRects(svg) }
    val lines = remember(svg) { parseLines(svg) }
    val texts = remember(svg) { parseTexts(svg) }
    val viewBox = remember(svg) { parseViewBox(svg) }

    Canvas(modifier = modifier.fillMaxSize()) {
        val sx = size.width / viewBox.first
        val sy = size.height / viewBox.second
        withTransform({ scale(sx, sy, pivot = Offset.Zero) }) {
            rects.forEach { rect ->
                drawRoundRect(
                    color = parseColor(rect.fill, Color(0xFFF3F4F6)),
                    topLeft = Offset(rect.x, rect.y),
                    size = androidx.compose.ui.geometry.Size(rect.width, rect.height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(rect.rx, rect.rx)
                )
            }
            lines.forEach { line ->
                drawLine(
                    color = parseColor(line.stroke, Color.Gray).copy(alpha = line.opacity),
                    start = Offset(line.x1, line.y1),
                    end = Offset(line.x2, line.y2),
                    strokeWidth = line.strokeWidth
                )
            }
            texts.forEach { t ->
                val style = TextStyle(
                    fontSize = t.fontSize.sp,
                    fontWeight = FontWeight.Bold,
                    color = parseColor(t.fill, Color.Black)
                )
                val layout = measurer.measure(t.text, style)
                withTransform({
                    rotate(t.rotate, pivot = Offset(t.cx, t.cy))
                }) {
                    drawText(
                        textLayoutResult = layout,
                        topLeft = Offset(
                            t.x - layout.size.width / 2f,
                            t.y - layout.size.height * 0.8f
                        )
                    )
                }
            }
        }
    }
}

private data class SvgRect(val x: Float, val y: Float, val width: Float, val height: Float, val rx: Float, val fill: String)
private data class SvgLine(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val stroke: String, val strokeWidth: Float, val opacity: Float)
private data class SvgText(val x: Float, val y: Float, val fontSize: Float, val fill: String, val rotate: Float, val cx: Float, val cy: Float, val text: String)

private val ATTR = Regex("""([\w-]+)="([^"]*)"""")

private fun attrsOf(tag: String): Map<String, String> =
    ATTR.findAll(tag).associate { it.groupValues[1] to it.groupValues[2] }

private fun attrFloat(a: Map<String, String>, key: String, fallback: Float = 0f): Float =
    a[key]?.toFloatOrNull() ?: fallback

private fun parseViewBox(svg: String): Pair<Float, Float> {
    val a = attrsOf(Regex("""<svg[^>]*>""").find(svg)?.value ?: "")
    val vb = a["viewBox"]?.split(Regex("[\\s,]+"))?.mapNotNull { it.toFloatOrNull() }
    if (vb != null && vb.size == 4 && vb[2] > 0f && vb[3] > 0f) return vb[2] to vb[3]
    return (attrFloat(a, "width", 132f).coerceAtLeast(1f)) to (attrFloat(a, "height", 44f).coerceAtLeast(1f))
}

private fun parseRects(svg: String): List<SvgRect> =
    Regex("""<rect[^>]*>""").findAll(svg).mapNotNull { m ->
        val a = attrsOf(m.value)
        SvgRect(
            x = attrFloat(a, "x"),
            y = attrFloat(a, "y"),
            width = attrFloat(a, "width"),
            height = attrFloat(a, "height"),
            rx = attrFloat(a, "rx"),
            fill = a["fill"] ?: "#f3f4f6"
        )
    }.toList()

private fun parseLines(svg: String): List<SvgLine> =
    Regex("""<line[^>]*>""").findAll(svg).mapNotNull { m ->
        val a = attrsOf(m.value)
        SvgLine(
            x1 = attrFloat(a, "x1"),
            y1 = attrFloat(a, "y1"),
            x2 = attrFloat(a, "x2"),
            y2 = attrFloat(a, "y2"),
            stroke = a["stroke"] ?: "#999999",
            strokeWidth = attrFloat(a, "stroke-width", 1f),
            opacity = attrFloat(a, "opacity", 1f)
        )
    }.toList()

private fun parseTexts(svg: String): List<SvgText> =
    Regex("""<text([^>]*)>([^<]*)</text>""").findAll(svg).mapNotNull { m ->
        val a = attrsOf(m.groupValues[1])
        val rotate = Regex("""rotate\(([-\d.]+)[\s,]+([-\d.]+)[\s,]+([-\d.]+)\)""")
            .find(a["transform"] ?: "")
        val text = m.groupValues[2].trim()
        if (text.isEmpty()) return@mapNotNull null
        SvgText(
            x = attrFloat(a, "x"),
            y = attrFloat(a, "y"),
            fontSize = attrFloat(a, "font-size", 26f),
            fill = a["fill"] ?: "#111111",
            rotate = rotate?.groupValues?.get(1)?.toFloatOrNull() ?: 0f,
            cx = rotate?.groupValues?.get(2)?.toFloatOrNull() ?: attrFloat(a, "x"),
            cy = rotate?.groupValues?.get(3)?.toFloatOrNull() ?: attrFloat(a, "y"),
            text = text
        )
    }.toList()

private fun parseColor(value: String, fallback: Color): Color {
    val v = value.trim()
    return if (v.startsWith("#") && v.length >= 7) {
        val hex = v.substring(1, 7).toLongOrNull(16)
        if (hex == null) fallback else Color(0xFF000000 or hex)
    } else {
        fallback
    }
}

private fun formatSize(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "${kb.toInt()} KB"
    return "${(kb / 1024 * 10).toInt() / 10.0} MB"
}
