package com.mediacompact.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import kotlin.math.cos
import kotlin.math.sin

/** Hand-drawn line icons on a 24 unit grid, so the app needs no icon dependency. */
internal enum class Glyph {
    ABLoop, Add, Archive, ArrowDown, ArrowUp, Back, Backspace, Battery, Bookmark, BookmarkFilled, Camera, Check,
    ChevronDown, ChevronRight, Close, Copy, Display, Download, DragHandle, Edit, ExitFullscreen, Export, External,
    Eye, EyeOff, Fingerprint, Flag, Folder, Forward, Fullscreen, Heart, HeartFilled, Image, Info, Invert, Link,
    ListBullets, Lock, Minus, Moon, More, Music, Muted, Next, Palette, Pause, Pip, Play, Previous, QueueAdd,
    Refresh, Repeat, RepeatOne, Restore, Rewind, Rotate, Search, Sections, SelectAll, Settings, Share, Shield,
    Shuffle, Slideshow, Sort, Sound, Sparkle, Speed, Stack, Storage, Sun, Tag, Trash, Unlock, Video,
}

@Composable
internal fun Mark(
    glyph: Glyph,
    color: Color,
    size: Dp,
    description: String? = null,
    modifier: Modifier = Modifier,
) {
    val semantics = if (description == null) Modifier else Modifier.semantics { contentDescription = description }
    Canvas(modifier.size(size).then(semantics)) { drawGlyph(glyph, color) }
}

private val GearOutline: List<Pair<Float, Double>> = buildList {
    for (tooth in 0 until 8) {
        val angle = tooth * 45.0
        add(7.2f to angle - 15.0)
        add(9.6f to angle - 8.5)
        add(9.6f to angle + 8.5)
        add(7.2f to angle + 15.0)
    }
}

