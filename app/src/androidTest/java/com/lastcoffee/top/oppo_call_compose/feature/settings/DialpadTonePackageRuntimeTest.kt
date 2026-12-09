package com.lastcoffee.top.oppo_call_compose.feature.settings

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.net.Uri
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.lastcoffee.top.oppo_call_compose.data.ConfigurationPackage
import com.lastcoffee.top.oppo_call_compose.data.ManualCallDatabase
import com.lastcoffee.top.oppo_call_compose.data.ManualCallStore
import com.lastcoffee.top.oppo_call_compose.data.PhoneExtrasStore
import com.lastcoffee.top.oppo_call_compose.data.RingbackBadgeStore
import com.lastcoffee.top.oppo_call_compose.model.CallAudioMode
import com.lastcoffee.top.oppo_call_compose.model.CallMediaEntry
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.UUID
import java.util.zip.ZipFile

class DialpadTonePackageRuntimeTest {
    @Test
    fun packageRestoresSwitchAndOmitsObsoleteUploadedKeySounds() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val prefix = "tone_switch_${UUID.randomUUID()}_"
        val root = File(app.cacheDir, prefix).apply { mkdirs() }
        val context = object : ContextWrapper(app) {
            override fun getApplicationContext(): Context = this
            override fun getCacheDir(): File = root
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
                super.getSharedPreferences(prefix + name, mode)
        }
        val db = Room.inMemoryDatabaseBuilder(app, ManualCallDatabase::class.java).build()
        try {
            val calls = ManualCallStore(context, db)
            val extras = PhoneExtrasStore(context)
            val badges = RingbackBadgeStore(context)
            calls.addMedia(CallMediaEntry("legacy-key", CallAudioMode.DIALPAD_TONE, "旧按键音", "/missing/legacy.wav", "audio/wav"))
            extras.setDialpadToneEnabled(true)
            val packager = ConfigurationPackage(context, calls, extras, badges)
            val archive = packager.createShareFile()
            ZipFile(archive).use { zip ->
                val manifest = JSONObject(zip.getInputStream(zip.getEntry("manifest.json")).bufferedReader().readText())
                assertTrue(manifest.getJSONObject("phoneExtras").getBoolean("dialpadToneEnabled"))
                assertFalse(manifest.getJSONObject("phoneExtras").has("dialpadToneMediaId"))
                assertEquals(0, manifest.getJSONArray("media").length())
            }
            extras.setDialpadToneEnabled(false)
            packager.applyImport(packager.prepareImport(Uri.fromFile(archive)))
            assertTrue(extras.settings.value.dialpadToneEnabled)
            assertTrue(calls.exportTransferState().mediaEntries.isEmpty())
        } finally {
            db.close()
            listOf("phone_extras", "ringback_badge_rules").forEach { app.deleteSharedPreferences(prefix + it) }
            root.deleteRecursively()
        }
    }
}
