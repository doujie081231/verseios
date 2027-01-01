package com.verse.explorer.app.ui.host

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Verified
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.AssetIconCache
import com.verse.explorer.app.ui.components.PageHeader
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
import com.verse.explorer.app.ui.components.RoseLoader
import com.verse.explorer.app.ui.resources.RemoteImageLoader
import com.verse.explorer.app.ui.theme.VerseColors
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.TimeMark
import kotlin.time.TimeSource

private val AcctsCardWidth = 180.dp
private val AcctsCardHeight = 240.dp
private val AcctsCardGap = 24.dp

/** 轻扫翻页的最小水平速度（px/s）：超过它就不看拖拽距离，直接翻到相邻卡片 */
private const val FLING_VELOCITY_PX = 900f

/**
 * 暗色主题卡片颜色；浅色主题回落到默认玻璃白（rgba(255,255,255,0.08/0.12) + 白边框），
 * 与 Android 版账号卡一致。
 */
private val AcctsCardBg: Color
    get() = if (VerseColors.isDark) Color(0x59121218) else Color(0x14FFFFFF)
private val AcctsCardBgSel: Color
    get() = if (VerseColors.isDark) Color(0x8C181820) else Color(0x1FFFFFFF)
private val AcctsCardBorder: Color
    get() = if (VerseColors.isDark) Color(0x14FFFFFF) else Color(0x28FFFFFF)
private val AcctsCardBorderSel: Color
    get() = if (VerseColors.isDark) Color(0x28FFFFFF) else Color(0x40FFFFFF)

private fun typeLabelOf(type: String): String = when (type) {
    "microsoft" -> "微软账户"
    "authlib" -> "外置登录"
    else -> "离线账户"
}

/** 外置登录待选角色的上下文：服务器 / 账号 / 密码 + 服务器返回的角色列表 */
private data class AuthlibPending(
    val server: String,
    val username: String,
    val password: String,
    val profiles: List<VerseAuthlibProfileUi>
)

/**
 * 账户页（等价迁移 Android 的 AccountsScreen）：
 * - 顶部「账户」标题 + 添加入口
 * - 可拖动账号轮播轨道：第一张为「添加账号」虚线卡，之后为账号卡片
 * - 左右拖动切换账号（选中卡放大 1.12，其余 0.55 透明度），上滑删除（沿 z 轴翻飞），
 *   点击选中卡进入详情，点击未选中卡直接切换
 */
