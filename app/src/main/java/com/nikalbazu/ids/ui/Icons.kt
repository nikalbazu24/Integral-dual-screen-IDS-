package com.nikalbazu.ids.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Íconos de línea (cuadro de 24×24). */
object Ico {
    const val INICIO = "M3 11 12 3l9 8M5 9.5V21h14V9.5M10 21v-6h4v6"
    const val PANEL = "M4 4h7v9H4zM13 4h7v5h-7zM13 11h7v9h-7zM4 15h7v5H4z"
    const val CONTROL = "M6 8h12a4 4 0 0 1 4 4v1a3.5 3.5 0 0 1-6.3 2.1L14.5 14h-5l-1.2 1.1A3.5 3.5 0 0 1 2 13v-1a4 4 0 0 1 4-4zM7 10v4M5 12h4M16 11h.01M18 13h.01"
    const val CT = "M7 7h10v10H7zM10 10h4v4h-4zM10 3v4M14 3v4M10 17v4M14 17v4M3 10h4M3 14h4M17 10h4M17 14h4"
    const val HW = "M10 12a2 2 0 1 0 4 0a2 2 0 1 0-4 0M12 10c0-4 1-7 4-7 2 0 2 3 0 5l-2 2M14 12c4 0 7 1 7 4 0 2-3 2-5 0l-2-2M12 14c0 4-1 7-4 7-2 0-2-3 0-5l2-2M10 12c-4 0-7-1-7-4 0-2 3-2 5 0l2 2"
    const val JUEGOS = "M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z"
    const val HERR = "M3 8h18v12H3zM8 8V5h8v3M3 13h18M11 12h2v2h-2z"
    const val PERS = "M12 3a9 9 0 1 0 0 18c1.5 0 2-1 2-2s-1-2 0-3 2-1 3-1 4-1 4-4a9 9 0 0 0-9-8zM7.5 11h.01M9.5 7.5h.01M14.5 7.5h.01M17 11h.01"
    const val POWER = "M9 2v5M15 2v5M6 7h12v4a6 6 0 0 1-12 0zM12 17v5"
    const val LAND = "M4.5 7h15A2.5 2.5 0 0 1 22 9.5v6a2.5 2.5 0 0 1-2.5 2.5h-15A2.5 2.5 0 0 1 2 15.5v-6A2.5 2.5 0 0 1 4.5 7zM6 4.5c2-1.5 4.5-2 7-1.3M13 1.5l.5 1.8-1.8.5"
    const val AIM = "M5 12a7 7 0 1 0 14 0a7 7 0 1 0-14 0M10 12a2 2 0 1 0 4 0a2 2 0 1 0-4 0M12 2v4M12 18v4M2 12h4M18 12h4"
    const val BOLT = "M13 2 4 14h7l-1 8 9-12h-7l1-8z"
    const val ROTATE = "M20 12a8 8 0 1 1-2.3-5.7M20 4v5h-5"
    const val RESIZE = "M20 10v10H10M20 20 9 9"
    const val RAM = "M3 7h18v10H3zM7 7v10M11 7v10M15 7v10M5 17v3M19 17v3"
    const val SUN = "M12 8a4 4 0 1 0 0 8a4 4 0 1 0 0-8zM12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"
    const val VOL = "M11 5L6 9H3v6h3l5 4V5zM15.5 8.5a5 5 0 0 1 0 7M18.5 5.5a9 9 0 0 1 0 13"
    const val SHOT = "M23 19a2 2 0 0 1-2 2H3a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4l2-3h6l2 3h4a2 2 0 0 1 2 2zM12 17a4 4 0 1 0 0-8 4 4 0 0 0 0 8z"
    const val SLIDERS = "M4 21v-7M4 10V3M12 21v-9M12 8V3M20 21v-5M20 12V3M1 14h6M9 8h6M17 16h6"
    const val CHECK = "M5 13l4 4L19 7"
    const val SHIELD = "M12 3l7 3v5c0 5-3 8.5-7 10-4-1.5-7-5-7-10V6l7-3z"
    const val ECO = "M3 7h15a1 1 0 0 1 1 1v8a1 1 0 0 1-1 1H3a1 1 0 0 1-1-1V8a1 1 0 0 1 1-1zM22 10v4M7 15c0-4 2-6 7-6-.5 4-2.5 6-7 6zM7 15l3-3"
    const val LIMIT = "M3 7h15a1 1 0 0 1 1 1v8a1 1 0 0 1-1 1H3a1 1 0 0 1-1-1V8a1 1 0 0 1 1-1zM22 10v4M5 10v4M8 10v4M11 10v4M14 9v6"
    const val WIFI = "M2 9a15 15 0 0 1 20 0M5 12.5a10 10 0 0 1 14 0M8.5 16a5 5 0 0 1 7 0M12 19.5h.01"
    const val BT = "M7 7l10 10-5 4V3l5 4L7 17"
    const val MOON = "M20 14.5A8 8 0 0 1 9.5 4 8 8 0 1 0 20 14.5z"
    const val BULB = "M9 18h6M10 21h4M12 3a6 6 0 0 0-4 10.5c.8.8 1 1.5 1 2.5h6c0-1 .2-1.7 1-2.5A6 6 0 0 0 12 3z"
    const val XCLOSE = "M6 6l12 12M18 6 6 18"
    const val LOCK = "M6 11h12v10H6zM8 11V7a4 4 0 0 1 8 0v4"
    const val MOUSE = "M12 3a6 6 0 0 0-6 6v6a6 6 0 0 0 12 0V9a6 6 0 0 0-6-6zM12 7v4"
    const val KEYS = "M3 6h18v12H3zM7 10h.01M11 10h.01M15 10h.01M7 14h10"
    const val HOME = "M3 11 12 3l9 8M5 9.5V21h14V9.5M9 15h6"
    const val VIBE = "M8 4h8v16H8zM4 8v8M20 8v8M1.5 10v4M22.5 10v4"
    const val HZ = "M2 12h4l3-7 4 14 3-7h6"
    const val PLUS = "M12 5v14M5 12h14"
    const val EDIT = "M4 20h4L19 9l-4-4L4 16zM13.5 6.5l4 4"
    const val STYLE = "M4 6h16M4 12h10M4 18h6"
    const val FAN = "M12 12a1.5 1.5 0 1 0 0 .01M12 10.5c-.5-3 .5-7 3-7 3 0 2.5 4-3 7zM13.5 12c3-.5 7 .5 7 3 0 3-4 2.5-7-3zM12 13.5c.5 3-.5 7-3 7-3 0-2.5-4 3-7zM10.5 12c-3 .5-7-.5-7-3 0-3 4-2.5 7 3z"
    const val BTN = "M12 7a5 5 0 1 0 0 10a5 5 0 1 0 0-10z"
}

@Composable
fun Icon(d: String, color: Color, size: Dp = 24.dp, stroke: Float = 2.1f) {
    val path = remember(d) { PathParser().parsePathString(d).toPath() }
    Canvas(Modifier.size(size)) {
        scale(this.size.minDimension / 24f, Offset.Zero) {
            drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
