package com.nikalbazu.ids.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun T(
    text: String,
    size: TextUnit = 16.sp,
    weight: FontWeight = FontWeight.Bold,
    color: Color? = null,
    modifier: Modifier = Modifier,
    num: Boolean = false,
    align: TextAlign = TextAlign.Start,
    maxLines: Int = 2,
) {
    val t = LocalTok.current
    BasicText(
        text = text,
        modifier = modifier,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(
            color = color ?: t.tx, fontSize = size, fontWeight = weight,
            fontFamily = if (num) t.numFont else t.font, textAlign = align,
            lineHeight = size * 1.22f,
        ),
    )
}

/** Tarjeta limpia con borde sutil y profundidad equilibrada. */
fun Modifier.card(t: Tok, accent: Int? = null, radius: Dp = 24.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    val ac = accent?.let { t.v[it % t.v.size] }
    return if (t.light) {
        this.shadow(6.dp, shape, ambientColor = Color(0x2223222B), spotColor = Color(0x2223222B))
            .background(if (accent != null) t.tile[accent % t.tile.size] else t.surf, shape)
            .border(1.dp, ac?.copy(alpha = 0.25f) ?: t.line, shape)
    } else {
        this.background(t.surf, shape)
            .then(if (accent != null) Modifier.background(t.tile[accent % t.tile.size], shape) else Modifier)
            .border(1.dp, ac?.copy(alpha = 0.42f) ?: t.line, shape)
    }
}

@Composable
fun Card(
    modifier: Modifier = Modifier,
    accent: Int? = null,
    radius: Dp = 24.dp,
    padding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
    gap: Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val t = LocalTok.current
    Column(modifier.card(t, accent, radius).padding(padding), verticalArrangement = Arrangement.spacedBy(gap), content = content)
}

fun Modifier.tap(onClick: () -> Unit): Modifier = this.clickable(
    interactionSource = MutableInteractionSource(), indication = null, onClick = onClick,
)

/** Botón píldora legible y cómodo al tacto con respuesta suave a 120 Hz. */
@Composable
fun Pill(
    label: String,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    size: TextUnit = 15.5.sp,
    onClick: () -> Unit,
) {
    val t = LocalTok.current
    val shape = if (height == Dp.Unspecified) RoundedCornerShape(18.dp) else RoundedCornerShape(height / 2)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.965f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "pillScale")
    val bg by animateColorAsState(if (selected) t.sel else t.track, tween(150), label = "pillBg")
    val fg by animateColorAsState(if (selected) t.selTx else t.tx, tween(150), label = "pillFg")
    val borderCol = if (selected) Color.Transparent else if (t.light) Color(0x1423222B) else Color.White.copy(alpha = 0.06f)
    val base = (if (selected && t.light) modifier.shadow(4.dp, shape, ambientColor = t.sel.copy(alpha = 0.28f), spotColor = t.sel.copy(alpha = 0.35f)) else modifier)
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .background(bg, shape)
        .border(1.dp, borderCol, shape)
    Box(
        (if (height == Dp.Unspecified) base else base.height(height))
            .clip(shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        T(label, size, if (selected) FontWeight.Bold else FontWeight.SemiBold, fg, maxLines = 1, align = TextAlign.Center)
    }
}

@Composable
fun SegRow(
    options: List<String>,
    selected: String?,
    modifier: Modifier = Modifier,
    height: Dp = 46.dp,
    size: TextUnit = 15.sp,
    onPick: (String) -> Unit,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> Pill(o, o == selected, Modifier.weight(1f), height, size) { onPick(o) } }
    }
}

@Composable
fun LabeledSeg(title: String, options: List<String>, selected: String?, labelWidth: Dp = 120.dp, height: Dp = 46.dp, onPick: (String) -> Unit) {
    val t = LocalTok.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        T(title, 15.5.sp, FontWeight.SemiBold, t.mu, Modifier.width(labelWidth), maxLines = 1)
        SegRow(options, selected, Modifier.weight(1f), height, 15.sp, onPick)
    }
}

