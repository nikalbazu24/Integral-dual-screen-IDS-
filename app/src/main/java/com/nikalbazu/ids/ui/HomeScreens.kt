package com.nikalbazu.ids.ui

import android.media.AudioManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nikalbazu.ids.core.Store
import com.nikalbazu.ids.core.Tele
import com.nikalbazu.ids.priv.Device
import java.util.Locale

fun ghz(khz: Int?): String = if (khz == null || khz <= 0) "—" else String.format(Locale("es"), "%.2f", khz / 1_000_000f)
fun mhz(hz: Long?): String = if (hz == null || hz <= 0) "—" else "${hz / 1_000_000}"
fun deg(c: Float?): String = if (c == null || c <= 0f) "—" else "${c.toInt()}°"

data class Stat(val label: String, val value: String, val unit: String, val detail: String, val fraction: Float, val color: Int)

fun stats(t: Tele): List<Stat> {
    val cur = t.cpuCur["7"]; val hw = t.cpuHw["7"] ?: 3187200
    val gpu = t.gpuHz; val gpuHw = 680_000_000L
    val ram = t.ramUsedGb; val total = t.ramTotalGb.coerceAtLeast(1f)
    return listOf(
        Stat("CPU", ghz(cur).let { if (it == "—") it else it.dropLast(1) }, "GHz", "de ${ghz(hw)} GHz", (cur ?: 0) / hw.toFloat(), 2),
        Stat("GPU", mhz(gpu), "MHz", "de 680 MHz", ((gpu ?: 0L).toFloat() / gpuHw), 3),
        Stat("RAM", String.format(Locale("es"), "%.1f", ram), "GB", String.format(Locale("es"), "de %.0f GB", total), ram / total, 0),
        Stat("Consumo", t.watts?.let { String.format(Locale("es"), "%.1f", it) } ?: "—", "W", "de la batería", (t.watts ?: 0f) / 15f, 1),
    )
}

/**
 * Marcas de temperatura según la propia consola: la Thor informa a cuántos grados empieza a frenar el chip
 * (en un Snapdragon 8 Gen 2 suele ser ~95 °C). Si aún no se leyó, se usa ese valor de referencia.
 *  - Fría: bajo 40 °C · Normal: hasta 30 °C antes del freno · Caliente: hasta 10 °C antes · Muy caliente: cerca o pasado el freno.
 */
fun throttleC(): Float = com.nikalbazu.ids.core.Store.tele.value.throttleC?.takeIf { it in 60f..130f } ?: 95f

/** Tope de los anillos de temperatura del chip: el máximo de la consola, o el freno + 15 °C. */
fun chipScaleC(): Float = com.nikalbazu.ids.core.Store.tele.value.throttleMaxC?.takeIf { it > throttleC() } ?: (throttleC() + 15f)

/** Colores de temperatura: frío azul, normal verde, caliente naranjo, muy caliente rojo. */
fun tempColor(c: Float): Color {
    val th = throttleC()
    return when {
        c <= 0f -> Color(0xFF8A8792)
        c < 40f -> Color(0xFF5AB4F0)
        c < th - 30f -> Color(0xFF5CD68A)
        c < th - 10f -> Color(0xFFF5A04A)
        else -> Color(0xFFF0605A)
    }
}

fun tempState(c: Float): String {
    val th = throttleC()
    return when {
        c <= 0f -> "Leyendo…"
        c < 40f -> "Fría"
        c < th - 30f -> "Normal"
        c < th - 10f -> "Caliente"
        c < th -> "Muy caliente"
        else -> "Frenando"
    }
}

/** Color de estabilidad de FPS: verde fluido, ámbar medio, coral bajo. */
fun fpsColor(fps: Float?, t: Tok): Color = when {
    fps == null || fps <= 0f -> t.mu
    fps >= 55f -> t.v[1]
    fps >= 40f -> t.v[4]
    else -> t.v[0]
}

@Composable
fun InicioScreen() {
    var pop by remember { mutableStateOf<String?>(null) }
    Box(Modifier.fillMaxSize()) {
        TileBoard { pop = it }
        AnimatedVisibility(pop != null, enter = fadeIn() + scaleIn(initialScale = 0.94f), exit = fadeOut() + scaleOut(targetScale = 0.94f)) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.65f)).tap { pop = null }, contentAlignment = Alignment.Center) {
                when (pop) {
                    "brillo" -> BrightPopup { pop = null }
                    "volumen" -> VolumePopup { pop = null }
                    else -> {}
                }
            }
        }
    }
}

