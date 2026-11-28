package com.verse.explorer.app.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.AssetIconCache
import com.verse.explorer.app.ui.theme.VerseColors
import com.verse.explorer.cardgrid.state.CardGridState

/**
 * 主页页面内容：整页均为可自定义排布的卡片网格，
 * 账户、当前版本、启动入口与已固定的版本全部是卡片组件。
 * 平台壳只需提供 [CardGridState] 与 [com.verse.explorer.app.ui.home.LocalHomeHub] 等状态。
 */
@Composable
fun HomePageContent(
    gridState: CardGridState,
    modifier: Modifier = Modifier
) {
    val homeScrollState = rememberScrollState()
    // 视口高度（滚动容器「外」测到的父约束高度）。
    // 原实现用滚动容器内部内容的 onSizeChanged 当屏幕高度传给网格，而网格高度又依赖这个值，
    // 结果是「内容高 → 边界变高 → 内容更高」，主页就被撑得能一直往下滑。
    var viewportHeightPx by remember { mutableStateOf(0f) }
    // 忽略刘海/全屏时状态栏隐藏，系统内边距会归零导致内容贴到屏幕顶端；
    // 这里保留最小顶部留白，使全屏开关前后主页顶部的间距保持一致
    val safeTop = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    val topPadding = if (safeTop < 24.dp) 24.dp else safeTop

    val density = LocalDensity.current
    val topPaddingPx = with(density) { topPadding.toPx() }
    val contentPaddingPx = with(density) { 20.dp.toPx() } // 上下各 10dp
    val gridViewportPx = (viewportHeightPx - topPaddingPx - contentPaddingPx).coerceAtLeast(0f)

    // 主页是「卡片桌面」而不是列表：卡片没有超出一屏时不该能上下拖动。
    // 只有内容确实放不下（需要往下排卡片）时才启用滚动，拖拽自动滚动也因此仍可用。
    val canScroll = gridViewportPx > 0f && gridState.gridHeightPx() > gridViewportPx + 1f

    Box(
        modifier = modifier
            .fillMaxSize()
            // 横屏刘海/手势条避让：左右与底部交给系统安全区，顶部按最小留白单独处理
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { viewportHeightPx = it.height.toFloat() }
                .padding(top = topPadding)
                .verticalScroll(homeScrollState, enabled = canScroll)
                .padding(horizontal = 24.dp, vertical = 10.dp)
        ) {
            VerseHomeGrid(
                state = gridState,
                outerScrollState = homeScrollState,
                modifier = Modifier.fillMaxWidth(),
                screenBoundsHeightPx = gridViewportPx
            )
            // 底部留出品牌标识（左下角 Verse App）的高度，避免卡片贴到它上面
            Spacer(Modifier.height(26.dp))
        }

        // 左下角品牌标识：样式取自 VersePC2 启动页标题（font-weight 800、-0.03em 字距，
        // 前半为主色文字、后半为「主色 → 次要色」的水平渐变）。
        // 纯文本无手势，不会挡住下面可拖动的卡片网格。
        VerseBrandMark(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 24.dp, bottom = 10.dp)
        )
    }
}

/**
 * 「Verse App」品牌标识：对应 VersePC2 的 `#splash-title` / `#splash-title-accent`。
 * 前半为常规主色，后半用水平渐变裁切到文字上（Compose 用 SpanStyle(brush=…) 实现）。
 */
@Composable
fun VerseBrandMark(modifier: Modifier = Modifier) {
    val accent = Brush.horizontalGradient(
        colors = listOf(VerseColors.PcTextPrimary, VerseColors.PcTextMuted)
    )
    Text(
        text = buildAnnotatedString {
            withStyle(
                SpanStyle(
                    color = VerseColors.PcTextPrimary,
                    fontWeight = FontWeight.ExtraBold
                )
            ) { append("Verse ") }
            withStyle(
                SpanStyle(
                    brush = accent,
                    fontWeight = FontWeight.ExtraBold
                )
            ) { append("App") }
        },
        fontSize = 19.sp,
        letterSpacing = (-0.6).sp,
        modifier = modifier
    )
}

/**
 * 头像:未登录显示虚线"添加账号"框;已登录显示平台注入的皮肤头部。
 * 不内建点击手势:点按由账户卡片内容统一处理,长按拖拽由网格容器处理,
 * 内部任何手势消费都会让网格的长按会话失效。
 */
