package com.nikalbazu.ids.ui

import android.media.AudioManager
import android.view.KeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nikalbazu.ids.core.Store
import com.nikalbazu.ids.priv.Device
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val EaseOut120 = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * Panel completo de la pantalla inferior (OLED 3.92", 1240×1080).
 * Diseño minimalista en 4 pestañas con escala real de lectura.
 */
@Composable
fun PanelRoot() {
    val ctx = LocalContext.current
    val s by Store.settings.collectAsState()
    val nav by Store.nav.collectAsState()
    val tok = remember(s.design, s.palette, s.font, s.techNumbers) { buildTok(ctx, s) }
    val baseW = when (s.size) {
        "Compacta", "Pequeña" -> 1040f
        "Grande" -> 820f
        else -> 920f
    }

    val off by Store.bottomOff.collectAsState()
    if (off) {
        // Pantalla de abajo "apagada": negro puro y se tragan los toques. Se enciende manteniendo el botón AYN.
        Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {
            awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
        })
        return
    }
    val visible by Store.panelVisible.collectAsState()
    val shown = remember { MutableTransitionState(false) }
    shown.targetState = visible

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val px = constraints.maxWidth.toFloat().coerceAtLeast(320f)
        val density = Density(px / baseW, 1f)
        CompositionLocalProvider(LocalDensity provides density, LocalTok provides tok) {
            AnimatedVisibility(
                visibleState = shown,
                enter = fadeIn(tween(150)) +
                    slideInVertically(tween(190, easing = EaseOut120)) { it / 12 } +
                    scaleIn(tween(190, easing = EaseOut120), initialScale = 0.97f),
                exit = fadeOut(tween(130)) +
                    slideOutVertically(tween(150, easing = FastOutSlowInEasing)) { it / 14 } +
                    scaleOut(tween(150), targetScale = 0.98f),
            ) {
                Column(Modifier.fillMaxSize().background(tok.bg).padding(horizontal = 20.dp, vertical = 14.dp)) {
                    LaunchedEffect(nav.sec, visible) { if (nav.sec != "inicio" || !visible) { Store.editing.value = false; Store.tray.value = false } }
                    StatusBar(nav.sec == "inicio")
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        Crossfade(nav.sec, animationSpec = tween(140, easing = FastOutSlowInEasing), label = "seccion") { sec ->
                            when (sec) {
                                "inicio" -> InicioScreen()
                                "perf", "ct" -> RendimientoScreen()
                                "consola", "control", "hw", "juegos", "herr" -> ConsolaScreen()
                                else -> PersonalizarScreen()
                            }
                        }
                        ToastBanner(Modifier.align(Alignment.TopCenter))
                    }
                    Spacer(Modifier.height(10.dp))
                    Dock(nav.sec)
                }
            }
        }
    }
}

