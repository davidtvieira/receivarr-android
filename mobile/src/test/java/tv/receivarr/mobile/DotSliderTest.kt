package tv.receivarr.mobile

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tv.receivarr.mobile.ui.DotSlider

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class DotSliderTest {
    @get:Rule val compose = createComposeRule()
    private var value by mutableFloatStateOf(0.2f)

    private fun slider() = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
    /** Where the dot is, as the slider itself says. */
    private fun dot(): ProgressBarRangeInfo = slider().fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]

    @Test fun `the dot follows the finger, and what is playing`() {
        compose.setContent { Box(Modifier.width(300.dp)) { DotSlider(value, { value = it }) } }
        assertEquals(0.2f, dot().current, 0.01f)
        slider().performTouchInput {
            down(Offset(width * 0.2f, height / 2f))
            repeat(10) { moveBy(Offset(width * 0.05f, 0f)) }
        }
        compose.waitForIdle()
        assertTrue("$value", value > 0.5f)
        assertEquals(value, dot().current, 0.01f)
        slider().performTouchInput { up() }
        compose.runOnIdle { value = 0.9f }
        compose.waitForIdle()
        assertEquals(0.9f, dot().current, 0.01f)
    }
}
