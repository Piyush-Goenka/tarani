package com.cohelper.reminders

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.cohelper.appGraph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * One escalation step of an unanswered reminder (EscalationStep in its input), run by WorkManager at the
 * repeat or missed time. The coordinator checks whether the medicine was taken meanwhile, so a step that
 * was not cancelled in time still does nothing after "Le liya".
 */
class EscalationWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val step = EscalationQueue.stepOf(inputData) ?: return Result.success()
        val occurrence = EscalationQueue.occurrenceOf(inputData) ?: return Result.success()
        return try {
            // On the main thread, like the alarm, the card and the speak service: the voice plays from there.
            withContext(Dispatchers.Main) { applicationContext.appGraph.reminders.onEscalation(step, occurrence) }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "escalation $step failed for ${occurrence.id}", e)
            if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    private companion object {
        const val TAG = "CoHelperReminders"
        const val MAX_ATTEMPTS = 3
    }
}

/** Enqueues and cancels the two escalation steps of an occurrence in WorkManager. */
class EscalationQueue(context: Context) {

    private val context: Context = context.applicationContext

    /** The repeat at [EscalationPlan.repeatAtMillis] and the missed step at [EscalationPlan.missedAtMillis]. */
    fun enqueue(occurrence: Occurrence, plan: EscalationPlan, nowMillis: Long) {
        val work = WorkManager.getInstance(context)
        work.enqueueUniqueWork(
            repeatWorkName(occurrence.id), ExistingWorkPolicy.KEEP,
            request(EscalationStep.REPEAT, occurrence, plan.repeatAtMillis - nowMillis),
        )
        work.enqueueUniqueWork(
            missedWorkName(occurrence.id), ExistingWorkPolicy.KEEP,
            request(EscalationStep.MISSED, occurrence, plan.missedAtMillis - nowMillis),
        )
    }

    fun cancel(occurrenceId: String) {
        val work = WorkManager.getInstance(context)
        work.cancelUniqueWork(repeatWorkName(occurrenceId))
        work.cancelUniqueWork(missedWorkName(occurrenceId))
    }

    private fun request(step: EscalationStep, occurrence: Occurrence, delayMs: Long): OneTimeWorkRequest =
        OneTimeWorkRequestBuilder<EscalationWorker>()
            .setInitialDelay(delayMs.coerceAtLeast(0), TimeUnit.MILLISECONDS)
            .setInputData(dataOf(step, occurrence))
            .addTag(TAG_ESCALATION)
            .build()

    companion object {
        const val TAG_ESCALATION = "reminder-escalation"

        private const val KEY_STEP = "step"
        private const val KEY_OCCURRENCE = "occurrence_id"
        private const val KEY_REMINDER = "reminder_id"
        private const val KEY_LABEL = "label"
        private const val KEY_FIRED_AT = "fired_at"

        fun repeatWorkName(occurrenceId: String): String = "repeat-$occurrenceId"

        fun missedWorkName(occurrenceId: String): String = "missed-$occurrenceId"

        fun dataOf(step: EscalationStep, occurrence: Occurrence): Data = workDataOf(
            KEY_STEP to step.name,
            KEY_OCCURRENCE to occurrence.id,
            KEY_REMINDER to occurrence.reminderId,
            KEY_LABEL to occurrence.label,
            KEY_FIRED_AT to occurrence.firedAtMillis,
        )

        fun stepOf(data: Data): EscalationStep? =
            data.getString(KEY_STEP)?.let { name -> EscalationStep.entries.firstOrNull { it.name == name } }

        fun occurrenceOf(data: Data): Occurrence? {
            val id = data.getString(KEY_OCCURRENCE) ?: return null
            val parsed = ReminderMath.parseOccurrenceId(id)
            return Occurrence(
                id = id,
                reminderId = data.getString(KEY_REMINDER) ?: parsed?.first ?: id,
                label = data.getString(KEY_LABEL).orEmpty(),
                firedAtMillis = data.getLong(KEY_FIRED_AT, parsed?.second ?: 0L),
            )
        }
    }
}
