package com.verse.explorer.app.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.verse.explorer.app.host.AndroidHostPickerBridge
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
import com.verse.explorer.app.ui.host.VerseAccountDetailPage
import com.verse.explorer.app.ui.host.VerseAccountsPage
import com.verse.explorer.app.ui.theme.VerseColors
import com.verse.explorer.app.viewmodel.AccountsViewModel
import com.verse.explorer.app.viewmodel.MicrosoftLoginState
import com.verse.explorer.app.viewmodel.VerseLoginState
import com.verse.explorer.core.account.Account
import com.verse.explorer.core.account.AsyncStatus
import kotlinx.coroutines.launch

/**
 * 「账户」路由：共享页 [VerseAccountsPage] + Android 平台覆盖层。
 *
 * 共享页负责轮播卡、添加弹窗（微软 / 离线 / 外置登录 / Verse 快捷登录入口）、删除确认；
 * 平台侧保留：账户详情页（皮肤 / 披风等进阶操作）、微软与 Verse 的内置浏览器授权页、
 * 皮肤库（SkinLibraryScreen）。
 */
@Composable
internal fun AccountsRoute(navController: NavHostController) {
    val context = LocalContext.current
    val viewModel = remember {
        AccountsViewModel.shared(context.applicationContext as android.app.Application)
    }
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val msaState by viewModel.microsoftLoginState.collectAsStateWithLifecycle()
    val verseState by viewModel.verseLoginState.collectAsStateWithLifecycle()
    val verseWaiting = verseState as? VerseLoginState.Waiting
    val scope = rememberCoroutineScope()

    var pendingDelete by remember { mutableStateOf<Account?>(null) }
    var showMsaWeb by remember { mutableStateOf(false) }
    var showVerseWeb by remember { mutableStateOf(false) }
    var verseErrorText by remember { mutableStateOf<String?>(null) }
    var verseLoggedInName by remember { mutableStateOf<String?>(null) }

    // 账户详情里导入皮肤 / 披风需要系统图片选择器，只能挂在组合里，注册到桥接后由
    // AndroidAccountDetailService 转发（与 Java 包、反馈截图同一套做法）
    var pendingImagePick by remember { mutableStateOf<((Uri?) -> Unit)?>(null) }
    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        pendingImagePick?.invoke(uri)
        pendingImagePick = null
    }

    // 皮肤库由 Android 自己的页面接管（共享页据此不切内置皮肤库）
    DisposableEffect(Unit) {
        AndroidHostPickerBridge.onOpenSkinLibrary = { navController.navigate("skin_library") }
        AndroidHostPickerBridge.pickAccountImage = { mime, callback ->
            pendingImagePick = callback
            imagePicker.launch(mime)
        }
        onDispose {
            AndroidHostPickerBridge.onOpenSkinLibrary = null
            AndroidHostPickerBridge.pickAccountImage = null
        }
    }

    // 微软登录：轮询开始即弹内置浏览器；成功/失败/取消收回
    LaunchedEffect(msaState) {
        when (val state = msaState) {
            is MicrosoftLoginState.Polling -> showMsaWeb = true
            is MicrosoftLoginState.Authenticating -> showMsaWeb = true
            is MicrosoftLoginState.Success -> {
                showMsaWeb = false
                toast(context, "微软账号登录成功：${state.account.username}")
            }
            is MicrosoftLoginState.Failed -> showMsaWeb = false
            is MicrosoftLoginState.Cancelled -> showMsaWeb = false
            else -> Unit
        }
    }

    // Verse 皮肤站快捷登录：Waiting 弹内置浏览器，终态提示
    LaunchedEffect(verseState) {
        when (val state = verseState) {
            is VerseLoginState.Waiting -> showVerseWeb = true
            is VerseLoginState.Success -> {
                showVerseWeb = false
                verseLoggedInName = state.account.username
                viewModel.resetVerseLogin()
            }
            is VerseLoginState.Failed -> {
                showVerseWeb = false
                verseErrorText = state.message
                viewModel.resetVerseLogin()
            }
            is VerseLoginState.Cancelled -> showVerseWeb = false
            else -> Unit
        }
    }

    VerseAccountsPage(
        onBack = if (navController.previousBackStackEntry != null) {
            { navController.navigateUp() }
        } else null,
        detailContent = { ui, onBack ->
            val account = accounts.firstOrNull { it.id.toString() == ui.id }
            // 账户被删除后自动退出详情页（不能在组合里直接写状态，用副作用触发）
            LaunchedEffect(account) { if (account == null) onBack() }
            if (account != null) {
                // 详情页本体在共享层（VerseAccountDetailPage），皮肤 / 披风库等平台能力
                // 由 VerseAccountDetailProvider 注入（Android 实现见 host/AndroidHostServices.kt）
                VerseAccountDetailPage(
                    account = ui,
                    onBack = onBack,
                    onSelect = {
                        scope.launch {
                            viewModel.selectAccount(account.id)
                            onBack()
                        }
                    },
                    onDelete = { pendingDelete = account },
                    onOpenSkinLibrary = { navController.navigate("skin_library") }
                )
            }
        }
    )

    pendingDelete?.let { account ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = VerseColors.PcBgCard,
            titleContentColor = VerseColors.PcTextPrimary,
            textContentColor = VerseColors.PcTextSecondary,
            shape = RoundedCornerShape(12.dp),
            title = { Text("删除账户", fontWeight = FontWeight.Bold) },
            text = { Text("确定要删除账户「${account.username}」吗？此操作不可撤销。") },
            confirmButton = {
                PcButton(
                    text = "删除",
                    onClick = {
                        scope.launch { viewModel.removeAccount(account.id) }
                        pendingDelete = null
                    },
                    variant = PcButtonVariant.DANGER
                )
            },
            dismissButton = {
                PcButton(
                    text = "取消",
                    onClick = { pendingDelete = null },
                    variant = PcButtonVariant.GHOST
                )
            }
        )
    }

    // 内置浏览器 + 右下角轮询状态卡片：从右侧 1/3 屏幕滑入（不做 alpha 淡入，避免 WebView 首帧白底）
    AnimatedVisibility(
        visible = showMsaWeb,
        modifier = Modifier.fillMaxSize(),
        enter = slideInHorizontally(
            animationSpec = tween(340, easing = FastOutSlowInEasing)
        ) { it / 3 },
        exit = slideOutHorizontally(
            animationSpec = tween(340, easing = FastOutSlowInEasing)
        ) { it / 3 }
    ) {
        BackHandler {
            viewModel.cancelMicrosoftLogin()
            showMsaWeb = false
        }
        val polling = msaState as? MicrosoftLoginState.Polling
        DeviceCodeBrowserScreen(
            title = "微软登录",
            webUrl = polling?.deviceCode?.let {
                it.verificationUriComplete.ifBlank { it.verificationUri }
            }.orEmpty(),
            userCode = polling?.deviceCode?.userCode.orEmpty(),
            statusText = msaStatusText(msaState),
            onCancel = {
                viewModel.cancelMicrosoftLogin()
                showMsaWeb = false
            },
            onBack = {
                viewModel.cancelMicrosoftLogin()
                showMsaWeb = false
            }
        )
    }

    AnimatedVisibility(
        visible = showVerseWeb && verseWaiting != null,
        modifier = Modifier.fillMaxSize(),
        enter = slideInHorizontally(
            animationSpec = tween(340, easing = FastOutSlowInEasing)
        ) { it / 3 },
        exit = slideOutHorizontally(
            animationSpec = tween(340, easing = FastOutSlowInEasing)
        ) { it / 3 }
    ) {
        BackHandler {
            viewModel.cancelVerseLogin()
            showVerseWeb = false
        }
        DeviceCodeBrowserScreen(
            title = "Verse 账号登录",
            webUrl = verseWaiting?.webUrl.orEmpty(),
            userCode = verseWaiting?.code?.userCode.orEmpty(),
            statusText = verseWaiting?.status.orEmpty(),
            // 授权页没自动跳回来 / 验证码过期时，卡片上直接重新授权
            showReauthorize = true,
            // 皮肤站保留登录态：下次快捷登录不用再输一次网页账号
            clearCookiesOnExit = false,
            onReauthorize = { viewModel.restartVerseLogin() },
            onCancel = {
                viewModel.cancelVerseLogin()
                showVerseWeb = false
            },
            onBack = {
                viewModel.cancelVerseLogin()
                showVerseWeb = false
            }
        )
    }

    // 正在申请设备码（短暂，给个加载态避免点了没反应）
    if (verseState is VerseLoginState.Requesting) {
        Dialog(onDismissRequest = { viewModel.cancelVerseLogin() }) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(VerseColors.PcBgCard)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = VerseColors.PcAccent
                )
                Spacer(Modifier.width(10.dp))
                Text("正在向皮肤站申请授权码…", fontSize = 13.sp, color = VerseColors.PcTextSecondary)
            }
        }
    }

    verseLoggedInName?.let { name ->
        Dialog(onDismissRequest = { verseLoggedInName = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(VerseColors.PcBgCard)
                    .padding(18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = VerseColors.PcGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "已登录 Verse 账号",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = VerseColors.PcTextPrimary
                    )
                }
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = VerseColors.PcBgTertiary,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.AccountCircle,
                            contentDescription = null,
                            tint = VerseColors.PcAccent,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                name,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = VerseColors.PcTextPrimary
                            )
                            Text(
                                "可直接启动游戏（authlib-injector 已注入）",
                                fontSize = 10.sp,
                                color = VerseColors.PcTextMuted
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    PcButton(
                        text = "好",
                        onClick = { verseLoggedInName = null },
                        variant = PcButtonVariant.PRIMARY
                    )
                }
            }
        }
    }

    verseErrorText?.let { err ->
        Dialog(onDismissRequest = { verseErrorText = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(VerseColors.PcBgCard)
                    .padding(18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Error,
                        contentDescription = null,
                        tint = VerseColors.PcRed,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Verse 登录失败",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = VerseColors.PcTextPrimary
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(err, fontSize = 12.sp, color = VerseColors.PcTextSecondary)
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PcButton(
                        text = "重试",
                        onClick = {
                            verseErrorText = null
                            viewModel.startVerseLogin()
                        },
                        variant = PcButtonVariant.PRIMARY,
                        modifier = Modifier.weight(1f)
                    )
                    PcButton(
                        text = "关闭",
                        onClick = { verseErrorText = null },
                        variant = PcButtonVariant.OUTLINE,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/** 微软登录轮询状态文案（与旧账号页一致） */
private fun msaStatusText(state: MicrosoftLoginState): String = when (state) {
    is MicrosoftLoginState.Polling -> "等待在浏览器中完成授权..."
    is MicrosoftLoginState.Authenticating -> when (state.status) {
        AsyncStatus.GETTING_ACCESS_TOKEN -> "获取访问令牌"
        AsyncStatus.GETTING_XBL_TOKEN -> "获取 XBL 令牌"
        AsyncStatus.GETTING_XSTS_TOKEN -> "获取 XSTS 令牌"
        AsyncStatus.AUTHENTICATE_MINECRAFT -> "验证 Minecraft 基本信息"
        AsyncStatus.VERIFY_GAME_OWNERSHIP -> "验证是否拥有 Minecraft"
        AsyncStatus.GETTING_PLAYER_PROFILE -> "获取玩家账户信息"
    }
    is MicrosoftLoginState.Failed -> "登录失败，请重试"
    is MicrosoftLoginState.Cancelled -> "已取消登录"
    else -> "正在连接..."
}
