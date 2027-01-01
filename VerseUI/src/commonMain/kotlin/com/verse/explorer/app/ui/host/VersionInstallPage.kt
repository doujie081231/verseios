package com.verse.explorer.app.ui.host

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.verse.explorer.app.ui.components.AssetIconCache
import com.verse.explorer.app.ui.components.RoseLoader
import com.verse.explorer.app.ui.theme.VerseColors

/**
 * 版本下载页的加载器选项（共享层唯一来源，安卓适配器直接复用这份列表）：
 * id 为空串表示「不安装（原版）」。
 */
val verseInstallLoaderOptions: List<VerseInstallLoaderUi> = listOf(
    VerseInstallLoaderUi("", "不安装（原版）", "纯净的Minecraft，无任何模组加载器", "icons/loader_icon_vanilla.png"),
    VerseInstallLoaderUi("forge", "Forge", "经典模组加载器，兼容性强", "icons/loader_icon_forge.png"),
    VerseInstallLoaderUi("neoforge", "NeoForge", "新一代模组加载器，性能更优", "icons/loader_icon_neoforge.png"),
    VerseInstallLoaderUi("fabric", "Fabric", "轻量级模组加载器，更新快", "icons/loader_icon_fabric.png"),
    VerseInstallLoaderUi("quilt", "Quilt", "Fabric 的分支，更好的兼容性", "icons/loader_icon_quilt.png"),
    VerseInstallLoaderUi("optifine", "OptiFine", "高清修复与性能优化", "icons/loader_icon_optifine.png")
)

/** 下载源选项（与安卓原版一致的两项；选中值当前不参与安装语义） */
private val installSourceOptions: List<VerseInstallSourceUi> = listOf(
    VerseInstallSourceUi("mojang", "Mojang 官方源", "官方直连，海外服务器"),
    VerseInstallSourceUi("bmclapi", "BMCLAPI 镜像", "BMCLAPI 国内镜像，速度更快")
)

/** 版本类型 → 展示标签（逐字照搬安卓原版 getVersionTypeLabel） */
private fun versionTypeLabel(type: String): String = when {
    type.equals("snapshot", ignoreCase = true) -> "快照版"
    type.equals("special", ignoreCase = true) -> "愚人节版"
    type.equals("old_beta", ignoreCase = true) -> "旧测试版"
    type.equals("old_alpha", ignoreCase = true) -> "旧内测版"
    else -> "正式版"
}

/** 版本类型 → 图标资源（逐字照搬安卓原版 VersionTypeIcon 的取值） */
private fun versionTypeIconAsset(type: String): String = when {
    type.equals("snapshot", ignoreCase = true) -> "icons/version_icon_cobblestone.png"
    type.contains("old", ignoreCase = true) -> "icons/version_icon_old.png"
    else -> "icons/version_icon_grass.png"
}

/** 版本类型 → 图标底色（逐字照搬安卓原版） */
private fun versionTypeIconBg(type: String): Color = when {
    type.equals("snapshot", ignoreCase = true) -> VerseColors.PcOrange.copy(alpha = 0.15f)
    type.contains("old", ignoreCase = true) -> VerseColors.PcTextMuted.copy(alpha = 0.15f)
    else -> VerseColors.PcGreen.copy(alpha = 0.12f)
}

/** 安装结果弹窗数据 */
private data class InstallResultUi(
    val success: Boolean,
    val versionName: String,
    val message: String?
)

/**
 * 版本「下载 / 安装」页：下载源 + 模组加载器 + 加载器版本选择 + 确认下载，
 * 安装中弹安装流程卡片，完成后/失败后弹结果提示。
 *
 * 平台能力全部来自 [VerseVersionInstallProvider]（安卓实现见 host/AndroidHostServices.kt）：
 * 平台不接入时页面只展示只读信息，确认下载按钮不可用。
 *
 * [namingDialog] 是命名输入的平台插槽：安卓传入 VersionNamingDialog；
 * 不传（如 iOS）时直接以版本号作为安装名。
 */
