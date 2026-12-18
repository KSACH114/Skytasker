package com.Skyhelp.tasker.core.tasks

/**
 * 每日任务数据源抽象（L0-1 / L1-2）。
 *
 * 本期只接 [MockTaskSource]（示例数据，先把界面与流程跑通）；
 * 真实接口逻辑保留在 [RemoteTaskSource]，接入时只换实现，不动 UI 与服务。
 */
interface TaskSource {
    /** 拉取指定日期（yyyy-MM-dd）的任务表；失败返回 null（由 Repository 决定回退缓存） */
    suspend fun fetch(date: String): TaskDay?
}

/**
 * 示例数据源：取 2026-12-18 实测国服 4 条每日任务（来源见 docs/research-sky-elf-tasks.md）。
 * TODO 接入真实数据后删除/停用。
 */
class MockTaskSource : TaskSource {
    override suspend fun fetch(date: String): TaskDay = TaskDay(
        date = date,
        tasks = listOf(
            DailyTask(
                id = "light_20_candles",
                title = "点燃20根蜡烛",
                iconKey = DailyTask.ICON_COMPASS
            ),
            DailyTask(
                id = "recharge_by_shroom",
                title = "在荧光小菇旁恢复能量",
                iconKey = DailyTask.ICON_INTERACT
            ),
            DailyTask(
                id = "shoute_at_5_crabs",
                title = "掀翻5只螃蟹",
                iconKey = DailyTask.ICON_SPARKLE
            ),
            DailyTask(
                id = "world_quest_dusk_die",
                title = "前往暮土-边陲荒漠，重温昏厥战士的回忆",
                iconKey = DailyTask.ICON_COMPASS
            )
        )
    )
}

/**
 * 真实网络数据源 —— **本期不实现，只留接口与约定**。
 *
 * 目标 JSON（自建静态 JSON 或转接小精灵 /api/gy_mr_rw/ 后统一成这个结构）：
 * {
 *   "date": "2026-12-18",
 *   "tasks": [
 *     { "id": "light_20_candles", "title": "点燃20根蜡烛", "iconKey": "compass" }
 *   ]
 * }
 *
 * 接入时：用 HttpURLConnection 或 OkHttp GET `${baseUrl}/tasks?server=cn&date=YYYY-MM-DD`，
 * 解析成 [TaskDay]（可复用 [TaskDay.fromJson]）；超时/重试/断网回退由 Repository 兜底。
 */
class RemoteTaskSource(
    private val baseUrl: String = ""
) : TaskSource {
    override suspend fun fetch(date: String): TaskDay? {
        // TODO 接入真实任务接口（目前返回 null → Repository 回退缓存/报错）
        return null
    }
}
