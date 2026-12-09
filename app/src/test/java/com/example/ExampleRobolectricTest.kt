package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.SampleAiVideoRepository
import com.example.model.AspectRatioOption
import com.example.model.VideoStyle
import com.example.model.VoiceLanguage
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches CineForge`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("CineForge", appName)
    }

    @Test
    fun `sample ai repository builds 3d cartoon storyboard and frames`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SampleAiVideoRepository(context)
        assertFalse(repo.isLiveAiEnabled)

        val draft = repo.generateStoryboard(
            prompt = "3D cartoon adventure",
            style = VideoStyle.CARTOON_3D,
            aspectRatio = AspectRatioOption.PORTRAIT_9_16,
            sceneCount = 3,
            language = VoiceLanguage.ENGLISH,
            includeVoiceover = true,
            includeCaptions = true,
            includeMotion = true
        )

        assertEquals(3, draft.scenes.size)
        assertTrue(draft.isSampleAi)
        draft.scenes.forEach { scene ->
            val path = scene.frameImagePath
            assertTrue(path != null && File(path).exists())
        }
    }
}