@Composable
fun HomeAvatar(
    hasAccount: Boolean,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)
    val sizeModifier = modifier.fillMaxSize()
    val avatarSlot = LocalHomeAvatar.current
    if (hasAccount && avatarSlot != null) {
        Box(modifier = sizeModifier.clip(shape)) {
            avatarSlot(Modifier.fillMaxSize())
        }
    } else {
        // 无账户:虚线框 + 十字 + 添加账号
        Box(
            modifier = sizeModifier
                .clip(shape)
                .background(Color(0x0BFFFFFF)),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = null,
                    tint = VerseColors.PcTextMuted,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(Modifier.height(6.dp))
                Text("添加账号", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = VerseColors.PcTextMuted)
            }
            // 虚线边框
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(shape)
                    .background(Color.Transparent)
                    .then(Modifier.border(2.5.dp, VerseColors.PcBorder, shape))
            )
        }
    }
}

/**
 * 版本图标:优先平台自定义图标(Android 为整合包作者图标),
 * 其次加载器图标(hint/名称),最后按版本类型回退(grass/cobblestone/old)
 */
@Composable
fun HomeVersionIcon(
    version: HomeVersionUi,
    size: Dp,
    reloadKey: Int = 0
) {
    // 平台自定义图标（Android 读取 versions/<id>/modpack_icon.png）
    val customIcon = remember(version.id, reloadKey) {
        HomeVersionIconLoader.loader?.invoke(version.id)
    }
    val lower = version.id.lowercase()
    val hint = version.loaderHint?.lowercase()
    val loaderAsset = hint?.let { h ->
        when (h) {
            "fabric" -> "icons/loader_icon_fabric.png"
            "quilt" -> "icons/loader_icon_quilt.png"
            "neoforge" -> "icons/loader_icon_neoforge.png"
            "forge" -> "icons/loader_icon_forge.png"
            "optifine" -> "icons/loader_icon_optifine.png"
            else -> null
        }
    } ?: when {
        lower.contains("fabric") -> "icons/loader_icon_fabric.png"
        lower.contains("quilt") -> "icons/loader_icon_quilt.png"
        lower.contains("neoforge") -> "icons/loader_icon_neoforge.png"
        lower.contains("forge") -> "icons/loader_icon_forge.png"
        lower.contains("optifine") -> "icons/loader_icon_optifine.png"
        else -> null
    }
    val iconAssetPath = loaderAsset ?: when (version.kind) {
        HomeVersionKind.SNAPSHOT -> "icons/version_icon_cobblestone.png"
        HomeVersionKind.OLD -> "icons/version_icon_old.png"
        HomeVersionKind.RELEASE -> "icons/version_icon_grass.png"
    }
    val iconBg = when (version.kind) {
        HomeVersionKind.SNAPSHOT -> VerseColors.PcOrange.copy(alpha = 0.15f)
        HomeVersionKind.OLD -> VerseColors.PcPurple.copy(alpha = 0.15f)
        HomeVersionKind.RELEASE -> VerseColors.PcGreen.copy(alpha = 0.15f)
    }
    // 共享缓存：主页卡片与列表行复用同一份解码结果
    val assetBitmap = remember(iconAssetPath) {
        AssetIconCache.get(iconAssetPath)
    }
    val iconBitmap = customIcon ?: assetBitmap
    Box(
        modifier = Modifier.size(size).clip(RoundedCornerShape(6.dp)).background(iconBg),
        contentAlignment = Alignment.Center
    ) {
        if (iconBitmap != null) {
            Image(
                bitmap = iconBitmap,
                contentDescription = null,
                modifier = Modifier.size(size * 0.9f),
                contentScale = ContentScale.Fit
            )
        }
    }
}

/**
 * 加载器徽章(原版/Forge/Fabric/NeoForge/整合包等)。
 * 优先读取 json 解析出的加载器(loaderHint),否则按版本名推断
 */
@Composable
fun HomeLoaderBadge(version: HomeVersionUi) {
    val hint = version.loaderHint?.lowercase()
    val (badge, color) = if (!hint.isNullOrBlank()) {
        when (hint) {
            "fabric" -> "Fabric" to VerseColors.ForgeColor
            "quilt" -> "Quilt" to VerseColors.PcAccent
            "neoforge" -> "NeoForge" to VerseColors.PcOrange
            "forge" -> "Forge" to VerseColors.PcOrange
            "optifine" -> "OptiFine" to VerseColors.PcYellow
            else -> "原版" to VerseColors.PcTextSecondary
        }
    } else {
        val lower = version.id.lowercase()
        when {
            lower.contains("fabric") -> "Fabric" to VerseColors.ForgeColor
            lower.contains("forge") -> "Forge" to VerseColors.PcOrange
            lower.contains("neoforge") -> "NeoForge" to VerseColors.PcOrange
            lower.contains("modpack") || lower.contains("整合") -> "整合包" to VerseColors.PcGreen
            else -> "原版" to VerseColors.PcTextSecondary
        }
    }
    Surface(shape = RoundedCornerShape(3.dp), color = color.copy(alpha = 0.15f)) {
        Text(
            text = badge,
            fontSize = 9.sp,
            color = color,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
        )
    }
}