/** Anillo de datos con punta redondeada y transición fluida. */
@Composable
fun Ring(
    value: String,
    unit: String,
    fraction: Float,
    color: Color,
    size: Dp,
    stroke: Dp = 10.dp,
    valueSize: TextUnit = 24.sp,
    unitSize: TextUnit = 13.sp,
    track: Color? = null,
) {
    val t = LocalTok.current
    val tr = track ?: t.gt
    val animFrac by animateFloatAsState(fraction.coerceIn(0.02f, 1f), tween(320, easing = FastOutSlowInEasing), label = "ringFrac")
    val animCol by animateColorAsState(color, tween(280), label = "ringCol")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = stroke.toPx()
            val d = this.size.minDimension - sw
            val tl = Offset((this.size.width - d) / 2, (this.size.height - d) / 2)
            drawArc(tr, 0f, 360f, false, tl, Size(d, d), style = Stroke(sw))
            drawArc(animCol, -90f, 360f * animFrac, false, tl, Size(d, d), style = Stroke(sw, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (value.isNotEmpty()) T(value, valueSize, FontWeight.ExtraBold, num = true, maxLines = 1)
            if (unit.isNotEmpty()) T(unit, unitSize, FontWeight.SemiBold, t.mu, maxLines = 1)
        }
    }
}

@Composable
fun Switch(on: Boolean) {
    val t = LocalTok.current
    val trackCol by animateColorAsState(if (on) t.v[1] else if (t.light) Color(0xFFD8D2C8) else Color(0xFF2E313E), tween(180), label = "swTrack")
    val thumbCol by animateColorAsState(if (on) Color.Black else if (t.light) Color.White else Color(0xFF9694A4), tween(180), label = "swThumb")
    val thumbX by animateDpAsState(if (on) 22.dp else 0.dp, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow), label = "swX")
    Box(
        Modifier.width(52.dp).height(30.dp).clip(CircleShape)
            .background(trackCol)
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.offset(x = thumbX).size(24.dp).clip(CircleShape).background(thumbCol))
    }
}

/** Barra deslizable moderna con contraste nítido. */
@Composable
fun StepBar(
    text: String,
    fraction: Float,
    fill: Color,
    modifier: Modifier = Modifier,
    height: Dp = 54.dp,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onSlide: ((Float) -> Unit)? = null,
    onRelease: (() -> Unit)? = null,
) {
    val t = LocalTok.current
    val slide by rememberUpdatedState(onSlide)
    val release by rememberUpdatedState(onRelease)
    val shape = RoundedCornerShape(height / 2)
    Box(
        modifier.fillMaxWidth().height(height).clip(shape).background(t.track)
            .border(1.dp, if (t.light) Color(0x1423222B) else Color.White.copy(alpha = 0.06f), shape)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = { release?.invoke() },
                    onDragCancel = { release?.invoke() },
                ) { change, _ ->
                    change.consume()
                    slide?.invoke((change.position.x / size.width).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    slide?.invoke((pos.x / size.width).coerceIn(0f, 1f))
                    release?.invoke()
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0.04f, 1f)).clip(shape).background(fill))
        T(text, 15.5.sp, FontWeight.Bold, modifier = Modifier.padding(horizontal = 18.dp), maxLines = 1)
    }
}

/** Columna deslizable vertical. */
@Composable
fun VBar(text: String, fraction: Float, fill: Color, modifier: Modifier = Modifier, onSlide: (Float) -> Unit, onRelease: () -> Unit) {
    val t = LocalTok.current
    val slide by rememberUpdatedState(onSlide)
    val release by rememberUpdatedState(onRelease)
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier.clip(shape).background(t.track)
            .border(1.dp, if (t.light) Color(0x1423222B) else Color.White.copy(alpha = 0.06f), shape)
            .pointerInput(Unit) {
                detectVerticalDragGestures(onDragEnd = { release() }, onDragCancel = { release() }) { change, _ ->
                    change.consume()
                    slide(1f - (change.position.y / size.height).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) { detectTapGestures { pos -> slide(1f - (pos.y / size.height).coerceIn(0f, 1f)); release() } },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(fraction.coerceIn(0.04f, 1f)).clip(shape).background(fill))
        T(text, 18.sp, FontWeight.ExtraBold, modifier = Modifier.padding(bottom = 10.dp), num = true, maxLines = 1)
    }
}

