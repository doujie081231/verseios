package com.verse.explorer.app.ui.host

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
import com.verse.explorer.app.ui.theme.VerseColors

/**
 * 传输页：与 PC / Android 端一致的 8 位识别码点对点互传界面。
 * 实际收发由平台层实现（iOS 走 ObjC 的 BSD socket + 信令服务）。
 */
@Composable
fun VerseTransferPage() {
    val service = VerseTransferProvider.service

    var sending by remember { mutableStateOf(false) }
    var sendFileName by remember { mutableStateOf("") }
    var sendCode by remember { mutableStateOf("") }
    var sendStatus by remember { mutableStateOf("") }
    var sendProgress by remember { mutableStateOf(-1f) }
    var sendError by remember { mutableStateOf("") }
    var sendDone by remember { mutableStateOf(false) }

    var receiveCode by remember { mutableStateOf("") }
    var saveLabel by remember { mutableStateOf(runCatching { service?.saveDirectoryLabel() }.getOrNull()) }
    var receiving by remember { mutableStateOf(false) }
    var receiveProgress by remember { mutableStateOf(-1f) }
    var receiveMsg by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    fun resetSend() {
        sending = false
        sendFileName = ""
        sendCode = ""
        sendStatus = ""
        sendProgress = -1f
        sendError = ""
        sendDone = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Text("传输", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = VerseColors.PcTextPrimary)
        Spacer(Modifier.height(4.dp))
        Text(
            "与 PC（VersePC2）互传文件，点对点直连一步到位",
            fontSize = 13.sp,
            color = VerseColors.PcTextSecondary
        )
        Spacer(Modifier.height(18.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = VerseColors.PcGlassCardBg
        ) {
            Column(Modifier.padding(18.dp)) {
                Text("免费互传", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = VerseColors.PcTextPrimary)
                Spacer(Modifier.height(4.dp))
                Text(
                    "互传功能免费使用，无需激活码；文件在两台设备间点对点直连，服务器只做信令不中转数据",
                    fontSize = 13.sp,
                    color = VerseColors.PcTextSecondary
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "安全提示：请仅传输自己有权分享的内容，勿传播违规文件；建议在可信网络环境下使用",
                    fontSize = 13.sp,
                    color = VerseColors.PcTextSecondary
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = VerseColors.PcGlassCardBg
        ) {
            Column(Modifier.padding(18.dp)) {
                Text("发送文件", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = VerseColors.PcTextPrimary)
                Spacer(Modifier.height(4.dp))
                Text(
                    "选择文件生成 8 位识别码，对方凭识别码连接后自动直传",
                    fontSize = 13.sp,
                    color = VerseColors.PcTextSecondary
                )
                Spacer(Modifier.height(14.dp))

                if (sendCode.isEmpty()) {
                    PcButton(
                        text = if (sending) "处理中…" else "选择文件并生成识别码",
                        onClick = {
                            if (!sending && service != null) {
                                sending = true
                                resetSend()
                                sending = true
                                service.pickAndSend(
                                    onName = { sendFileName = it },
                                    onCode = { sendCode = it },
                                    onStatus = { sendStatus = it },
                                    onProgress = { sendProgress = it },
                                    onDone = {
                                        sendDone = true
                                        sending = false
                                    },
                                    onError = {
                                        sendError = it
                                        sending = false
                                    }
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        enabled = !sending && service != null,
                        icon = Icons.Outlined.UploadFile
                    )
                } else {
                    Text(
                        sendCode,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = VerseColors.PcAccent,
                        letterSpacing = 6.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "把识别码告诉对方（10 分钟内有效） · 文件：$sendFileName",
                        fontSize = 12.sp,
                        color = VerseColors.PcTextMuted
                    )
                }

                if (sendStatus.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(sendStatus, fontSize = 13.sp, color = VerseColors.PcTextSecondary)
                }
                if (sendProgress >= 0f) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { sendProgress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = VerseColors.PcAccent,
                        trackColor = VerseColors.PcTextMuted.copy(alpha = 0.2f)
                    )
                }
                if (sendDone) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = VerseColors.PcGreen,
                            modifier = Modifier.width(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("传输完成，校验通过", fontSize = 13.sp, color = VerseColors.PcGreen)
                    }
                }
                if (sendError.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(sendError, fontSize = 13.sp, color = VerseColors.PcRed)
                }
                if (sendCode.isNotEmpty() || sendError.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    PcButton(
                        text = "重置",
                        onClick = { resetSend() },
                        modifier = Modifier.fillMaxWidth(),
                        variant = PcButtonVariant.OUTLINE,
                        enabled = !sending
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = VerseColors.PcGlassCardBg
        ) {
            Column(Modifier.padding(18.dp)) {
                Text("接收文件", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = VerseColors.PcTextPrimary)
                Spacer(Modifier.height(4.dp))
                Text(
                    "输入对方的 8 位识别码，选择保存位置后接收并校验",
                    fontSize = 13.sp,
                    color = VerseColors.PcTextSecondary
                )
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = receiveCode,
                    onValueChange = { receiveCode = it.uppercase().take(8) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("识别码") },
                    placeholder = { Text("8 位识别码") },
                    singleLine = true,
                    enabled = !receiving
                )
                Spacer(Modifier.height(12.dp))
                PcButton(
                    text = saveLabel ?: "选择保存位置",
                    onClick = {
                        service?.pickSaveDirectory { picked ->
                            if (picked != null) saveLabel = picked
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    variant = PcButtonVariant.OUTLINE,
                    enabled = !receiving && service != null,
                    icon = Icons.Outlined.Download
                )
                Spacer(Modifier.height(12.dp))
                PcButton(
                    text = if (receiving) "接收中…" else "开始接收",
                    onClick = {
                        if (!receiving && receiveCode.isNotBlank() && service != null) {
                            receiving = true
                            receiveProgress = -1f
                            receiveMsg = null
                            service.receive(
                                code = receiveCode.trim(),
                                onProgress = { receiveProgress = it },
                                onResult = { ok, text ->
                                    receiving = false
                                    receiveMsg = ok to text
                                }
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    enabled = !receiving && receiveCode.isNotBlank() && saveLabel != null && service != null
                )
                if (receiveProgress >= 0f) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { receiveProgress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = VerseColors.PcAccent,
                        trackColor = VerseColors.PcTextMuted.copy(alpha = 0.2f)
                    )
                }
                receiveMsg?.let { (ok, text) ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text,
                        fontSize = 13.sp,
                        color = if (ok) VerseColors.PcGreen else VerseColors.PcRed,
                        textAlign = TextAlign.Start
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Outlined.SwapHoriz,
                contentDescription = null,
                tint = VerseColors.PcTextMuted,
                modifier = Modifier.width(16.dp)
            )
            Text(
                "文件在两台设备间点对点直连，服务器只做信令不中转数据，免费使用",
                fontSize = 12.sp,
                color = VerseColors.PcTextMuted
            )
        }
        if (service == null) {
            Spacer(Modifier.height(12.dp))
            Text("当前平台暂未接入传输服务", fontSize = 12.sp, color = VerseColors.PcTextMuted)
        }
    }
}
