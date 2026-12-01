package com.nikalbazu.ids.ui

import android.view.KeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.nikalbazu.ids.core.Freq
import com.nikalbazu.ids.core.Grid as G
import com.nikalbazu.ids.core.Store
import com.nikalbazu.ids.core.Tile
import com.nikalbazu.ids.priv.Device
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToInt

private val GAP = 10.dp

/** Estado del arrastre: se lee solo al dibujar (no recompone todo el Panel en cada movimiento del dedo). */
private class DragState {
    var id by mutableStateOf<String?>(null)
    var resize by mutableStateOf(false)
    var origin: Tile? = null
    var dx by mutableFloatStateOf(0f)
    var dy by mutableFloatStateOf(0f)
    var target by mutableStateOf<Tile?>(null)
    var preview by mutableStateOf<List<Tile>?>(null)
}

/** Panel principal hecho de tarjetas 100 % editables (mover, cambiar tamaño, girar, quitar y agregar) con adaptación automática. */
@Composable
fun TileBoard(onPop: (String) -> Unit) {
    val t = LocalTok.current
    val s by Store.settings.collectAsState()
    val editing by Store.editing.collectAsState()
    val tray by Store.tray.collectAsState()
    val drag = remember { DragState() }
    val dens = LocalDensity.current
    val scroll = rememberScrollState()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val gapPx = with(dens) { GAP.toPx() }
        val minRowPx = with(dens) { 96.dp.toPx() }
        val cw = (constraints.maxWidth - gapPx * (G.COLS - 1)) / G.COLS
        val fitCh = (constraints.maxHeight - gapPx * (G.ROWS - 1)) / G.ROWS
        val ch = maxOf(fitCh, minRowPx)
        val boardH = G.ROWS * ch + (G.ROWS - 1) * gapPx

        fun pxOf(c: Tile) = IntOffset((c.x * (cw + gapPx)).roundToInt(), (c.y * (ch + gapPx)).roundToInt())
        fun sizeOf(c: Tile) = IntSize((c.w * cw + (c.w - 1) * gapPx).roundToInt(), (c.h * ch + (c.h - 1) * gapPx).roundToInt())

        Box(Modifier.fillMaxSize().verticalScroll(scroll, enabled = drag.id == null)) {
            Box(Modifier.fillMaxWidth().height(with(dens) { boardH.toDp() })) {
                if (editing) Canvas(Modifier.fillMaxSize()) {
                    for (y in 0 until G.ROWS) for (x in 0 until G.COLS)
                        drawRoundRect(Color.White.copy(alpha = 0.04f), Offset(x * (cw + gapPx), y * (ch + gapPx)), Size(cw, ch), CornerRadius(18f, 18f))
                }
                drag.target?.let { tg ->
                    val ghost = drag.preview?.firstOrNull { it.id == tg.id } ?: tg
                    val p = pxOf(ghost); val z = sizeOf(ghost)
                    val ok = drag.preview != null
                    Box(Modifier.offset { p }.size(with(dens) { z.width.toDp() }, with(dens) { z.height.toDp() })
                        .border(2.dp, if (ok) t.tx.copy(alpha = 0.6f) else t.v[0], RoundedCornerShape(22.dp))
                        .background((if (ok) t.tx else t.v[0]).copy(alpha = 0.07f), RoundedCornerShape(22.dp)))
                }

                val tiles = drag.preview ?: s.layout
                tiles.forEach { tile ->
                    key(tile.id) {
                        TileBox(tile, pxOf(tile), sizeOf(tile), editing, drag, cw, ch, gapPx, onPop)
                    }
                }
            }
        }

        // Bandeja para agregar tarjetas
        AnimatedVisibility(tray, enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.65f)).tap { Store.tray.value = false })
        }
        AnimatedVisibility(tray, Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it }, exit = slideOutVertically(tween(180)) { it }) {
            TrayPanel(s.layout)
        }
    }
}

