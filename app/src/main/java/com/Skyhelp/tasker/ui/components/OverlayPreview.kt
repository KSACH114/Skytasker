package com.Skyhelp.tasker.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Skyhelp.tasker.R
import com.Skyhelp.tasker.core.IconStore
import com.Skyhelp.tasker.core.Prefs

/** 软件内悬浮按钮预览：按当前档位尺寸 / 不透明度 / 自定义图标绘制 */
@Composable
fun OverlayPreview(
    sizeDp: Int,
    alpha: Float,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val ver by Prefs.changed.collectAsStateWithLifecycle()
    val size = Prefs.overlaySize(ctx)
    val bmp = remember(ver, size) { IconStore.loadOverlay(ctx, size.iconSpec) }

    Box(
        modifier = modifier
            .size(132.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "悬浮按钮预览",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(sizeDp.dp)
                    .alpha(alpha)
            )
        } else {
            Image(
                painter = painterResource(R.drawable.icon),
                contentDescription = "悬浮按钮预览",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(sizeDp.dp)
                    .alpha(alpha)
            )
        }
    }
}
