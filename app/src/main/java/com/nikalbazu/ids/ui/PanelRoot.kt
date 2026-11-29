package com.nikalbazu.ids.ui

import android.media.AudioManager
import android.view.KeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nikalbazu.ids.core.Store
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Panel completo de la pantalla de abajo.
 * Escala real pensada para la pantalla OLED de 3.92" (1240×1080): lectura amplia y nítida.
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

    val visible by Store.panelVisible.collectAsState()
    val shown = remember { MutableTransitionState(false) }
    shown.targetState = visible

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val px = constraints.maxWidth.toFloat().coerceAtLeast(320f)
        val density = Density(px / baseW, 1f)
        CompositionLocalProvider(LocalDensity provides density, LocalTok provides tok) {
            // Al estar oculto, el contenido se retira por completo: no consume nada mientras juegas.
            AnimatedVisibility(
                visibleState = shown,
                enter = fadeIn(tween(200)) +
                    slideInVertically(tween(280, easing = FastOutSlowInEasing)) { it / 8 } +
                    scaleIn(tween(280, easing = FastOutSlowInEasing), initialScale = 0.96f),
                exit = fadeOut(tween(180)) +
                    slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { it / 10 } +
                    scaleOut(tween(220), targetScale = 0.97f),
            ) {
                Column(Modifier.fillMaxSize().background(tok.bg).padding(horizontal = 20.dp, vertical = 14.dp)) {
                    LaunchedEffect(nav.sec, visible) { if (nav.sec != "inicio" || !visible) { Store.editing.value = false; Store.tray.value = false } }
                    StatusBar(nav.sec == "inicio")
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        Crossfade(nav.sec, animationSpec = tween(160), label = "seccion") { sec ->
                            when (sec) {
                                "inicio" -> InicioScreen()
                                "control" -> ControlScreen()
                                "ct" -> ClusterTuneScreen()
                                "hw" -> HardwareScreen()
                                "juegos" -> JuegosScreen()
                                "herr" -> HerramientasScreen()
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
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(15_000) } }
    val es = Locale("es", "CL")
    val date = SimpleDateFormat("EEE d MMM", es).format(now).replace(".", "").replaceFirstChar { it.uppercase() }

    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        T(SimpleDateFormat("HH:mm", es).format(now), 32.sp, FontWeight.ExtraBold, num = true, maxLines = 1)
        Spacer(Modifier.width(10.dp))
        T(date, 16.sp, FontWeight.SemiBold, t.mu, maxLines = 1)
        Spacer(Modifier.weight(1f))
        if (inicio) {
            val editing by Store.editing.collectAsState()
            if (editing) {
                Pill("+ Tarjeta", false, height = 40.dp, size = 14.sp) { Store.tray.value = true }
                Spacer(Modifier.width(8.dp))
                Pill("Restablecer", false, height = 40.dp, size = 14.sp) {
                    Store.update { it.copy(layout = com.nikalbazu.ids.core.Grid.DEFAULT) }; Store.toast("Inicio restablecido")
                }
                Spacer(Modifier.width(8.dp))
            }
            Pill(if (editing) "Listo" else "Editar", editing, height = 40.dp, size = 14.sp) {
                Store.editing.value = !editing; Store.tray.value = false
            }
            Spacer(Modifier.width(10.dp))
        }
        if (!tele.helperAlive) {
            val wShape = RoundedCornerShape(18.dp)
            Box(Modifier.height(38.dp).clip(wShape).background(t.v[0].copy(alpha = 0.16f)).border(1.dp, t.v[0].copy(alpha = 0.5f), wShape).padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center) {
                T("Sin sistema", 13.5.sp, FontWeight.Bold, t.v[0], maxLines = 1)
            }
            Spacer(Modifier.width(10.dp))
        }
        val shape = RoundedCornerShape(22.dp)
        Row(
            Modifier.height(42.dp).clip(shape).background(t.track).border(1.dp, t.line, shape).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.width(28.dp).height(14.dp).clip(RoundedCornerShape(4.dp)).background(t.tx).padding(2.dp)) {
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(2.dp)).background(t.bg).padding(1.dp)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(tele.batteryPct / 100f).background(if (tele.batteryPct <= 20) t.v[0] else t.v[1]))
                }
            }
            AnimatedVisibility(tele.charging, enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut()) {
                Icon(Ico.BOLT, t.v[1], 20.dp, 2.5f)
            }
            T("${tele.batteryPct}%", 18.sp, FontWeight.ExtraBold, num = true, maxLines = 1)
            val extra = when {
                tele.charging -> "cargando"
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
    val items = listOf(
        Triple("inicio", "Inicio", Ico.INICIO),
        Triple("control", "Control", Ico.CONTROL),
        Triple("ct", "ClusterTune", Ico.CT),
        Triple("hw", "Hardware", Ico.HW),
        Triple("juegos", "Juegos", Ico.JUEGOS),
        Triple("herr", "Útiles", Ico.HERR),
        Triple("pers", "Ajustes", Ico.PERS),
    )
    Row(Modifier.fillMaxWidth().card(t, null, 28.dp).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        items.forEach { (id, label, ico) ->
            val on = id == sec
            val shape = RoundedCornerShape(22.dp)
            val base = if (on) Modifier.background(t.sel, shape) else Modifier.background(Color.Transparent, shape)
            Column(
                Modifier.weight(1f).height(62.dp).then(base).clip(shape).tap { Store.nav { it.copy(sec = id) } }.padding(horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            ) {
                Icon(ico, if (on) t.selTx else t.mu, 22.dp, 2.1f)
                T(label, 13.sp, if (on) FontWeight.Bold else FontWeight.SemiBold, if (on) t.selTx else t.mu, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ToastBanner(modifier: Modifier) {
    val t = LocalTok.current
    val msg by Store.message.collectAsState()
    LaunchedEffect(msg) { if (msg != null) { delay(2600); Store.message.value = null } }
    msg?.let {
        val shape = RoundedCornerShape(22.dp)
        Box(modifier.padding(top = 6.dp).shadow(14.dp, shape).clip(shape).background(t.sel).padding(horizontal = 22.dp, vertical = 12.dp)) {
            T(it, 16.sp, FontWeight.Bold, t.selTx, maxLines = 2)
        }
    }
}

fun mediaKey(ctx: android.content.Context, code: Int) {
    val am = ctx.getSystemService(AudioManager::class.java)
    am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
    am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
}

val TRANSPARENT = Color.Transparent
