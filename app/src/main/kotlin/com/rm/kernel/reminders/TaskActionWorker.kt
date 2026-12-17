package com.rm.kernel.reminders

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.rm.kernel.data.schedule.ScheduleCache
import com.rm.kernel.data.schedule.ScheduleRepository
import com.rm.kernel.data.schedule.StatusResult
import com.rm.kernel.widget.WidgetUpdater

class TaskActionWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    companion object {
        const val INPUT_TASK_ID = "input_task_id"
        const val INPUT_ACTION = "input_action"
    }

    override suspend fun doWork(): Result {
        val taskId = inputData.getString(INPUT_TASK_ID) ?: return Result.failure()
        val action = inputData.getString(INPUT_ACTION) ?: return Result.failure()

        return when (action) {
            "done" -> {
                val result = ScheduleRepository.setStatus(taskId, "done")
                when (result) {
                    is StatusResult.Ok -> {
                        val cached = ScheduleCache.read()
                        val schedule = cached?.schedule?.takeIf { it.findTask(taskId) != null }
                        if (cached != null && schedule != null) {
                            ScheduleCache.write(
                                schedule.updateTask(taskId) { it.copy(status = result.serverStatus ?: "done") },
                                cached.savedAtMillis
                            )
                        } else {
                            WidgetUpdater.updateAllWidgets(applicationContext)
                        }
                        Result.success()
                    }
                    is StatusResult.Locked -> {
                        // Item is not actionable (409) - don't retry
                        Result.failure()
                    }
                    is StatusResult.Failed -> {
                        // Network error or other failure - retry
                        Result.retry()
                    }
                }
            }
            else -> Result.failure()
        }
    }
}