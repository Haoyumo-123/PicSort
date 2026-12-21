package com.picsort.demo.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp

enum class Symbol {
    BACK, LEFT, RIGHT, ARROW, BIN, UNDO, SETTINGS, PLAY, PAUSE, INFO, SHRINK,
    CHECK, CLOSE, SORT, DOWN, VOLUME, MUTE, PHOTO, VIDEO, MOON, STACK, RETRY
}

@Composable
fun Glyph(symbol: Symbol, color: Color, modifier: Modifier = Modifier.size(24.dp)) {
    Canvas(modifier) {
        scale(size.width / 24f, size.height / 24f, Offset.Zero) {
            val stroke = Stroke(1.75f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            fun line(vararg points: Float) {
                val path = Path()
                path.moveTo(points[0], points[1])
                for (i in 2 until points.size step 2) path.lineTo(points[i], points[i + 1])
                drawPath(path, color, style = stroke)
            }
            fun circle(x: Float, y: Float, radius: Float) =
                drawCircle(color, radius, Offset(x, y), style = stroke)
            fun rect(x: Float, y: Float, w: Float, h: Float) =
                drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(2f), style = stroke)
            when (symbol) {
                Symbol.BACK -> { line(13f, 5f, 6f, 12f, 13f, 19f); line(6f, 12f, 21f, 12f) }
                Symbol.LEFT -> line(15f, 5f, 8f, 12f, 15f, 19f)
                Symbol.RIGHT -> line(9f, 5f, 16f, 12f, 9f, 19f)
                Symbol.ARROW -> { line(11f, 5f, 18f, 12f, 11f, 19f); line(3f, 12f, 18f, 12f) }
                Symbol.BIN -> {
                    line(3f, 5f, 21f, 5f); line(9f, 5f, 10f, 2.5f, 14f, 2.5f, 15f, 5f)
                    line(5f, 5f, 6f, 21f, 18f, 21f, 19f, 5f)
                    line(10f, 9f, 10f, 17f); line(14f, 9f, 14f, 17f)
                }
                Symbol.UNDO, Symbol.RETRY -> {
                    line(8f, 4f, 3f, 9f, 8f, 13f)
                    val path = Path().apply {
                        moveTo(3f, 9f); lineTo(14f, 9f)
                        cubicTo(22f, 9f, 23f, 20f, 14f, 20f); lineTo(8f, 20f)
                    }
                    drawPath(path, color, style = stroke)
                }
                Symbol.SETTINGS -> {
                    circle(12f, 12f, 3.2f)
                    line(10f, 2f, 14f, 2f, 15f, 5f, 17f, 6f, 20f, 5f, 22f, 9f,
                        20f, 11f, 20f, 14f, 22f, 16f, 20f, 19f, 17f, 18f, 15f, 19f,
                        14f, 22f, 10f, 22f, 9f, 19f, 7f, 18f, 4f, 19f, 2f, 16f,
                        4f, 14f, 4f, 11f, 2f, 9f, 4f, 5f, 7f, 6f, 9f, 5f, 10f, 2f)
                }
                Symbol.PLAY -> drawPath(Path().apply {
                    moveTo(8f, 4f); lineTo(21f, 12f); lineTo(8f, 20f); close()
                }, color)
                Symbol.PAUSE -> {
                    drawRoundRect(color, Offset(6f, 5f), Size(4f, 14f), CornerRadius(1f))
                    drawRoundRect(color, Offset(14f, 5f), Size(4f, 14f), CornerRadius(1f))
                }
                Symbol.INFO -> {
                    circle(12f, 12f, 9f); line(12f, 11f, 12f, 16f)
                    drawCircle(color, .95f, Offset(12f, 7.8f))
                }
                Symbol.SHRINK -> {
                    line(2f, 12f, 9f, 12f); line(6f, 8f, 10f, 12f, 6f, 16f)
                    line(22f, 12f, 15f, 12f); line(18f, 8f, 14f, 12f, 18f, 16f)
                }
                Symbol.CHECK -> line(4f, 12f, 9f, 17f, 21f, 6f)
                Symbol.CLOSE -> { line(5f, 5f, 19f, 19f); line(5f, 19f, 19f, 5f) }
                Symbol.SORT -> {
                    line(5f, 3f, 5f, 20f); line(2f, 17f, 5f, 20f, 8f, 17f)
                    line(11f, 6f, 22f, 6f); line(11f, 11f, 19f, 11f); line(11f, 16f, 16f, 16f)
                }
                Symbol.DOWN -> line(5f, 9f, 12f, 16f, 19f, 9f)
                Symbol.VOLUME, Symbol.MUTE -> {
                    line(3f, 9f, 7f, 9f, 12f, 5f, 12f, 19f, 7f, 15f, 3f, 15f, 3f, 9f)
                    if (symbol == Symbol.VOLUME) {
                        drawArc(color, -48f, 96f, false, Offset(12f, 5f), Size(10f, 14f), style = stroke)
                    } else { line(16f, 9f, 22f, 15f); line(22f, 9f, 16f, 15f) }
                }
                Symbol.PHOTO -> {
                    rect(3f, 3f, 18f, 18f); circle(15.5f, 8.5f, 1.2f)
                    line(4f, 17f, 9f, 11f, 14f, 16f, 17f, 13f, 21f, 17f)
                }
                Symbol.VIDEO -> { rect(2f, 6f, 13f, 12f); line(15f, 10f, 22f, 6f, 22f, 18f, 15f, 14f) }
                Symbol.MOON -> {
                    val moon = Path().apply {
                        moveTo(11f, 3f); cubicTo(3f, 4f, 2f, 16f, 9f, 19f)
                        cubicTo(14f, 22f, 19f, 19f, 21f, 14f); cubicTo(13f, 17f, 7f, 10f, 11f, 3f)
                    }
                    drawPath(moon, color, style = stroke)
                }
                Symbol.STACK -> { rect(7f, 3f, 13f, 15f); line(4f, 7f, 3f, 7f, 3f, 21f, 16f, 21f) }
            }
        }
    }
}
