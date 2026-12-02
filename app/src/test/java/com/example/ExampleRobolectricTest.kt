package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.BuiltInEqPresets
import com.example.localization.LanguageManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context matches Nexo Music`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Nexo Music", appName)
    }

    @Test
    fun `built in equalizer presets cover all 14 presets with 10 bands`() {
        assertEquals(14, BuiltInEqPresets.all.size)
        BuiltInEqPresets.all.forEach { preset ->
            assertEquals(10, preset.bandLevelsMb.size)
        }
    }

    @Test
    fun `language manager includes system default and all 12 supported languages`() {
        assertEquals(13, LanguageManager.supportedLanguages.size)
        assertTrue(LanguageManager.supportedLanguages.any { it.tag == "en" })
        assertTrue(LanguageManager.supportedLanguages.any { it.tag == "vi" })
        assertTrue(LanguageManager.supportedLanguages.any { it.isSystemDefault })
    }
}
