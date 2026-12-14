package com.kmab.upstream.runtime.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import kotlinx.serialization.json.JsonPrimitive

class AnswerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val occId = intent.getStringExtra(EXTRA_OCCURRENCE_ID) ?: return
        val action = intent.action ?: return
        runAsyncInContainer(context) { app ->
            val runner = app.containerOrNull()?.engineRunner ?: return@runAsyncInContainer
            when (action) {
                ACTION_YES -> runner.answer(occId, JsonPrimitive("yes"), fromNotification = true)
                ACTION_SKIP -> runner.skip(occId, fromNotification = true)
                ACTION_MEASURE -> {
                    val amt = intent.getDoubleExtra(EXTRA_AMOUNT, Double.NaN)
                    if (!amt.isNaN() && amt > 0.0) {
                        runner.answer(occId, JsonPrimitive(amt), fromNotification = true)
                    }
                }
                ACTION_MEASURE_INLINE -> {
                    val bundle = RemoteInput.getResultsFromIntent(intent)
                    val raw = bundle?.getCharSequence(KEY_INLINE_AMOUNT)?.toString()?.trim()
                    val num = raw?.toDoubleOrNull()
                    if (num != null && num > 0.0) {
                        runner.answer(occId, JsonPrimitive(num), fromNotification = true)
                    }
                }
                ACTION_END_EARLY -> runner.endEarly(occId)
            }
        }
    }

    companion object {
        const val ACTION_YES = "com.kmab.upstream.action.ANSWER_YES"
        const val ACTION_SKIP = "com.kmab.upstream.action.ANSWER_SKIP"
        const val ACTION_MEASURE = "com.kmab.upstream.action.ANSWER_MEASURE"
        const val ACTION_MEASURE_INLINE = "com.kmab.upstream.action.ANSWER_MEASURE_INLINE"
        const val ACTION_END_EARLY = "com.kmab.upstream.action.END_EARLY"

        const val EXTRA_OCCURRENCE_ID = "extra_occurrence_id"
        const val EXTRA_AMOUNT = "extra_amount"
        const val KEY_INLINE_AMOUNT = "key_inline_amount"
    }
}
