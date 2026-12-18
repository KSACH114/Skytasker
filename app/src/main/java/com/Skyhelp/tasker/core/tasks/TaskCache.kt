package com.Skyhelp.tasker.core.tasks

import android.content.Context
import android.content.SharedPreferences

/**
 * 任务表本地缓存（L1-4）：缓存上次成功拉取的 TaskDay。
 * 断网/接口失败时由 [TaskRepository] 回退到缓存，并标记「缓存过期」。
 */
class TaskCache(context: Context) {

    companion object {
        private const val PREFS = "task_cache"
        private const val KEY_DATE = "cache_date"
        private const val KEY_JSON = "tasks_json"
    }

    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): TaskDay? = try {
        val day = TaskDay.fromJson(sp.getString(KEY_JSON, null))
        if (day == null || day.tasks.isEmpty()) null else day
    } catch (t: Throwable) {
        null
    }

    fun save(day: TaskDay) {
        try {
            sp.edit()
                .putString(KEY_DATE, day.date)
                .putString(KEY_JSON, day.toJson())
                .apply()
        } catch (t: Throwable) {
            // 忽略：缓存写失败不影响展示
        }
    }

    fun clear() {
        sp.edit().remove(KEY_DATE).remove(KEY_JSON).apply()
    }
}