@Composable
private fun TileBox(tile: Tile, pos: IntOffset, size: IntSize, editing: Boolean, drag: DragState, cw: Float, ch: Float, gapPx: Float, onPop: (String) -> Unit) {
    val t = LocalTok.current
    val info = G.INFO[tile.id] ?: return
    val col = t.v[info.color % t.v.size]
    val off = remember { Animatable(pos, IntOffset.VectorConverter) }
    val sz = remember { Animatable(size, IntSize.VectorConverter) }
    val isDragged = drag.id == tile.id

    LaunchedEffect(isDragged) {
        if (isDragged) snapshotFlow { drag.dx to drag.dy }.collect { (dx, dy) ->
            val o = drag.origin ?: return@collect
            val op = IntOffset((o.x * (cw + gapPx)).roundToInt(), (o.y * (ch + gapPx)).roundToInt())
            val os = IntSize((o.w * cw + (o.w - 1) * gapPx).roundToInt(), (o.h * ch + (o.h - 1) * gapPx).roundToInt())
            if (drag.resize) sz.snapTo(IntSize((os.width + dx).roundToInt().coerceAtLeast(cw.roundToInt()), (os.height + dy).roundToInt().coerceAtLeast((ch * 0.6f).roundToInt())))
            else off.snapTo(IntOffset(op.x + dx.roundToInt(), op.y + dy.roundToInt()))
        }
    }
    LaunchedEffect(pos, size, isDragged) {
        if (!isDragged) {
            launch { off.animateTo(pos, spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMedium)) }
            launch { sz.animateTo(size, spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMedium)) }
        }
    }

    fun cellFromDrag(o: Tile): Tile {
        val nx = (drag.dx / (cw + gapPx)); val ny = (drag.dy / (ch + gapPx))
        return if (drag.resize) o.copy(w = (o.w + nx).roundToInt().coerceIn(info.minW, G.COLS - o.x), h = (o.h + ny).roundToInt().coerceIn(info.minH, G.ROWS - o.y))
        else o.copy(x = (o.x + nx).roundToInt().coerceIn(0, G.COLS - o.w), y = (o.y + ny).roundToInt().coerceIn(0, G.ROWS - o.h))
    }
    fun start(resize: Boolean) {
        drag.origin = Store.settings.value.layout.firstOrNull { it.id == tile.id } ?: tile
        drag.resize = resize; drag.dx = 0f; drag.dy = 0f; drag.target = null; drag.preview = null
        drag.id = tile.id
    }
    fun moveBy(x: Float, y: Float) {
        drag.dx += x; drag.dy += y
        val o = drag.origin ?: return
        val tg = cellFromDrag(o)
        if (tg != drag.target) {
            drag.target = tg
            drag.preview = G.fit(Store.settings.value.layout.map { if (it.id == o.id) tg else it }, o.id)
        }
    }
    fun end() {
        val p = drag.preview
        if (p != null) Store.update { it.copy(layout = p) }
        else if (drag.target != null) Store.toast("No cabe ahí: prueba otro lugar")
        drag.id = null; drag.target = null; drag.preview = null; drag.origin = null
    }

    val dragMod = Modifier.pointerInput(editing) {
        if (editing) detectDragGestures(onDragStart = { start(false) }, onDragEnd = { end() }, onDragCancel = { end() }) { c, d -> c.consume(); moveBy(d.x, d.y) }
    }
    val shape = RoundedCornerShape(22.dp)

    Box(
        Modifier
            .layout { m, _ ->
                val z = sz.value
                val p = m.measure(Constraints.fixed(z.width.coerceAtLeast(1), z.height.coerceAtLeast(1)))
                layout(z.width, z.height) { p.place(0, 0) }
            }
            .offset { off.value }
            .zIndex(if (isDragged) 10f else 0f)
            .graphicsLayer {
                val k = if (isDragged && !drag.resize) 1.03f else 1f
                scaleX = k; scaleY = k
            }
            .card(t, null, 22.dp)
            .border(if (editing) 1.5.dp else 0.dp, if (editing) col.copy(alpha = if (isDragged) 1f else 0.55f) else Color.Transparent, shape)
            .clip(shape),
    ) {
        if (tile.id == "temp") TempTintOverlay(shape)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            TileContent(tile.id, maxWidth, maxHeight, editing, col, onPop)
        }
        if (editing) {
            Box(Modifier.matchParentSize().then(dragMod))
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(44.dp).clip(CircleShape).background(t.v[0])
                .tap { Store.update { st -> st.copy(layout = st.layout.filter { it.id != tile.id }) }; Store.toast(info.name + " quitada") },
                contentAlignment = Alignment.Center) { T("−", 24.sp, FontWeight.ExtraBold, Color.Black) }
            val canRotate = tile.w != tile.h && tile.h >= info.minW && tile.w >= info.minH
            if (canRotate) Box(Modifier.align(Alignment.BottomStart).padding(6.dp).size(48.dp).clip(CircleShape).background(t.track)
                .border(1.5.dp, t.tx.copy(alpha = 0.28f), CircleShape)
                .tap {
                    val r = tile.copy(w = tile.h, h = tile.w).let { it.copy(x = it.x.coerceAtMost(G.COLS - it.w), y = it.y.coerceAtMost(G.ROWS - it.h)) }
                    val p = G.fit(Store.settings.value.layout.map { if (it.id == tile.id) r else it }, tile.id)
                    if (p != null) Store.update { it.copy(layout = p) } else Store.toast("No hay espacio para girarla aquí")
                }, contentAlignment = Alignment.Center) { Icon(Ico.ROTATE, t.tx, 23.dp, 2.3f) }
            Box(Modifier.align(Alignment.BottomEnd).padding(6.dp).size(54.dp).clip(CircleShape).background(t.tx)
                .border(2.dp, t.bg.copy(alpha = 0.25f), CircleShape)
                .pointerInput(Unit) {
                    detectDragGestures(onDragStart = { start(true) }, onDragEnd = { end() }, onDragCancel = { end() }) { c, d -> c.consume(); moveBy(d.x, d.y) }
                }, contentAlignment = Alignment.Center) { Icon(Ico.RESIZE, t.bg, 26.dp, 2.4f) }
        }
    }
}

@Composable
private fun TrayPanel(layout: List<Tile>) {
    val t = LocalTok.current
    val used = layout.map { it.id }.toSet()
    val free = G.INFO.filterKeys { it !in used }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(t.surf).border(1.dp, t.line, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).tap { }
        .padding(horizontal = 22.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T("Agregar tarjeta", 24.sp, FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            Pill("✕", false, Modifier.width(46.dp), 44.dp, 18.sp) { Store.tray.value = false }
        }
        if (free.isEmpty()) T("Ya están todas las tarjetas en el Panel.", 16.sp, FontWeight.SemiBold, t.mu)
        else T("Toca una para colocarla en el primer hueco libre. Luego muévela o ajusta su tamaño.", 14.5.sp, FontWeight.Medium, t.mu)
        val list = free.entries.toList()
        Grid(3, list.size, 10.dp) { i ->
            val (id, info) = list[i]
            val c = t.v[info.color % t.v.size]
            Row(Modifier.weight(1f).height(82.dp).clip(RoundedCornerShape(20.dp)).background(t.track)
                .tap {
                    val p = G.add(Store.settings.value.layout, id)
                    if (p != null) { Store.update { it.copy(layout = p) }; Store.tray.value = false; Store.toast(info.name + " agregada") }
                    else Store.toast("No hay espacio libre: quita otra tarjeta")
                }.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(c.copy(alpha = 0.2f)).border(2.dp, c, CircleShape))
                Column(Modifier.weight(1f)) {
                    T(info.name, 16.sp, FontWeight.Bold, maxLines = 1)
                    T(info.hint, 13.sp, FontWeight.Medium, t.mu, maxLines = 1)
                }
            }
        }
    }
}

// ------------------------------------------------------------------
// Contenido adaptable a cualquier tamaño elegido por el usuario.
// ------------------------------------------------------------------

