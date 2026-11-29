package com.verse.explorer.app.ui.host

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.AssetIconCache
import com.verse.explorer.app.ui.components.PageHeader
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
import com.verse.explorer.app.ui.resources.RemoteImageLoader
import com.verse.explorer.app.ui.theme.VerseColors
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

/**
 * 账户页（对齐 Android 的账号卡片）：
 * 全屏横滑卡片 + 最左侧「添加账号」卡片；选中卡点开详情，
 * 未选中卡点一下直接切换。头像从完整皮肤裁剪头部（含帽子层）绘制。
 */
@Composable
fun VerseAccountsPage() {
    val service = VerseAccountProvider.service
    var accounts by remember { mutableStateOf<List<VerseAccountUi>>(emptyList()) }
    var selectedDetail by remember { mutableStateOf<VerseAccountUi?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<VerseAccountUi?>(null) }
    var showSkins by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    if (showSkins) {
        VerseSkinPage(onBack = { showSkins = false })
        return
    }

    fun refresh() {
        accounts = runCatching { service?.list() ?: emptyList() }.getOrDefault(emptyList())
    }

    LaunchedEffect(Unit) { refresh() }

    val detail = selectedDetail
    if (detail != null) {
        AccountDetailView(
            account = accounts.firstOrNull { it.id == detail.id } ?: detail,
            busy = busy,
            message = message,
            onBack = { selectedDetail = null },
            onSelect = {
                if (!busy) {
                    busy = true
                    message = null
                    service?.select(it.username) { ok, error ->
                        busy = false
                        message = if (ok) "已切换到 ${it.username}" else error
                        refresh()
                        selectedDetail = null
                    }
                }
            },
            onOpenSkinLibrary = {
                selectedDetail = null
                showSkins = true
            },
            onDelete = { pendingDelete = it }
        )
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                PageHeader(title = "账户") {
                    PcButton(
                        text = "添加账户",
                        onClick = { showAdd = true },
                        variant = PcButtonVariant.OUTLINE,
                        icon = Icons.Filled.Add
                    )
                }
                Text(
                    text = "离线账户可直接进入游戏；微软账户可使用正版皮肤与服务器",
                    fontSize = 13.sp,
                    color = VerseColors.PcTextSecondary
                )
            }

            if (service == null) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("当前平台暂未接入账户服务", fontSize = 12.sp, color = VerseColors.PcTextMuted)
                }
            } else if (accounts.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("还没有账户", fontSize = 14.sp, color = VerseColors.PcTextSecondary)
                        Spacer(Modifier.height(6.dp))
                        Text("先添加一个离线账户，或登录微软账户", fontSize = 12.sp, color = VerseColors.PcTextMuted)
                        Spacer(Modifier.height(16.dp))
                        PcButton(text = "添加账户", onClick = { showAdd = true }, icon = Icons.Filled.Add)
                    }
                }
            } else {
                val pageCount = accounts.size + 1
                val pagerState = rememberPagerState(pageCount = { pageCount })
                // 与 Android 一致：卡片固定 180x240，页间距 24；中间卡放大到 1.12，两侧缩小变暗
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    pageSize = PageSize.Fixed(204.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    pageSpacing = 12.dp
                ) { page ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        val offset = (
                            pagerState.currentPage - page + pagerState.currentPageOffsetFraction
                            ).absoluteValue.coerceIn(0f, 1f)
                        val cardModifier = Modifier
                            .size(width = 180.dp, height = 240.dp)
                            .graphicsLayer {
                                val scale = 1.12f - 0.12f * offset
                                scaleX = scale
                                scaleY = scale
                                alpha = 1f - 0.45f * offset
                            }
                        if (page == 0) {
                            AddAccountCard(modifier = cardModifier, onClick = { showAdd = true })
                        } else {
                            val account = accounts[page - 1]
                            AccountCard(
                                account = account,
                                selected = account.selected,
                                modifier = cardModifier,
                                onClick = {
                                    if (account.selected) {
                                        selectedDetail = account
                                    } else if (!busy) {
                                        busy = true
                                        message = null
                                        service?.select(account.username) { ok, error ->
                                            busy = false
                                            message = if (ok) "已切换到 ${account.username}" else error
                                            refresh()
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
                Text(
                    text = "← 左右拖动切换账号，最左侧可添加 →",
                    fontSize = 12.sp,
                    color = VerseColors.PcTextMuted,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(vertical = 12.dp)
                )
            }

            message?.let {
                Text(
                    it,
                    fontSize = 12.sp,
                    color = VerseColors.PcTextSecondary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
            }
        }
    }

    if (showAdd) {
        AddAccountDialog(
            service = service,
            busy = busy,
            onBusy = { busy = it },
            onResult = { ok, text ->
                message = text
                if (ok) {
                    showAdd = false
                    refresh()
                }
            },
            onDismiss = { showAdd = false }
        )
    }

    pendingDelete?.let { account ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除账户", color = VerseColors.PcTextPrimary) },
            text = {
                Text(
                    "确认删除「${account.username}」？该操作不可撤销。",
                    fontSize = 13.sp,
                    color = VerseColors.PcTextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    service?.delete(account.username)
                    pendingDelete = null
                    selectedDetail = null
                    refresh()
                }) { Text("删除", color = VerseColors.PcRed) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("取消", color = VerseColors.PcTextSecondary)
                }
            },
            containerColor = VerseColors.PcBgSecondary
        )
    }
}

/** 账号卡片：头像 + 用户名 + 选中时的类型胶囊（与 Android 同一版式） */
@Composable
private fun AccountCard(
    account: VerseAccountUi,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val typeLabel = when (account.type) {
        "microsoft" -> "微软账户"
        "authlib" -> "外置登录"
        else -> "离线账户"
    }
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        color = VerseColors.PcBgCard,
        border = BorderStroke(
            1.dp,
            if (selected) VerseColors.PcAccent.copy(alpha = 0.6f) else VerseColors.PcBorder
        )
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            AccountSkinAvatar(
                account = account,
                modifier = Modifier.size(110.dp),
                shape = RoundedCornerShape(28.dp)
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = account.username,
                fontSize = if (selected) 20.sp else 16.sp,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold,
                color = VerseColors.PcTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (selected) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = VerseColors.PcAccent
                ) {
                    Text(
                        text = typeLabel,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = VerseColors.PcAccentText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = account.detail.ifBlank { typeLabel },
                fontSize = 11.sp,
                color = VerseColors.PcTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AddAccountCard(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        color = VerseColors.PcBgTertiary,
        border = BorderStroke(1.dp, VerseColors.PcBorder)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                Icons.Filled.Add,
                contentDescription = null,
                tint = VerseColors.PcAccent,
                modifier = Modifier.size(60.dp)
            )
            Spacer(Modifier.height(14.dp))
            Text(
                "添加账号",
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = VerseColors.PcTextSecondary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "微软 / 离线登录",
                fontSize = 11.sp,
                color = VerseColors.PcTextMuted
            )
        }
    }
}

@Composable
private fun AccountDetailView(
    account: VerseAccountUi,
    busy: Boolean,
    message: String?,
    onBack: () -> Unit,
    onSelect: (VerseAccountUi) -> Unit,
    onOpenSkinLibrary: () -> Unit,
    onDelete: (VerseAccountUi) -> Unit
) {
    val skinImage = rememberAccountSkin(account.uuid)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        PageHeader(title = "账户详情") {
            PcButton(text = "返回", onClick = onBack, variant = PcButtonVariant.OUTLINE)
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = VerseColors.PcBgCard,
            border = BorderStroke(1.dp, VerseColors.PcBorder)
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Surface(
                    modifier = Modifier.size(width = 132.dp, height = 176.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = VerseColors.PcBgTertiary
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (skinImage != null) {
                            MinecraftSkin3D(skin = skinImage, modifier = Modifier.fillMaxSize())
                        } else {
                            AccountSkinAvatar(account = account, modifier = Modifier.size(72.dp))
                        }
                    }
                }
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            account.username,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = VerseColors.PcTextPrimary
                        )
                        if (account.selected) {
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = VerseColors.PcGreen,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (account.type == "microsoft") "微软账户" else "离线账户",
                        fontSize = 12.sp,
                        color = VerseColors.PcTextSecondary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = account.detail.ifBlank { "无附加信息" },
                        fontSize = 11.sp,
                        color = VerseColors.PcTextMuted
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = when {
                            account.type != "microsoft" -> "离线账户不支持更换皮肤，登录微软账户后可用"
                            account.uuid.isBlank() -> "点击「皮肤库」可查看并更换皮肤"
                            else -> "拖动模型可旋转查看，点「皮肤库」更换皮肤"
                        },
                        fontSize = 11.sp,
                        color = VerseColors.PcTextMuted
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PcButton(
                            text = if (busy) "切换中…" else "设为当前账户",
                            onClick = { onSelect(account) },
                            enabled = !busy && !account.selected,
                            icon = Icons.Filled.Person
                        )
                        PcButton(
                            text = "皮肤库",
                            onClick = onOpenSkinLibrary,
                            variant = PcButtonVariant.OUTLINE,
                            icon = Icons.Outlined.Palette
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PcButton(
                text = "删除账户",
                onClick = { onDelete(account) },
                variant = PcButtonVariant.DANGER,
                icon = Icons.Outlined.Delete
            )
        }
        message?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, fontSize = 12.sp, color = VerseColors.PcTextSecondary)
        }
    }
}

