package com.verse.explorer.app.ui.host

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.verse.explorer.app.ui.components.PageHeader
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
import com.verse.explorer.app.ui.components.RoseLoader
import com.verse.explorer.app.ui.resources.RemoteImageLoader
import com.verse.explorer.app.ui.theme.VerseColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 皮肤概览页的平台能力：当前账户 UUID、是否支持换肤、导入并上传皮肤 */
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
 * 皮肤库。
 *
 * 平台接入了公开皮肤库（[VerseSkinLibraryProvider]）时渲染共享皮肤库页——与 Android 原版
 * `SkinLibraryScreen` 逐字一致：标签头、三列皮肤网格、滚动到底自动补页、点击弹 3D 预览、
 * 「切换到此皮肤」把皮肤挂到当前账号上，以及加载中 / 空库 / 加载失败 / 无账号四种态。
 *
 * 平台还没接入时（iOS 现状）退回原来的「当前皮肤」概览页，用户可见流程与迁移前一致。
 */
@Composable
fun VerseSkinPage(onBack: () -> Unit) {
    if (VerseSkinLibraryProvider.service == null) {
        VerseSkinOverviewPage(onBack = onBack)
        return
    }
    VerseSkinLibraryContent(onBack = onBack)
}

/**
 * 共享皮肤库页本体：纯 Compose，换肤与列表请求全部经 [VerseSkinLibraryService]。
 */
