package com.Skyhelp.tasker.core.tasks

import org.json.JSONArray
import org.json.JSONObject

/**
 * 低门槛方案每日任务数据模型（L0-2）。
 *
 * 当前只做「任务文字展示」：server / rewardCandles 字段先预留，界面暂不使用。
 * done 固定 true —— 低门槛方案任务条统一按「已完成」黄底样式显示（K 拍板），不追踪进度。
 */
data class DailyTask(
    val id: String,
    val title: String,
    val iconKey: String = ICON_COMPASS,
    val rewardCandles: Int? = null,
    val server: String = SERVER_CN,
    val done: Boolean = true
) {
    companion object {
        const val ICON_COMPASS = "compass"
        const val ICON_SPARKLE = "sparkle"
        const val ICON_INTERACT = "interact"
        const val SERVER_CN = "cn"
        const val SERVER_GLOBAL = "global"
    }
}

/** 某一天的任务表（date 为 yyyy-MM-dd，国服按 Asia/Shanghai 换日） */
data class TaskDay(
    val date: String,
    val tasks: List<DailyTask>
) {
    fun toJson(): String {
        val root = JSONObject()
        root.put("date", date)
        val arr = JSONArray()
        tasks.forEach { t ->
            val o = JSONObject()
            o.put("id", t.id)
            o.put("title", t.title)
            o.put("iconKey", t.iconKey)
            if (t.rewardCandles != null) o.put("rewardCandles", t.rewardCandles)
            o.put("server", t.server)
            o.put("done", t.done)
            arr.put(o)
        }
        root.put("tasks", arr)
        return root.toString()
    }

    companion object {
        /** 容错解析：任何字段缺失/格式异常都返回 null，不抛异常 */
        fun fromJson(raw: String?): TaskDay? {
            if (raw.isNullOrBlank()) return null
            return try {
                val root = JSONObject(raw)
                val date = root.optString("date", "")
                if (date.isBlank()) return null
                val arr = root.optJSONArray("tasks") ?: JSONArray()
                val tasks = ArrayList<DailyTask>(arr.length())
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val title = o.optString("title", "")
                    if (title.isBlank()) continue
                    tasks.add(
                        DailyTask(
                            id = o.optString("id", "task_$i"),
                            title = title,
                            iconKey = o.optString("iconKey", DailyTask.ICON_COMPASS),
                            rewardCandles = if (o.has("rewardCandles")) o.optInt("rewardCandles", 0) else null,
                            server = o.optString("server", DailyTask.SERVER_CN),
                            done = o.optBoolean("done", true)
                        )
                    )
                }
                TaskDay(date, tasks)
            } catch (t: Throwable) {
                null
            }
        }
    }
}