/**
 * 账户皮肤：微软账户从 mc-heads/crafatar 拉完整皮肤；离线账户回退内置 Steve。
 * 头像与详情页共用同一份加载结果（各自 remember）。
 */
@Composable
private fun rememberAccountSkin(uuid: String): ImageBitmap? {
    var skin by remember(uuid) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(uuid) {
        val normalized = uuid.replace("-", "")
        val remote = if (normalized.isBlank() || normalized.all { it == '0' }) {
            null
        } else {
            RemoteImageLoader.get("https://mc-heads.net/skin/$normalized")
                ?: RemoteImageLoader.get("https://crafatar.com/skins/$uuid")
        }
        skin = remote ?: AssetIconCache.get("skins/steve.png")
    }
    return skin
}

/**
 * 从 64×64 / 64×32 皮肤裁剪头部（8,8 起）并叠加帽子层（40,8），
 * 像素放大后保持清晰，和 Android 的 AccountAvatar 一致。
 */
@Composable
fun AccountSkinAvatar(
    account: VerseAccountUi,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(10.dp)
) {
    val skin = rememberAccountSkin(account.uuid)
    Box(
        modifier = modifier
            .clip(shape)
            .background(VerseColors.PcBgActive),
        contentAlignment = Alignment.Center
    ) {
        if (skin != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val dst = IntSize(size.width.roundToInt(), size.height.roundToInt())
                // 头部
                drawImage(
                    image = skin,
                    srcOffset = IntOffset(8, 8),
                    srcSize = IntSize(8, 8),
                    dstOffset = IntOffset.Zero,
                    dstSize = dst,
                    filterQuality = FilterQuality.None
                )
                // 帽子/头发层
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
                text = account.username.take(1).uppercase(),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = VerseColors.PcAccent
            )
        }
    }
}

