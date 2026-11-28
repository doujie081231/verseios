package com.verse.explorer.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp

/**
 * 顶部导航条实际占用的宽度（由导航条自身测量后写入，供页面标题行避让使用）。
 */
object TopNavMetrics {
    var reservedWidth by mutableStateOf(236.dp)
}
