package com.Skyhelp.tasker.ui.navigation

import android.content.res.Configuration
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.Skyhelp.tasker.MainViewModel
import com.Skyhelp.tasker.R
import com.Skyhelp.tasker.core.Prefs
import com.Skyhelp.tasker.ui.screens.AboutScreen
import com.Skyhelp.tasker.ui.screens.BehaviorSettingsPage
import com.Skyhelp.tasker.ui.screens.CandleAdjustScreen
import com.Skyhelp.tasker.ui.screens.CandleGuardScreen
import com.Skyhelp.tasker.ui.screens.HomeScreen
import com.Skyhelp.tasker.ui.screens.PermissionOnboardingScreen
import com.Skyhelp.tasker.ui.screens.PersonalizeSettingsPage
import com.Skyhelp.tasker.ui.screens.PrivacySettingsPage
import com.Skyhelp.tasker.ui.screens.SchemeOnboardingScreen
import com.Skyhelp.tasker.ui.screens.SchemeSettingsPage
import com.Skyhelp.tasker.ui.screens.SettingsRoute
import com.Skyhelp.tasker.ui.screens.SettingsScreen
import com.Skyhelp.tasker.ui.screens.ShizukuGuideScreen
import com.Skyhelp.tasker.ui.screens.TutorialScreen
import com.Skyhelp.tasker.ui.screens.TutorialUsageScreen
import com.Skyhelp.tasker.ui.screens.WelcomeScreen
import com.Skyhelp.tasker.ui.components.WidthCappedPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class HomeTab(val labelRes: Int, val icon: ImageVector) {
    HOME(R.string.tab_home, Icons.Filled.Home),
    CANDLE(R.string.tab_candle, Icons.Filled.Favorite),
    TUTORIAL(R.string.tab_tutorial, Icons.AutoMirrored.Filled.List),
    SETTINGS(R.string.tab_settings, Icons.Filled.Settings)
}

/** 全屏二级页（设置子页 / 教程两篇 / 蜡烛遮挡区域调整 / 关于） */
private enum class SubPage {
    SETTINGS_SCHEME, SETTINGS_BEHAVIOR, SETTINGS_PERSONALIZE, SETTINGS_PRIVACY, SETTINGS_ABOUT,
    GUIDE_SHIZUKU, GUIDE_USAGE,
    CANDLE_ADJUST
}

private fun SettingsRoute.toSub(): SubPage = when (this) {
    SettingsRoute.SCHEME -> SubPage.SETTINGS_SCHEME
    SettingsRoute.BEHAVIOR -> SubPage.SETTINGS_BEHAVIOR
    SettingsRoute.PERSONALIZE -> SubPage.SETTINGS_PERSONALIZE
    SettingsRoute.PRIVACY -> SubPage.SETTINGS_PRIVACY
    SettingsRoute.ABOUT -> SubPage.SETTINGS_ABOUT
}

/** App 根：引导流程 / 主界面 */
@Composable
fun SkytaskerApp(vm: MainViewModel) {
    val context = LocalContext.current
    var oobeDone by rememberSaveable { mutableStateOf(Prefs.isOobeDone(context)) }
    var welcomeSeen by rememberSaveable { mutableStateOf(Prefs.isWelcomeSeen(context)) }

    // 冷启动 / 首次走完引导后：按偏好尝试自动开启悬浮窗、自动跳转光遇。
    // 两个动作都在 ViewModel 里做了「每进程只执行一次」保护，界面重建（旋转等）不会重复触发。
    LaunchedEffect(oobeDone) {
        if (oobeDone) {
            vm.requestAutoStartIfNeeded()
            vm.tryLaunchGameOnce()
        }
    }

    when {
        !oobeDone -> {
            // 退出重进时跳过已完成步骤：欢迎页 → 选方案 → 权限页
            val startStep = when {
                !welcomeSeen -> 0
                !Prefs.isSchemeChosen(context) -> 1
                else -> 2
            }
            OobeFlow(
                vm = vm,
                startStep = startStep,
                onWelcomeNext = {
                    Prefs.markWelcomeSeen(context)
                    welcomeSeen = true
                },
                onFinish = {
                    Prefs.markOobeDone(context)
                    oobeDone = true
                }
            )
        }

        else -> MainScreen(vm = vm)
    }
}