internal fun DrawScope.drawGlyph(glyph: Glyph, color: Color, weight: Float = 1.8f) {
    scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
        val stroke = Stroke(weight, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val softEdge = Stroke(1.3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun line(x: Float, y: Float, endX: Float, endY: Float) =
            drawLine(color, Offset(x, y), Offset(endX, endY), weight, StrokeCap.Round)
        fun outline(build: Path.() -> Unit) = drawPath(Path().apply(build), color, style = stroke)
        fun solid(build: Path.() -> Unit) {
            val path = Path().apply(build)
            drawPath(path, color, style = Fill)
            drawPath(path, color, style = softEdge)
        }
        val heart: Path.() -> Unit = {
            moveTo(12f, 19.8f)
            cubicTo(12f, 19.8f, 3.6f, 14.9f, 3.6f, 9.3f)
            cubicTo(3.6f, 6.5f, 5.7f, 4.5f, 8.2f, 4.5f)
            cubicTo(9.8f, 4.5f, 11.2f, 5.3f, 12f, 6.7f)
            cubicTo(12.8f, 5.3f, 14.2f, 4.5f, 15.8f, 4.5f)
            cubicTo(18.3f, 4.5f, 20.4f, 6.5f, 20.4f, 9.3f)
            cubicTo(20.4f, 14.9f, 12f, 19.8f, 12f, 19.8f)
            close()
        }
        val bookmark: Path.() -> Unit = {
            moveTo(5.8f, 5.8f); quadraticTo(5.8f, 4f, 7.6f, 4f); lineTo(16.4f, 4f); quadraticTo(18.2f, 4f, 18.2f, 5.8f)
            lineTo(18.2f, 20f); lineTo(12f, 15.9f); lineTo(5.8f, 20f); close()
        }
        fun tray() = outline {
            moveTo(5f, 13.5f); lineTo(5f, 17.2f); quadraticTo(5f, 20f, 7.8f, 20f)
            lineTo(16.2f, 20f); quadraticTo(19f, 20f, 19f, 17.2f); lineTo(19f, 13.5f)
        }
        fun speaker() = solid {
            moveTo(3.8f, 9.6f); lineTo(7.2f, 9.6f); lineTo(11.4f, 5.6f); lineTo(11.4f, 18.4f)
            lineTo(7.2f, 14.4f); lineTo(3.8f, 14.4f); close()
        }
        fun padlock() {
            drawRoundRect(color, Offset(5f, 10.5f), Size(14f, 10f), CornerRadius(3f), style = stroke)
            line(12f, 14.4f, 12f, 16.4f)
        }
        when (glyph) {
            Glyph.ABLoop -> {
                outline { moveTo(4f, 11.5f); lineTo(4f, 9.2f); quadraticTo(4f, 6.2f, 7f, 6.2f); lineTo(19.5f, 6.2f) }
                outline { moveTo(17.2f, 4f); lineTo(19.5f, 6.2f); lineTo(17.2f, 8.4f) }
                outline { moveTo(20f, 12.5f); lineTo(20f, 14.8f); quadraticTo(20f, 17.8f, 17f, 17.8f); lineTo(4.5f, 17.8f) }
                outline { moveTo(6.8f, 15.6f); lineTo(4.5f, 17.8f); lineTo(6.8f, 20f) }
                drawCircle(color, 1.45f, Offset(9.2f, 12f))
                drawCircle(color, 1.45f, Offset(14.8f, 12f))
                line(9.2f, 12f, 14.8f, 12f)
            }
            Glyph.Add -> {
                line(12f, 5f, 12f, 19f)
                line(5f, 12f, 19f, 12f)
            }
            Glyph.Archive -> {
                drawRoundRect(color, Offset(3.5f, 4.5f), Size(17f, 4.5f), CornerRadius(1.6f), style = stroke)
                outline {
                    moveTo(5.2f, 9f); lineTo(5.2f, 17.4f); quadraticTo(5.2f, 19.5f, 7.3f, 19.5f)
                    lineTo(16.7f, 19.5f); quadraticTo(18.8f, 19.5f, 18.8f, 17.4f); lineTo(18.8f, 9f)
                }
                line(10f, 12.8f, 14f, 12.8f)
            }
            Glyph.ArrowDown -> {
                line(12f, 5f, 12f, 19f)
                outline { moveTo(7f, 14f); lineTo(12f, 19f); lineTo(17f, 14f) }
            }
            Glyph.ArrowUp -> {
                line(12f, 19f, 12f, 5f)
                outline { moveTo(7f, 10f); lineTo(12f, 5f); lineTo(17f, 10f) }
            }
            Glyph.Back -> {
                line(5f, 12f, 19f, 12f)
                outline { moveTo(11f, 6f); lineTo(5f, 12f); lineTo(11f, 18f) }
            }
            Glyph.Backspace -> {
                outline {
                    moveTo(9f, 5.5f); lineTo(19f, 5.5f); quadraticTo(21f, 5.5f, 21f, 7.5f); lineTo(21f, 16.5f)
                    quadraticTo(21f, 18.5f, 19f, 18.5f); lineTo(9f, 18.5f); lineTo(2.8f, 12f); close()
                }
                line(11.5f, 9.5f, 16.5f, 14.5f)
                line(16.5f, 9.5f, 11.5f, 14.5f)
            }
            Glyph.Battery -> {
                drawRoundRect(color, Offset(3f, 7f), Size(16f, 10f), CornerRadius(2.6f), style = stroke)
                drawRoundRect(color, Offset(19.6f, 10.2f), Size(1.8f, 3.6f), CornerRadius(0.8f), style = Fill)
                drawRoundRect(color, Offset(5.6f, 9.6f), Size(7.4f, 4.8f), CornerRadius(1.2f), style = Fill)
            }
            Glyph.Camera -> {
                outline {
                    moveTo(4.2f, 8.2f); lineTo(7.4f, 8.2f); lineTo(9f, 5.6f); lineTo(15f, 5.6f); lineTo(16.6f, 8.2f)
                    lineTo(19.8f, 8.2f); quadraticTo(21f, 8.2f, 21f, 9.6f); lineTo(21f, 17.6f)
                    quadraticTo(21f, 19.2f, 19.4f, 19.2f); lineTo(4.6f, 19.2f); quadraticTo(3f, 19.2f, 3f, 17.6f)
                    lineTo(3f, 9.6f); quadraticTo(3f, 8.2f, 4.2f, 8.2f); close()
                }
                drawCircle(color, 3.4f, Offset(12f, 13.4f), style = stroke)
            }
            Glyph.DragHandle -> {
                line(5.5f, 8.5f, 18.5f, 8.5f)
                line(5.5f, 12f, 18.5f, 12f)
                line(5.5f, 15.5f, 18.5f, 15.5f)
            }
            Glyph.Fingerprint -> {
                drawArc(color, 200f, 140f, false, topLeft = Offset(5f, 4.5f), size = Size(14f, 14f), style = stroke)
                drawArc(color, 185f, 175f, false, topLeft = Offset(7.4f, 7f), size = Size(9.2f, 10.5f), style = stroke)
                outline { moveTo(12f, 10.4f); quadraticTo(12f, 16.5f, 14.4f, 19.5f) }
                outline { moveTo(9.4f, 12.2f); quadraticTo(9.2f, 16.8f, 7.6f, 19.2f) }
                outline { moveTo(16.6f, 12f); quadraticTo(16.8f, 16.2f, 18.2f, 18.4f) }
            }
            Glyph.Invert -> {
                drawRoundRect(color, Offset(4f, 4f), Size(16f, 16f), CornerRadius(4.6f), style = stroke)
                solid {
                    moveTo(4.6f, 19.4f); lineTo(19.4f, 4.6f); lineTo(19.4f, 16.4f)
                    quadraticTo(19.4f, 19.4f, 16.4f, 19.4f); close()
                }
            }
            Glyph.Link -> rotate(-45f, Offset(12f, 12f)) {
                drawRoundRect(color, Offset(2.6f, 8.8f), Size(10.6f, 6.4f), CornerRadius(3.2f), style = stroke)
                drawRoundRect(color, Offset(10.8f, 8.8f), Size(10.6f, 6.4f), CornerRadius(3.2f), style = stroke)
            }
            Glyph.Palette -> {
                outline {
                    moveTo(12f, 3.6f)
                    cubicTo(16.9f, 3.6f, 20.6f, 7.2f, 20.6f, 11.6f)
                    cubicTo(20.6f, 14.2f, 18.6f, 15.8f, 16.3f, 15.8f)
                    lineTo(14.7f, 15.8f)
                    cubicTo(13.7f, 15.8f, 13.2f, 16.5f, 13.6f, 17.5f)
                    cubicTo(14.1f, 18.8f, 13.3f, 20.4f, 11.6f, 20.4f)
                    cubicTo(7f, 20.4f, 3.4f, 16.7f, 3.4f, 12f)
                    cubicTo(3.4f, 7.3f, 7.2f, 3.6f, 12f, 3.6f)
                    close()
                }
                drawCircle(color, 1.35f, Offset(8f, 10.6f))
                drawCircle(color, 1.35f, Offset(11.2f, 7.6f))
                drawCircle(color, 1.35f, Offset(15.2f, 9f))
                drawCircle(color, 1.35f, Offset(8.4f, 14.6f))
            }
            Glyph.QueueAdd -> {
                line(4f, 7f, 14.5f, 7f)
                line(4f, 12f, 12.5f, 12f)
                line(4f, 17f, 11.5f, 17f)
                line(17.5f, 12.5f, 17.5f, 19.5f)
                line(14f, 16f, 21f, 16f)
            }
            Glyph.Rotate -> {
                drawArc(color, -60f, 275f, false, topLeft = Offset(4.6f, 4.8f), size = Size(14.8f, 14.8f), style = stroke)
                outline { moveTo(14.8f, 3.4f); lineTo(18.5f, 6.2f); lineTo(15.2f, 9.2f) }
            }
            Glyph.Share -> {
                drawCircle(color, 2.5f, Offset(6.2f, 12f), style = stroke)
                drawCircle(color, 2.5f, Offset(17.4f, 6.2f), style = stroke)
                drawCircle(color, 2.5f, Offset(17.4f, 17.8f), style = stroke)
                line(8.5f, 10.8f, 15.1f, 7.4f)
                line(8.5f, 13.2f, 15.1f, 16.6f)
            }
            Glyph.Slideshow -> {
                drawRoundRect(color, Offset(3.2f, 4.6f), Size(17.6f, 13.6f), CornerRadius(3.4f), style = stroke)
                solid { moveTo(10.3f, 8.8f); lineTo(15.1f, 11.4f); lineTo(10.3f, 14f); close() }
                line(8f, 20.6f, 16f, 20.6f)
            }
            Glyph.Sun -> {
                drawCircle(color, 4.2f, Offset(12f, 12f), style = stroke)
                for (step in 0 until 8) {
                    val angle = Math.toRadians(step * 45.0)
                    val c = cos(angle).toFloat()
                    val s = sin(angle).toFloat()
                    line(12f + c * 6.8f, 12f + s * 6.8f, 12f + c * 9.3f, 12f + s * 9.3f)
                }
            }
            Glyph.Stack -> {
                outline {
                    moveTo(7.6f, 6.2f); lineTo(7.6f, 5.8f); quadraticTo(7.6f, 3.6f, 9.8f, 3.6f); lineTo(18.2f, 3.6f)
                    quadraticTo(20.4f, 3.6f, 20.4f, 5.8f); lineTo(20.4f, 14.2f); quadraticTo(20.4f, 16.4f, 18.2f, 16.4f); lineTo(17.8f, 16.4f)
                }
                drawRoundRect(color, Offset(3.6f, 7.6f), Size(12.8f, 12.8f), CornerRadius(2.6f), style = stroke)
                solid { moveTo(6.6f, 17.6f); lineTo(9.4f, 13.6f); lineTo(11.4f, 16f); lineTo(12.6f, 14.8f); lineTo(14f, 17.6f); close() }
            }
            Glyph.Copy -> {
                outline {
                    moveTo(4f, 14.6f); lineTo(4f, 5.8f); quadraticTo(4f, 3.8f, 6f, 3.8f); lineTo(14.8f, 3.8f)
                }
                drawRoundRect(color, Offset(8f, 7.8f), Size(12f, 12.4f), CornerRadius(2.4f), style = stroke)
                line(11.2f, 12.4f, 16.8f, 12.4f)
                line(11.2f, 15.6f, 16.8f, 15.6f)
            }
            Glyph.Heart -> outline(heart)
            Glyph.HeartFilled -> solid(heart)
            Glyph.Minus -> line(6.5f, 12f, 17.5f, 12f)
            Glyph.Pip -> {
                drawRoundRect(color, Offset(3f, 5f), Size(18f, 14f), CornerRadius(2.6f), style = stroke)
                drawRoundRect(color, Offset(11.6f, 11.4f), Size(6.6f, 4.8f), CornerRadius(1.2f), style = Fill)
            }
            Glyph.Sections -> {
                line(4f, 4.6f, 10.5f, 4.6f)
                drawRoundRect(color, Offset(4f, 7f), Size(16f, 4.4f), CornerRadius(1.6f), style = stroke)
                line(4f, 14.4f, 10.5f, 14.4f)
                drawRoundRect(color, Offset(4f, 16.8f), Size(16f, 3.6f), CornerRadius(1.4f), style = stroke)
            }
            Glyph.Bookmark -> outline(bookmark)
            Glyph.BookmarkFilled -> solid(bookmark)
            Glyph.Check -> outline { moveTo(5f, 12.6f); lineTo(9.6f, 17f); lineTo(19f, 7.4f) }
            Glyph.ChevronDown -> outline { moveTo(6.5f, 9.3f); lineTo(12f, 14.8f); lineTo(17.5f, 9.3f) }
            Glyph.ChevronRight -> outline { moveTo(9.5f, 5.8f); lineTo(15.7f, 12f); lineTo(9.5f, 18.2f) }
            Glyph.Close -> {
                line(6.5f, 6.5f, 17.5f, 17.5f)
                line(17.5f, 6.5f, 6.5f, 17.5f)
            }
            Glyph.Display -> {
                drawRoundRect(color, Offset(3.2f, 5f), Size(17.6f, 14f), CornerRadius(3f), style = stroke)
                outline { moveTo(7f, 12f); lineTo(7f, 9f); lineTo(10f, 9f) }
                outline { moveTo(17f, 12f); lineTo(17f, 15f); lineTo(14f, 15f) }
            }
            Glyph.Download -> {
                line(12f, 4f, 12f, 15f)
                outline { moveTo(8f, 11f); lineTo(12f, 15f); lineTo(16f, 11f) }
                tray()
            }
            Glyph.Edit -> {
                outline {
                    moveTo(4.8f, 19.2f); lineTo(5.4f, 15.6f); lineTo(15.3f, 5.7f); quadraticTo(16.5f, 4.5f, 17.7f, 5.7f)
                    lineTo(18.3f, 6.3f); quadraticTo(19.5f, 7.5f, 18.3f, 8.7f); lineTo(8.4f, 18.6f); close()
                }
                line(13.6f, 7.4f, 16.6f, 10.4f)
            }
            Glyph.ExitFullscreen -> {
                outline { moveTo(4.5f, 9f); lineTo(9f, 9f); lineTo(9f, 4.5f) }
                outline { moveTo(15f, 4.5f); lineTo(15f, 9f); lineTo(19.5f, 9f) }
                outline { moveTo(19.5f, 15f); lineTo(15f, 15f); lineTo(15f, 19.5f) }
                outline { moveTo(9f, 19.5f); lineTo(9f, 15f); lineTo(4.5f, 15f) }
            }
            Glyph.Export -> {
                line(12f, 4f, 12f, 14.6f)
                outline { moveTo(8f, 8f); lineTo(12f, 4f); lineTo(16f, 8f) }
                tray()
            }
            Glyph.External -> {
                outline { moveTo(13.5f, 4.5f); lineTo(19.5f, 4.5f); lineTo(19.5f, 10.5f) }
                line(19.2f, 4.8f, 11f, 13f)
                outline {
                    moveTo(17.5f, 14f); lineTo(17.5f, 17.5f); quadraticTo(17.5f, 19.5f, 15.5f, 19.5f)
                    lineTo(6.5f, 19.5f); quadraticTo(4.5f, 19.5f, 4.5f, 17.5f); lineTo(4.5f, 8.5f)
                    quadraticTo(4.5f, 6.5f, 6.5f, 6.5f); lineTo(10f, 6.5f)
                }
            }
            Glyph.Eye, Glyph.EyeOff -> {
                outline {
                    moveTo(2.8f, 12f)
                    cubicTo(5.2f, 7.4f, 8.4f, 5.2f, 12f, 5.2f)
                    cubicTo(15.6f, 5.2f, 18.8f, 7.4f, 21.2f, 12f)
                    cubicTo(18.8f, 16.6f, 15.6f, 18.8f, 12f, 18.8f)
                    cubicTo(8.4f, 18.8f, 5.2f, 16.6f, 2.8f, 12f)
                    close()
                }
                drawCircle(color, 3f, Offset(12f, 12f), style = stroke)
                if (glyph == Glyph.EyeOff) line(4.5f, 4.5f, 19.5f, 19.5f)
            }
            Glyph.Flag -> {
                line(6.5f, 4f, 6.5f, 20.5f)
                outline { moveTo(6.5f, 4.8f); lineTo(17.6f, 4.8f); lineTo(15f, 8.8f); lineTo(17.6f, 12.8f); lineTo(6.5f, 12.8f) }
            }
            Glyph.Folder -> outline {
                moveTo(4.5f, 5f); lineTo(9f, 5f); lineTo(11f, 7.5f); lineTo(19f, 7.5f)
                quadraticTo(21f, 7.5f, 21f, 9.5f); lineTo(21f, 17.5f); quadraticTo(21f, 19.5f, 19f, 19.5f)
                lineTo(5f, 19.5f); quadraticTo(3f, 19.5f, 3f, 17.5f); lineTo(3f, 6.5f)
                quadraticTo(3f, 5f, 4.5f, 5f); close()
            }
            Glyph.Forward -> {
                drawArc(color, -90f, -300f, false, topLeft = Offset(4.4f, 5.4f), size = Size(15.2f, 15.2f), style = stroke)
                outline { moveTo(9.6f, 2.9f); lineTo(12f, 5.4f); lineTo(9.6f, 7.9f) }
            }
            Glyph.Fullscreen -> {
                outline { moveTo(4.5f, 9f); lineTo(4.5f, 4.5f); lineTo(9f, 4.5f) }
                outline { moveTo(15f, 4.5f); lineTo(19.5f, 4.5f); lineTo(19.5f, 9f) }
                outline { moveTo(19.5f, 15f); lineTo(19.5f, 19.5f); lineTo(15f, 19.5f) }
                outline { moveTo(9f, 19.5f); lineTo(4.5f, 19.5f); lineTo(4.5f, 15f) }
            }
            Glyph.Image -> {
                drawRoundRect(color, Offset(3f, 4f), Size(18f, 16f), CornerRadius(4f), style = stroke)
                drawCircle(color, 1.7f, Offset(8.6f, 9.1f))
                outline { moveTo(3.8f, 17.2f); lineTo(9f, 12.6f); lineTo(12.6f, 15.8f); lineTo(15.6f, 13.2f); lineTo(20.2f, 17f) }
            }
            Glyph.Info -> {
                drawCircle(color, 8.7f, Offset(12f, 12f), style = stroke)
                line(12f, 11f, 12f, 16.3f)
                drawCircle(color, 1.15f, Offset(12f, 7.9f))
            }
            Glyph.ListBullets -> listOf(6.5f, 12f, 17.5f).forEach { y ->
                drawCircle(color, 1.35f, Offset(5f, y))
                line(9f, y, 19.5f, y)
            }
            Glyph.Lock -> {
                padlock()
                outline {
                    moveTo(8.2f, 10.5f); lineTo(8.2f, 8f); cubicTo(8.2f, 5.6f, 9.9f, 4f, 12f, 4f)
                    cubicTo(14.1f, 4f, 15.8f, 5.6f, 15.8f, 8f); lineTo(15.8f, 10.5f)
                }
            }
            Glyph.Moon -> {
                val disc = Path().apply { addOval(Rect(Offset(11.3f, 12.7f), 7.6f)) }
                val bite = Path().apply { addOval(Rect(Offset(16.4f, 8f), 6.5f)) }
                drawPath(Path.combine(PathOperation.Difference, disc, bite), color, style = stroke)
            }
            Glyph.Music -> {
                solid { addOval(Rect(Offset(7.6f, 17.4f), 2.7f)) }
                solid { addOval(Rect(Offset(16.6f, 15.4f), 2.7f)) }
                line(10.2f, 17.2f, 10.2f, 6.7f)
                line(19.2f, 15.2f, 19.2f, 4.7f)
                solid { moveTo(10.2f, 6.7f); lineTo(19.2f, 4.7f); lineTo(19.2f, 7.7f); lineTo(10.2f, 9.7f); close() }
            }
            Glyph.More -> {
                drawCircle(color, 1.75f, Offset(12f, 5.5f))
                drawCircle(color, 1.75f, Offset(12f, 12f))
                drawCircle(color, 1.75f, Offset(12f, 18.5f))
            }
            Glyph.Muted -> {
                speaker()
                line(15.4f, 9.4f, 20.6f, 14.6f)
                line(20.6f, 9.4f, 15.4f, 14.6f)
            }
            Glyph.Next -> {
                line(17.8f, 6f, 17.8f, 18f)
                solid { moveTo(5.8f, 6.3f); lineTo(14.4f, 12f); lineTo(5.8f, 17.7f); close() }
            }
            Glyph.Pause -> {
                drawRoundRect(color, Offset(6.2f, 5f), Size(4.2f, 14f), CornerRadius(1.5f))
                drawRoundRect(color, Offset(13.6f, 5f), Size(4.2f, 14f), CornerRadius(1.5f))
            }
            Glyph.Play -> solid { moveTo(8f, 5.3f); lineTo(18.8f, 12f); lineTo(8f, 18.7f); close() }
            Glyph.Previous -> {
                line(6.2f, 6f, 6.2f, 18f)
                solid { moveTo(18.2f, 6.3f); lineTo(9.6f, 12f); lineTo(18.2f, 17.7f); close() }
            }
            Glyph.Refresh -> {
                drawArc(color, 30f, 300f, false, topLeft = Offset(5f, 5f), size = Size(14f, 14f), style = stroke)
                outline { moveTo(18.6f, 4.2f); lineTo(18.4f, 8.6f); lineTo(14f, 8.4f) }
            }
            Glyph.Repeat, Glyph.RepeatOne -> {
                outline { moveTo(4.5f, 12.5f); lineTo(4.5f, 10f); quadraticTo(4.5f, 7f, 7.5f, 7f); lineTo(19.5f, 7f) }
                outline { moveTo(17f, 4.5f); lineTo(19.5f, 7f); lineTo(17f, 9.5f) }
                outline { moveTo(19.5f, 11.5f); lineTo(19.5f, 14f); quadraticTo(19.5f, 17f, 16.5f, 17f); lineTo(4.5f, 17f) }
                outline { moveTo(7f, 14.5f); lineTo(4.5f, 17f); lineTo(7f, 19.5f) }
                if (glyph == Glyph.RepeatOne) {
                    line(12f, 10.3f, 12f, 13.7f)
                    line(10.9f, 11.2f, 12f, 10.3f)
                }
            }
            Glyph.Restore -> {
                drawArc(color, 200f, 300f, false, topLeft = Offset(5f, 5f), size = Size(14f, 14f), style = stroke)
                outline { moveTo(3.4f, 6.6f); lineTo(5.2f, 9.9f); lineTo(8.6f, 8.6f) }
                line(12f, 8.4f, 12f, 12.2f)
                line(12f, 12.2f, 14.6f, 13.8f)
            }
            Glyph.Rewind -> {
                drawArc(color, -90f, 300f, false, topLeft = Offset(4.4f, 5.4f), size = Size(15.2f, 15.2f), style = stroke)
                outline { moveTo(14.4f, 2.9f); lineTo(12f, 5.4f); lineTo(14.4f, 7.9f) }
            }
            Glyph.Search -> {
                drawCircle(color, 6.3f, Offset(10.6f, 10.6f), style = stroke)
                line(15.3f, 15.3f, 20f, 20f)
            }
            Glyph.SelectAll -> {
                drawRoundRect(color, Offset(4f, 4f), Size(16f, 16f), CornerRadius(4.6f), style = stroke)
                outline { moveTo(8.2f, 12.3f); lineTo(10.8f, 14.8f); lineTo(15.9f, 9.4f) }
            }
            Glyph.Settings -> {
                outline {
                    GearOutline.forEachIndexed { index, (radius, degrees) ->
                        val radians = Math.toRadians(degrees)
                        val x = 12f + radius * cos(radians).toFloat()
                        val y = 12f + radius * sin(radians).toFloat()
                        if (index == 0) moveTo(x, y) else lineTo(x, y)
                    }
                    close()
                }
                drawCircle(color, 2.9f, Offset(12f, 12f), style = stroke)
            }
            Glyph.Shuffle -> {
                outline { moveTo(3.5f, 7f); lineTo(7f, 7f); cubicTo(11f, 7f, 12.5f, 17f, 16.5f, 17f); lineTo(20f, 17f) }
                outline { moveTo(3.5f, 17f); lineTo(7f, 17f); cubicTo(11f, 17f, 12.5f, 7f, 16.5f, 7f); lineTo(20f, 7f) }
                outline { moveTo(17.5f, 4.5f); lineTo(20f, 7f); lineTo(17.5f, 9.5f) }
                outline { moveTo(17.5f, 14.5f); lineTo(20f, 17f); lineTo(17.5f, 19.5f) }
            }
            Glyph.Sort -> {
                line(4f, 7f, 13f, 7f)
                line(4f, 12f, 10.5f, 12f)
                line(4f, 17f, 8f, 17f)
                line(17.5f, 5f, 17.5f, 19f)
                outline { moveTo(14.5f, 16f); lineTo(17.5f, 19f); lineTo(20.5f, 16f) }
            }
            Glyph.Speed -> {
                drawArc(color, 150f, 240f, false, topLeft = Offset(3.5f, 4f), size = Size(17f, 17f), style = stroke)
                line(12f, 12.5f, 16.2f, 8.3f)
                drawCircle(color, 1.7f, Offset(12f, 12.5f))
            }
            Glyph.Shield -> {
                outline {
                    moveTo(12f, 3.6f); lineTo(18.8f, 6.3f); lineTo(18.8f, 11.4f)
                    cubicTo(18.8f, 15.6f, 15.9f, 18.9f, 12f, 20.4f)
                    cubicTo(8.1f, 18.9f, 5.2f, 15.6f, 5.2f, 11.4f); lineTo(5.2f, 6.3f); close()
                }
                outline { moveTo(9.1f, 12.1f); lineTo(11.2f, 14.1f); lineTo(15f, 10.1f) }
            }
            Glyph.Sound -> {
                speaker()
                drawArc(color, -48f, 96f, false, topLeft = Offset(8.2f, 8.2f), size = Size(7.6f, 7.6f), style = stroke)
                drawArc(color, -45f, 90f, false, topLeft = Offset(4.6f, 4.6f), size = Size(14.8f, 14.8f), style = stroke)
            }
            Glyph.Sparkle -> {
                solid {
                    moveTo(10f, 3.5f); quadraticTo(10.9f, 9.6f, 16.5f, 10.5f); quadraticTo(10.9f, 11.4f, 10f, 17.5f)
                    quadraticTo(9.1f, 11.4f, 3.5f, 10.5f); quadraticTo(9.1f, 9.6f, 10f, 3.5f); close()
                }
                solid {
                    moveTo(17.5f, 14f); quadraticTo(17.9f, 16.6f, 20.5f, 17f); quadraticTo(17.9f, 17.4f, 17.5f, 20f)
                    quadraticTo(17.1f, 17.4f, 14.5f, 17f); quadraticTo(17.1f, 16.6f, 17.5f, 14f); close()
                }
            }
            Glyph.Storage -> {
                drawOval(color, topLeft = Offset(5f, 3.6f), size = Size(14f, 5f), style = stroke)
                line(5f, 6.1f, 5f, 17.9f)
                line(19f, 6.1f, 19f, 17.9f)
                drawArc(color, 0f, 180f, false, topLeft = Offset(5f, 9.5f), size = Size(14f, 5f), style = stroke)
                drawArc(color, 0f, 180f, false, topLeft = Offset(5f, 15.4f), size = Size(14f, 5f), style = stroke)
            }
            Glyph.Tag -> {
                outline {
                    moveTo(4f, 5.2f); quadraticTo(4f, 4f, 5.2f, 4f); lineTo(11.3f, 4f); lineTo(20f, 12.7f)
                    lineTo(12.7f, 20f); lineTo(4f, 11.3f); close()
                }
                drawCircle(color, 1.5f, Offset(8.4f, 8.4f))
            }
            Glyph.Trash -> {
                line(4.5f, 7f, 19.5f, 7f)
                outline {
                    moveTo(9.4f, 7f); lineTo(9.4f, 5.3f); quadraticTo(9.4f, 4f, 10.7f, 4f)
                    lineTo(13.3f, 4f); quadraticTo(14.6f, 4f, 14.6f, 5.3f); lineTo(14.6f, 7f)
                }
                outline {
                    moveTo(6.4f, 7f); lineTo(7.3f, 18.5f); quadraticTo(7.4f, 20f, 8.9f, 20f)
                    lineTo(15.1f, 20f); quadraticTo(16.6f, 20f, 16.7f, 18.5f); lineTo(17.6f, 7f)
                }
                line(10.3f, 10.8f, 10.3f, 16.2f)
                line(13.7f, 10.8f, 13.7f, 16.2f)
            }
            Glyph.Unlock -> {
                padlock()
                outline {
                    moveTo(8.2f, 10.5f); lineTo(8.2f, 8f); cubicTo(8.2f, 5.6f, 9.9f, 4f, 12f, 4f)
                    cubicTo(13.7f, 4f, 15.1f, 5f, 15.6f, 6.6f)
                }
            }
            Glyph.Video -> {
                drawRoundRect(color, Offset(3f, 5f), Size(18f, 14f), CornerRadius(4f), style = stroke)
                solid { moveTo(10.3f, 9.3f); lineTo(15f, 12f); lineTo(10.3f, 14.7f); close() }
            }
        }
    }
}