@Composable
private fun VerseSkinLibraryContent(onBack: () -> Unit) {
    val service = VerseSkinLibraryProvider.service
    val scope = rememberCoroutineScope()

    var accountName by remember { mutableStateOf<String?>(null) }
    var items by remember { mutableStateOf<List<VerseSkinLibraryItemUi>>(emptyList()) }
    var page by remember { mutableIntStateOf(0) }
    var total by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<VerseSkinLibraryItemUi?>(null) }
    var applying by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }

    suspend fun loadPage(next: Int) {
        val svc = service ?: return
        loading = true
        val result = runCatching { svc.loadPage(next) }
            .getOrElse { VerseSkinLibraryPageUi(page = next, error = it.message ?: "加载失败") }
        if (result.error != null) {
            error = result.error
        } else {
            items = if (next <= 1) result.items else items + result.items
            page = result.page
            total = result.total
            error = null
        }
        loading = false
    }

    LaunchedEffect(service) {
        accountName = runCatching { service?.currentAccountName() }.getOrNull()
        items = emptyList()
        page = 0
        total = 0
        error = null
        loadPage(1)
    }

    val gridState = rememberLazyGridState()
    // 接近底部时补下一页：公开皮肤可能上百条，一次拉全量既慢也给站点压力
    LaunchedEffect(gridState, page, total, items.size) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { last ->
                if (!loading && items.size < total && last >= items.size - 3) {
                    loadPage(page + 1)
                }
            }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            PageHeader(title = "皮肤库", compact = true) {
                PcButton(
                    text = "返回",
                    onClick = onBack,
                    variant = PcButtonVariant.OUTLINE
                )
            }
            Text(
                text = when {
                    accountName != null -> "将应用到 $accountName · 共 $total 款公开皮肤"
                    else -> "共 $total 款公开皮肤"
                },
                fontSize = 11.sp,
                color = VerseColors.PcTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(10.dp))

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    accountName == null -> SkinLibraryEmptyHint(
                        title = "先添加一个账号",
                        detail = "皮肤库会直接给「当前选中的账号」换肤：微软账号走官方接口、外置账号走其验证服务器、离线账号保存到本地。\n回到账户页添加账号后即可使用。"
                    )

                    error != null && items.isEmpty() -> SkinLibraryEmptyHint(
                        title = "加载失败",
                        detail = error ?: "",
                        action = "重试" to { scope.launch { loadPage(1) } }
                    )

                    items.isEmpty() && loading -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        RoseLoader(
                            modifier = Modifier.size(28.dp),
                            size = 28.dp,
                            color = VerseColors.PcAccent
                        )
                    }

                    items.isEmpty() -> SkinLibraryEmptyHint(
                        title = "皮肤库还是空的",
                        detail = "皮肤站目前没有公开皮肤。到皮肤站「皮肤库」上传并设为公开后，这里就能看到。"
                    )

                    else -> LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        state = gridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(0.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(items, key = { it.id }) { skin ->
                            SkinLibraryCell(
                                service = service,
                                skin = skin,
                                onClick = { preview = skin }
                            )
                        }
                    }
                }
            }
        }

        // 操作结果用小气泡（居中底部、限宽、自动消失），不要横跨整屏的横幅：
        // 一句「已保存为 xxx 的皮肤」铺满屏幕，看起来像弹了个大窗
        notice?.let { text ->
            LaunchedEffect(text) {
                delay(2800)
                if (notice == text) notice = null
            }
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                Surface(
                    modifier = Modifier
                        .padding(horizontal = 40.dp, vertical = 28.dp)
                        .widthIn(max = 320.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = VerseColors.PcBgCard,
                    shadowElevation = 6.dp
                ) {
                    Text(
                        text = text,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = VerseColors.PcTextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }

    preview?.let { skin ->
        // 尺寸对齐「版本下载/安装」弹窗：默认平台宽度 + 高度上限 480dp，不用百分比撑满全屏。
        // 模型区固定 1:1，高度受限时按高度缩（仍是正方形），不会出现被压扁的细条。
        var previewSkin by remember(skin.id, skin.url) { mutableStateOf<ImageBitmap?>(null) }
        LaunchedEffect(skin.id, skin.url) {
            previewSkin = RemoteImageLoader.get(skin.url)
        }
        Dialog(onDismissRequest = { if (!applying) preview = null }) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = VerseColors.PcBgSecondary,
                modifier = Modifier.heightIn(max = 480.dp)
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = skin.name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = VerseColors.PcTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = (if (skin.isSlim) "纤细模型（Alex）" else "经典模型（Steve）") + " · 拖动查看",
                        fontSize = 11.sp,
                        color = VerseColors.PcTextMuted
                    )

                    Spacer(Modifier.height(10.dp))

                    // 正方形模型容器：宽度撑满、高度上限 300dp，两者取小保证 1:1
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(VerseColors.PcBgCard),
                        contentAlignment = Alignment.Center
                    ) {
                        val tex = previewSkin
                        if (tex != null) {
                            MinecraftSkin3D(
                                skin = tex,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            RoseLoader(
                                modifier = Modifier.size(24.dp),
                                size = 24.dp,
                                color = VerseColors.PcTextMuted
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    PcButton(
                        text = if (applying) "切换中…" else "切换到此皮肤",
                        onClick = {
                            if (applying) return@PcButton
                            val svc = service
                            if (svc == null) {
                                notice = "当前平台不支持切换皮肤"
                                return@PcButton
                            }
                            applying = true
                            // 直接给「当前账号」换肤：微软走官方、外置走其验证服务器、离线落本地
                            svc.applySkin(skin) { ok, message ->
                                notice = if (ok) {
                                    "「${skin.name}」${message.orEmpty()}"
                                } else {
                                    message ?: "切换失败"
                                }
                                if (ok) runCatching { svc.refreshAccounts() }
                                applying = false
                                preview = null
                            }
                        },
                        variant = PcButtonVariant.PRIMARY,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(8.dp))

                    PcButton(
                        text = "取消",
                        onClick = { preview = null },
                        variant = PcButtonVariant.OUTLINE,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

/**
 * 皮肤卡片：展示「穿上这套皮肤后的样子」而不是一张平铺的纹理图。
 * 平台能离屏渲染人形时用预渲染位图；否则用共享 [MinecraftSkin3D] 把原纹理摆成静止站姿
 * （不自动旋转，避免一屏几十个模型同时在转）。
 */
@Composable
private fun SkinLibraryCell(
    service: VerseSkinLibraryService?,
    skin: VerseSkinLibraryItemUi,
    onClick: () -> Unit
) {
    var figure by remember(skin.id, skin.url) { mutableStateOf<ImageBitmap?>(null) }
    var texture by remember(skin.id, skin.url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(skin.id, skin.url) {
        figure = runCatching { service?.thumbnail(skin) }.getOrNull()
        if (figure == null) texture = RemoteImageLoader.get(skin.url)
    }

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(VerseColors.PcBgCard)
            .clickable(onClick = onClick)
            .padding(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(VerseColors.PcBgTertiary),
            contentAlignment = Alignment.Center
        ) {
            val fig = figure
            val tex = texture
            when {
                fig != null -> Image(
                    bitmap = fig,
                    contentDescription = skin.name,
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.None,
                    modifier = Modifier.fillMaxSize().padding(2.dp)
                )

                tex != null -> MinecraftSkin3D(
                    skin = tex,
                    modifier = Modifier.fillMaxSize().padding(2.dp),
                    autoRotate = false
                )

                // 模型没渲染好之前不铺原始纹理图（那是一张摊平的皮肤，和成品差别很大），
                // 只留骨架底色 + 菊花，渲染完直接出人形
                else -> RoseLoader(
                    modifier = Modifier.size(18.dp),
                    size = 18.dp,
                    color = VerseColors.PcTextMuted
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = skin.name,
            fontSize = 11.sp,
            color = VerseColors.PcTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SkinLibraryEmptyHint(
    title: String,
    detail: String,
    action: Pair<String, () -> Unit>? = null
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = VerseColors.PcTextPrimary
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = detail,
                fontSize = 12.sp,
                color = VerseColors.PcTextMuted,
                lineHeight = 18.sp,
                textAlign = TextAlign.Center
            )
            if (action != null) {
                Spacer(Modifier.height(16.dp))
                PcButton(
                    text = action.first,
                    onClick = action.second,
                    variant = PcButtonVariant.OUTLINE
                )
            }
        }
    }
}

/**
 * 旧版「当前皮肤」概览页（平台未接入公开皮肤库时的回落）：
 * 展示当前账户皮肤渲染图，支持导入 PNG 上传到微软账户，并提供皮肤站入口。离线账户只展示提示。
 */
@Composable
private fun VerseSkinOverviewPage(onBack: () -> Unit) {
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
                RemoteImageLoader.get("https://crafatar.com/skins/$id")
                    ?: RemoteImageLoader.get("https://mc-heads.net/skin/$id")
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
                    modifier = Modifier.size(width = 150.dp, height = 200.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = VerseColors.PcBgTertiary
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        val skinImage = preview
                        if (skinImage != null) {
                            MinecraftSkin3D(
                                skin = skinImage,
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
                            !online -> "离线账户不支持更换皮肤，登录微软账户后可用；拖动左侧模型可旋转观看"
                            uuid.isNullOrBlank() -> "登录后重新进入本页可加载皮肤预览"
                            else -> "拖动模型可旋转；支持导入 64×64 或 64×32 的 PNG 皮肤"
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
