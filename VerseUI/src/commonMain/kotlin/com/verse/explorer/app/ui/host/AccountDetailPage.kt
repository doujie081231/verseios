package com.verse.explorer.app.ui.host

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
import com.verse.explorer.app.ui.components.RoseLoader
import com.verse.explorer.app.ui.components.navButtonAvoid
import com.verse.explorer.app.ui.copyToClipboard
import com.verse.explorer.app.ui.theme.VerseColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** 账户类型文案：与安卓原版（以及共享账户页）逐字一致 */
private fun detailTypeLabel(type: String): String = when (type) {
    "microsoft" -> "微软账户"
    "authlib" -> "外置登录"
    else -> "离线账户"
}

/**
 * 账户详情页（等价迁移 Android 的 AccountDetailContent）。
 *
 * 左栏皮肤 3D 预览（可拖动旋转、预览底色可切）+ 右栏账户信息、皮肤库入口、
 * 皮肤 / 披风管理与「切换到此账户 / 刷新皮肤 / 登出」。
 * 平台能力全部走 [VerseAccountDetailProvider]：未接入的平台（iOS）只显示只读信息，
 * 皮肤与披风的编辑区块整块隐藏。
 */
@Composable
fun VerseAccountDetailPage(
    account: VerseAccountUi,
    onBack: () -> Unit,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
    /** 皮肤库入口：默认交给平台的 [VerseAccountService.openSkinLibrary] */
    onOpenSkinLibrary: () -> Unit = { VerseAccountProvider.service?.openSkinLibrary() },
    modifier: Modifier = Modifier
) {
    val service = VerseAccountDetailProvider.service
    val capabilities = remember(service) {
        runCatching { service?.capabilities() }.getOrNull() ?: VerseAccountDetailCapabilities()
    }
    val scope = rememberCoroutineScope()

    var detail by remember(account.id) { mutableStateOf(VerseAccountDetailUi()) }
    var reloadTick by remember(account.id) { mutableIntStateOf(0) }
    var loading by remember(account.id) { mutableStateOf(service != null) }

    // 预览底色（原版默认白底）与模型自转
    var background by remember { mutableStateOf("white") }
    var autoRotate by remember { mutableStateOf(false) }

    // 微软账户：导入皮肤的模型选择（经典 / 纤细）
    var importModel by remember(account.id) { mutableStateOf("default") }
    var skinBusy by remember(account.id) { mutableStateOf(false) }
    var skinMessage by remember(account.id) { mutableStateOf<String?>(null) }
    var applyingSkinId by remember(account.id) { mutableStateOf<String?>(null) }
    var capeBusy by remember(account.id) { mutableStateOf(false) }

    LaunchedEffect(account.id, reloadTick) {
        val svc = service ?: return@LaunchedEffect
        loading = true
        detail = runCatching { svc.load(account.id) }.getOrDefault(VerseAccountDetailUi())
        loading = false
    }

    val isMicrosoft = account.type == "microsoft"
    val isOffline = account.type == "offline"
    val typeLabel = detailTypeLabel(account.type)
    val canFetchCape = remember(service, account.id) {
        runCatching { service?.canFetchOfficialCape(account.id) }.getOrNull() == true
    }

    fun reload() {
        reloadTick++
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // 侧栏在原版固定 420dp；窄窗口（iOS 手机竖屏）按比例收窄，避免预览区被挤没
        val railWidth = minOf(420.dp, maxWidth * 0.7f)
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(if (background == "black") Color.Black else Color.White)
            ) {
                val skin = detail.skin
                if (skin != null) {
                    MinecraftSkin3D(
                        skin = skin,
                        modifier = Modifier.fillMaxSize(),
                        autoRotate = autoRotate
                    )
                } else if (loading) {
                    RoseLoader(
                        modifier = Modifier.align(Alignment.Center).size(28.dp),
                        size = 28.dp,
                        color = VerseColors.PcAccent
                    )
                }
                Row(
                    modifier = Modifier.align(Alignment.TopEnd).padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BgToggleBtn(color = Color.White, active = background == "white") { background = "white" }
                    BgToggleBtn(color = Color.Black, active = background == "black") { background = "black" }
                }
            }

            Column(
                modifier = Modifier
                    .width(railWidth)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 20.dp)
            ) {
                Row(
                    modifier = Modifier.navButtonAvoid(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = VerseColors.PcBgTertiary,
                        border = BorderStroke(1.dp, VerseColors.PcBorder),
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onBack
                        )
                    ) {
                        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "返回",
                                modifier = Modifier.size(18.dp),
                                tint = VerseColors.PcTextSecondary
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = account.username,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = VerseColors.PcTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Surface(shape = RoundedCornerShape(6.dp), color = Color(0x1A000000)) {
                        Text(
                            text = typeLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF1A1A1A),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                // 皮肤库入口放在详情侧栏里：换肤路径变成「账户 → 详情 → 皮肤库」，
                // 比在账户页底部单独摆一个按钮更贴近「这是给这个账号换肤」的语义
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = VerseColors.PcBgCard,
                    border = BorderStroke(1.dp, VerseColors.PcBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onOpenSkinLibrary
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "皮肤库",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = VerseColors.PcTextPrimary
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "给这个账号换皮肤",
                            fontSize = 11.sp,
                            color = VerseColors.PcTextMuted,
                            modifier = Modifier.weight(1f)
                        )
                        Text(text = "›", fontSize = 18.sp, color = VerseColors.PcTextMuted)
                    }
                }

                Spacer(Modifier.height(4.dp))

                DetailField(label = "UUID") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = account.uuid.ifBlank { "无 UUID" },
                            fontSize = 14.sp,
                            fontFamily = FontFamily.Monospace,
                            color = VerseColors.PcTextPrimary,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(
                            onClick = {
                                if (account.uuid.isNotEmpty()) {
                                    copyToClipboard(account.uuid)
                                    service?.toast("UUID 已复制")
                                }
                            },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                Icons.Filled.ContentCopy,
                                "复制 UUID",
                                Modifier.size(15.dp),
                                VerseColors.PcTextSecondary
                            )
                        }
                    }
                }
                DetailField(label = "账户类型") {
                    Text(
                        typeLabel,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = VerseColors.PcTextPrimary
                    )
                }

                Spacer(Modifier.height(16.dp))

                // 自动旋转开关（模型绕 Y 轴匀速展示）
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val rotateSelected = autoRotate
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (rotateSelected) VerseColors.PcAccent else VerseColors.PcBgTertiary,
                        border = if (rotateSelected) null else BorderStroke(1.dp, VerseColors.PcBorder),
                        modifier = Modifier
                            .weight(1f)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { autoRotate = !autoRotate }
                    ) {
                        Text(
                            text = "旋转",
                            fontSize = 11.sp,
                            color = if (rotateSelected) VerseColors.PcAccentText else VerseColors.PcTextSecondary,
                            fontWeight = if (rotateSelected) FontWeight.SemiBold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                        )
                    }
                    Spacer(Modifier.weight(3f))
                }

                Spacer(Modifier.height(16.dp))

                if (isOffline && capabilities.uploadOfflineSkin) {
                    SectionLabel("皮肤")
                    Spacer(Modifier.height(8.dp))
                    // 内置默认皮肤选择卡片已移除：离线头像跟随所选皮肤，未上传时展示默认皮肤头像
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        PcButton(
                            text = "上传皮肤",
                            onClick = {
                                if (skinBusy) return@PcButton
                                skinBusy = true
                                service?.uploadOfflineSkin(account.id) { ok, message ->
                                    skinBusy = false
                                    if (ok) {
                                        reload()
                                    } else {
                                        service?.toast(message ?: "皮肤保存失败")
                                    }
                                }
                            },
                            variant = PcButtonVariant.PRIMARY,
                            icon = Icons.Filled.Upload,
                            enabled = !skinBusy
                        )
                    }
                }

                if (isMicrosoft && (capabilities.importMicrosoftSkin || capabilities.applyMicrosoftSkin)) {
                    SectionLabel("皮肤")
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "导入的皮肤保存在本地，可应用到 Minecraft 官方（每分钟限一次）",
                        fontSize = 11.sp,
                        color = VerseColors.PcTextMuted
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("模型", fontSize = 12.sp, color = VerseColors.PcTextSecondary)
                            listOf("default" to "经典", "slim" to "纤细").forEach { (model, label) ->
                                val selected = importModel == model
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (selected) VerseColors.PcAccent else VerseColors.PcBgTertiary,
                                    border = if (selected) null else BorderStroke(1.dp, VerseColors.PcBorder),
                                    modifier = Modifier.clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { importModel = model }
                                ) {
                                    Text(
                                        label,
                                        fontSize = 11.sp,
                                        color = if (selected) VerseColors.PcAccentText else VerseColors.PcTextSecondary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                        PcButton(
                            text = "导入皮肤",
                            onClick = {
                                if (skinBusy) return@PcButton
                                skinBusy = true
                                skinMessage = null
                                service?.importMicrosoftSkin(account.id, importModel) { ok, message ->
                                    skinBusy = false
                                    if (ok) {
                                        service?.toast("已导入到本地皮肤库")
                                        reload()
                                    } else {
                                        service?.toast(message ?: "皮肤导入失败")
                                    }
                                }
                            },
                            variant = PcButtonVariant.PRIMARY,
                            icon = Icons.Filled.Upload,
                            enabled = !skinBusy && capabilities.importMicrosoftSkin
                        )
                    }
                    Text(
                        "模型决定导入时默认的体型（经典/纤细），可在导入前切换",
                        fontSize = 10.sp,
                        color = VerseColors.PcTextMuted
                    )

                    skinMessage?.let { message ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = VerseColors.PcAccent.copy(alpha = 0.08f)
                        ) {
                            Text(
                                message,
                                fontSize = 12.sp,
                                color = VerseColors.PcAccent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    if (detail.skins.isEmpty()) {
                        Text(
                            "本地皮肤库为空，点击上方导入皮肤",
                            fontSize = 12.sp,
                            color = VerseColors.PcTextMuted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                        )
                    } else {
                        detail.skins.forEach { skin ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = VerseColors.PcBgTertiary,
                                border = BorderStroke(1.dp, VerseColors.PcBorder)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SkinHeadPreview(
                                        skin = skin.skin,
                                        fallback = skin.name,
                                        modifier = Modifier
                                            .size(width = 52.dp, height = 72.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            skin.name,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = VerseColors.PcTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            if (skin.model == "slim") "纤细 (slim)" else "经典 (default)",
                                            fontSize = 11.sp,
                                            color = VerseColors.PcTextMuted
                                        )
                                    }
                                    if (applyingSkinId == skin.id) {
                                        Text(
                                            "应用中...",
                                            fontSize = 11.sp,
                                            color = VerseColors.PcAccent,
                                            modifier = Modifier.padding(horizontal = 6.dp)
                                        )
                                    } else {
                                        if (capabilities.applyMicrosoftSkin) {
                                            PcButton(
                                                text = "应用",
                                                onClick = {
                                                    applyingSkinId = skin.id
                                                    skinMessage = null
                                                    service?.applyMicrosoftSkin(account.id, skin.id) { ok, message ->
                                                        applyingSkinId = null
                                                        skinMessage = if (ok) "已应用到 Minecraft 官方" else message
                                                        service?.toast(
                                                            if (ok) "皮肤已应用到 Minecraft 官方"
                                                            else (message ?: "应用失败")
                                                        )
                                                        if (ok) reload()
                                                    }
                                                },
                                                variant = PcButtonVariant.OUTLINE,
                                                modifier = Modifier.padding(end = 4.dp)
                                            )
                                        }
                                        if (capabilities.deleteMicrosoftSkin) {
                                            IconButton(onClick = {
                                                service?.deleteMicrosoftSkin(account.id, skin.id) { ok, _ ->
                                                    if (ok) {
                                                        service?.toast("已删除")
                                                        reload()
                                                    }
                                                }
                                            }) {
                                                Icon(
                                                    Icons.Filled.Delete,
                                                    contentDescription = "删除皮肤",
                                                    tint = VerseColors.PcTextSecondary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // 披风（离线 / 微软账户共用）：本地披风库网格 + 导入 / 获取官方 / 卸下
                if ((isOffline || isMicrosoft) &&
                    (capabilities.importCape || capabilities.fetchOfficialCape || capabilities.selectCape)
                ) {
                    SectionLabel("披风")
                    Spacer(Modifier.height(8.dp))
                    if (detail.capes.isEmpty()) {
                        Text(
                            "暂无披风，点击下方按钮导入",
                            fontSize = 12.sp,
                            color = VerseColors.PcTextMuted
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            detail.capes.chunked(3).forEach { rowCapes ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    rowCapes.forEach { cape ->
                                        val selected = detail.selectedCapeId == cape.id
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (selected) {
                                                VerseColors.PcAccent.copy(alpha = 0.08f)
                                            } else {
                                                VerseColors.PcBgTertiary
                                            },
                                            border = BorderStroke(
                                                1.dp,
                                                if (selected) VerseColors.PcAccent else VerseColors.PcBorder
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null
                                                ) {
                                                    if (!capabilities.selectCape) return@clickable
                                                    service?.selectCape(account.id, cape.id)
                                                    service?.toast("披风已装备")
                                                    reload()
                                                }
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(8.dp).fillMaxWidth(),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                CapeThumb(
                                                    image = cape.image,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(max = 40.dp)
                                                        .clip(RoundedCornerShape(4.dp))
                                                )
                                                Spacer(Modifier.height(6.dp))
                                                Text(
                                                    cape.id,
                                                    fontSize = 12.sp,
                                                    color = if (selected) VerseColors.PcAccent else VerseColors.PcTextSecondary,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                    repeat(3 - rowCapes.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PcButton(
                            text = "导入披风",
                            onClick = {
                                if (capeBusy) return@PcButton
                                capeBusy = true
                                service?.importCape(account.id) { ok, message ->
                                    capeBusy = false
                                    if (ok) {
                                        service?.toast("披风已装备")
                                        reload()
                                    } else {
                                        service?.toast(message ?: "披风导入失败")
                                    }
                                }
                            },
                            variant = PcButtonVariant.OUTLINE,
                            enabled = !capeBusy && capabilities.importCape,
                            modifier = Modifier.weight(1f)
                        )
                        // 微软账户的披风来自账户记录；外置登录（皮肤站）的披风在 yggdrasil
                        // profile 的 textures.CAPE 里，能否拿到由平台判断（canFetchOfficialCape）
                        if (isMicrosoft || account.type == "authlib") {
                            PcButton(
                                text = "获取账户披风",
                                onClick = {
                                    if (capeBusy) return@PcButton
                                    capeBusy = true
                                    service?.fetchOfficialCape(account.id) { ok, message ->
                                        capeBusy = false
                                        if (ok) {
                                            service?.toast("已装备官方披风")
                                            reload()
                                        } else {
                                            service?.toast(message ?: "该账户没有官方披风")
                                        }
                                    }
                                },
                                variant = PcButtonVariant.OUTLINE,
                                enabled = !capeBusy && capabilities.fetchOfficialCape && canFetchCape,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        PcButton(
                            text = "卸下披风",
                            onClick = {
                                service?.selectCape(account.id, "")
                                service?.toast("披风已卸下")
                                reload()
                            },
                            variant = PcButtonVariant.OUTLINE,
                            enabled = detail.selectedCapeId.isNotEmpty() && capabilities.selectCape,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))

                if (!account.selected) {
                    PcButton(
                        text = "切换到此账户",
                        onClick = onSelect,
                        variant = PcButtonVariant.PRIMARY,
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Filled.Check
                    )
                    Spacer(Modifier.height(8.dp))
                }
                PcButton(
                    text = "刷新皮肤",
                    onClick = {
                        scope.launch {
                            runCatching { service?.refreshSkin(account.id) }
                            reload()
                        }
                    },
                    variant = PcButtonVariant.OUTLINE,
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Filled.Refresh,
                    enabled = service != null
                )
                Spacer(Modifier.height(8.dp))
                PcButton(
                    text = "登出",
                    onClick = onDelete,
                    variant = PcButtonVariant.DANGER,
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Filled.Delete
                )
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

/** 区块小标题（皮肤 / 披风），与原版字号字距一致 */
@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = VerseColors.PcTextMuted,
        letterSpacing = 0.6.sp
    )
}

/**
 * 皮肤头像预览：从整张皮肤裁头部（8,8 起 8×8）并叠加帽子层（40,8），
 * 最近邻放大保持像素清晰（与共享账户页的头像裁法一致）。
 *
 * 原版这里用离屏 GL 渲染整个人形，共享层不做 GL，退化为头像预览。
 */
@Composable
private fun SkinHeadPreview(
    skin: ImageBitmap?,
    fallback: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.background(VerseColors.PcBgPrimary),
        contentAlignment = Alignment.Center
    ) {
        if (skin != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val dst = IntSize(size.width.roundToInt(), size.height.roundToInt())
                drawImage(
                    image = skin,
                    srcOffset = IntOffset(8, 8),
                    srcSize = IntSize(8, 8),
                    dstOffset = IntOffset.Zero,
                    dstSize = dst,
                    filterQuality = FilterQuality.None
                )
                drawImage(
                    image = skin,
                    srcOffset = IntOffset(40, 8),
                    srcSize = IntSize(8, 8),
                    dstOffset = IntOffset.Zero,
                    dstSize = dst,
                    filterQuality = FilterQuality.None
                )
            }
        } else {
            Text(
                fallback.firstOrNull()?.uppercase() ?: "?",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = VerseColors.PcTextSecondary
            )
        }
    }
}

/** 披风缩略图；位图缺失时显示占位文案 */
@Composable
private fun CapeThumb(
    image: ImageBitmap?,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.background(VerseColors.PcBgPrimary),
        contentAlignment = Alignment.Center
    ) {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text("披风", fontSize = 10.sp, color = VerseColors.PcTextMuted)
        }
    }
}

/** 信息行：标签 + 内容 + 分隔线 */
@Composable
private fun DetailField(
    label: String,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text(
            label,
            fontSize = 11.sp,
            color = VerseColors.PcTextMuted,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        content()
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(
            modifier = Modifier.fillMaxWidth(),
            thickness = 1.dp,
            color = VerseColors.PcBorderSubtle
        )
    }
}

/** 3D 预览底色切换小方块 */
@Composable
private fun BgToggleBtn(
    color: Color,
    active: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color,
        border = BorderStroke(
            2.dp,
            if (active) Color(0xFF1A1A1A) else Color(0x33808080)
        ),
        modifier = Modifier
            .size(28.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {}
}
