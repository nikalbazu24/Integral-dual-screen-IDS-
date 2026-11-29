package com.nikalbazu.ids.ui

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nikalbazu.ids.MainActivity
import com.nikalbazu.ids.core.Freq
import com.nikalbazu.ids.core.GameProfile
import com.nikalbazu.ids.core.Store
import com.nikalbazu.ids.panel.AppEntry
import com.nikalbazu.ids.panel.Apps
import com.nikalbazu.ids.panel.PanelService
import com.nikalbazu.ids.priv.Device
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
private fun rememberApps(): List<AppEntry> {
    val ctx = LocalContext.current
    var apps by remember { mutableStateOf(emptyList<AppEntry>()) }
    LaunchedEffect(Unit) { apps = withContext(Dispatchers.IO) { Apps.list(ctx) } }
    return apps
}

// ------------------------------------------------------------ ClusterTune
@Composable
fun ClusterTuneScreen() {
    val t = LocalTok.current
    val s by Store.settings.collectAsState()
    val nav by Store.nav.collectAsState()
    val tele by Store.tele.collectAsState()
    val apps = rememberApps()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Title("ClusterTune")
            Box(Modifier.clip(RoundedCornerShape(16.dp)).background(t.track).padding(horizontal = 12.dp, vertical = 6.dp)) {
                T(if (tele.helperAlive) "conectado" else "sin conexión", 13.5.sp, FontWeight.Bold, if (tele.helperAlive) t.v[1] else t.v[0], maxLines = 1)
            }
            Spacer(Modifier.weight(1f))
            val ctOn = Device.ctLinked(s)
            SegRow(listOf("Esta app", "ClusterTune"), if (ctOn) "ClusterTune" else "Esta app", Modifier.width(236.dp), 42.dp, 14.5.sp) { o ->
                Store.update { it.copy(ctOwner = o) }
            }
        }
        val cts by com.nikalbazu.ids.core.ClusterTune.state.collectAsState()
        if (Device.ctLinked(s)) {
            Card(accent = 2) {
                T("ClusterTune conectado · perfil: " + (cts.profile ?: "—") + " · Auto Tune " + (if (cts.autoTune) "activo" else "apagado"), 17.5.sp, FontWeight.Bold, maxLines = 2)
                T("IDS se sincroniza con ClusterTune para que nunca se contradigan.", 14.5.sp, FontWeight.Medium, t.mu, maxLines = 2)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pill("Elegir perfil", true, Modifier.weight(1f), 46.dp) { Device.clusterTune("picker") }
                    Pill("Auto Tune", false, Modifier.weight(1f), 46.dp) { Device.clusterTune("tuner") }
                    Pill("Abrir app", false, Modifier.weight(1f), 46.dp) { Device.openClusterTune() }
                }
            }
        }
        Tabs(listOf("perf" to "Perfiles", "games" to "Por juego", "auto" to "Auto Tune", "autom" to "Auto", "log" to "Historial"), nav.ctTab) { id ->
            Store.nav { it.copy(ctTab = id) }
        }
        when (nav.ctTab) {
            "perf" -> Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1.9f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("Stock", "Batería", "Silencioso", "Equilibrado", "Personalizado").forEach { name ->
                        val on = s.ct == name
                        val shape = RoundedCornerShape(22.dp)
                        Column(
                            Modifier.fillMaxWidth().height(76.dp).then(if (on) Modifier.background(t.sel, shape) else Modifier.card(t, null, 22.dp))
                                .clip(shape).tap { if (name == "Personalizado") Store.update { it.copy(ct = name) } else Device.applyCaps(name) }
                                .padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            T(name, 18.sp, FontWeight.Bold, if (on) t.selTx else t.tx, maxLines = 1)
                            T(Freq.HINT[name] ?: "", 13.5.sp, FontWeight.Medium, if (on) t.selTx.copy(alpha = 0.72f) else t.mu, maxLines = 1)
                        }
                    }
                }
                Card(Modifier.weight(3f)) {
                    T(s.ct, 24.sp, FontWeight.ExtraBold)
                    T("Pone un tope a la frecuencia máxima sin tocar voltaje ni gobernador.", 14.5.sp, FontWeight.Medium, t.mu)
                    var draft by remember(s.caps) { mutableStateOf(s.caps) }
                    listOf(
                        Triple("s", "CPU pequeños · A510", 2016000),
                        Triple("g", "CPU medianos · A715", 2803200),
                        Triple("p", "CPU principal · X3", 3187200),
                        Triple("gpu", "GPU · Adreno 740", 680000000),
                    ).forEach { (k, label, max) ->
                        val v = draft[k] ?: max
                        val isGpu = k == "gpu"
                        val step = if (isGpu) 25_000_000 else 100_000
                        val text = if (isGpu) "$label · ${v / 1_000_000} MHz" else "$label · ${ghz(v)} GHz"
                        StepBar(text, v / max.toFloat(), t.v[3].copy(alpha = 0.42f), height = 50.dp,
                            onMinus = { Device.applyCaps("Personalizado", draft + (k to (v - step).coerceAtLeast(max / 4))) },
                            onPlus = { Device.applyCaps("Personalizado", draft + (k to (v + step).coerceAtMost(max))) },
                            onSlide = { f -> draft = draft + (k to (max * f).toInt().coerceIn(max / 4, max)) },
                            onRelease = { Device.applyCaps("Personalizado", draft) })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Abrir ClusterTune", false, Modifier.weight(1f), 46.dp) { Device.openClusterTune() }
                        Pill("Volver a Stock", true, Modifier.weight(1f), 46.dp) { Device.applyCaps("Stock") }
                    }
                }
            }
            "games" -> Card {
                T("El perfil cambia solo al abrir cada juego. Marca tus favoritos en la pestaña Juegos.", 15.sp, FontWeight.Medium, t.mu)
                val list = apps.filter { it.pkg in s.favorites || it.pkg in s.games.keys }
                if (list.isEmpty()) T("Aún no tienes juegos favoritos.", 17.sp, FontWeight.Bold)
                list.forEach { app ->
                    val cur = s.games[app.pkg]?.ct ?: "Ninguno"
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        T(app.label, 16.sp, FontWeight.Bold, modifier = Modifier.width(170.dp), maxLines = 1)
                        SegRow(listOf("Ninguno", "Stock", "Batería", "Silencioso", "Equilibrado"), cur, Modifier.weight(1f), 44.dp, 13.5.sp) { o ->
                            Store.update { st -> st.copy(games = st.games + (app.pkg to (st.games[app.pkg] ?: GameProfile()).copy(ct = o))) }
                        }
                    }
                }
            }
            "auto" -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                val ctA by com.nikalbazu.ids.core.ClusterTune.state.collectAsState()
                if (Device.ctLinked(s)) ToggleCard("Auto Tune de ClusterTune", "Toca para abrir su ajuste rápido. Aquí ves su estado real.",
                    ctA.autoTune, height = 104.dp) { Device.clusterTune("tuner") }
                else ToggleCard("Auto Tune (experimental)", "Instala ClusterTune para el Auto Tune real con medición de FPS.",
                    s.autoTune, height = 104.dp) { Store.update { it.copy(autoTune = !it.autoTune) } }
                Card {
                    T("Meta de FPS por juego", 15.5.sp, FontWeight.Bold, t.mu)
                    apps.filter { it.pkg in s.favorites || it.pkg in s.games.keys }.forEach { app ->
                        val cur = (s.games[app.pkg]?.fps ?: 60).toString()
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            T(app.label, 16.sp, FontWeight.Bold, modifier = Modifier.width(190.dp), maxLines = 1)
                            SegRow(listOf("30", "45", "60", "90", "120"), cur, Modifier.weight(1f), 44.dp, 14.5.sp) { o ->
                                Store.update { st -> st.copy(games = st.games + (app.pkg to (st.games[app.pkg] ?: GameProfile()).copy(fps = o.toInt()))) }
                            }
                        }
                    }
                }
            }
            "autom" -> {
                val items = listOf(
                    Triple("boot", "Aplicar al encender", "Carga tu perfil después de reiniciar"),
                    Triple("sleep", "Perfil al dormir", "Usa Batería con la pantalla apagada"),
                    Triple("minf", "Proteger velocidad mínima", "No se tocan las frecuencias mínimas"),
                    Triple("tile", "Acceso en ajustes rápidos", "Botón “Panel IDS” en la barra de Android"),
                )
                Grid(2, items.size, 12.dp) { i ->
                    val (k, name, hint) = items[i]
                    ToggleCard(name, hint, k in s.automation, Modifier.weight(1f), 100.dp) {
                        Store.update { st -> st.copy(automation = if (k in st.automation) st.automation - k else st.automation + k) }
                    }
                }
            }
            else -> {
                val hist by Store.history.collectAsState()
                Card {
                    T("Cambios automáticos", 16.sp, FontWeight.Bold, t.mu)
                    if (hist.isEmpty()) T("Todavía no hay cambios registrados.", 17.sp, FontWeight.Bold)
                    hist.take(12).forEach { e ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            T(e.time, 15.sp, FontWeight.SemiBold, t.mu, Modifier.width(56.dp), num = true)
                            T(e.text, 16.sp, FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Box(Modifier.clip(RoundedCornerShape(14.dp)).background(t.track).padding(horizontal = 12.dp, vertical = 5.dp)) {
                                T(e.tag, 13.5.sp, FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------ Hardware
@Composable
fun HardwareScreen() {
    val t = LocalTok.current
    val s by Store.settings.collectAsState()
    val nav by Store.nav.collectAsState()
    val tele by Store.tele.collectAsState()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Title("Hardware")
        Tabs(listOf("led" to "Luces", "fan" to "Ventilador", "ctl" to "Controles", "bat" to "Batería"), nav.hwTab) { id -> Store.nav { it.copy(hwTab = id) } }
        when (nav.hwTab) {
            "led" -> {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Card(Modifier.weight(1.7f)) {
                        T("Sticks", 16.sp, FontWeight.Bold, t.mu)
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            listOf("l" to "Izquierdo", "r" to "Derecho").forEach { (k, name) ->
                                val color = Color(if (k == "l") s.ledL else s.ledR)
                                val active = s.ledSame || nav.ledSide == k
                                Column(Modifier.tap { Store.nav { it.copy(ledSide = k) } }, horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(Modifier.size(116.dp).border(3.dp, if (active) t.sel else Color.Transparent, CircleShape).padding(6.dp)
                                        .border(10.dp, color, CircleShape).padding(10.dp).clip(CircleShape).background(t.track))
                                    T(name, 16.sp, FontWeight.Bold)
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Pill((if (s.ledSame) "●  " else "○  ") + "Mismo color en ambos", s.ledSame, Modifier.fillMaxWidth(), 46.dp, 14.5.sp) {
                            Store.update { it.copy(ledSame = !it.ledSame, ledR = if (!it.ledSame) it.ledL else it.ledR) }
                            Device.applyLeds()
                        }
                    }
                    Column(Modifier.weight(2.6f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Card {
                            T("Color · " + if (s.ledSame) "ambos sticks" else if (nav.ledSide == "l") "stick izquierdo" else "stick derecho", 15.5.sp, FontWeight.SemiBold, t.mu)
                            val cur = if (nav.ledSide == "l" || s.ledSame) s.ledL else s.ledR
                            var live by remember(cur) { mutableStateOf(Color(cur)) }
                            var lastSent by remember { mutableStateOf(0L) }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                ColorWheel(live, Modifier.size(184.dp)) { c, final ->
                                    live = c
                                    val now = System.currentTimeMillis()
                                    if (final || now - lastSent > 350) {
                                        lastSent = now
                                        val keepV = FloatArray(3).also { android.graphics.Color.colorToHSV((cur and 0xFFFFFF).toInt() or 0xFF000000.toInt(), it) }[2].coerceAtLeast(0.05f)
                                        val ph = FloatArray(3).also { android.graphics.Color.colorToHSV(c.toArgb(), it) }
                                        val hex = 0xFF000000 or (android.graphics.Color.HSVToColor(floatArrayOf(ph[0], ph[1], keepV)).toLong() and 0xFFFFFF)
                                        Store.update { st ->
                                            val base = if (st.effect == "Apagadas") st.copy(effect = "Fijo") else st
                                            if (base.ledSame) base.copy(ledL = hex, ledR = hex)
                                            else if (nav.ledSide == "l") base.copy(ledL = hex) else base.copy(ledR = hex)
                                        }
                                        Device.applyLeds()
                                    }
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val quick = listOf(0xFFFF0000, 0xFFFF8000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFF8000FF, 0xFFFF00FF, 0xFFFFFFFF)
                                    Grid(3, quick.size, 8.dp) { i ->
                                        val hex = quick[i]
                                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                            Box(Modifier.size(44.dp).border(2.5.dp, if (hex == cur) t.sel else Color.Transparent, CircleShape).padding(4.dp)
                                                .clip(CircleShape).background(Color(hex)).tap {
                                                    Store.update { st ->
                                                        val base = if (st.effect == "Apagadas") st.copy(effect = "Fijo") else st
                                                        if (base.ledSame) base.copy(ledL = hex, ledR = hex)
                                                        else if (nav.ledSide == "l") base.copy(ledL = hex) else base.copy(ledR = hex)
                                                    }
                                                    Device.applyLeds()
                                                })
                                        }
                                    }
                                }
                            }
                            val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV((cur and 0xFFFFFF).toInt() or 0xFF000000.toInt(), it) }
                            var inten by remember(cur) { mutableIntStateOf((hsv[2] * 100).toInt().coerceIn(5, 100)) }
                            StepBar("Intensidad del color · $inten %", inten / 100f, live.copy(alpha = 0.55f), height = 50.dp,
                                onMinus = {}, onPlus = {},
                                onSlide = { f -> inten = (f * 100).toInt().coerceIn(5, 100) },
                                onRelease = {
                                    val c = android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], hsv[1], inten / 100f))
                                    val hex = 0xFF000000 or (c.toLong() and 0xFFFFFF)
                                    Store.update { st ->
                                        if (st.ledSame) st.copy(ledL = hex, ledR = hex) else if (nav.ledSide == "l") st.copy(ledL = hex) else st.copy(ledR = hex)
                                    }
                                    Device.applyLeds()
                                })
                            var ledB by remember(s.ledBright) { mutableIntStateOf(s.ledBright) }
                            StepBar("Brillo de las luces · $ledB %", ledB / 100f, t.v[4].copy(alpha = 0.45f), height = 50.dp,
                                onMinus = {}, onPlus = {},
                                onSlide = { f -> ledB = (f * 100).toInt().coerceIn(1, 100) },
                                onRelease = { Store.update { it.copy(ledBright = ledB) }; Device.applyLeds() })
                        }
                        Card {
                            T("Efecto", 15.5.sp, FontWeight.SemiBold, t.mu)
                            val fx = listOf("Fijo", "Respirar", "Arcoíris", "Según batería", "Según temperatura", "Apagadas")
                            Grid(3, fx.size, 8.dp) { i ->
                                Pill(fx[i], s.effect == fx[i], Modifier.weight(1f), 46.dp, 14.sp) {
                                    Store.update { it.copy(effect = fx[i]) }; Device.applyLeds()
                                }
                            }
                        }
                    }
                }
            }
            "fan" -> {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(
                        Triple("Velocidad", tele.fanRpm?.toString() ?: "—", "rpm") to ((tele.fanRpm ?: 0) / 6000f),
                        Triple("Chip", deg(tele.socC), "°C") to ((tele.socC ?: 0f) / 90f),
                        Triple("Batería", deg(tele.batteryC), "°C") to ((tele.batteryC ?: 0f) / 60f),
                    ).forEachIndexed { i, (info, frac) ->
                        Row(Modifier.weight(1f).card(t, listOf(2, 4, 1)[i]).padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Ring(info.second, info.third, frac, t.v[listOf(2, 4, 1)[i]], 94.dp, 10.dp, 22.sp, 12.5.sp, t.track)
                            T(info.first, 18.sp, FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().card(t).padding(12.dp)) {
                    SegRow(listOf("Silencio", "Auto", "Inteligente", "Máx", "Personalizado"), s.fan, height = 52.dp, size = 14.5.sp) { Device.setFan(it) }
                }
                if (s.fan == "Inteligente") {
                    val now by Store.fanNow.collectAsState()
                    T("Inteligente ajusta el ventilador según el chip: bajo 55 °C Silencio, 55–70 °C Auto y sobre 70 °C Máx. Ahora: " + now.ifBlank { "leyendo…" },
                        14.5.sp, FontWeight.Medium, t.mu, maxLines = 3)
                }
                Card {
                    val custom = s.fan == "Personalizado"
                    T("Curva del ventilador · " + if (custom) "desliza o toca + / −" else "elige Personalizado para editar", 15.5.sp, FontWeight.SemiBold, t.mu)
                    var curve by remember(s.curve) { mutableStateOf(s.curve) }
                    fun save(list: List<Int>) = Store.update { st -> st.copy(fan = "Personalizado", curve = list) }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf(40, 50, 60, 70, 80).forEachIndexed { i, temp ->
                            val v = curve.getOrElse(i) { 50 }
                            fun bump(d: Int) = save(curve.toMutableList().also { it[i] = (it[i] + d).coerceIn(0, 100) })
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Pill("+", false, Modifier.fillMaxWidth(), 40.dp, 20.sp) { bump(5) }
                                VBar("$v%", v / 100f, t.v[2].copy(alpha = 0.45f), Modifier.fillMaxWidth().height(146.dp),
                                    onSlide = { f -> curve = curve.toMutableList().also { it[i] = (f * 100).toInt() } },
                                    onRelease = { save(curve) })
                                Pill("−", false, Modifier.fillMaxWidth(), 40.dp, 20.sp) { bump(-5) }
                                T("$temp °C", 15.5.sp, FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            "ctl" -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth().card(t).padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    T("Gatillos L2/R2", 17.sp, FontWeight.Bold, modifier = Modifier.width(190.dp))
                    SegRow(listOf("Analógico", "Digital"), s.trig, Modifier.weight(1f), 48.dp) { o -> Store.update { it.copy(trig = o) } }
                }
                var vib by remember(s.vib) { mutableIntStateOf(s.vib) }
                var dz by remember(s.deadZone) { mutableIntStateOf(s.deadZone) }
                StepBar("Vibración · $vib %", vib / 100f, t.v[3].copy(alpha = 0.45f),
                    onMinus = { Store.update { it.copy(vib = (it.vib - 10).coerceAtLeast(0)) } },
                    onPlus = { Store.update { it.copy(vib = (it.vib + 10).coerceAtMost(100)) } },
                    onSlide = { f -> vib = (f * 100).toInt() }, onRelease = { Store.update { it.copy(vib = vib) } })
                StepBar("Zona muerta de sticks · $dz %", dz / 25f, t.v[3].copy(alpha = 0.45f),
                    onMinus = { Store.update { it.copy(deadZone = (it.deadZone - 1).coerceAtLeast(0)) } },
                    onPlus = { Store.update { it.copy(deadZone = (it.deadZone + 1).coerceAtMost(25)) } },
                    onSlide = { f -> dz = (f * 25).toInt() }, onRelease = { Store.update { it.copy(deadZone = dz) } })
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ToggleCard("Intercambiar A/B y X/Y", "Distribución tipo Nintendo", "swapAB" in s.toggles, Modifier.weight(1f), 94.dp) { Device.toggle("swapAB") }
                    ToggleCard("Giroscopio como stick", "Apuntar moviendo la consola", "gyro" in s.toggles, Modifier.weight(1f), 94.dp) { Device.toggle("gyro") }
                }
            }
            else -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth().card(t, 1).padding(horizontal = 22.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Ring("${tele.batteryPct}", "%", tele.batteryPct / 100f, t.v[1], 112.dp, 12.dp, 32.sp, 15.sp)
                    val left = tele.minutesLeft?.let { "${it / 60} h ${it % 60} min restantes" } ?: if (tele.charging) "Cargando" else "Calculando…"
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        T(left, 20.sp, FontWeight.ExtraBold)
                        T("Consumo ${tele.watts?.let { String.format(java.util.Locale("es"), "%.1f W", it) } ?: "—"} · ${deg(tele.batteryC)}C", 15.5.sp, FontWeight.SemiBold, t.mu)
                    }
                }
                val items = listOf(
                    Triple("Carga 80 %", "Limitar carga al 80 %", "Cuida la batería si juegas enchufado"),
                    Triple("low", "Ahorro automático al 20 %", "Pasa a 60 Hz y perfil Batería"),
                    Triple("warn", "Aviso de batería baja", "En la pantalla de abajo, sin cortar"),
                    Triple("night", "Carga nocturna", "Carga lento de noche para cuidarla"),
                )
                Grid(2, items.size, 12.dp) { i ->
                    val (k, name, hint) = items[i]
                    val on = if (k == "Carga 80 %") k in s.toggles else k in s.battery
                    ToggleCard(name, hint, on, Modifier.weight(1f), 100.dp) {
                        if (k == "Carga 80 %") Device.toggle(k)
                        else Store.update { st -> st.copy(battery = if (k in st.battery) st.battery - k else st.battery + k) }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------ Juegos
@Composable
fun JuegosScreen() {
    val t = LocalTok.current
    val s by Store.settings.collectAsState()
    val nav by Store.nav.collectAsState()
    val apps = rememberApps()
    val favs = apps.filter { it.pkg in s.favorites }
    val selected = apps.firstOrNull { it.pkg == nav.selectedGame } ?: favs.firstOrNull() ?: apps.firstOrNull()
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Title("Juegos")
        if (favs.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            favs.take(6).forEach { a ->
                Column(Modifier.weight(1f).tap { Device.launch(a.pkg, 0) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AppIcon(a, 68)
                    T(a.label, 14.sp, FontWeight.SemiBold, maxLines = 1)
                }
            }
            repeat(6 - favs.take(6).size) { Spacer(Modifier.weight(1f)) }
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            LazyColumn(Modifier.weight(1.75f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(apps, key = { it.pkg }) { a ->
                    val on = a.pkg == selected?.pkg
                    val shape = RoundedCornerShape(20.dp)
                    Row(Modifier.fillMaxWidth().height(66.dp).then(if (on) Modifier.background(t.sel, shape) else Modifier.background(t.track, shape))
                        .clip(shape).tap { Store.nav { it.copy(selectedGame = a.pkg) } }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AppIcon(a, 44)
                        T(a.label, 16.sp, FontWeight.Bold, if (on) t.selTx else t.tx, Modifier.weight(1f), maxLines = 1)
                        if (a.pkg in s.favorites) T("★", 18.sp, FontWeight.Bold, if (on) t.selTx else t.v[4])
                    }
                }
            }
            if (selected != null) {
                val p = s.games[selected.pkg] ?: GameProfile()
                fun set(block: (GameProfile) -> GameProfile) = Store.update { st -> st.copy(games = st.games + (selected.pkg to block(st.games[selected.pkg] ?: GameProfile()))) }
                Card(Modifier.weight(3f).fillMaxHeight().verticalScroll(rememberScrollState()), gap = 10.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AppIcon(selected, 54)
                        T(selected.label, 22.sp, FontWeight.ExtraBold, modifier = Modifier.weight(1f), maxLines = 1)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Abrir arriba", true, Modifier.weight(1f), 46.dp, 14.5.sp) { Device.launch(selected.pkg, 0) }
                        Pill("Abrir abajo", false, Modifier.weight(1f), 46.dp, 14.5.sp) {
                            Device.launch(selected.pkg, PanelService.instance?.bottomDisplayId() ?: 0)
                        }
                        Pill(if (selected.pkg in s.favorites) "★ Favorito" else "☆ Favorito", selected.pkg in s.favorites, Modifier.weight(1f), 46.dp, 14.5.sp) {
                            Store.update { st -> st.copy(favorites = if (selected.pkg in st.favorites) st.favorites - selected.pkg else st.favorites + selected.pkg) }
                        }
                    }
                    T("Refresco", 14.5.sp, FontWeight.SemiBold, t.mu)
                    SegRow(listOf("60 Hz", "120 Hz"), p.hz, height = 44.dp, size = 14.5.sp) { o -> set { it.copy(hz = o) } }
                    T("Rendimiento", 14.5.sp, FontWeight.SemiBold, t.mu)
                    SegRow(listOf("Ahorro", "Equilibrado", "Rendimiento"), p.perf, height = 44.dp, size = 14.5.sp) { o -> set { it.copy(perf = o) } }
                    T("Ventilador", 14.5.sp, FontWeight.SemiBold, t.mu)
                    SegRow(listOf("Silencio", "Inteligente", "Máx"), p.fan, height = 44.dp, size = 14.5.sp) { o -> set { it.copy(fan = o) } }
                    T("Pantalla de abajo al jugar", 14.5.sp, FontWeight.SemiBold, t.mu)
                    SegRow(listOf("Inicio", "Útiles", "Táctil"), p.pane, height = 44.dp, size = 14.5.sp) { o -> set { it.copy(pane = o) } }
                    T("CPU/GPU de este juego: ${p.ct} (ClusterTune › Por juego)", 14.sp, FontWeight.Medium, t.mu)
                }
            }
        }
    }
}

@Composable
private fun AppIcon(a: AppEntry, size: Int) {
    val t = LocalTok.current
    Box(Modifier.size(size.dp).clip(RoundedCornerShape((size * 0.28f).dp)).background(t.track), contentAlignment = Alignment.Center) {
        a.icon?.let { Image(it, contentDescription = a.label, modifier = Modifier.fillMaxSize()) } ?: T(a.label.take(1), (size / 2.4f).sp, FontWeight.ExtraBold)
    }
}

// ------------------------------------------------------------ Herramientas (Útiles)
@Composable
fun HerramientasScreen() {
    val t = LocalTok.current
    val s by Store.settings.collectAsState()
    val endsAt by Store.timerEndsAt.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(endsAt) { while (endsAt > 0) { now = System.currentTimeMillis(); delay(1000) } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Title("Herramientas")
        val tools = listOf(
            Triple("Captura", "Pantalla de arriba") { Device.screenshot() },
            Triple("Cerrar juego", "Sin salir al inicio") { Device.closeGame() },
            Triple("Liberar RAM", "Cierra apps de fondo") { Device.freeRam() },
            Triple("Grabar 30 s", "Próxima versión") { Store.toast("Grabar llegará en la próxima versión") },
        )
        Grid(2, tools.size, 12.dp) { i ->
            val (name, hint, action) = tools[i]
            Column(Modifier.weight(1f).height(96.dp).card(t).tap(action).padding(horizontal = 20.dp), verticalArrangement = Arrangement.Center) {
                T(name, 19.sp, FontWeight.Bold)
                T(hint, 14.sp, FontWeight.Medium, t.mu)
            }
        }
        Row(Modifier.height(264.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Card(Modifier.weight(1.15f).fillMaxHeight(), accent = 3) {
                T("Temporizador de sesión", 17.sp, FontWeight.Bold)
                val remain = if (endsAt > 0) ((endsAt - now) / 1000).coerceAtLeast(0) else s.timerMin * 60L
                T(String.format("%02d:%02d:%02d", remain / 3600, (remain % 3600) / 60, remain % 60), 50.sp, FontWeight.ExtraBold, num = true, maxLines = 1)
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(15, 30, 60, 120).forEach { m ->
                        Pill(if (m < 60) "${m}m" else "${m / 60}h", s.timerMin == m && endsAt == 0L, Modifier.weight(1f), 44.dp, 14.5.sp) {
                            Store.update { it.copy(timerMin = m) }
                        }
                    }
                    Pill(if (endsAt > 0) "Parar" else "Iniciar", true, Modifier.weight(1.3f), 44.dp, 14.5.sp) {
                        Store.timerEndsAt.value = if (endsAt > 0) 0 else System.currentTimeMillis() + s.timerMin * 60_000L
                    }
                }
            }
            Card(Modifier.weight(0.85f).fillMaxHeight(), accent = 2) {
                T("Panel táctil", 17.sp, FontWeight.Bold)
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(t.track).padding(16.dp), contentAlignment = Alignment.Center) {
                    T("Mover el cursor de arriba llegará en la próxima versión", 15.sp, FontWeight.Medium, t.mu, maxLines = 3)
                }
            }
        }
    }
}

// ------------------------------------------------------------ Personalizar (Ajustes)
@Composable
fun PersonalizarScreen() {
    val ctx = LocalContext.current
    val t = LocalTok.current
    val s by Store.settings.collectAsState()
    val normSize = if (s.size == "Pequeña") "Compacta" else s.size
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Title("Personalizar")
        Card(accent = 2) {
            T("Escala de lectura", 18.sp, FontWeight.Bold)
            T("Ajusta el tamaño general de textos, controles y tarjetas en las dos pantallas.", 14.5.sp, FontWeight.Medium, t.mu)
            SegRow(listOf("Compacta", "Normal", "Grande"), normSize, height = 50.dp, size = 15.5.sp) { o ->
                Store.update { it.copy(size = o) }
            }
        }
        Card {
            T("Tarjetas del Inicio y panel de AYN", 18.sp, FontWeight.Bold)
            T("En Inicio toca “Editar” para mover, girar, quitar o cambiar el tamaño de las tarjetas.", 14.5.sp, FontWeight.Medium, t.mu)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill("Editar Inicio", true, Modifier.weight(1f), 48.dp) { Store.nav { it.copy(sec = "inicio") }; Store.editing.value = true }
                Pill("Restablecer Inicio", false, Modifier.weight(1f), 48.dp) { Store.update { it.copy(layout = com.nikalbazu.ids.core.Grid.DEFAULT) }; Store.toast("Inicio restablecido") }
                Pill("Ajustes de AYN", false, Modifier.weight(1f), 48.dp) {
                    runCatching {
                        ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(
                Triple("Negro puro", "OLED · máximo contraste y ahorro", false),
                Triple("Aurora claro", "Tonos claros y suaves", true),
            ).forEach { (name, hint, light) ->
                val on = s.design == name
                val shape = RoundedCornerShape(24.dp)
                Row(
                    Modifier.weight(1f).height(96.dp).clip(shape)
                        .background(if (light) Color(0xFFF3F0EB) else Color(0xFF121319), shape)
                        .border(if (on) 2.5.dp else 1.dp, if (on) t.sel else t.line, shape)
                        .tap { Store.update { it.copy(design = name) } }.padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    val fg = if (light) Color(0xFF23222B) else Color(0xFFF5F4F0)
                    T(if (on) "●" else "○", 22.sp, FontWeight.Bold, fg)
                    Column {
                        T(name, 18.sp, FontWeight.Bold, fg)
                        T(hint, 13.5.sp, FontWeight.Medium, fg.copy(alpha = 0.72f))
                    }
                }
            }
        }
        Card {
            T("Tipografía", 18.sp, FontWeight.Bold)
            val names = FONTS.keys.toList()
            Grid(3, names.size, 10.dp) { i ->
                val n = names[i]
                val on = s.font == n
                val fam = remember(n) { fontFamily(ctx, n) }
                val shape = RoundedCornerShape(20.dp)
                Column(
                    Modifier.weight(1f).height(88.dp).clip(shape).background(if (on) t.sel else t.track, shape)
                        .tap { Store.update { it.copy(font = n) } },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    androidx.compose.foundation.text.BasicText("Aa", style = TextStyle(color = if (on) t.selTx else t.tx, fontSize = 30.sp, fontWeight = FontWeight.Bold, fontFamily = fam))
                    androidx.compose.foundation.text.BasicText(n, maxLines = 1, style = TextStyle(color = if (on) t.selTx else t.tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = fam))
                }
            }
            LabeledSeg("Números", listOf("Igual al texto", "Fuente técnica"), if (s.techNumbers) "Fuente técnica" else "Igual al texto", 120.dp, 46.dp) { o ->
                Store.update { it.copy(techNumbers = o == "Fuente técnica") }
            }
        }
        Card {
            T("Paleta de colores · " + if (s.design == "Aurora claro") "se usa en Negro puro" else "acentos y anillos", 16.sp, FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PALETTES.forEach { (name, pair) ->
                    val on = s.palette == name
                    val shape = RoundedCornerShape(22.dp)
                    Column(
                        Modifier.weight(1f).height(96.dp).clip(shape).background(Color.Black, shape)
                            .border(if (on) 2.5.dp else 1.dp, if (on) pair.second else Color(0xFF272936), shape)
                            .tap { Store.update { it.copy(palette = name) } }.padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0, 1, 3).forEach { i -> Box(Modifier.size(24.dp).border(2.5.dp, pair.first[i], CircleShape)) }
                        }
                        T(name, 16.5.sp, FontWeight.Bold, Color(0xFFF5F4F0), maxLines = 1)
                    }
                }
            }
        }
    }
}
