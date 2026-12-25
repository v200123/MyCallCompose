package com.lastcoffee.top.oppo_call_compose.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lastcoffee.top.oppo_call_compose.model.CallAudioMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RingingDurationStoreRuntimeTest {
    @Test fun durationOverridesSurviveReloadAndTransferWithoutChangingExistingRules() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, ManualCallDatabase::class.java).build()
        try {
            val store = ManualCallStore(context, database)
            store.setSelectedAudioMode(CallAudioMode.RINGBACK)
            store.saveCallStatuses(store.configuration().statuses.map { rule ->
                when (rule.id) {
                    "waiting" -> rule.copy(durationSeconds = 19, audioPlayCount = 3, useDefaultPromptWait = false)
                    "no_answer" -> rule.copy(waitBeforePromptSeconds = 6)
                    "active" -> rule.copy(displayText = "已接通")
                    else -> rule
                }
            })
            val original = store.configuration()
            val waiting = original.statuses.single { it.id == "waiting" }
            fun expected(ringback: Int?, tone: Int?) = original.copy(
                statuses = original.statuses.map {
                    if (it == waiting) it.copy(ringbackSeconds = ringback, toneSeconds = tone) else it
                },
            )

            store.setRingingDurations(ringbackSeconds = 45, toneSeconds = 28)
            val reloaded = ManualCallStore(context, database)
            assertEquals(expected(45, 28), reloaded.configuration())
            val transferred: CallTransferState = reloaded.exportTransferState()

            reloaded.setRingingDurations(ringbackSeconds = null, toneSeconds = 28)
            assertEquals(expected(null, 28), reloaded.configuration())
            reloaded.setRingingDurations(ringbackSeconds = 45, toneSeconds = null)
            assertEquals(expected(45, null), reloaded.configuration())
            reloaded.setRingingDurations(ringbackSeconds = null, toneSeconds = null)
            assertEquals(original, ManualCallStore(context, database).configuration())
            val withoutOverrides = reloaded.exportTransferState()

            reloaded.replaceTransferState(transferred)
            assertEquals(expected(45, 28), reloaded.configuration())
            reloaded.replaceTransferState(withoutOverrides)
            assertEquals(original, reloaded.configuration())
        } finally {
            database.close()
        }
    }
}
