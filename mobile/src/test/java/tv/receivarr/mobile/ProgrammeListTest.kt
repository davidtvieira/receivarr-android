package tv.receivarr.mobile

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import tv.receivarr.app.core.data.Look
import tv.receivarr.app.core.model.Programme
import tv.receivarr.app.support.AppTest
import tv.receivarr.mobile.ui.Programmes
import tv.receivarr.mobile.ui.MobileTheme

/** The player's list of a channel's programmes: level with the channel's row, never with a gap at its ends. */
class ProgrammeListTest : AppTest() {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    /** Hour-long programmes, the one at [on] being on now, opened from a row 200 dp down a panel 400 dp tall. */
    private fun open(count: Int, on: Int) {
        signIn()
        val now = System.currentTimeMillis()
        val list = List(count) { i -> (now + (i - on) * HOUR - HOUR / 2).let { Programme(it, it + HOUR, "Show $i") } }
        compose.setContent {
            MobileTheme(Look()) {
                Box(Modifier.height(400.dp)) {
                    Programmes(channel("1"), list, now, with(LocalDensity.current) { 200.dp.roundToPx() }, {}, {}, {})
                }
            }
        }
    }

    private fun top(title: String) = compose.onNodeWithText(title).getUnclippedBoundsInRoot().top.value

    private fun scrollTo(i: Int) { compose.onNode(hasScrollToIndexAction()).performScrollToIndex(i); compose.waitForIdle() }
    private fun startsAt(title: String, card: Int) = top(title).let { assertTrue("$title at $it, not in the card at $card", it >= card && it < card + 74) }

    @Test fun `a long list opens with the programme on now level with the channel, and ends without a gap`() {
        open(count = 30, on = 15)
        startsAt("Show 15", 200)
        scrollTo(0)
        startsAt("Show 0", 68)
        scrollTo(29)
        startsAt("Show 29", 400 - 12 - 74)
    }

    @Test fun `with little before what is on now, the first programme is at the top`() {
        open(count = 30, on = 1)
        startsAt("Show 0", 68)
        startsAt("Show 1", 68 + 74 + 6)
    }

    @Test fun `with little after it, the last one is at the bottom`() {
        open(count = 30, on = 29)
        startsAt("Show 29", 400 - 12 - 74)
    }

    private companion object { const val HOUR = 3_600_000L }
}