/** OOBE：欢迎页(0) → 选择方案(1，不重启) → 权限引导页(2) */
@Composable
private fun OobeFlow(
    vm: MainViewModel,
    startStep: Int,
    onWelcomeNext: () -> Unit,
    onFinish: () -> Unit
) {
    val context = LocalContext.current
    var step by rememberSaveable { mutableIntStateOf(startStep) }
    AnimatedContent(
        targetState = step,
        label = "oobe",
        // edge-to-edge 下避开状态栏/导航栏
        modifier = Modifier.safeDrawingPadding()
    ) { s ->
        WidthCappedPage {
            when (s) {
                0 -> WelcomeScreen(onNext = {
                    onWelcomeNext()
                    step = 1
                })

                1 -> SchemeOnboardingScreen(
                    onNext = {
                        Prefs.markSchemeChosen(context)
                        step = 2
                    },
                    onBack = { step = 0 }
                )

                else -> PermissionOnboardingScreen(
                    vm = vm,
                    onFinish = onFinish,
                    onBackToScheme = { step = 1 }
                )
            }
        }
    }
}

/**
 * 主界面（参考 KernelSU Manager 的 Material 模式）：
 * - 4 个一级页用 HorizontalPager 承载，支持左右滑动
 * - 窄屏底栏 NavigationBar / 宽屏横屏左侧 NavigationRail，选中态跟 Pager 双向同步
 * - 二级页用自定义返回栈压栈，全屏显示（隐藏底栏/侧栏），支持逐层返回
 * - 预测性返回：
 *     栈非空      → 返回 = 退栈（跟手位移进度预览）
 *     栈空且非主页 → 返回 = 动画回到第 1 个 Pager 页（主页），而不是退出 App
 *     已在主页     → 不接管，交给系统（退出 App / 回桌面）
 */
@Composable
private fun MainScreen(vm: MainViewModel) {
    val tabs = HomeTab.entries
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val stack = rememberSaveable(
        saver = listSaver(
            save = { it.toList() },
            restore = { it.toMutableStateList() }
        )
    ) { mutableStateListOf<SubPage>() }
    val backProgress = remember { Animatable(0f) }
    // 退场中的旧二级页冻结的进度：pop 瞬间新页面归零，旧页保持原位移，避免「抽搐一下再播动画」
    var exitProgress by remember { mutableFloatStateOf(0f) }

    fun push(sub: SubPage) {
        exitProgress = 0f
        scope.launch { backProgress.snapTo(0f) }
        stack.add(sub)
    }

    fun pop() {
        if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
    }

    // 官方约定：无条件调用，只用 enabled 控制是否接管
    PredictiveBackHandler(enabled = stack.isNotEmpty() || pagerState.currentPage != 0) { progressFlow ->
        try {
            progressFlow.collect { event -> backProgress.snapTo(event.progress) }
            // 手势完成
            if (stack.isNotEmpty()) {
                // 退栈：冻结当前进度给离场旧页，新页面立刻归零（顶点无跳动）
                exitProgress = backProgress.value
                backProgress.snapTo(0f)
                pop()
            } else {
                // 非主页 → 回主页：翻页与进度缓动并行（tween 无过冲）
                scope.launch { pagerState.animateScrollToPage(0) }
                backProgress.animateTo(0f, tween(220))
            }
        } catch (_: CancellationException) {
            // 手势取消：缓动回弹到 0（用 tween，不用会过冲的 spring）
            scope.launch { backProgress.animateTo(0f, tween(180)) }
        }
    }

    AnimatedContent(
        targetState = stack.lastOrNull(),
        transitionSpec = {
            if (targetState != null) {
                // 进入二级页：从右滑入 + 淡入，下层轻微左移淡出
                (slideInHorizontally { it } + fadeIn()) togetherWith
                        (slideOutHorizontally { -it / 4 } + fadeOut())
            } else {
                // 退回一级页：淡入主界面，二级页右滑淡出
                fadeIn() togetherWith (slideOutHorizontally { it } + fadeOut())
            }
        },
        label = "subPage",
        modifier = Modifier.fillMaxSize()
    ) { sub ->
        if (sub == null) {
            // 主界面（仅 Pager 非主页时的返回手势有位移预览）
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationX = backProgress.value * size.width * 0.12f }
            ) {
                MainTabs(
                    vm = vm,
                    pagerState = pagerState,
                    tabs = tabs,
                    onOpen = { push(it) }
                )
            }
        } else {
            // 当前栈顶页跟手势进度；已出栈但仍在退场动画里的旧页读冻结值，避免跳变
            val isTop = stack.lastOrNull() == sub
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = if (isTop) backProgress.value else exitProgress
                        translationX = p * size.width * 0.2f
                    }
            ) {
                if (sub == SubPage.CANDLE_ADJUST) {
                    // 调整页是强制全屏横屏的画布，不做 840dp 限宽
                    SubPageContent(sub = sub, vm = vm, onBack = { pop() })
                } else {
                    WidthCappedPage {
                        SubPageContent(sub = sub, vm = vm, onBack = { pop() })
                    }
                }
            }
        }
    }
}

