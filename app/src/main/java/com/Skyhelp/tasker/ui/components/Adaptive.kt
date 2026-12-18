package com.Skyhelp.tasker.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Material 3 大屏规范：内容区域限宽并居中。
 *
 * 参考 Google Material Design（large screen / window size class）：
 * 展开宽度下单栏内容不超过 840dp，过宽会造成阅读与操作困难（横屏平板、桌面模式尤其明显）。
 */
object AdaptiveSpec {
    val ContentMaxWidth: Dp = 840.dp
}

/** 把页面内容限制在 [maxWidth] 内并水平居中；窗口比它窄时保持原样铺满 */
@Composable
fun WidthCappedPage(
    modifier: Modifier = Modifier,
    maxWidth: Dp = AdaptiveSpec.ContentMaxWidth,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = maxWidth)
                .fillMaxSize()
        ) {
            content()
        }
    }
}