@Composable
fun VerseAccountsPage(
    /** 返回入口：null = 不显示（iOS 现状） */
    onBack: (() -> Unit)? = null,
    /**
     * 平台自带的账户详情页（account, onBack）：Android 的详情页还有皮肤 / 披风等进阶操作，
     * 交给平台渲染可保证功能零丢失；null 时使用内置详情页。
     */
    detailContent: (@Composable (VerseAccountUi, onBack: () -> Unit) -> Unit)? = null
) {
    val service = VerseAccountProvider.service
    var accounts by remember { mutableStateOf<List<VerseAccountUi>>(emptyList()) }
    var detailAccount by remember { mutableStateOf<VerseAccountUi?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<VerseAccountUi?>(null) }
    var pendingProfiles by remember { mutableStateOf<AuthlibPending?>(null) }
    var showSkins by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        accounts = runCatching { service?.list() ?: emptyList() }.getOrDefault(emptyList())
    }

    fun selectAccount(account: VerseAccountUi) {
        if (busy) return
        busy = true
        message = null
        service?.select(account.username) { ok, error ->
            busy = false
            message = if (ok) "已切换到 ${account.username}" else error
            refresh()
        }
    }

    LaunchedEffect(Unit) { refresh() }

    if (showSkins) {
        VerseSkinPage(onBack = { showSkins = false })
        return
    }

    val detail = detailAccount
    if (detail != null) {
        if (detailContent != null) {
            detailContent(accounts.firstOrNull { it.id == detail.id } ?: detail) {
                detailAccount = null
                refresh()
            }
            return
        }
        AccountDetailView(
            account = accounts.firstOrNull { it.id == detail.id } ?: detail,
            busy = busy,
            message = message,
            onBack = { detailAccount = null },
            onSelect = {
                if (!busy) {
                    busy = true
                    message = null
                    service?.select(it.username) { ok, error ->
                        busy = false
                        message = if (ok) "已切换到 ${it.username}" else error
                        refresh()
                        detailAccount = null
                    }
                }
            },
            onOpenSkinLibrary = {
                // 平台接管皮肤库时（返回 true）不切内置皮肤库；各端现在都返回 false，
                // 统一进共享皮肤库页（VerseSkinPage）
                if (service?.openSkinLibrary() != true) {
                    detailAccount = null
                    showSkins = true
                }
            },
            onDelete = { pendingDelete = it }
        )
    } else {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp)) {
            PageHeader(title = "账户", compact = true) {
                PcButton(
                    text = "添加账户",
                    onClick = { showAdd = true },
                    variant = PcButtonVariant.OUTLINE,
                    icon = Icons.Filled.Add
                )
                if (onBack != null) {
                    PcButton(
                        text = "返回",
                        onClick = onBack,
                        variant = PcButtonVariant.GHOST
                    )
                }
            }

            if (service == null) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("当前平台暂未接入账户服务", fontSize = 12.sp, color = VerseColors.PcTextMuted)
                }
            } else {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    AccountCarousel(
                        accounts = accounts,
                        onAddAccount = { showAdd = true },
                        onOpenDetail = { detailAccount = it },
                        onDelete = { pendingDelete = it },
                        onSelectAccount = { selectAccount(it) }
                    )
                }
                Text(
                    text = "← 左右拖动切换账号，最左侧可添加 →",
                    fontSize = 12.sp,
                    color = VerseColors.PcTextMuted,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 12.dp)
                )
            }

            message?.let {
                Text(
                    it,
                    fontSize = 11.sp,
                    color = VerseColors.PcTextMuted,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }

    if (showAdd) {
        AddAccountDialog(
            service = service,
            onResult = { ok, text ->
                message = text
                if (ok) {
                    showAdd = false
                    refresh()
                }
            },
            onVerseQuickLogin = {
                showAdd = false
                message = null
                service?.loginVerseQuick { phase, text ->
                    when (phase) {
                        "waiting" -> message = "等待在浏览器中完成授权..."
                        "requesting" -> message = "正在向皮肤站申请授权码…"
                        "success" -> {
                            message = text?.let { "已登录 $it" } ?: "登录成功"
                            refresh()
                        }
                        "failed" -> message = text ?: "登录失败"
                        else -> Unit
                    }
                }
            },
            onAuthlibProfiles = { server, user, pass, profiles ->
                showAdd = false
                pendingProfiles = AuthlibPending(server, user, pass, profiles)
            },
            onDismiss = { showAdd = false }
        )
    }

    // 外置登录：服务器返回多个角色时先让用户选一个，再用该角色完成登录
    pendingProfiles?.let { pending ->
        var authenticating by remember(pending) { mutableStateOf(false) }
        var error by remember(pending) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { if (!authenticating) pendingProfiles = null },
            title = { Text("选择角色", color = VerseColors.PcTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        "该账号有多个角色，请选择一个继续登录。",
                        fontSize = 12.sp,
                        color = VerseColors.PcTextSecondary
                    )
                    Spacer(Modifier.height(12.dp))
                    pending.profiles.forEach { profile ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = VerseColors.PcBgTertiary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clickable(enabled = !authenticating) {
                                    authenticating = true
                                    error = null
                                    service?.completeAuthlib(
                                        pending.server,
                                        pending.username,
                                        pending.password,
                                        profile
                                    ) { ok, text ->
                                        authenticating = false
                                        if (ok) {
                                            pendingProfiles = null
                                            message = text ?: "已添加 ${profile.name}"
                                            refresh()
                                        } else {
                                            error = text ?: "登录失败"
                                        }
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(VerseColors.PcPurple.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        // 角色名可能为空（皮肤站 availableProfiles 里有 name 缺失的条目）
                                        profile.name.firstOrNull()?.uppercase() ?: "?",
                                        color = VerseColors.PcPurple,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 16.sp
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        profile.name,
                                        fontSize = 14.sp,
                                        color = VerseColors.PcTextPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        profile.id,
                                        fontSize = 11.sp,
                                        color = VerseColors.PcTextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (authenticating) {
                                    RoseLoader(
                                        modifier = Modifier.size(16.dp),
                                        size = 16.dp,
                                        color = VerseColors.PcAccent
                                    )
                                }
                            }
                        }
                    }
                    error?.let {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = VerseColors.PcRed.copy(alpha = 0.08f)
                        ) {
                            Text(
                                it,
                                fontSize = 11.sp,
                                color = VerseColors.PcRed,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = { pendingProfiles = null },
                    enabled = !authenticating
                ) { Text("取消", color = VerseColors.PcTextSecondary) }
            },
            containerColor = VerseColors.PcBgSecondary
        )
    }

    pendingDelete?.let { account ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除账户", color = VerseColors.PcTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "确定要删除账户「${account.username}」吗？此操作不可撤销。",
                    fontSize = 13.sp,
                    color = VerseColors.PcTextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    service?.delete(account.username)
                    pendingDelete = null
                    if (detailAccount?.id == account.id) detailAccount = null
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

/**
 * 账号轮播轨道（与 Android 版同一套手势与动画参数）。
 * 卡片顺序：[添加账号] + accounts；选中账号居中放大；左右拖动切换；上滑删除。
 */
@Composable
private fun AccountCarousel(
    accounts: List<VerseAccountUi>,
    onAddAccount: () -> Unit,
    onOpenDetail: (VerseAccountUi) -> Unit,
    onDelete: (VerseAccountUi) -> Unit,
    onSelectAccount: (VerseAccountUi) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val cardWpx = with(density) { AcctsCardWidth.toPx() }
    val stepPx = with(density) { (AcctsCardWidth + AcctsCardGap).toPx() }
    val ejectThresholdPx = with(density) { 40.dp.toPx() }

    // cards：null 表示「添加账号」卡片
    val cards = remember(accounts) { listOf<VerseAccountUi?>(null) + accounts }
    val maxIndex = cards.size - 1

    // 选中索引初值：选中+1；无选中但有账户 -> 1；无账户 -> 0。
    // 只按「账号数量」重建，避免切换账号时被重置回第一位。
    var currentIndex by remember(accounts.size) {
        mutableIntStateOf(
            accounts.indexOfFirst { it.selected }
                .let { if (it >= 0) it + 1 else if (accounts.isNotEmpty()) 1 else 0 }
        )
    }

    // 轨道额外偏移：拖动手势期间为拖拽量，松手后动画吸附
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var dragAccumX by remember { mutableFloatStateOf(0f) }
    var dragAccumY by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    // 最近一次拖动的水平速度（px/s）：松手时判断轻扫翻页，并作为吸附动画初速度
    var dragVelocity by remember { mutableFloatStateOf(0f) }
    var lastMark by remember { mutableStateOf<TimeMark?>(null) }
    // 吸附动画进行中：此时不用外部选中状态去改 currentIndex
    var animating by remember { mutableStateOf(false) }

    // 外部选中变化（点卡片、别处切号）时平滑跟随
    LaunchedEffect(accounts.size, accounts.firstOrNull { it.selected }?.id) {
        if (dragging || animating) return@LaunchedEffect
        val idx = accounts.indexOfFirst { it.selected }
        if (idx >= 0) {
            val target = idx + 1
            if (target != currentIndex) {
                currentIndex = target
                dragOffset = 0f
            }
        }
    }

    // 上滑删除：选中卡片沿 z 轴翻飞，动画结束后弹删除确认
    var ejectIndex by remember { mutableStateOf(-1) }
    var ejectProgress by remember { mutableFloatStateOf(0f) }

    val scope = rememberCoroutineScope()

    // 从 from 平滑吸附到 to：用弹簧而不是固定补间，初速度接上手势
    suspend fun animateOffsetTo(from: Float, to: Float, velocity: Float = 0f) {
        if (from == to) {
            dragOffset = to
            return
        }
        val anim = Animatable(from)
        anim.animateTo(
            targetValue = to,
            animationSpec = spring(
                dampingRatio = 0.85f,
                stiffness = 420f,
                visibilityThreshold = 0.5f
            ),
            initialVelocity = velocity
        ) {
            dragOffset = value
        }
        dragOffset = to
    }

    LaunchedEffect(ejectIndex) {
        if (ejectIndex >= 0) {
            val anim = Animatable(0f)
            anim.animateTo(1f, animationSpec = tween(420, easing = LinearEasing)) {
                ejectProgress = value
            }
            val target = cards.getOrNull(ejectIndex)
            ejectProgress = 0f
            ejectIndex = -1
            if (target != null) onDelete(target)
        }
    }

    // 拖动阻尼（超界反弹系数 0.25）
    fun dampedOffset(accum: Float): Float {
        val eff = currentIndex - accum / stepPx
        val maxF = maxIndex.toFloat()
        if (eff > maxF) {
            val excess = eff - maxF
            return (currentIndex - (maxF + excess * 0.25f)) * stepPx
        }
        if (eff < 0f) {
            val excess = -eff
            return (currentIndex + excess * 0.25f) * stepPx
        }
        return accum
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .pointerInput(accounts.size) {
                detectDragGestures(
                    onDragStart = {
                        dragging = true
                        dragAccumX = 0f
                        dragAccumY = 0f
                        dragVelocity = 0f
                        lastMark = null
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val now = TimeSource.Monotonic.markNow()
                        lastMark?.let { prev ->
                            val dt = prev.elapsedNow().inWholeMilliseconds.coerceAtLeast(1L)
                            // 简单低通：新采样占七成，避免单帧抖动主导末速度
                            dragVelocity = dragVelocity * 0.3f + (dragAmount.x / dt * 1000f) * 0.7f
                        }
                        lastMark = now
                        dragAccumX += dragAmount.x
                        dragAccumY += dragAmount.y
                        dragOffset = dampedOffset(dragAccumX)
                    },
                    onDragEnd = {
                        dragging = false
                        // 上滑删除：dy<-40 且正交判定
                        if (dragAccumY < -ejectThresholdPx &&
                            abs(dragAccumY) > abs(dragAccumX) * 1.1f
                        ) {
                            if (currentIndex > 0) {
                                dragOffset = 0f
                                ejectIndex = currentIndex
                            } else {
                                scope.launch {
                                    animateOffsetTo(dragOffset, 0f)
                                }
                            }
                            return@detectDragGestures
                        }
                        // 松手吸附：轻扫（速度够快）直接翻一页，否则按位置吸到最近卡片
                        val eff = (currentIndex - dragAccumX / stepPx)
                            .coerceIn(0f, maxIndex.toFloat())
                        val target = when {
                            dragVelocity <= -FLING_VELOCITY_PX -> (currentIndex + 1)
                            dragVelocity >= FLING_VELOCITY_PX -> (currentIndex - 1)
                            else -> eff.roundToInt()
                        }.coerceIn(0, maxIndex)
                        val finalDelta = (currentIndex - target) * stepPx
                        val velocityForAnim = dragVelocity
                        val switching = target != currentIndex
                        val targetCard = cards.getOrNull(target)

                        // 先把「切换账号」立刻落地，不等吸附动画跑完
                        if (switching) {
                            if (targetCard == null) {
                                onAddAccount()
                            } else {
                                onSelectAccount(targetCard)
                            }
                        }

                        scope.launch {
                            animating = true
                            animateOffsetTo(dragOffset, finalDelta, velocityForAnim)
                            if (switching) {
                                currentIndex = target
                                // 切页后轨道基准已按新下标重算，清零临时拖拽量避免二次平移
                                dragOffset = 0f
                            }
                            animating = false
                        }
                    },
                    onDragCancel = {
                        dragging = false
                        scope.launch {
                            animateOffsetTo(dragOffset, 0f)
                        }
                    }
                )
            }
    ) {
        val containerWpx = with(density) { maxWidth.toPx() }
        val cardHPx = with(density) { AcctsCardHeight.toPx() }
        val centerY = (with(density) { maxHeight.toPx() } - cardHPx) / 2f
        // 轨道左端 = 容器中心 - 卡片中心 - index*(卡宽+间距)
        val baseX = containerWpx / 2 - cardWpx / 2 - currentIndex * stepPx

        cards.forEachIndexed { i, card ->
            val isSel = i == currentIndex
            val scale by animateFloatAsState(
                targetValue = if (isSel && ejectIndex != i) 1.12f else 1f,
                animationSpec = tween(350),
                label = "accountCardScale$i"
            )
            val alpha by animateFloatAsState(
                targetValue = if (isSel && ejectIndex != i) 1f else 0.55f,
                animationSpec = tween(300),
                label = "accountCardAlpha$i"
            )
            val x = baseX + i * stepPx + dragOffset

            Box(
                modifier = Modifier
                    .offset { IntOffset(x.roundToInt(), centerY.roundToInt()) }
                    .size(AcctsCardWidth, AcctsCardHeight),
                contentAlignment = Alignment.Center
            ) {
                if (ejectIndex == i) {
                    // 上滑删除翻飞动画
                    EjectingCard(
                        modifier = Modifier.fillMaxSize(),
                        progress = ejectProgress
                    ) {
                        AccountCardContent(
                            card = card,
                            selected = true,
                            onAdd = onAddAccount,
                            onOpen = onOpenDetail
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                this.scaleX = scale
                                this.scaleY = scale
                                this.alpha = alpha
                            }
                    ) {
                        AccountCardContent(
                            card = card,
                            selected = isSel,
                            onAdd = onAddAccount,
                            onOpen = onOpenDetail,
                            onSelect = {
                                if (card != null && i != currentIndex) {
                                    scope.launch {
                                        val delta = (currentIndex - i) * stepPx
                                        animateOffsetTo(dragOffset, delta)
                                        currentIndex = i
                                        dragOffset = 0f
                                        onSelectAccount(card)
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

/** 统一的卡片内层：添加账号卡 或 账号卡 */
@Composable
private fun AccountCardContent(
    card: VerseAccountUi?,
    selected: Boolean,
    onAdd: () -> Unit,
    onOpen: (VerseAccountUi) -> Unit,
    onSelect: () -> Unit = {}
) {
    if (card == null) {
        AddAccountCard(selected = selected, onClick = onAdd)
    } else {
        // 选中卡点开详情，未选中的卡点一下直接切过去
        AccountCard(
            account = card,
            selected = selected,
            onClick = { if (selected) onOpen(card) else onSelect() }
        )
    }
}

/**
 * 上滑删除的 z 轴翻飞：
 *   0%   scale(1.12) rotateX(0)   y0
 *   40%  scale(1.18) rotateX(18)  y-30
 *   100% scale(1.3)  rotateX(72)  y-260 / opacity 0
 */
@Composable
private fun EjectingCard(
    modifier: Modifier = Modifier,
    progress: Float,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val px = { dp: Dp -> with(density) { dp.toPx() } }
    Box(
        modifier = modifier.graphicsLayer {
            val t = progress.coerceIn(0f, 1f)
            val seg1 = (t / 0.4f).coerceIn(0f, 1f)
            val seg2 = ((t - 0.4f) / 0.6f).coerceIn(0f, 1f)
            val s1 = 1.12f + (1.18f - 1.12f) * seg1
            val s2 = 1.18f + (1.3f - 1.18f) * seg2
            val rx1 = 18f * seg1
            val rx2 = 18f + (72f - 18f) * seg2
            val y1 = px(-30.dp) * seg1
            val y2 = px(-30.dp) + (px(-260.dp) - px(-30.dp)) * seg2
            // 用加大 cameraDistance 的近景透视近似 translateZ 的外翻感
            cameraDistance = 180f * density.density
            scaleX = if (t <= 0.4f) s1 else s2
            scaleY = if (t <= 0.4f) s1 else s2
            rotationX = if (t <= 0.4f) rx1 else rx2
            translationY = if (t <= 0.4f) y1 else y2
            alpha = 1f - t
        }
    ) {
        content()
    }
}

/**
 * 添加账号卡片：
 * 虚线 2.5dp + 十字 + 「添加账号」 + 登录方式提示
 */
@Composable
private fun AddAccountCard(selected: Boolean, onClick: () -> Unit) {
    val bgColor = if (selected) VerseColors.PcAccent.copy(alpha = 0.08f) else Color(0x0AFFFFFF)
    val borderColor = if (selected) VerseColors.PcAccent else VerseColors.PcBorder
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp))
            .background(bgColor)
            .drawBehind {
                drawRoundRect(
                    color = borderColor,
                    cornerRadius = CornerRadius(24.dp.toPx()),
                    style = Stroke(
                        width = 2.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                    )
                )
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Icon(
                Icons.Filled.Add,
                contentDescription = null,
                tint = if (selected) VerseColors.PcAccent else VerseColors.PcTextMuted,
                modifier = Modifier.size(60.dp)
            )
            Text(
                text = "添加账号",
                fontSize = if (selected) 22.sp else 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (selected) VerseColors.PcAccent else VerseColors.PcTextMuted
            )
            Text(
                text = if (VerseAccountProvider.service?.supportsAuthlib() == true) {
                    "微软 / 离线 / 外置登录"
                } else {
                    "微软 / 离线登录"
                },
                fontSize = 12.sp,
                color = VerseColors.PcTextMuted,
                lineHeight = 18.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * 账号卡片：
 * 头像(110dp / 28dp 圆角) + 用户名 + 选中时显示类型胶囊
 */
@Composable
private fun AccountCard(
    account: VerseAccountUi,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp))
            .background(if (selected) AcctsCardBgSel else AcctsCardBg)
            .border(
                BorderStroke(1.dp, if (selected) AcctsCardBorderSel else AcctsCardBorder),
                RoundedCornerShape(24.dp)
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(110.dp)
                    .clip(RoundedCornerShape(28.dp)),
                contentAlignment = Alignment.Center
            ) {
                AccountSkinAvatar(
                    account = account,
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(28.dp)
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 8.dp)
            ) {
                Text(
                    text = account.username,
                    fontSize = if (selected) 20.sp else 16.sp,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold,
                    color = VerseColors.PcTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (selected) {
                    // accent 胶囊
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(VerseColors.PcAccent)
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = typeLabelOf(account.type),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = VerseColors.PcAccentText
                        )
                    }
                }
            }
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
        PageHeader(title = "账户详情", compact = true) {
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
                            color = VerseColors.PcTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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
                        text = typeLabelOf(account.type),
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
                            text = if (busy) "切换中…" else "切换到此账户",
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
                text = "登出",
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

/**
 * 添加账号弹窗（对齐 Android 的分步流程）：
 *   0 选择登录方式 -> 1 填写/开始登录 -> 2 等待结果
 * iOS 端目前只接入了离线账户与 Microsoft 登录，外置登录（authlib）未接入，故不展示。
 */
@Composable
private fun AddAccountDialog(
    service: VerseAccountService?,
    onResult: (Boolean, String?) -> Unit,
    /** Verse 皮肤站快捷登录：地址已预设，由平台发起设备码并打开内置浏览器 */
    onVerseQuickLogin: () -> Unit,
    /** 外置登录取回多个角色时交给账号页弹「选择角色」 */
    onAuthlibProfiles: (server: String, username: String, password: String, profiles: List<VerseAuthlibProfileUi>) -> Unit,
    onDismiss: () -> Unit
) {
    var step by remember { mutableIntStateOf(0) }
    var type by remember { mutableStateOf("") }
    var offlineName by remember { mutableStateOf("") }
    var offlineError by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    // 外置登录（Authlib）：能力由平台声明，未接入时不出现在登录方式里
    val supportsAuthlib = remember { service?.supportsAuthlib() == true }
    val supportsVerseQuick = remember { service?.supportsVerseQuickLogin() == true }
    val verseHost = remember { service?.verseQuickServerLabel().orEmpty() }
    var authlibServer by remember { mutableStateOf(service?.authlibDefaultServer().orEmpty()) }
    var authlibUser by remember { mutableStateOf("") }
    var authlibPass by remember { mutableStateOf("") }
    var serverInfo by remember { mutableStateOf<VerseAuthlibServerUi?>(null) }
    var verifying by remember { mutableStateOf(false) }
    var authenticating by remember { mutableStateOf(false) }
    var authStatus by remember { mutableStateOf("") }
    var authError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        containerColor = VerseColors.PcBgSecondary,
        title = {
            Text(
                when (step) {
                    0 -> "添加新账户"
                    1 -> when (type) {
                        "microsoft" -> "Microsoft 登录"
                        "offline" -> "离线账户"
                        "authlib" -> "外置登录"
                        else -> "添加账户"
                    }
                    else -> "正在登录..."
                },
                color = VerseColors.PcTextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                when (step) {
                    0 -> {
                        val methods = buildList {
                            add(Triple("microsoft", "Microsoft 登录", "使用微软账户正版登录"))
                            add(Triple("offline", "离线账户", "无需网络，直接输入用户名"))
                            if (supportsAuthlib) {
                                add(Triple("authlib", "外置登录 (Authlib)", "第三方验证服务器登录"))
                            }
                        }
                        methods.forEach { (value, label, desc) ->
                            MethodRow(
                                title = label,
                                desc = desc,
                                selected = type == value,
                                icon = when (value) {
                                    "microsoft" -> Icons.Filled.Email
                                    "authlib" -> Icons.Filled.Dns
                                    else -> Icons.Filled.Person
                                },
                                accent = when (value) {
                                    "microsoft" -> VerseColors.PcAccent
                                    "authlib" -> VerseColors.PcPurple
                                    else -> VerseColors.PcTextSecondary
                                },
                                onClick = { type = value }
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                    1 -> when (type) {
                        "offline" -> {
                        Column {
                            Text(
                                "离线账户仅提供基础登录功能，无法进入正版服务器。",
                                fontSize = 13.sp,
                                color = VerseColors.PcTextSecondary
                            )
                            Spacer(Modifier.height(12.dp))
                            OutlinedTextField(
                                value = offlineName,
                                onValueChange = {
                                    offlineName = it.take(16)
                                    offlineError = null
                                },
                                label = { Text("用户名", fontSize = 12.sp) },
                                placeholder = { Text("输入游戏用户名", fontSize = 13.sp) },
                                singleLine = true,
                                isError = offlineError != null,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                "只能使用字母、数字、下划线，长度 1-16；中文或其他符号会导致单人游戏无法连接。",
                                fontSize = 11.sp,
                                color = VerseColors.PcTextMuted,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                            offlineError?.let { err ->
                                Text(
                                    err,
                                    fontSize = 11.sp,
                                    color = VerseColors.PcRed,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                    }
                        "authlib" -> {
                            Column {
                                Text(
                                    "使用第三方验证服务器登录，例如 LittleSkin、Blessing Skin 等。",
                                    fontSize = 13.sp,
                                    color = VerseColors.PcTextSecondary
                                )
                                Spacer(Modifier.height(10.dp))
                                OutlinedTextField(
                                    value = authlibServer,
                                    onValueChange = {
                                        authlibServer = it
                                        serverInfo = null
                                    },
                                    label = { Text("验证服务器地址", fontSize = 12.sp) },
                                    placeholder = { Text("https://littleskin.cn/api/yggdrasil", fontSize = 12.sp) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(6.dp))
                                PcButton(
                                    text = if (verifying) "验证中..." else "验证服务器",
                                    onClick = {
                                        if (authlibServer.isNotBlank() && !verifying) {
                                            verifying = true
                                            service?.verifyAuthlibServer(authlibServer.trim()) { info ->
                                                verifying = false
                                                serverInfo = info
                                            } ?: run { verifying = false }
                                        }
                                    },
                                    enabled = authlibServer.isNotBlank() && !verifying,
                                    variant = PcButtonVariant.OUTLINE
                                )
                                serverInfo?.let { info ->
                                    Spacer(Modifier.height(6.dp))
                                    if (info.success) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = VerseColors.PcPurple.copy(alpha = 0.06f),
                                            border = BorderStroke(
                                                1.dp,
                                                VerseColors.PcPurple.copy(alpha = 0.3f)
                                            )
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Filled.Verified,
                                                    contentDescription = null,
                                                    tint = VerseColors.PcPurple,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Column {
                                                    Text(
                                                        info.name.ifBlank { "未知服务器" },
                                                        fontSize = 12.sp,
                                                        color = VerseColors.PcTextPrimary,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    if (info.description.isNotEmpty()) {
                                                        Text(
                                                            info.description,
                                                            fontSize = 10.sp,
                                                            color = VerseColors.PcTextSecondary
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = VerseColors.PcRed.copy(alpha = 0.06f)
                                        ) {
                                            Text(
                                                "无法连接到服务器，请检查地址",
                                                fontSize = 11.sp,
                                                color = VerseColors.PcRed,
                                                modifier = Modifier.padding(10.dp)
                                            )
                                        }
                                    }
                                }
                                if (supportsVerseQuick) {
                                    Spacer(Modifier.height(12.dp))
                                    // Verse 皮肤站快捷登录：地址已预设，直接在内置浏览器里授权，无需输密码
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = VerseColors.PcAccent.copy(alpha = 0.10f),
                                        border = BorderStroke(
                                            1.dp,
                                            VerseColors.PcAccent.copy(alpha = 0.45f)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onVerseQuickLogin() }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Filled.AccountCircle,
                                                contentDescription = null,
                                                tint = VerseColors.PcAccent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    "Verse 账号登录",
                                                    fontSize = 13.sp,
                                                    color = VerseColors.PcTextPrimary,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    "已预设 $verseHost，打开内置浏览器授权",
                                                    fontSize = 10.sp,
                                                    color = VerseColors.PcTextMuted
                                                )
                                            }
                                            Text(
                                                "一键登录",
                                                fontSize = 11.sp,
                                                color = VerseColors.PcAccent,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            Modifier
                                                .weight(1f)
                                                .height(1.dp)
                                                .background(VerseColors.PcTextMuted.copy(alpha = 0.25f))
                                        )
                                        Text(
                                            "  或使用账号密码登录  ",
                                            fontSize = 10.sp,
                                            color = VerseColors.PcTextMuted
                                        )
                                        Box(
                                            Modifier
                                                .weight(1f)
                                                .height(1.dp)
                                                .background(VerseColors.PcTextMuted.copy(alpha = 0.25f))
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                } else {
                                    Spacer(Modifier.height(10.dp))
                                }
                                OutlinedTextField(
                                    value = authlibUser,
                                    onValueChange = { authlibUser = it },
                                    label = { Text("邮箱/用户名", fontSize = 12.sp) },
                                    placeholder = { Text("输入登录邮箱", fontSize = 13.sp) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = authlibPass,
                                    onValueChange = { authlibPass = it },
                                    label = { Text("密码", fontSize = 12.sp) },
                                    placeholder = { Text("输入密码", fontSize = 13.sp) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                // 登录进度与错误就地显示：登录期间留在本表单页，失败原因直接回显
                                if (authenticating) {
                                    Spacer(Modifier.height(10.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        RoseLoader(
                                            modifier = Modifier.size(14.dp),
                                            size = 14.dp,
                                            color = VerseColors.PcAccent
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            authStatus.ifEmpty { "正在登录..." },
                                            fontSize = 11.sp,
                                            color = VerseColors.PcTextSecondary
                                        )
                                    }
                                }
                                authError?.let { err ->
                                    Spacer(Modifier.height(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = VerseColors.PcRed.copy(alpha = 0.08f)
                                    ) {
                                        Text(
                                            err,
                                            fontSize = 11.sp,
                                            color = VerseColors.PcRed,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                            }
                        }
                        else -> {
                        Column {
                            Text(
                                "将打开浏览器完成微软登录，返回后会添加账户。",
                                fontSize = 13.sp,
                                color = VerseColors.PcTextSecondary
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "确保使用已购买 Minecraft Java Edition 的微软账户登录。",
                                fontSize = 11.sp,
                                color = VerseColors.PcOrange
                            )
                            error?.let {
                                Spacer(Modifier.height(10.dp))
                                Text(it, fontSize = 11.sp, color = VerseColors.PcRed)
                            }
                        }
                    }
                    }
                    else -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            RoseLoader(size = 24.dp, color = VerseColors.PcAccent)
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "正在打开浏览器完成微软登录...",
                                fontSize = 13.sp,
                                color = VerseColors.PcTextSecondary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "完成授权后返回 Verse Explorer 即可",
                                fontSize = 10.sp,
                                color = VerseColors.PcTextMuted
                            )
                            error?.let {
                                Spacer(Modifier.height(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = VerseColors.PcRed.copy(alpha = 0.08f)
                                ) {
                                    Text(
                                        it,
                                        fontSize = 11.sp,
                                        color = VerseColors.PcRed,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            when (step) {
                0 -> TextButton(
                    onClick = { step = 1 },
                    enabled = type.isNotEmpty()
                ) { Text("下一步", color = VerseColors.PcAccent) }
                1 -> TextButton(
                    enabled = if (type == "authlib") {
                        !authenticating && authlibServer.isNotBlank() &&
                            authlibUser.isNotBlank() && authlibPass.isNotBlank()
                    } else {
                        !working
                    },
                    onClick = {
                        offlineError = null
                        error = null
                        if (type == "offline") {
                            val name = offlineName.trim()
                            if (!name.matches(Regex("^[A-Za-z0-9_]{1,16}$"))) {
                                offlineError = "用户名只能包含字母、数字、下划线，长度 1-16"
                                return@TextButton
                            }
                            working = true
                            service?.createOffline(name) { ok, text ->
                                working = false
                                if (ok) {
                                    onResult(true, text ?: "已添加离线账户")
                                } else {
                                    offlineError = text ?: "添加失败"
                                }
                            }
                        } else if (type == "authlib") {
                            if (authlibServer.isNotBlank() && authlibUser.isNotBlank() && authlibPass.isNotBlank()) {
                                authenticating = true
                                authStatus = "正在验证..."
                                authError = null
                                val svc = service
                                if (svc == null) {
                                    authenticating = false
                                    authError = "外置登录不可用"
                                } else {
                                    svc.loginAuthlib(
                                        server = authlibServer.trim(),
                                        username = authlibUser.trim(),
                                        password = authlibPass,
                                        onProfiles = { profiles ->
                                            authenticating = false
                                            if (profiles.isEmpty()) {
                                                // 单角色：平台已直接完成登录
                                                onResult(true, "登录成功")
                                            } else {
                                                onAuthlibProfiles(
                                                    authlibServer.trim(),
                                                    authlibUser.trim(),
                                                    authlibPass,
                                                    profiles
                                                )
                                            }
                                        },
                                        onError = { err ->
                                            authenticating = false
                                            authError = err
                                        }
                                    )
                                }
                            }
                        } else {
                            working = true
                            step = 2
                            service?.loginMicrosoft { ok, text ->
                                working = false
                                if (ok) {
                                    onResult(true, text ?: "微软账户登录成功")
                                } else {
                                    step = 1
                                    error = text ?: "微软登录失败"
                                }
                            }
                        }
                    }
                ) {
                    Text(
                        when {
                            type == "authlib" -> "登录"
                            working -> "处理中…"
                            type == "offline" -> "添加"
                            else -> "开始登录"
                        },
                        color = VerseColors.PcAccent
                    )
                }
                else -> Unit
            }
        },
        dismissButton = {
            when (step) {
                0 -> TextButton(onClick = onDismiss) {
                    Text("取消", color = VerseColors.PcTextSecondary)
                }
                1 -> TextButton(
                    onClick = { step = 0 },
                    enabled = !working
                ) { Text("上一步", color = VerseColors.PcTextSecondary) }
                else -> Unit
            }
        }
    )
}

@Composable
private fun MethodRow(
    title: String,
    desc: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color = VerseColors.PcTextSecondary
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) VerseColors.PcAccent.copy(alpha = 0.08f) else VerseColors.PcBgCard,
        border = if (selected) BorderStroke(1.dp, VerseColors.PcAccent) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    fontSize = 14.sp,
                    color = VerseColors.PcTextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(desc, fontSize = 11.sp, color = VerseColors.PcTextSecondary)
            }
            if (selected) {
                Text("已选择", fontSize = 11.sp, color = VerseColors.PcAccent)
            }
        }
    }
}
