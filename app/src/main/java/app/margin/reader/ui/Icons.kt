package app.margin.reader.ui

import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color

/** Hand-drawn tool icons (24dp grid) so the palette reads like a pen case. */
object ToolIcons {
    private fun icon(name: String, fill: String? = null, stroke: String? = null, strokeWidth: Float = 2f): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        if (fill != null) b.addPath(addPathNodes(fill), fill = SolidColor(Color.Black))
        if (stroke != null) b.addPath(
            addPathNodes(stroke), stroke = SolidColor(Color.Black),
            strokeLineWidth = strokeWidth, strokeLineCap = StrokeCap.Round,
        )
        return b.build()
    }

    val Pen: ImageVector by lazy {
        icon("Pen",
            fill = "M4,20 L4.6,16.4 L15.2,5.8 L18.2,8.8 L7.6,19.4 Z M16.3,4.7 L17.6,3.4 C18.1,2.9 18.9,2.9 19.4,3.4 L20.6,4.6 C21.1,5.1 21.1,5.9 20.6,6.4 L19.3,7.7 Z")
    }
    val Highlighter: ImageVector by lazy {
        icon("Highlighter",
            fill = "M6.5,14.5 L14.8,6.2 L18.8,10.2 L10.5,18.5 Z M15.9,5.1 L17.4,3.6 C17.9,3.1 18.7,3.1 19.2,3.6 L21.4,5.8 C21.9,6.3 21.9,7.1 21.4,7.6 L19.9,9.1 Z M5.8,15.6 L9.4,19.2 L8,20.6 L3.4,20.6 Z")
    }
    val Eraser: ImageVector by lazy {
        icon("Eraser",
            fill = "M14.4,3.2 C15,2.6 16,2.6 16.6,3.2 L20.8,7.4 C21.4,8 21.4,9 20.8,9.6 L12.8,17.6 L6.4,11.2 Z M5.3,12.3 L11.7,18.7 L10.4,20 L6.2,20 L3.2,17 C2.6,16.4 2.6,15.4 3.2,14.8 Z",
            stroke = "M13,20.5 L21,20.5", strokeWidth = 1.6f)
    }
    /** Straight line with a right-angle marker: "straight lines that snap to 90°". */
    val StraightLine: ImageVector by lazy {
        icon("StraightLine", stroke = "M4,19 L20,19 M4,19 L4,5 M4,14 L9,14 L9,19", strokeWidth = 2f)
    }
}