/** Ventana emergente adaptable con barras por pantalla o por canal de audio. */
@Composable
private fun PopupFrame(title: String, hint: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val t = LocalTok.current
    Column(
        Modifier.fillMaxWidth(0.76f).widthIn(max = 540.dp).card(t, null, 28.dp).tap { }.padding(horizontal = 24.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T(title, 22.sp, FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            Pill("✕", false, Modifier.width(46.dp), 44.dp, 18.sp, onClose)
        }
        T(hint, 14.5.sp, FontWeight.Medium, t.mu, maxLines = 2)
        content()
    }
}

@Composable
private fun PopBar(name: String, value: Int, fill: Color, onSlide: (Float) -> Unit, onRelease: () -> Unit) {
    Column(Modifier.width(124.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        VBar("$value", value / 100f, fill, Modifier.fillMaxWidth().height(230.dp), onSlide, onRelease)
        T(name, 14.5.sp, FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun BrightPopup(onClose: () -> Unit) {
    val t = LocalTok.current
    val s by Store.settings.collectAsState()
    var top by remember { mutableIntStateOf(Device.topBrightness()) }
    var bottom by remember { mutableIntStateOf(Device.bottomPct) }
    PopupFrame("Brillo por pantalla", "La barra lateral mueve " + (if (s.brightLinked) "las dos pantallas juntas." else "solo la pantalla de arriba."), onClose) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally)) {
            PopBar("Arriba", top, t.v[4].copy(alpha = 0.45f), { top = (it * 100).toInt().coerceIn(1, 100) }) { Device.setTopBrightness(top) }
            PopBar("Abajo", bottom, t.v[4].copy(alpha = 0.45f), { bottom = (it * 100).toInt().coerceIn(1, 100) }) { Device.setBottomBrightness(bottom) }
        }
        Pill(if (s.brightLinked) "Mover juntas: sí" else "Mover juntas: no", s.brightLinked, Modifier.fillMaxWidth(), 48.dp, 15.sp) {
            Store.update { it.copy(brightLinked = !it.brightLinked) }
        }
    }
}

@Composable
private fun VolumePopup(onClose: () -> Unit) {
    val t = LocalTok.current
    val streams = listOf("Multimedia" to AudioManager.STREAM_MUSIC, "Avisos" to AudioManager.STREAM_NOTIFICATION, "Sistema" to AudioManager.STREAM_SYSTEM)
    PopupFrame("Volumen por canal", "Lo que se oye depende de Multimedia y del Amplificador de AYN: si uno está bajo, suena bajo.", onClose) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)) {
            streams.forEachIndexed { i, (name, st) ->
                var v by remember { mutableIntStateOf(Device.streamVolume(st)) }
                PopBar(name, v, t.v[listOf(2, 3, 1)[i]].copy(alpha = 0.45f), { val n = (it * 100).toInt(); if (n != v) { v = n; Device.setStreamVolume(n, st) } }) {}
            }
            var amp by remember { mutableIntStateOf(Device.ampVolume()) }
            PopBar("Amplificador AYN", amp, t.v[4].copy(alpha = 0.45f), { val n = (it * 100).toInt(); if (n != amp) { amp = n; Device.setAmpVolume(n) } }) {}
        }
    }
}

@Composable
fun ControlScreen() {
    val t = LocalTok.current
    val s by Store.settings.collectAsState()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Title("Control")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(Triple("Dos", "Dos pantallas", 3), Triple("Arriba", "Solo arriba", 1), Triple("Abajo", "Solo abajo", 2)).forEach { (id, name, mask) ->
                val on = s.mode == id
                val shape = RoundedCornerShape(24.dp)
                val mod = if (on) Modifier.background(t.sel, shape) else Modifier.card(t, null, 24.dp)
                Column(
                    Modifier.weight(1f).height(132.dp).then(mod).clip(shape).tap { Device.setScreens(id) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    val idle = if (on) Color(0xFFC9C5CF) else t.track
                    Box(Modifier.width(72.dp).height(30.dp).clip(RoundedCornerShape(8.dp)).background(if (mask and 1 != 0) t.v[0] else idle))
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.width(56.dp).height(30.dp).clip(RoundedCornerShape(8.dp)).background(if (mask and 2 != 0) t.v[0] else idle))
                    Spacer(Modifier.height(10.dp))
                    T(name, 18.sp, FontWeight.Bold, if (on) t.selTx else t.tx, maxLines = 1)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Pill("Apagar pantalla arriba", false, Modifier.weight(1f), 58.dp, 16.sp) { Device.setScreens("Abajo") }
            Pill("Captura de pantalla", false, Modifier.weight(1f), 58.dp, 16.sp) { Device.screenshot() }
            Pill("Limpiar RAM", false, Modifier.weight(1f), 58.dp, 16.sp) { Device.cleanMemory() }
        }
        val community by com.nikalbazu.ids.core.Community.buttons.collectAsState()
        val learned = community.keys + s.learned.keys
        val names = listOf("Wi‑Fi", "Bluetooth", "No molestar") + Device.AYN_DIRECT.keys +
            Device.STOCK_BUTTONS.take(3) + Device.STOCK_BUTTONS.drop(3).filter { it in learned } +
            listOf("Carga 80 %", "Ratón virtual")
        val states by Device.states.collectAsState()
        LaunchedEffect(Unit) { Device.refreshStates() }
        Grid(3, names.size, 12.dp) { i ->
            val n = names[i]
            val on = states[n] ?: false
            val label = when (n) {
                "Direct power supply" -> "Carga directa"
                "Force landscape" -> "Forzar horizontal"
                else -> n
            }
            val hint = when {
                n in Device.AYN_DIRECT -> "Ajuste de AYN"
                n in learned -> "Botón de AYN"
                n in Device.STOCK_BUTTONS -> "Sin aprender"
                else -> if (on) "Activado" else "Apagado"
            }
            ToggleCard(label, hint, on, Modifier.weight(1f), 88.dp) { Device.toggle(n) }
        }
        T("Los botones extra de AYN se enseñan una vez en la pantalla de arriba (Aprender botones de AYN).", 14.5.sp, FontWeight.Medium, t.mu)
    }
}