@Composable
private fun AddAccountDialog(
    service: VerseAccountService?,
    busy: Boolean,
    onBusy: (Boolean) -> Unit,
    onResult: (Boolean, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var type by remember { mutableStateOf("offline") }
    var offlineName by remember { mutableStateOf("") }
    var localBusy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val working = busy || localBusy

    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        title = { Text("添加账户", color = VerseColors.PcTextPrimary) },
        text = {
            Column {
                MethodRow(
                    title = "离线账户",
                    desc = "无需网络，直接输入用户名",
                    selected = type == "offline",
                    onClick = { type = "offline" },
                    icon = Icons.Filled.Person
                )
                Spacer(Modifier.height(8.dp))
                MethodRow(
                    title = "Microsoft 登录",
                    desc = "使用已购买 Minecraft 的微软账户",
                    selected = type == "microsoft",
                    onClick = { type = "microsoft" },
                    icon = Icons.Filled.Email
                )
                Spacer(Modifier.height(14.dp))

                if (type == "offline") {
                    Text(
                        "只能使用字母、数字、下划线，长度 1-16",
                        fontSize = 12.sp,
                        color = VerseColors.PcTextSecondary
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = offlineName,
                        onValueChange = { offlineName = it.take(16) },
                        singleLine = true,
                        label = { Text("玩家名称") }
                    )
                } else {
                    Text(
                        "将打开微软登录流程，完成后会自动添加账户。",
                        fontSize = 12.sp,
                        color = VerseColors.PcTextSecondary
                    )
                }

                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, fontSize = 12.sp, color = VerseColors.PcRed)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !working && service != null,
                onClick = {
                    error = null
                    if (type == "offline") {
                        val name = offlineName.trim()
                        if (!name.matches(Regex("^[A-Za-z0-9_]{1,16}$"))) {
                            error = "用户名只能包含字母、数字、下划线，长度 1-16"
                            return@TextButton
                        }
                        localBusy = true
                        service?.createOffline(name) { ok, text ->
                            localBusy = false
                            if (ok) onResult(true, text ?: "已添加离线账户") else error = text ?: "添加失败"
                        }
                    } else {
                        localBusy = true
                        onBusy(true)
                        service?.loginMicrosoft { ok, text ->
                            localBusy = false
                            onBusy(false)
                            if (ok) onResult(true, text ?: "微软账户登录成功") else {
                                error = text ?: "微软登录失败"
                                onResult(false, text)
                            }
                        }
                    }
                }
            ) {
                Text(
                    if (working) "处理中…" else if (type == "offline") "创建" else "开始登录",
                    color = VerseColors.PcAccent
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !working) {
                Text("取消", color = VerseColors.PcTextSecondary)
            }
        },
        containerColor = VerseColors.PcBgSecondary
    )
}

@Composable
private fun MethodRow(
    title: String,
    desc: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) VerseColors.PcAccent.copy(alpha = 0.10f) else VerseColors.PcBgCard,
        border = if (selected) BorderStroke(1.dp, VerseColors.PcAccent) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) VerseColors.PcAccent else VerseColors.PcTextSecondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 14.sp, color = VerseColors.PcTextPrimary, fontWeight = FontWeight.SemiBold)
                Text(desc, fontSize = 11.sp, color = VerseColors.PcTextSecondary)
            }
            if (selected) {
                Text("已选择", fontSize = 11.sp, color = VerseColors.PcAccent)
            }
        }
    }
}
