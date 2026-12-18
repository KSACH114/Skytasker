package com.Skyhelp.tasker.core.tasks

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** 任务面板 UI 状态 */
sealed interface TaskUiState {
    /** 正在拉取 */
    data object Loading : TaskUiState

    /** 有任务可展示；[fromCache] = true 表示当前是回退到本地缓存的数据 */
    data class Ready(val day: TaskDay, val fromCache: Boolean = false) : TaskUiState

    /** 接口返回了空任务表 */
    data class Empty(val date: String) : TaskUiState

    /** 拉取失败且无可用缓存 */
    data class Error(val message: String) : TaskUiState
}

/** 日期工具：低门槛暂只支持国服，按 Asia/Shanghai 每日 0 点换日 */
object TaskDate {
    private val TZ: TimeZone = TimeZone.getTimeZone("Asia/Shanghai")

    fun today(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        sdf.timeZone = TZ
        return sdf.format(Date())
    }
}

/**
 * 任务仓库（store）：对外只暴露 [state] 与 [refresh] / [ensureLoaded]。
 *
 * 流程（L1-4）：
 *  - 成功拿到任务 → 写缓存 → Ready(fromCache = false)
 *  - 返回空表 → Empty
 *  - 失败 → 回退缓存：有缓存 → Ready(fromCache = true)；无缓存 → Error
 */
class TaskRepository private constructor(
    context: Context,
    private val source: TaskSource
) {
    companion object {
        @Volatile
        private var instance: TaskRepository? = null

        /** 全局单例（服务与 UI 共用同一份状态） */
        fun get(context: Context): TaskRepository =
            instance ?: synchronized(this) {
                instance ?: TaskRepository(
                    context.applicationContext,
                    // TODO 接入真实接口时把这里换成 RemoteTaskSource(baseUrl)
                    MockTaskSource()
                ).also { instance = it }
            }
    }

    private val cache = TaskCache(context)
    private val mutex = Mutex()

    private val _state = MutableStateFlow<TaskUiState>(TaskUiState.Loading)
    val state: StateFlow<TaskUiState> = _state.asStateFlow()

    /** 最近一次成功加载（或失败尝试）的日期，用于跨 0 点判断是否需要重拉 */
    @Volatile
    private var loadedDate: String? = null

    /** 今天还没加载过才拉；已加载直接返回 */
    suspend fun ensureLoaded() {
        if (loadedDate == TaskDate.today()) return
        refresh()
    }

    /** 强制重新拉取（跨 0 点、手动刷新、服务启动时调用） */
    suspend fun refresh() {
        mutex.withLock {
            val date = TaskDate.today()
            _state.value = TaskUiState.Loading

            val fetched = try {
                source.fetch(date)
            } catch (t: Throwable) {
                null
            }

            when {
                fetched != null && fetched.tasks.isNotEmpty() -> {
                    cache.save(fetched)
                    loadedDate = date
                    _state.value = TaskUiState.Ready(fetched, fromCache = false)
                }

                fetched != null && fetched.tasks.isEmpty() -> {
                    loadedDate = date
                    _state.value = TaskUiState.Empty(date)
                }

                else -> {
                    // 失败：回退缓存
                    val cached = cache.load()
                    if (cached != null) {
                        loadedDate = date
                        _state.value = TaskUiState.Ready(cached, fromCache = true)
                    } else {
                        _state.value = TaskUiState.Error("今日任务暂未更新")
                    }
                }
            }
        }
    }
}