/** 一级页容器：窄屏底栏 / 宽屏侧栏 + HorizontalPager */
@Composable
private fun MainTabs(
    vm: MainViewModel,
    pagerState: PagerState,
    tabs: List<HomeTab>,
    onOpen: (SubPage) -> Unit
) {
    val scope = rememberCoroutineScope()
    val cfg = LocalConfiguration.current
    val wide = cfg.screenWidthDp >= 600 || cfg.orientation == Configuration.ORIENTATION_LANDSCAPE

    val pager: @Composable (Modifier) -> Unit = { m ->
        HorizontalPager(
            state = pagerState,
            modifier = m.fillMaxSize(),
            beyondViewportPageCount = 1
        ) { page ->
            // 大屏规范：一级页内容限宽 840dp 居中（窄屏无影响）
            WidthCappedPage {
                when (tabs[page]) {
                    HomeTab.HOME -> HomeScreen(
                        vm = vm,
                        onOpenPrivacy = { onOpen(SubPage.SETTINGS_PRIVACY) }
                    )

                    HomeTab.CANDLE -> CandleGuardScreen(
                        vm = vm,
                        onAdjust = { onOpen(SubPage.CANDLE_ADJUST) }
                    )

                    HomeTab.TUTORIAL -> TutorialScreen(
                        onOpenShizuku = { onOpen(SubPage.GUIDE_SHIZUKU) },
                        onOpenUsage = { onOpen(SubPage.GUIDE_USAGE) }
                    )

                    HomeTab.SETTINGS -> SettingsScreen(onOpen = { onOpen(it.toSub()) })
                }
            }
        }
    }

    if (wide) {
        // 安全区由 Row 统一处理，NavigationRail 自身不再加 insets，避免重复留白
        Row(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            NavigationRail(windowInsets = WindowInsets(0, 0, 0, 0)) {
                tabs.forEachIndexed { index, tab ->
                    NavigationRailItem(
                        selected = pagerState.currentPage == index,
                        onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(stringResource(tab.labelRes)) }
                    )
                }
            }
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                pager(Modifier.fillMaxSize())
            }
        }
    } else {
        Scaffold(
            bottomBar = {
                NavigationBar(tonalElevation = 8.dp) {
                    tabs.forEachIndexed { index, tab ->
                        NavigationBarItem(
                            selected = pagerState.currentPage == index,
                            onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(stringResource(tab.labelRes)) }
                        )
                    }
                }
            }
        ) { pad ->
            pager(Modifier.padding(pad))
        }
    }
}

/** 二级页内容分发（返回回调统一为 pop） */
@Composable
private fun SubPageContent(sub: SubPage, vm: MainViewModel, onBack: () -> Unit) {
    when (sub) {
        SubPage.SETTINGS_SCHEME -> SchemeSettingsPage(onBack = onBack)
        SubPage.SETTINGS_BEHAVIOR -> BehaviorSettingsPage(onBack = onBack)
        SubPage.SETTINGS_PERSONALIZE -> PersonalizeSettingsPage(onBack = onBack)
        SubPage.SETTINGS_PRIVACY -> PrivacySettingsPage(vm = vm, onBack = onBack)
        SubPage.SETTINGS_ABOUT -> AboutScreen(onBack = onBack)
        SubPage.GUIDE_SHIZUKU -> ShizukuGuideScreen(onBack = onBack)
        SubPage.GUIDE_USAGE -> TutorialUsageScreen(onBack = onBack)
        SubPage.CANDLE_ADJUST -> CandleAdjustScreen(onBack = onBack)
    }
}