/** Tarjeta de interruptor con excelente lectura, jerarquía y transición suave. */
@Composable
fun ToggleCard(name: String, hint: String, on: Boolean, modifier: Modifier = Modifier, height: Dp = 94.dp, onClick: () -> Unit) {
    val t = LocalTok.current
    val shape = RoundedCornerShape(22.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.985f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "tgScale")
    val bg by animateColorAsState(if (on) t.sel else t.surfSolid, tween(180), label = "tgBg")
    val titleCol by animateColorAsState(if (on) t.selTx else t.tx, tween(180), label = "tgTitle")
    val hintCol by animateColorAsState(if (on) t.selTx.copy(alpha = 0.72f) else t.mu, tween(180), label = "tgHint")
    val borderCol = if (on) Color.Transparent else t.line
    Row(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .background(bg, shape)
            .border(1.dp, borderCol, shape)
            .heightIn(min = height)
            .clip(shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            T(name, 16.5.sp, FontWeight.Bold, titleCol, maxLines = 2)
            if (hint.isNotEmpty()) T(hint, 13.5.sp, FontWeight.Medium, hintCol, maxLines = 3)
        }
        Switch(on)
    }
}

@Composable
fun Title(text: String) = T(text, 30.sp, FontWeight.ExtraBold, maxLines = 1)

@Composable
fun Grid(columns: Int, count: Int, gap: Dp = 12.dp, item: @Composable RowScope.(Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        for (r in 0 until (count + columns - 1) / columns) {
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                for (c in 0 until columns) {
                    val i = r * columns + c
                    if (i < count) item(i) else Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun Tabs(options: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit) {
    val t = LocalTok.current
    Row(
        Modifier.fillMaxWidth().card(t, null, 24.dp).padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEach { (id, label) ->
            val on = id == selected
            val shape = RoundedCornerShape(20.dp)
            val bg by animateColorAsState(if (on) t.sel else Color.Transparent, tween(160), label = "tabBg")
            val fg by animateColorAsState(if (on) t.selTx else t.mu, tween(160), label = "tabFg")
            Box(
                Modifier.weight(1f).height(46.dp).clip(shape).background(bg, shape).tap { onPick(id) }.padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) { T(label, 15.sp, if (on) FontWeight.Bold else FontWeight.SemiBold, fg, maxLines = 1, align = TextAlign.Center) }
        }
    }
}

/** Rueda de colores como la de AYN: tocas o arrastras para elegir el tono y la saturación. */
@Composable
fun ColorWheel(color: Color, modifier: Modifier = Modifier, onPick: (Color, Boolean) -> Unit) {
    val pick by rememberUpdatedState(onPick)
    val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(android.graphics.Color.rgb((color.red * 255).toInt(), (color.green * 255).toInt(), (color.blue * 255).toInt()), it) }
    fun at(pos: Offset, w: Float, h: Float, final: Boolean) {
        val cx = w / 2; val cy = h / 2; val r = minOf(w, h) / 2
        val dx = pos.x - cx; val dy = pos.y - cy
        val dist = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtMost(r)
        val hue = ((Math.toDegrees(kotlin.math.atan2(dy, dx).toDouble()) + 360) % 360).toFloat()
        pick(Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, dist / r, 1f))), final)
    }
    Canvas(
        modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val w = size.width.toFloat(); val h = size.height.toFloat()
                at(down.position, w, h, false)
                var last = down.position
                while (true) {
                    val e = awaitPointerEvent()
                    val c = e.changes.firstOrNull() ?: break
                    if (!c.pressed) break
                    last = c.position; c.consume(); at(last, w, h, false)
                }
                at(last, w, h, true)
            }
        },
    ) {
        val r = size.minDimension / 2
        val hues = (0..360 step 30).map { Color(android.graphics.Color.HSVToColor(floatArrayOf(it.toFloat(), 1f, 1f))) }
        drawCircle(Brush.sweepGradient(hues), r)
        drawCircle(Brush.radialGradient(listOf(Color.White, Color.White.copy(alpha = 0f)), radius = r), r)
        val a = Math.toRadians(hsv[0].toDouble()); val d = hsv[1] * r
        val p = Offset(center.x + (kotlin.math.cos(a) * d).toFloat(), center.y + (kotlin.math.sin(a) * d).toFloat())
        drawCircle(Color.White, 15.dp.toPx(), p)
        drawCircle(color.copy(alpha = 1f), 11.dp.toPx(), p)
    }
}