private data class Row2(val k: String, val v: String)
private data class AccItem(val key: String, val label: String, val ico: String, val col: Int)

@Composable
private fun TempTintOverlay(shape: RoundedCornerShape) {
    val tele by Store.tele.collectAsState()
    val accent by animateColorAsState(tempColor(tele.socC ?: 0f), tween(450), label = "tempTint")
    Box(Modifier.fillMaxSize().background(accent.copy(alpha = 0.08f), shape).border(1.dp, accent.copy(alpha = 0.36f), shape))
}

@Composable
private fun TempHeaderRow(title: String, editing: Boolean) {
    val t = LocalTok.current
    val tele by Store.tele.collectAsState()
    val c = tele.socC ?: 0f
    val col by animateColorAsState(tempColor(c), tween(450), label = "tempDot")
    Row(
        Modifier.height(24.dp).padding(end = if (editing) 38.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(col))
        T(title, 16.5.sp, FontWeight.ExtraBold, modifier = Modifier.weight(1f), maxLines = 1)
        if (!editing) {
            Box(Modifier.clip(RoundedCornerShape(12.dp)).background(t.track).padding(horizontal = 9.dp, vertical = 2.dp)) {
                T(tempState(c), 12.5.sp, FontWeight.Bold, col, maxLines = 1)
            }
        }
    }
}

@Composable
private fun TempBody(W: Dp, H: Dp, onTap: () -> Unit) {
    val s by Store.settings.collectAsState()
    val tele by Store.tele.collectAsState()
    val fanNow by Store.fanNow.collectAsState()
    val c = tele.socC ?: 0f
    val fanBase = if (s.fan == "Inteligente" && fanNow.isNotBlank()) fanNow else s.fan
    val fanVal = tele.fanRpm?.let { "$fanBase · $it" } ?: fanBase
    RingRows(deg(tele.socC), "chip", c / chipScaleC(), tempColor(c), listOf(
        tele.skinC?.let { Row2("Carcasa", "${it.toInt()} °C") } ?: Row2("Batería", tele.batteryC?.let { "${it.toInt()} °C" } ?: "—"),
        Row2("Ventilador", fanVal),
        Row2("Máxima hoy", if (tele.maxTodayC > 0) "${tele.maxTodayC.toInt()} °C" else "—"),
    ), W, H, onTap)
}

@Composable
private fun FanBody(col: Color, W: Dp, H: Dp, onTap: () -> Unit) {
    val s by Store.settings.collectAsState()
    val tele by Store.tele.collectAsState()
    val fanNow by Store.fanNow.collectAsState()
    RingRows(tele.fanRpm?.toString() ?: "—", "rpm", (tele.fanRpm ?: 0) / 6000f, col,
        listOf(Row2("Modo", if (s.fan == "Inteligente" && fanNow.isNotBlank()) fanNow else s.fan), Row2("Chip", deg(tele.socC))), W, H, onTap)
}

@Composable
private fun BateriaBody(W: Dp, H: Dp, onTap: () -> Unit) {
    val t = LocalTok.current
    val tele by Store.tele.collectAsState()
    RingRows("${tele.batteryPct}%", if (tele.charging) "cargando" else "batería", tele.batteryPct / 100f, if (tele.batteryPct <= 20) t.v[0] else t.v[1],
        listOf(Row2("Quedan", tele.minutesLeft?.let { "${it / 60}h ${it % 60}m" } ?: "—"), Row2("Temp.", tele.batteryC?.let { "${it.toInt()} °C" } ?: "—")), W, H, onTap)
}

