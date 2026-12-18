package com.Skyhelp.tasker

import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Skyhelp.tasker.core.AppLog
import com.Skyhelp.tasker.core.Prefs
import com.Skyhelp.tasker.ui.navigation.SkytaskerApp
import com.Skyhelp.tasker.ui.theme.SkytaskerTheme

/**
 * 唯一的 Activity：Compose 承载 OOBE 与主界面。
 * 悬浮窗仍在 [UhidService]（保持 View 体系）。
 */
class MainActivity : ComponentActivity() {

    /** Activity 级 ViewModel：onResume 与 Compose 共用同一实例 */
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // targetSdk 35+ 强制 edge-to-edge，不开会让内容顶到状态栏底下
        enableEdgeToEdge()
        // 兜底：上次在调整页被强杀会留下「调整中」标记，启动时清零，避免拦截层永远不生效
        if (Prefs.isCandleAdjusting(this)) Prefs.setCandleAdjusting(this, false)
        AppLog.i("App 启动")

        setContent {
            // 全局外观：亮色 / 暗色 / 纯黑（设置 → 个性化 → 外观 手动选择）
            val ver by Prefs.changed.collectAsStateWithLifecycle()
            val themeMode = remember(ver) { Prefs.themeMode(this@MainActivity) }
            // 窗口底色跟随主题（纯黑 = #000000）：否则预测性返回 / 页面位移时露出的窗口底色会闪白
            SideEffect {
                val bg = when (themeMode) {
                    Prefs.ThemeMode.BLACK -> 0xFF000000.toInt()
                    Prefs.ThemeMode.DARK -> 0xFF1A1C1E.toInt()
                    Prefs.ThemeMode.LIGHT -> 0xFFFCFCFF.toInt()
                }
                window.setBackgroundDrawable(ColorDrawable(bg))
            }
            SkytaskerTheme(themeMode = themeMode) {
                SkytaskerApp(vm)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // 从系统设置页（悬浮窗授权等）返回时刷新 Shizuku / 权限状态
        vm.refresh()
    }
}
