package tv.receivarr.app.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * The app's one type scale. Every piece of text uses one of these sizes; nothing
 * sets its own fontSize (the `checkTypeScale` build check fails if anything does).
 * A call site may change the weight or colour (`Theme.type.body.copy(fontWeight = …)`),
 * never the size. Sizes are dp-scale for a 1080p TV (960 × 540 dp, 1 dp = 2 px):
 * multiply by 2 for the px at 1080p.
 *
 *   display 30   page heroes, big numbers
 *   h1      22   hero card titles
 *   h2      18   dialog and page titles, the player's programme title
 *   h3      14   row and section titles, the player's channel line
 *   body    11   everything else: running text, buttons, card titles, metadata, pills
 *                (the smallest size: nothing smaller reads from the sofa)
 */
class AppType {
    // The scale.
    val display = TextStyle(fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold)
    val h1 = TextStyle(fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
    val h2 = TextStyle(fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold)
    val h3 = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold)
    val body = TextStyle(fontSize = 11.sp, lineHeight = 15.5.sp)

    // Roles: a step of the scale with a set weight.
    val cardTitle = body.copy(fontWeight = FontWeight.Medium)
    val button = body.copy(fontWeight = FontWeight.Medium)
    val pill = body.copy(fontWeight = FontWeight.SemiBold)
    val label = body.copy(letterSpacing = 0.06.em, fontWeight = FontWeight.SemiBold)
}

val AppTypography = AppType()