@Composable
private fun TileContent(id: String, W0: Dp, H0: Dp, editing: Boolean, col: Color, onPop: (String) -> Unit) {
    val t = LocalTok.current
    val s by Store.settings.collectAsState()
    val info = G.INFO[id] ?: return

    // Modo compacto sin encabezado para sliders horizontales (Brillo / Volumen), FPS y Accesos en franja de 1 fila
    val isSlider = id == "brillo" || id == "volumen"
    val verticalSlider = isSlider && H0 > W0 * 1.15f
    val compactStrip = H0 < 125.dp && id in setOf("brillo", "volumen", "fps", "accesos", "stats")
    val nav = { sec: String, tab: String? ->
        if (!editing) Store.nav {
            when (sec) {
                "perf" -> it.copy(sec = "perf", ctTab = tab ?: it.ctTab)
                "consola" -> it.copy(sec = "consola", conTab = tab ?: it.conTab)
                else -> it.copy(sec = sec)
            }
        }
    }

    if (isSlider && !verticalSlider) {
        // Slider horizontal adaptable a cualquier tamaño (compacto o gigante)
        HorizontalSliderTile(id, W0, H0, col, editing, onPop)
        return
    }

    val narrowVertical = verticalSlider && W0 < 120.dp
    val padH = if (narrowVertical) 8.dp else if (compactStrip) 14.dp else 16.dp
    val padV = if (narrowVertical) 10.dp else if (compactStrip) 10.dp else 13.dp
    val showHeader = !compactStrip && id != "reloj"
    val headerH = if (narrowVertical) 26.dp else if (showHeader) 24.dp else 0.dp
    val W = (W0 - padH * 2).coerceAtLeast(24.dp)
    val H = (H0 - padV * 2 - headerH - if (headerH > 0.dp) 8.dp else 0.dp).coerceAtLeast(24.dp)

    Column(Modifier.fillMaxSize().padding(horizontal = padH, vertical = padV), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (narrowVertical) {
            Box(Modifier.fillMaxWidth().height(26.dp).tap { if (!editing) onPop(id) }, contentAlignment = Alignment.Center) {
                Icon(if (id == "brillo") Ico.SUN else Ico.VOL, col, 22.dp, 2.2f)
            }
        } else if (showHeader || editing) {
            if (id == "temp") {
                TempHeaderRow(info.name, editing)
            } else {
                var title = info.name
                var badge = ""
                var headerTap: (() -> Unit)? = null
                when (id) {
                    "ct" -> title = "ClusterTune · " + (if (Device.ctLinked(s)) com.nikalbazu.ids.core.ClusterTune.state.collectAsState().value.profile ?: "—" else s.ct)
                    "brillo", "volumen" -> {
                        badge = if (W0 >= 220.dp) "Por pantalla ›" else ""
                        headerTap = { if (!editing) onPop(id) }
                    }
                    "juego" -> title = Store.foreground.collectAsState().value?.let { Device.label(it) } ?: "Ningún juego abierto"
                    "reloj" -> title = if (editing) "Reloj" else ""
                }
                if (title.isNotEmpty()) Row(
                    Modifier.height(24.dp).padding(end = if (editing) 38.dp else 0.dp).then(if (headerTap != null) Modifier.tap(headerTap) else Modifier),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(col))
                    T(title, 16.5.sp, FontWeight.ExtraBold, modifier = Modifier.weight(1f), maxLines = 1)
                    if (badge.isNotEmpty() && !editing) {
                        Box(Modifier.clip(RoundedCornerShape(12.dp)).background(t.track).padding(horizontal = 9.dp, vertical = 2.dp)) {
                            T(badge, 12.5.sp, FontWeight.Bold, t.mu, maxLines = 1)
                        }
                    }
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (id) {
                "temp" -> TempBody(W, H) { nav("perf", "fan") }
                "consola" -> ConsolaBody(W, H)
                "fps" -> FpsBody(W, H)
                "ct" -> CtBody(W, H, editing)
                "stats" -> StatsBody(W, H) { nav("perf", "perf") }
                "brillo" -> {
                    var v by remember { mutableIntStateOf(Device.topBrightness()) }
                    Slide(v, t.v[4].copy(alpha = 0.45f), verticalSlider, { v = it }) {
                        Device.setTopBrightness(v); if (Store.settings.value.brightLinked) Device.setBottomBrightness(v)
                    }
                }
                "volumen" -> {
                    var v by remember { mutableIntStateOf(Device.volume()) }
                    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1500); val r = Device.volume(); if (kotlin.math.abs(r - v) > 7) v = r } }
                    Slide(v, t.v[2].copy(alpha = 0.45f), verticalSlider, { if (it != v) { v = it; Device.setVolume(it) } }) {}
                }
                "accesos" -> AccessBody(W, H)
                "luces" -> RingRows("${s.ledBright}%", "brillo", s.ledBright / 100f, Color(if (s.effect == "Apagadas") 0xFF55535C else s.ledL),
                    listOf(Row2("Efecto", s.effect), Row2("Color", if (s.ledSame) "Iguales" else "Distinto")), W, H) { nav("consola", "led") }
                "fan" -> FanBody(col, W, H) { nav("perf", "fan") }
                "bateria" -> BateriaBody(W, H) { nav("perf", "bat") }
                "reloj" -> {
                    var now by remember { mutableStateOf(java.util.Date()) }
                    LaunchedEffect(Unit) { while (true) { now = java.util.Date(); kotlinx.coroutines.delay(10_000) } }
                    val size = minOf(W.value / 3f, (H0.value - padV.value * 2) * 0.72f, 120f).coerceAtLeast(24f)
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        T(java.text.SimpleDateFormat("HH:mm", java.util.Locale("es", "CL")).format(now), size.sp, FontWeight.ExtraBold, num = true, maxLines = 1)
                    }
                }
                "musica" -> {
                    val ctx = LocalContext.current
                    val all = listOf("«" to KeyEvent.KEYCODE_MEDIA_PREVIOUS, "II" to KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "»" to KeyEvent.KEYCODE_MEDIA_NEXT)
                    val list = if (W < 170.dp) listOf(all[1]) else all
                    ChipFill(list.size, W, H, 52.dp, prefer = listOf(list.size to 1, 1 to list.size)) { i, _ ->
                        Pill(list[i].first, list[i].first == "II", Modifier.fillMaxSize(), height = Dp.Unspecified, size = 20.sp) { mediaKey(ctx, list[i].second) }
                    }
                }
                "juego" -> {
                    val items = listOf("Cerrar juego", "Ajustes del juego")
                    ChipFill(2, W, H, 120.dp) { i, _ ->
                        Pill(items[i], i == 1, Modifier.fillMaxSize(), height = Dp.Unspecified, size = 15.sp) {
                            if (i == 0) Device.closeGame() else nav("consola", "games")
                        }
                    }
                }
            }
        }
    }
}