@Composable
private fun StatusBar(inicio: Boolean) {
    val t = LocalTok.current
    val tele by Store.tele.collectAsState()
    val fg by Store.foreground.collectAsState()
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(15_000) } }
    val es = Locale("es", "CL")
    val subtitle = fg?.let { Device.label(it) }
        ?: SimpleDateFormat("EEE d MMM", es).format(now).replace(".", "").replaceFirstChar { it.uppercase() }

    Row(Modifier.fillMaxWidth().height(46.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        T(SimpleDateFormat("HH:mm", es).format(now), 30.sp, FontWeight.ExtraBold, num = true, maxLines = 1)
        Box(Modifier.width(1.dp).height(18.dp).background(t.line))
        T(subtitle, 15.5.sp, FontWeight.SemiBold, t.mu, modifier = Modifier.weight(1f), maxLines = 1)
        if (inicio) {
            val editing by Store.editing.collectAsState()
            if (editing) {
                Pill("+ Tarjeta", false, height = 38.dp, size = 14.sp) { Store.tray.value = true }
                Pill("Restablecer", false, height = 38.dp, size = 14.sp) {
                    Store.update { it.copy(layout = com.nikalbazu.ids.core.Grid.DEFAULT) }; Store.toast("Panel restablecido")
                }
            }
            Pill(if (editing) "Listo" else "Editar", editing, height = 38.dp, size = 14.sp) {
                Store.editing.value = !editing; Store.tray.value = false
            }
        }
        if (!tele.helperAlive) {
            val wShape = RoundedCornerShape(18.dp)
            Box(Modifier.height(38.dp).clip(wShape).background(t.v[0].copy(alpha = 0.16f)).border(1.dp, t.v[0].copy(alpha = 0.5f), wShape).padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center) {
                T("Sin sistema", 13.5.sp, FontWeight.Bold, t.v[0], maxLines = 1)
            }
        }
        val shape = RoundedCornerShape(20.dp)
        Row(
            Modifier.height(40.dp).clip(shape).background(t.track).border(1.dp, t.line, shape).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(if (tele.batteryPct <= 20) t.v[0] else t.v[1]))
            AnimatedVisibility(tele.charging, enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut()) {
                Icon(Ico.BOLT, t.v[1], 19.dp, 2.5f)
            }
            T("${tele.batteryPct}%", 17.5.sp, FontWeight.ExtraBold, num = true, maxLines = 1)
            val extra = when {
                tele.charging -> "cargando"
                tele.watts != null -> String.format(es, "%.1f W", tele.watts)
                tele.minutesLeft != null -> "${tele.minutesLeft!! / 60}h ${tele.minutesLeft!! % 60}m"
                else -> ""
            }
            if (extra.isNotEmpty()) T(extra, 13.5.sp, FontWeight.SemiBold, t.mu, maxLines = 1)
        }
    }
}

@Composable
private fun Dock(sec: String) {
    val t = LocalTok.current
    val active = when (sec) {
        "inicio" -> "inicio"
        "perf", "ct" -> "perf"
        "consola", "control", "hw", "juegos", "herr" -> "consola"
        else -> "ajustes"
    }
    val items = listOf(
        Triple("inicio", "Panel", Ico.PANEL),
        Triple("perf", "Rendimiento", Ico.BOLT),
        Triple("consola", "Consola", Ico.CONTROL),
        Triple("ajustes", "Ajustes", Ico.PERS),
    )
    Row(Modifier.fillMaxWidth().card(t, null, 26.dp).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { (id, label, ico) ->
            val on = id == active
            val shape = RoundedCornerShape(20.dp)
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val scale by animateFloatAsState(if (pressed) 0.96f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "dockScale")
            val bg by animateColorAsState(if (on) t.sel else Color.Transparent, tween(160), label = "dockBg")
            val fg by animateColorAsState(if (on) t.selTx else t.mu, tween(160), label = "dockFg")
            Row(
                Modifier.weight(1f).height(56.dp)
                    .graphicsLayer { scaleX = scale; scaleY = scale }
                    .background(bg, shape)
                    .clip(shape)
                    .clickable(interactionSource = interaction, indication = null) { Store.nav { it.copy(sec = id) } }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
            ) {
                Icon(ico, fg, 22.dp, 2.2f)
                T(label, 15.5.sp, if (on) FontWeight.ExtraBold else FontWeight.SemiBold, fg, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ToastBanner(modifier: Modifier) {
    val t = LocalTok.current
    val msg by Store.message.collectAsState()
    var last by remember { mutableStateOf("") }
    if (msg != null) last = msg!!
    LaunchedEffect(msg) { if (msg != null) { delay(2200); Store.message.value = null } }
    AnimatedVisibility(
        visible = msg != null,
        modifier = modifier.padding(top = 6.dp),
        enter = fadeIn(tween(150)) + slideInVertically(tween(180, easing = EaseOut120)) { -it / 2 },
        exit = fadeOut(tween(140)) + slideOutVertically(tween(140)) { -it / 2 },
    ) {
        val shape = RoundedCornerShape(20.dp)
        Box(Modifier.shadow(14.dp, shape).clip(shape).background(t.sel).padding(horizontal = 22.dp, vertical = 11.dp)) {
            T(last, 15.5.sp, FontWeight.Bold, t.selTx, maxLines = 2)
        }
    }
}

fun mediaKey(ctx: android.content.Context, code: Int) {
    val am = ctx.getSystemService(AudioManager::class.java)
    am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
    am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
}

val TRANSPARENT = Color.Transparent