@Composable
fun VerseVersionInstallPage(
    versionId: String,
    versionType: String,
    versionUrl: String,
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
    namingDialog: (@Composable (gameVersion: String, selectedLoaderId: String?, onDismiss: () -> Unit, onConfirm: (String) -> Unit) -> Unit)? = null
) {
    val service = VerseVersionInstallProvider.service

    var snapshot by remember(versionId) { mutableStateOf(VerseVersionInstallUi(versionId = versionId)) }
    /** 平台预置的选中加载器只采用一次，之后完全由用户操作决定 */
    var adoptedPlatformSelection by remember(versionId) { mutableStateOf(false) }

    var selectedSource by remember(versionId) { mutableStateOf("mojang") }
    var selectedLoader by remember(versionId) { mutableStateOf("") }
    var selectedLoaderVersion by remember(versionId) { mutableStateOf<String?>(null) }
    var loaderVersions by remember(versionId) { mutableStateOf<List<VerseInstallLoaderVersionUi>>(emptyList()) }
    var loadingLoader by remember(versionId) { mutableStateOf(false) }
    var loaderError by remember(versionId) { mutableStateOf<String?>(null) }
    var versionInfoText by remember(versionId) { mutableStateOf("") }
    var showNamingDialog by remember(versionId) { mutableStateOf(false) }
    var confirmedInstallName by remember(versionId) { mutableStateOf<String?>(null) }
    /** 移动网络确认（开始下载前确认，避免无意消耗流量） */
    var showMobileDataConfirm by remember(versionId) { mutableStateOf(false) }
    var pendingInstallName by remember(versionId) { mutableStateOf<String?>(null) }
    /** 安装结果弹窗：完成弹「版本安装完成」，失败弹错误提示 */
    var installResult by remember(versionId) { mutableStateOf<InstallResultUi?>(null) }
    /** 无法下发安装时的行内提示（原安卓版是 Toast） */
    var footerHint by remember(versionId) { mutableStateOf<String?>(null) }

    val sources = snapshot.sources.takeIf { it.isNotEmpty() } ?: installSourceOptions
    val loaders = service?.loaders()?.takeIf { it.isNotEmpty() } ?: verseInstallLoaderOptions
    val typeLabel = snapshot.typeLabel.ifBlank { versionTypeLabel(versionType) }
    val typeIconAsset = snapshot.typeIconAsset.ifBlank { versionTypeIconAsset(versionType) }
    val canInstall = service != null && service.supportsInstall()
    val isDownloading = snapshot.installing && snapshot.versionId == versionId

    DisposableEffect(versionId) {
        val cancel = service?.observe(versionId) { state ->
            snapshot = state
            // 平台可以在首帧给出预置选中项（如从已安装版本跳进来时带上加载器）
            if (!adoptedPlatformSelection) {
                if (state.selectedLoader.isNotBlank()) selectedLoader = state.selectedLoader
                if (state.loaderVersions.isNotEmpty() && loaderVersions.isEmpty()) {
                    loaderVersions = state.loaderVersions
                }
                adoptedPlatformSelection = true
            }
        } ?: {}
        onDispose { cancel() }
    }

    // 安装结果弹窗：与安卓原版一致，结果只提示一次（记账在平台侧）
    LaunchedEffect(
        snapshot.versionId,
        snapshot.installing,
        snapshot.completed,
        snapshot.failed,
        snapshot.resultNotified
    ) {
        if (snapshot.versionId != versionId) return@LaunchedEffect
        if (snapshot.resultNotified) return@LaunchedEffect
        val name = snapshot.installName.ifBlank { versionId }
        when {
            snapshot.completed -> {
                service?.markResultNotified()
                installResult = InstallResultUi(success = true, versionName = name, message = null)
            }

            snapshot.failed -> {
                service?.markResultNotified()
                installResult = InstallResultUi(
                    success = false,
                    versionName = name,
                    message = snapshot.error?.takeIf { it.isNotBlank() }
                )
            }
        }
    }

    // 切换加载器时拉取该加载器的可用版本（与安卓原版同一时序：清空 → 加载 → 自动选中第一条）
    LaunchedEffect(versionId, selectedLoader) {
        if (selectedLoader.isEmpty()) {
            versionInfoText = ""
            loaderVersions = emptyList()
            selectedLoaderVersion = null
            loaderError = null
            loadingLoader = false
            return@LaunchedEffect
        }
        loadingLoader = true
        loaderError = null
        loaderVersions = emptyList()
        selectedLoaderVersion = null
        val loaderName = loaders.firstOrNull { it.id == selectedLoader }?.name ?: selectedLoader
        if (service == null) {
            versionInfoText = "暂无可用版本"
            loadingLoader = false
            return@LaunchedEffect
        }
        service.fetchLoaderVersions(versionId, selectedLoader) { versions, error ->
            loadingLoader = false
            if (error != null || versions == null) {
                loaderError = error ?: "加载失败"
                versionInfoText = "加载失败"
            } else {
                loaderVersions = versions
                if (versions.isNotEmpty()) {
                    selectedLoaderVersion = versions.first().version
                    versionInfoText = "$loaderName ${versions.first().version} 可用"
                } else {
                    versionInfoText = "暂无可用版本"
                }
            }
        }
    }

    /** 下发版本下载任务（命名确认或移动网络确认后调用） */
    fun beginInstall(name: String) {
        val svc = service
        if (svc == null || !svc.supportsInstall()) {
            footerHint = "当前平台不支持下载安装"
            return
        }
        // 版本下载是独占任务：任何下载（含其他版本/整合包）进行中都不允许再开
        if (!svc.canStartInstall()) {
            footerHint = "有下载任务正在进行，完成后再下载版本"
            return
        }
        footerHint = null
        svc.startInstall(
            versionId = versionId,
            versionType = versionType,
            versionUrl = versionUrl,
            installName = name,
            loaderId = selectedLoader,
            loaderVersion = selectedLoaderVersion
        )
    }

    /** 命名确认后：先过移动网络确认，再下发下载任务 */
    fun onNameConfirmed(name: String) {
        showNamingDialog = false
        confirmedInstallName = name
        if (service?.isMobileNetwork() == true) {
            pendingInstallName = name
            showMobileDataConfirm = true
        } else {
            beginInstall(name)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 顶栏：返回 + 类型图标 + 版本号 + 类型标签
            Surface(
                color = VerseColors.PcBgSecondary,
                shadowElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            "返回",
                            Modifier.size(20.dp),
                            VerseColors.PcTextPrimary
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    VersionTypeIcon(iconAsset = typeIconAsset, bg = versionTypeIconBg(versionType), modifier = Modifier.size(32.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            versionId,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = VerseColors.PcTextPrimary
                        )
                        Text(
                            typeLabel,
                            fontSize = 12.sp,
                            color = VerseColors.PcTextMuted
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .align(Alignment.CenterHorizontally),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // 下载源
                item {
                    VersionDetailSectionTitle("下载源")
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        sources.forEach { source ->
                            DownloadSourceOption(
                                id = source.id,
                                name = source.name,
                                desc = source.desc,
                                selected = selectedSource == source.id,
                                onClick = { selectedSource = source.id }
                            )
                        }
                    }
                }

                // 模组加载器
                item {
                    VersionDetailSectionTitle("模组加载器")
                    if (versionInfoText.isNotEmpty()) {
                        Text(
                            versionInfoText,
                            fontSize = 11.sp,
                            color = VerseColors.PcAccent,
                            modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                        )
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        loaders.forEach { loader ->
                            LoaderCard(
                                loader = loader,
                                selected = selectedLoader == loader.id,
                                loading = loadingLoader && selectedLoader == loader.id,
                                onClick = { selectedLoader = loader.id }
                            )
                        }
                    }
                }

                // 加载器版本列表（最多 20 条，与原版一致）
                if (selectedLoader.isNotEmpty() && loaderVersions.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(4.dp))
                        VersionDetailSectionTitle("选择版本")
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(top = 8.dp)
                        ) {
                            val loader = loaders.firstOrNull { it.id == selectedLoader }
                            loaderVersions.take(20).forEach { lv ->
                                LoaderVersionCard(
                                    loader = loader,
                                    version = lv,
                                    selected = selectedLoaderVersion == lv.version,
                                    onClick = { selectedLoaderVersion = lv.version }
                                )
                            }
                        }
                    }
                }

                if (selectedLoader.isNotEmpty() && loadingLoader) {
                    item {
                        Box(
                            Modifier.fillMaxWidth().padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RoseLoader(
                                    modifier = Modifier.size(18.dp),
                                    size = 18.dp,
                                    color = VerseColors.PcAccent
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("正在获取版本列表...", fontSize = 13.sp, color = VerseColors.PcTextMuted)
                            }
                        }
                    }
                }

                if (loaderError != null) {
                    item {
                        Text(
                            loaderError!!,
                            color = VerseColors.PcRed,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                if (snapshot.completed && snapshot.versionId == versionId) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = VerseColors.PcGreen.copy(alpha = 0.1f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.CheckCircle, null, Modifier.size(18.dp), VerseColors.PcGreen)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "$versionId 下载完成！",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    color = VerseColors.PcGreen
                                )
                            }
                        }
                    }
                }

                if (snapshot.failed && snapshot.versionId == versionId) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = VerseColors.PcRed.copy(alpha = 0.1f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.Error, null, Modifier.size(18.dp), VerseColors.PcRed)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "下载失败",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        color = VerseColors.PcRed
                                    )
                                }
                                if (snapshot.error != null) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(snapshot.error!!, fontSize = 12.sp, color = VerseColors.PcRed)
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(80.dp)) }
            }

            // 底栏：返回 / 取消下载 + 确认下载
            Surface(
                color = VerseColors.PcBgSecondary,
                shadowElevation = 4.dp,
                tonalElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    footerHint?.let {
                        Text(
                            it,
                            fontSize = 11.sp,
                            color = VerseColors.PcRed,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isDownloading) {
                            OutlinedButton(
                                onClick = {
                                    service?.cancelInstall()
                                    service?.resetInstallState()
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = VerseColors.PcRed),
                                border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp)
                            ) {
                                Icon(Icons.Filled.Close, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("取消下载", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            OutlinedButton(
                                onClick = onBack,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = VerseColors.PcTextSecondary),
                                border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp)
                            ) {
                                Text("返回", fontSize = 14.sp)
                            }
                        }
                        Button(
                            onClick = {
                                if (namingDialog != null) {
                                    showNamingDialog = true
                                } else {
                                    // 平台没有命名弹窗：直接以版本号作为安装名
                                    onNameConfirmed(versionId)
                                }
                            },
                            modifier = Modifier.weight(1.5f),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = VerseColors.PcAccent,
                                contentColor = VerseColors.PcAccentText
                            ),
                            enabled = !isDownloading && canInstall
                        ) {
                            Text(
                                if (isDownloading) "下载中..." else "确认下载",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // 安装流程卡片：最小化后收起，任务留在下载小窗；点小窗任务会跳回本页并恢复弹窗
        if (isDownloading && !snapshot.minimized) {
            VerseInstallFlowCard(
                state = VerseInstallUiState(
                    stage = snapshot.stage,
                    progress = snapshot.progress,
                    downloaded = snapshot.downloaded,
                    totalBytes = snapshot.totalBytes,
                    speed = snapshot.speed,
                    currentFile = snapshot.currentFile,
                    error = snapshot.error,
                    done = snapshot.completed
                ),
                onCancel = {
                    service?.cancelInstall()
                    service?.resetInstallState()
                },
                onRetry = {
                    service?.cancelInstall()
                    service?.resetInstallState()
                    beginInstall(confirmedInstallName ?: versionId)
                },
                onDismiss = { service?.resetInstallState() },
                onMinimize = { service?.minimize() }
            )
        }
    }

    // 安装结果弹窗：成功给出明确完成提示，失败给出可读的错误原因与重试入口
    installResult?.let { result ->
        Dialog(onDismissRequest = {
            installResult = null
            // 失败结果关闭后清掉状态，避免回到本页时重复弹出
            if (!result.success) service?.resetInstallState()
        }) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = VerseColors.PcBgSecondary
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (result.success) Icons.Filled.CheckCircle else Icons.Filled.Error,
                            contentDescription = null,
                            tint = if (result.success) VerseColors.PcGreen else VerseColors.PcRed,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (result.success) "版本安装完成" else "安装失败",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (result.success) VerseColors.PcGreen else VerseColors.PcRed
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    if (result.success) {
                        Text(
                            text = "「${result.versionName}」已安装完成，可以返回主页开始游戏。",
                            fontSize = 13.sp,
                            color = VerseColors.PcTextPrimary
                        )
                    } else {
                        Text(
                            text = "「${result.versionName}」安装没有完成。",
                            fontSize = 13.sp,
                            color = VerseColors.PcTextPrimary
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = result.message ?: "未知错误，请检查网络后重试",
                            fontSize = 12.sp,
                            color = VerseColors.PcRed
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        if (!result.success) {
                            OutlinedButton(
                                onClick = {
                                    installResult = null
                                    service?.resetInstallState()
                                    beginInstall(confirmedInstallName ?: versionId)
                                },
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("重试", fontSize = 13.sp)
                            }
                            Spacer(Modifier.width(8.dp))
                        }
                        Button(
                            onClick = {
                                installResult = null
                                // 失败结果关闭后清掉状态，避免回到本页时重复弹出
                                if (!result.success) service?.resetInstallState()
                            },
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = VerseColors.PcAccent,
                                contentColor = VerseColors.PcAccentText
                            )
                        ) {
                            Text(if (result.success) "完成" else "关闭", fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }

    // 命名输入：平台插槽（安卓为 VersionNamingDialog）
    if (showNamingDialog && namingDialog != null) {
        namingDialog(
            versionId,
            selectedLoader.takeIf { it.isNotEmpty() },
            { showNamingDialog = false },
            { name -> onNameConfirmed(name) }
        )
    }

    // 移动网络确认（版本下载流程）
    if (showMobileDataConfirm) {
        AlertDialog(
            onDismissRequest = {
                showMobileDataConfirm = false
                pendingInstallName = null
            },
            containerColor = VerseColors.PcBgCard,
            title = { Text("警告") },
            text = { Text("您正在使用移动数据网络，继续下载将消耗流量。") },
            confirmButton = {
                TextButton(onClick = {
                    val name = pendingInstallName
                    showMobileDataConfirm = false
                    pendingInstallName = null
                    name?.let { beginInstall(it) }
                }) {
                    Text("坚持使用", color = VerseColors.PcAccent)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showMobileDataConfirm = false
                    pendingInstallName = null
                }) {
                    Text("取消", color = VerseColors.PcTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun VersionTypeIcon(iconAsset: String, bg: Color, modifier: Modifier = Modifier) {
    val iconBitmap = remember(iconAsset) { AssetIconCache.get(iconAsset) }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        if (iconBitmap != null) {
            Image(
                bitmap = iconBitmap,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                contentScale = ContentScale.Fit
            )
        }
    }
}

@Composable
private fun VersionDetailSectionTitle(title: String) {
    Text(
        title,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        color = VerseColors.PcTextPrimary
    )
}

@Composable
private fun DownloadSourceOption(
    id: String,
    name: String,
    desc: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) VerseColors.PcAccent.copy(alpha = 0.06f) else VerseColors.PcBgCard,
        border = if (selected) BorderStroke(1.5.dp, VerseColors.PcAccent.copy(alpha = 0.4f))
        else BorderStroke(1.dp, VerseColors.PcBorder),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(
                selected = selected,
                onClick = onClick,
                colors = RadioButtonDefaults.colors(selectedColor = VerseColors.PcAccent)
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = VerseColors.PcTextPrimary)
                Text(desc, fontSize = 11.sp, color = VerseColors.PcTextMuted)
            }
            if (selected) {
                Icon(Icons.Filled.Check, null, Modifier.size(16.dp), VerseColors.PcAccent)
            }
        }
    }
}

@Composable
private fun LoaderCard(
    loader: VerseInstallLoaderUi,
    selected: Boolean,
    loading: Boolean,
    onClick: () -> Unit
) {
    val iconBitmap = remember(loader.iconAsset) { AssetIconCache.get(loader.iconAsset) }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) VerseColors.PcAccent.copy(alpha = 0.06f) else VerseColors.PcBgCard,
        border = if (selected) BorderStroke(1.5.dp, VerseColors.PcAccent.copy(alpha = 0.4f))
        else BorderStroke(1.dp, VerseColors.PcBorder),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(VerseColors.PcBgHover),
                contentAlignment = Alignment.Center
            ) {
                if (loading) {
                    RoseLoader(
                        modifier = Modifier.size(18.dp),
                        size = 18.dp,
                        color = VerseColors.PcAccent
                    )
                } else if (iconBitmap != null) {
                    Image(
                        bitmap = iconBitmap,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        contentScale = ContentScale.Fit
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    loader.name,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = VerseColors.PcTextPrimary,
                    maxLines = 1
                )
                Text(loader.desc, fontSize = 11.sp, color = VerseColors.PcTextMuted, maxLines = 1)
            }
            if (selected) {
                Icon(Icons.Filled.CheckCircle, null, Modifier.size(20.dp), VerseColors.PcAccent)
            } else {
                Box(
                    Modifier
                        .size(20.dp)
                        .border(1.5.dp, VerseColors.PcBorder, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {}
            }
        }
    }
}

@Composable
private fun LoaderVersionCard(
    loader: VerseInstallLoaderUi?,
    version: VerseInstallLoaderVersionUi,
    selected: Boolean,
    onClick: () -> Unit
) {
    val iconBitmap = remember(loader?.iconAsset) { AssetIconCache.get(loader?.iconAsset.orEmpty()) }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) VerseColors.PcAccent.copy(alpha = 0.06f) else VerseColors.PcBgCard,
        border = if (selected) BorderStroke(1.5.dp, VerseColors.PcAccent.copy(alpha = 0.4f))
        else BorderStroke(1.dp, VerseColors.PcBorder),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(VerseColors.PcBgHover),
                contentAlignment = Alignment.Center
            ) {
                if (iconBitmap != null) {
                    Image(
                        bitmap = iconBitmap,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        contentScale = ContentScale.Fit
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    version.label.ifBlank { "${loader?.name.orEmpty()} ${version.version}".trim() },
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = VerseColors.PcTextPrimary
                )
                if (version.type.isNotEmpty()) {
                    Text(version.type, fontSize = 10.sp, color = VerseColors.PcTextMuted)
                }
            }
            if (selected) {
                Icon(Icons.Filled.CheckCircle, null, Modifier.size(18.dp), VerseColors.PcAccent)
            } else {
                Box(
                    Modifier
                        .size(18.dp)
                        .border(1.5.dp, VerseColors.PcBorder, RoundedCornerShape(9.dp)),
                    contentAlignment = Alignment.Center
                ) {}
            }
        }
    }
}