/** Slider horizontal adaptable (Brillo / Volumen) que escala íconos, barra y texto según el tamaño real de la tarjeta. */
@Composable
private fun HorizontalSliderTile(id: String, W0: Dp, H0: Dp, col: Color, editing: Boolean, onPop: (String) -> Unit) {
    val t = LocalTok.current
    val isBright = id == "brillo"
    var v by remember { mutableIntStateOf(if (isBright) Device.topBrightness() else Device.volume()) }
    // Se actualiza solo si cambió por fuera (botones de volumen, panel de AYN), para no mostrar un número viejo.
    LaunchedEffect(isBright) { while (true) { kotlinx.coroutines.delay(1500); val r = if (isBright) Device.topBrightness() else Device.volume(); if (kotlin.math.abs(r - v) > 7) v = r } }
    val slide by rememberUpdatedState<(Int) -> Unit> { nv ->
        v = nv
        if (!isBright) Device.setVolume(nv)
    }
    val release by rememberUpdatedState<() -> Unit> {
        if (isBright) {
            Device.setTopBrightness(v)
            if (Store.settings.value.brightLinked) Device.setBottomBrightness(v)
        }
    }
    val pad = (minOf(W0.value, H0.value) * 0.10f).coerceIn(6f, 16f).dp
    val btnSize = (H0.value * 0.56f).coerceIn(32f, 56.dp.value).dp
    val icoSize = (btnSize.value * 0.50f).coerceIn(16f, 26f).dp
    val showLabel = W0 >= 195.dp
    val showDetail = W0 >= 150.dp
    val textSp = (minOf(H0.value * 0.21f, W0.value * 0.08f)).coerceIn(13f, 22f).sp
    val barShape = RoundedCornerShape((H0.value * 0.22f).coerceIn(12f, 22f).dp)

    Row(
        Modifier.fillMaxSize().padding(pad),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.size(btnSize).clip(RoundedCornerShape(14.dp)).background(col.copy(alpha = 0.16f))
                .tap { if (!editing) onPop(id) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (isBright) Ico.SUN else Ico.VOL, col, icoSize, 2.2f)
        }
        Box(
            Modifier.weight(1f).fillMaxHeight().clip(barShape).background(t.track)
                .border(1.dp, if (t.light) Color(0x1423222B) else Color.White.copy(alpha = 0.06f), barShape)
                .pointerInput(editing) {
                    if (!editing) detectHorizontalDragGestures(onDragEnd = { release() }, onDragCancel = { release() }) { c, _ ->
                        c.consume()
                        slide(((c.position.x / size.width) * 100).roundToInt().coerceIn(if (isBright) 1 else 0, 100))
                    }
                }
                .pointerInput(editing) {
                    if (!editing) detectTapGestures { p ->
                        slide(((p.x / size.width) * 100).roundToInt().coerceIn(if (isBright) 1 else 0, 100))
                        release()
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.fillMaxHeight().fillMaxWidth((v / 100f).coerceAtLeast(0.05f)).clip(barShape).background(col.copy(alpha = 0.36f)))
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (showLabel) T(if (isBright) "Brillo" else "Volumen", textSp, FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
                else Spacer(Modifier.weight(1f))
                T("$v%", textSp, FontWeight.ExtraBold, num = true, maxLines = 1)
            }
        }
        if (showDetail) {
            Box(
                Modifier.size(btnSize).clip(RoundedCornerShape(14.dp)).background(t.track)
                    .border(1.dp, t.line, RoundedCornerShape(14.dp))
                    .tap { if (!editing) onPop(id) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Ico.SLIDERS, t.mu, (icoSize.value * 0.9f).dp, 2.1f)
            }
        }
    }
}

/** Contador exacto de FPS de la pantalla superior + frametime (ms) + gráfica en vivo adaptable a cualquier tamaño. */
@Composable
private fun FpsBody(W: Dp, H: Dp) {
    val t = LocalTok.current
    val s by Store.settings.collectAsState()
    val tele by Store.tele.collectAsState()
    val fps = tele.fps
    val fc = fpsColor(fps, t)
    val fpsTxt = fps?.let { "${it.roundToInt()}" } ?: "—"
    val msTxt = fps?.takeIf { it > 0f }?.let { String.format(Locale("es"), "%.1f ms", 1000f / it) } ?: "midiendo"
    val maxScale = if (s.hz.startsWith("120")) 125f else 65f
    val tall = H >= 125.dp
    val showGraph = W >= 190.dp
    val fpsSp = (if (tall) minOf(H.value * 0.36f, W.value * 0.22f) else minOf(H.value * 0.50f, W.value * 0.16f)).coerceIn(22f, 78f).sp
    val subSp = (fpsSp.value * 0.34f).coerceIn(11.5f, 18f).sp

    if (tall) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                T(fpsTxt, fpsSp, FontWeight.Black, fc, num = true, maxLines = 1)
                Column(Modifier.padding(bottom = 6.dp)) {
                    T("FPS", (subSp.value * 1.1f).sp, FontWeight.ExtraBold, maxLines = 1)
                    T(msTxt, subSp, FontWeight.SemiBold, t.mu, num = true, maxLines = 1)
                }
                Spacer(Modifier.weight(1f))
                if (W >= 220.dp) Box(Modifier.clip(RoundedCornerShape(12.dp)).background(t.track).padding(horizontal = 10.dp, vertical = 4.dp)) {
                    T(s.hz, (subSp.value * 0.9f).coerceAtLeast(11.5f).sp, FontWeight.Bold, t.mu, maxLines = 1)
                }
            }
            if (showGraph) FpsSparkline(tele.fpsHistory, fc, maxScale, Modifier.fillMaxWidth().weight(1f).padding(top = 6.dp))
        }
    } else {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.Center) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(fc))
                    T("FPS arriba", (subSp.value * 0.92f).coerceIn(11f, 14f).sp, FontWeight.Bold, t.mu, maxLines = 1)
                }
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    T(fpsTxt, fpsSp, FontWeight.Black, fc, num = true, maxLines = 1)
                    if (W >= 140.dp) T(msTxt, subSp, FontWeight.Bold, t.mu, Modifier.padding(bottom = 4.dp), num = true, maxLines = 1)
                }
            }
            if (showGraph) Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                FpsSparkline(tele.fpsHistory, fc, maxScale, Modifier.fillMaxWidth().weight(1f).padding(vertical = 2.dp))
                if (H >= 64.dp) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    T(if (fps != null && fps >= 55f) "fluido" else if (fps != null) "variable" else "pantalla 0", 11.sp, FontWeight.Medium, t.mu, maxLines = 1)
                    T("tope ${s.hz}", 11.sp, FontWeight.SemiBold, t.mu, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun FpsSparkline(values: List<Float>, color: Color, maxVal: Float, modifier: Modifier) {
    Canvas(modifier) {
        val pts = if (values.size >= 2) values else listOf(0f, 0f)
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f) return@Canvas
        val line = Path()
        val fill = Path()
        pts.forEachIndexed { idx, v ->
            val x = (idx.toFloat() / (pts.size - 1).coerceAtLeast(1)) * w
            val norm = (v / maxVal).coerceIn(0f, 1f)
            val y = h - 3f - norm * (h - 6f)
            if (idx == 0) {
                line.moveTo(x, y)
                fill.moveTo(x, h)
                fill.lineTo(x, y)
            } else {
                line.lineTo(x, y)
                fill.lineTo(x, y)
            }
        }
        fill.lineTo(w, h)
        fill.close()
        drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), Color.Transparent)))
        drawPath(line, color, style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Anillo con filas de datos limpias al lado o debajo según espacio real. */
@Composable
private fun RingRows(value: String, unit: String, fraction: Float, color: Color, rows: List<Row2>, W: Dp, H: Dp, onTap: () -> Unit) {
    val t = LocalTok.current
    val w = W.value; val h = H.value
    var ring: Float; var row = true; var n: Int
    if (h < 96) {
        ring = minOf(h, 54f); n = minOf(rows.size, floor((h + 4) / 24).toInt().coerceAtLeast(0)); if (w - ring - 14 < 120) n = 0
    } else {
        val rRow = minOf(h, 156f, w - 14 - 145)
        if (rRow >= 88) { ring = rRow; n = minOf(rows.size, floor((h + 6) / 26).toInt()) }
        else {
            row = false; ring = minOf(w * 0.68f, 146f, h - 22)
            n = minOf(rows.size, floor((h - ring - 10) / 25).toInt().coerceAtLeast(0))
            if (ring > h * 0.58f && rows.isNotEmpty()) {
                ring = minOf(w * 0.64f, floor(h * 0.54f))
                n = minOf(rows.size, floor((h - ring - 10) / 25).toInt().coerceAtLeast(0))
            }
        }
    }
    val showRing = ring >= 44
    val vSize = (ring * 0.28f).coerceIn(16f, 42f).sp
    val ringView = @Composable {
        if (showRing) Ring(value, if (ring >= 78) unit else "", fraction, color, ring.dp, (ring / 13f).coerceIn(6f, 12f).dp, vSize, 13.sp)
        else T(value, 24.sp, FontWeight.ExtraBold, color, num = true, maxLines = 1)
    }
    val rowsView = @Composable { mod: Modifier ->
        Column(mod, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
            rows.take(n).forEach { r ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    T(r.k, 14.sp, FontWeight.Medium, t.mu, Modifier.weight(1f), maxLines = 1)
                    T(r.v, 14.5.sp, FontWeight.Bold, maxLines = 1, align = TextAlign.End)
                }
            }
        }
    }
    if (row) Row(Modifier.fillMaxSize().tap(onTap), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)) {
        ringView(); if (n > 0) rowsView(Modifier.weight(1f))
    } else Column(Modifier.fillMaxSize().tap(onTap), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
        ringView(); if (n > 0) rowsView(Modifier.fillMaxWidth())
    }
}

