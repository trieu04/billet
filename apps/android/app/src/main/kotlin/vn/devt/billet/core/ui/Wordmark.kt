package vn.devt.billet.core.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val WIDTH = 422.33f
private const val HEIGHT = 140f
private val Strokes = listOf(
    "M50 109A41 41 0 0 1 91 150A41 41 0 0 1 50 191H9V150A41 41 0 0 1 50 109Z",
    "M9 60V150",
    "M132.9 100V200",
    "M174.8 60V200",
    "M216.7 60V200",
    "M258.6 150H336.6A39 39 0 1 0 326.92 175.72",
    "M380.33 72V167A24 24 0 0 0 404.33 191H422.33",
    "M360.33 109H420.33",
)

/** Wordmark đã chốt trong docs/brand/logo.md. */
@Composable
fun Wordmark(modifier: Modifier = Modifier, height: Dp = 28.dp) {
    val ink = Billet.colors.text
    val paths = remember { Strokes.map { PathParser().parsePathString(it).toPath() } }
    Canvas(
        modifier
            .size(height * (WIDTH / HEIGHT), height)
            .semantics {
                contentDescription = "Billet"
                role = Role.Image
            },
    ) {
        val factor = size.height / HEIGHT
        withTransform({
            scale(factor, factor, Offset.Zero)
            translate(0f, -60f)
        }) {
            paths.forEach { drawPath(it, ink, style = Stroke(18f)) }
            drawRect(ink, Offset(122.46f, 71.66f), Size(20.88f, 20.88f))
            drawCircle(Color(0xFFE3705A), 17.6f, Offset(50f, 150f))
        }
    }
}
