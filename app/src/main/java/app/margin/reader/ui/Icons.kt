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
    /** Text marker: a "T" over a marker bar — marks real document text. */
    val TextMarker: ImageVector by lazy {
        icon("TextMarker",
            fill = "M5,3.5 L19,3.5 L19,6.5 L13.6,6.5 L13.6,15 L10.4,15 L10.4,6.5 L5,6.5 Z M3.5,17.5 L20.5,17.5 L20.5,21 L3.5,21 Z")
    }
    /** Text cursor (I-beam) for the selector tool. */
    val Select: ImageVector by lazy {
        icon("Select",
            stroke = "M8.5,3.5 C10.5,3.5 12,4.2 12,6 C12,4.2 13.5,3.5 15.5,3.5 M12,6 L12,18 M8.5,20.5 C10.5,20.5 12,19.8 12,18 C12,19.8 13.5,20.5 15.5,20.5 M9.5,12 L14.5,12",
            strokeWidth = 1.8f)
    }
    /** Pen straight line: a diagonal ruler line with end points. */
    val StraightLine: ImageVector by lazy {
        icon("StraightLine", fill = "M3,19 a2,2 0 1,0 4,0 a2,2 0 1,0 -4,0 Z M17,5 a2,2 0 1,0 4,0 a2,2 0 1,0 -4,0 Z",
            stroke = "M5,19 L19,5", strokeWidth = 2f)
    }
    /** Highlighter straight across: a horizontal bar on a text line. */
    val StraightAcross: ImageVector by lazy {
        icon("StraightAcross", fill = "M3,10 L21,10 L21,15 L3,15 Z", stroke = "M3,19.5 L21,19.5", strokeWidth = 1.6f)
    }
    /** Undock: a bar with a floating rail below it. */
    val FloatToolbar: ImageVector by lazy {
        icon("FloatToolbar", stroke = "M4.5,3 L19.5,3 Q21,3 21,4.5 L21,5.5 Q21,7 19.5,7 L4.5,7 Q3,7 3,5.5 L3,4.5 Q3,3 4.5,3 Z M12,7 L12,10 M12,10 Q15,10 15,13 L15,18 Q15,21 12,21 Q9,21 9,18 L9,13 Q9,10 12,10 Z", strokeWidth = 1.8f)
    }
    /** Dock: arrow up into the top bar. */
    val DockToolbar: ImageVector by lazy {
        icon("DockToolbar", stroke = "M4.5,3 L19.5,3 Q21,3 21,4.5 L21,5.5 Q21,7 19.5,7 L4.5,7 Q3,7 3,5.5 L3,4.5 Q3,3 4.5,3 Z M12,21 L12,11 M8.5,14.5 L12,11 L15.5,14.5", strokeWidth = 1.8f)
    }
    val EditPencil: ImageVector by lazy {
        icon("EditPencil", stroke = "M4,20 L8,20 L19,9 L15,5 L4,16 Z", strokeWidth = 2f)
    }
}