@Composable
private fun ChipFill(n: Int, W: Dp, H: Dp, minW: Dp, prefer: List<Pair<Int, Int>>? = null, cell: @Composable (Int, Dp) -> Unit) {
    if (n <= 0) return
    val cands = prefer ?: listOf(4 to 1, 2 to 2, 1 to 4, 3 to 2, 2 to 1, 1 to 2, 3 to 1, 1 to 3, 1 to 1)
    var best: Triple<Int, Int, Float>? = null; var bestScore = -1f; var bestN = 1
    for ((cols, rows) in cands) {
        val k = minOf(n, cols * rows)
        if (cols > k && rows == 1) continue
        val cw = (W.value - (cols - 1) * 8) / cols; val chh = (H.value - (rows - 1) * 8) / rows
        if (cw < minW.value || chh < 38) continue
        val score = k * 1000 + minOf(cw / 2.4f, chh)
        if (score > bestScore) { bestScore = score; best = Triple(cols, rows, chh); bestN = k }
    }
    val (cols, _, chh) = best ?: Triple(1, 1, H.value.coerceAtLeast(38f))
    val rowsUsed = (bestN + cols - 1) / cols
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (r in 0 until rowsUsed) Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in 0 until cols) {
                val i = r * cols + c
                Box(Modifier.weight(1f).fillMaxHeight()) { if (i < bestN) cell(i, chh.dp) }
            }
        }
    }
}

/** Controles directos de Consola: se adaptan automáticamente a tarjetas estrechas, medianas o grandes. */
@Composable
private fun ConsolaBody(W: Dp, H: Dp) {
    val t = LocalTok.current
    val s by Store.settings.collectAsState()
    val ctLabel = if (Device.ctLinked(s)) com.nikalbazu.ids.core.ClusterTune.state.collectAsState().value.profile ?: "ClusterTune" else s.ct

    if (H.value >= 195f) {
        val rowH = (H.value - 20f) / 3f
        val pillSp = (minOf(rowH * 0.24f, W.value * 0.036f)).coerceIn(12.5f, 18f).sp
        val lblSp = (pillSp.value * 0.90f).coerceIn(11.5f, 15.5f).sp
        val fit3 = W.value >= 270f
        val fitScreens = W.value >= 330f

        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // 1. Rendimiento + perfil ClusterTune
            Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    T("Rendimiento", lblSp, FontWeight.SemiBold, t.mu, maxLines = 1)
                    if (W >= 290.dp) T("ClusterTune · $ctLabel", lblSp, FontWeight.Bold, t.tx, maxLines = 1)
                }
                val opts = listOf("Ahorro", "Equilibrado", "Rendimiento")
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (fit3) opts.forEach { o ->
                        Pill(o, s.perf == o, Modifier.weight(1f).fillMaxHeight(), Dp.Unspecified, pillSp) { Device.setPerf(o) }
                    } else Pill(s.perf, true, Modifier.weight(1f).fillMaxHeight(), Dp.Unspecified, pillSp) {
                        Device.setPerf(opts[(opts.indexOf(s.perf) + 1) % opts.size])
                    }
                }
            }
            // 2. Ventilador
            Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                T("Ventilador", lblSp, FontWeight.SemiBold, t.mu, maxLines = 1)
                val opts = listOf("Silencio", "Inteligente", "Máx")
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (fit3) opts.forEach { o ->
                        Pill(o, s.fan == o, Modifier.weight(1f).fillMaxHeight(), Dp.Unspecified, pillSp) { Device.setFan(o) }
                    } else Pill(s.fan, true, Modifier.weight(1f).fillMaxHeight(), Dp.Unspecified, pillSp) {
                        Device.setFan(opts[(opts.indexOf(s.fan) + 1) % opts.size])
                    }
                }
            }
            // 3. Pantallas + botón rápido 60/120 Hz
            Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                T("Pantallas y refresco", lblSp, FontWeight.SemiBold, t.mu, maxLines = 1)
                val opts = listOf("Dos", "Arriba", "Abajo")
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (fitScreens) opts.forEach { o ->
                        Pill(o, s.mode == o, Modifier.weight(1f).fillMaxHeight(), Dp.Unspecified, pillSp) { Device.setScreens(o) }
                    } else Pill("Pantallas: ${s.mode}", true, Modifier.weight(1f).fillMaxHeight(), Dp.Unspecified, pillSp) {
                        Device.setScreens(opts[(opts.indexOf(s.mode) + 1) % opts.size])
                    }
                    val hzShape = RoundedCornerShape(18.dp)
                    Box(
                        Modifier.fillMaxHeight().clip(hzShape).background(t.v[2].copy(alpha = 0.16f))
                            .border(1.dp, t.v[2].copy(alpha = 0.45f), hzShape)
                            .tap { Device.setHz(if (s.hz.startsWith("120")) "60 Hz" else "120 Hz") }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        T(s.hz, pillSp, FontWeight.ExtraBold, t.v[2], maxLines = 1)
                    }
                }
            }
        }
    } else {
        val all = listOf(
            Triple("Rendimiento", listOf("Ahorro", "Equilibrado", "Rendimiento"), s.perf) to { o: String -> Device.setPerf(o) },
            Triple("Ventilador", listOf("Silencio", "Inteligente", "Máx"), s.fan) to { o: String -> Device.setFan(o) },
            Triple("Pantallas", listOf("Dos", "Arriba", "Abajo"), s.mode) to { o: String -> Device.setScreens(o) },
            Triple("Refresco", listOf("60 Hz", "120 Hz"), s.hz) to { o: String -> Device.setHz(o) },
        )
        val n = ((H.value + 6) / 46).toInt().coerceIn(1, 4)
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            all.take(n).forEach { (row, pick) ->
                val (name, opts, cur) = row
                Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val fit = W.value / opts.size >= 86
                    if (fit) opts.forEach { o -> Pill(o, o == cur, Modifier.weight(1f).fillMaxHeight(), Dp.Unspecified, 14.sp) { pick(o) } }
                    else Pill("$name: $cur", true, Modifier.weight(1f).fillMaxHeight(), Dp.Unspecified, 14.sp) {
                        pick(opts[(opts.indexOf(cur) + 1) % opts.size])
                    }
                }
            }
        }
    }
}

@Composable
private fun CtBody(W: Dp, H: Dp, editing: Boolean) {
    val t = LocalTok.current
    val s by Store.settings.collectAsState()
    val tele by Store.tele.collectAsState()
    val cts by com.nikalbazu.ids.core.ClusterTune.state.collectAsState()
    val linked = Device.ctLinked(s)
    val p = tele.cpuMax["7"] ?: s.caps["p"] ?: Freq.STOCK.getValue("p")
    val g = tele.gpuMaxHz?.toInt()?.takeIf { it > 0 } ?: s.caps["gpu"] ?: Freq.STOCK.getValue("gpu")
    val at = if (linked) cts.autoTune else s.autoTune
    val names = if (linked) listOf("Elegir perfil", "Auto Tune") else listOf("Stock", "Batería", "Silencioso", "Equilibrado")
    val onChip = { i: Int -> if (linked) Device.clusterTune(if (i == 0) "picker" else "tuner") else Device.applyCaps(names[i]) }
    val sel = { i: Int -> if (linked) i == 1 && at else s.ct == names[i] }
    val rows = listOf(Row2("GPU", "${g / 1_000_000} MHz"), Row2("Auto Tune", if (at) "activo" else "apagado"))
    if (H.value < 100 && W.value >= 460) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Ring(ghz(p), "", p / 3187200f, t.v[3], minOf(H.value, 52f).dp, 6.dp, 14.sp, 11.sp)
            names.forEachIndexed { i, nm -> Pill(nm, sel(i), Modifier.weight(1f).fillMaxHeight(), Dp.Unspecified, 14.5.sp) { if (!editing) onChip(i) } }
        }
        return
    }
    val chipH = if (H.value >= 140) 48f else 0f
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            RingRows(ghz(p), "GHz · CPU", p / 3187200f, t.v[3], rows, W, (H.value - chipH).dp) { if (!editing) { if (linked) Device.openClusterTune() else Store.nav { it.copy(sec = "perf", ctTab = "perf") } } }
        }
        if (chipH > 0) Box(Modifier.fillMaxWidth().height(42.dp)) {
            ChipFill(names.size, W, 42.dp, 92.dp, prefer = listOf(names.size to 1, 2 to 1, 1 to 1)) { i, _ ->
                Pill(names[i], sel(i), Modifier.fillMaxSize(), Dp.Unspecified, 14.5.sp) { onChip(i) }
            }
        }
    }
}

@Composable
private fun StatsBody(W: Dp, H: Dp, onTap: () -> Unit) {
    val t = LocalTok.current
    val tele by Store.tele.collectAsState()
    val list = stats(tele)
    val cands = listOf(4 to 1, 2 to 2, 1 to 4, 2 to 1, 1 to 2, 1 to 1)
    var bestCols = 2; var bestRows = 2; var bestScore = -1f
    for ((cols, rows) in cands) {
        val k = minOf(4, cols * rows)
        val cw = (W.value - (cols - 1) * 10) / cols
        val chh = (H.value - (rows - 1) * 6) / rows
        if (cw < 105f || chh < 32f) continue
        val score = k * 1000f + minOf(cw * 0.45f, chh)
        if (score > bestScore) { bestScore = score; bestCols = cols; bestRows = rows }
    }
    val cellW = (W.value - (bestCols - 1) * 10) / bestCols
    val cellH = (H.value - (bestRows - 1) * 6) / bestRows
    val ringD = minOf(cellH * 0.78f, cellW * 0.34f, 74f).coerceIn(26f, 74f).dp
    val valSp = (ringD.value * 0.44f).coerceIn(13.5f, 24f).sp
    val lblSp = (ringD.value * 0.32f).coerceIn(10.5f, 15.5f).sp
    val n = minOf(4, bestCols * bestRows)

    Column(Modifier.fillMaxSize().tap(onTap), verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
        for (ri in 0 until (n + bestCols - 1) / bestCols) {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                for (ci in 0 until bestCols) {
                    val i = ri * bestCols + ci
                    Box(Modifier.weight(1f)) {
                        if (i < n) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            val st = list[i]
                            Ring("", "", st.fraction, t.v[st.color], ringD, (ringD.value / 7f).coerceIn(4.5f, 9f).dp, track = t.track)
                            Column {
                                T(st.label, lblSp, FontWeight.SemiBold, t.mu, maxLines = 1)
                                T("${st.value} ${st.unit}", valSp, FontWeight.ExtraBold, num = true, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccessBody(W: Dp, H: Dp) {
    val t = LocalTok.current
    val states by Device.states.collectAsState()
    LaunchedEffect(Unit) { Device.refreshStates() }
    val items = listOf(
        AccItem("Direct power supply", "Carga directa", Ico.POWER, 4),
        AccItem("Force landscape", "Horizontal", Ico.LAND, 2),
        AccItem("Captura", "Captura", Ico.SHOT, 3),
        AccItem("Clean memory", "Limpiar RAM", Ico.RAM, 1),
    )
    val cands = listOf(4 to 1, 2 to 2, 1 to 4, 2 to 1, 1 to 2, 1 to 1)
    var bestCols = 4; var bestRows = 1; var bestScore = -1f
    for ((cols, rows) in cands) {
        val k = minOf(items.size, cols * rows)
        val cw = (W.value - (cols - 1) * 8) / cols
        val chh = (H.value - (rows - 1) * 8) / rows
        if (cw < 48f || chh < 36f) continue
        val score = k * 1000f + minOf(cw * 0.45f, chh)
        if (score > bestScore) { bestScore = score; bestCols = cols; bestRows = rows }
    }
    val cellW = (W.value - (bestCols - 1) * 8) / bestCols
    val cellH = (H.value - (bestRows - 1) * 8) / bestRows
    val iconOnly = cellW < 115f
    val icoSize = minOf(cellH * 0.44f, cellW * 0.34f, 34f).coerceIn(18f, 34f).dp
    val lblSp = minOf(cellH * 0.27f, cellW * 0.115f, 20f).coerceIn(12.5f, 20f).sp
    val n = minOf(items.size, bestCols * bestRows)

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (r in 0 until (n + bestCols - 1) / bestCols) {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (c in 0 until bestCols) {
                    val i = r * bestCols + c
                    if (i < n) {
                        val it = items[i]
                        val col = t.v[it.col % t.v.size]
                        val action = it.key == "Clean memory" || it.key == "Captura"
                        val on = !action && (states[it.key] ?: false)
                        val shape = RoundedCornerShape(16.dp)
                        val bg by animateColorAsState(if (on) t.sel else t.track, tween(150), label = "accBg")
                        val fg by animateColorAsState(if (on) t.selTx else t.tx, tween(150), label = "accFg")
                        val icoCol by animateColorAsState(if (on) t.selTx else col, tween(150), label = "accIco")
                        Row(
                            Modifier.weight(1f).fillMaxHeight().clip(shape).background(bg)
                                .border(1.dp, if (on) Color.Transparent else Color.White.copy(alpha = 0.06f), shape)
                                .tap { Device.toggle(it.key) }.padding(horizontal = if (iconOnly) 4.dp else 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        ) {
                            Icon(it.ico, icoCol, icoSize, 2.2f)
                            if (!iconOnly) T(it.label, lblSp, FontWeight.Bold, fg, maxLines = 1)
                        }
                    } else Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** Barra deslizable adaptable (vertical si la tarjeta es alta, horizontal si es ancha). */
@Composable
private fun Slide(value: Int, fill: Color, vertical: Boolean, onSlide: (Int) -> Unit, onRelease: () -> Unit) {
    val t = LocalTok.current
    val slide by rememberUpdatedState(onSlide); val release by rememberUpdatedState(onRelease)
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier.fillMaxSize().clip(shape).background(t.track)
            .border(1.dp, if (t.light) Color(0x1423222B) else Color.White.copy(alpha = 0.06f), shape)
            .pointerInput(vertical) {
                if (vertical) detectVerticalDragGestures(onDragEnd = { release() }, onDragCancel = { release() }) { c, _ ->
                    c.consume(); slide(((1f - c.position.y / size.height) * 100).roundToInt().coerceIn(1, 100))
                } else detectHorizontalDragGestures(onDragEnd = { release() }, onDragCancel = { release() }) { c, _ ->
                    c.consume(); slide(((c.position.x / size.width) * 100).roundToInt().coerceIn(1, 100))
                }
            }
            .pointerInput(vertical) {
                detectTapGestures { p ->
                    slide((if (vertical) (1f - p.y / size.height) * 100 else p.x / size.width * 100).roundToInt().coerceIn(1, 100)); release()
                }
            },
        contentAlignment = if (vertical) Alignment.BottomCenter else Alignment.CenterStart,
    ) {
        Box(if (vertical) Modifier.fillMaxWidth().fillMaxHeight((value / 100f).coerceAtLeast(0.05f)).clip(shape).background(fill)
            else Modifier.fillMaxHeight().fillMaxWidth((value / 100f).coerceAtLeast(0.05f)).clip(shape).background(fill))
        Box(Modifier.matchParentSize().padding(8.dp), contentAlignment = if (vertical) Alignment.BottomCenter else Alignment.Center) {
            T("$value", 19.sp, FontWeight.ExtraBold, num = true, maxLines = 1, align = TextAlign.Center)
        }
    }
}
