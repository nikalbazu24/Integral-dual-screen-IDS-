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

// ------------------------------------------------------------ 2. RENDIMIENTO
// Diseño clásico de 2 columnas para perfiles ClusterTune + sub-pestañas Ventilador y Batería.
@Composable
fun RendimientoScreen() {
    val t = LocalTok.current
    val s by Store.settings.collectAsState()
    val nav by Store.nav.collectAsState()
    val tele by Store.tele.collectAsState()
    val apps = rememberApps()
    val tab = if (nav.ctTab in setOf("perf", "games", "auto", "fan", "bat")) nav.ctTab else "perf"

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Title("Rendimiento")
            Box(Modifier.clip(RoundedCornerShape(14.dp)).background(t.track).padding(horizontal = 12.dp, vertical = 5.dp)) {
                T(if (tele.helperAlive) "ClusterTune conectado" else "sin conexión", 13.5.sp, FontWeight.Bold, if (tele.helperAlive) t.v[1] else t.v[0], maxLines = 1)
            }
            Spacer(Modifier.weight(1f))
            val ctOn = Device.ctLinked(s)
            SegRow(listOf("Esta app", "ClusterTune"), if (ctOn) "ClusterTune" else "Esta app", Modifier.width(236.dp), 42.dp, 14.sp) { o ->
                Store.update { it.copy(ctOwner = o) }
            }
        }
        val cts by com.nikalbazu.ids.core.ClusterTune.state.collectAsState()
        if (Device.ctLinked(s) && tab == "perf") {
            Card(accent = 2) {
                T("ClusterTune activo · perfil: " + (cts.profile ?: "—") + " · Auto Tune " + (if (cts.autoTune) "activo" else "apagado"), 17.sp, FontWeight.Bold, maxLines = 2)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pill("Elegir perfil", true, Modifier.weight(1f), 46.dp) { Device.clusterTune("picker") }
                    Pill("Auto Tune", false, Modifier.weight(1f), 46.dp) { Device.clusterTune("tuner") }
                    Pill("Abrir app", false, Modifier.weight(1f), 46.dp) { Device.openClusterTune() }
                }
            }
        }
        Tabs(
            listOf("perf" to "Perfiles", "games" to "Por juego", "auto" to "Auto", "fan" to "Ventilador", "bat" to "Batería"),
            tab,
        ) { id -> Store.nav { it.copy(ctTab = id) } }

        if (tab == "perf") Card(accent = 3) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                T("Modo de la consola (AYN)", 19.sp, FontWeight.ExtraBold, modifier = Modifier.weight(1f), maxLines = 1)
                T("el mismo de la barra de AYN", 13.5.sp, FontWeight.Medium, t.mu, maxLines = 1)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    "Standard" to "Uso diario, consume menos",
                    "Performance" to "Más potencia para juegos",
                    "High Performance" to "Todo al máximo (más calor)",
                ).forEach { (name, hint) ->
                    val on = s.perf == name
                    val shape = RoundedCornerShape(20.dp)
                    Column(
                        Modifier.weight(1f).height(78.dp).then(if (on) Modifier.background(t.sel, shape) else Modifier.card(t, null, 20.dp))
                            .clip(shape).tap { Device.setPerf(name) }.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        T(name, 17.sp, FontWeight.ExtraBold, if (on) t.selTx else t.tx, maxLines = 1)
                        T(hint, 13.sp, FontWeight.Medium, if (on) t.selTx.copy(alpha = 0.72f) else t.mu, maxLines = 1)
                    }
                }
            }
            T("Debajo, los topes de ClusterTune afinan cada núcleo dentro del modo elegido.", 13.5.sp, FontWeight.Medium, t.mu, maxLines = 2)
        }
        when (tab) {
            "perf" -> Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1.85f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    listOf("Stock", "Batería", "Silencioso", "Equilibrado", "Personalizado").forEach { name ->
                        val on = s.ct == name
                        val shape = RoundedCornerShape(22.dp)
                        Column(
                            Modifier.fillMaxWidth().height(76.dp).then(if (on) Modifier.background(t.sel, shape) else Modifier.card(t, null, 22.dp))
                                .clip(shape).tap { if (name == "Personalizado") Store.update { it.copy(ct = name) } else Device.applyCaps(name) }
                                .padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            T(name, 18.sp, FontWeight.ExtraBold, if (on) t.selTx else t.tx, maxLines = 1)
                            T(Freq.HINT[name] ?: "", 13.5.sp, FontWeight.Medium, if (on) t.selTx.copy(alpha = 0.72f) else t.mu, maxLines = 1)
                        }
                    }
                }
                Card(Modifier.weight(3f)) {
                    T(s.ct, 24.sp, FontWeight.ExtraBold)
                    T("Solo pone un tope a la frecuencia máxima. No cambia el voltaje ni el gobernador.", 14.5.sp, FontWeight.Medium, t.mu)
                    var draft by remember(s.caps) { mutableStateOf(s.caps) }
                    listOf(
                        Triple("s", "CPU pequeños · 3× A510", 2016000),
                        Triple("g", "CPU medianos · 4× A715", 2803200),
                        Triple("p", "CPU principal · 1× X3", 3187200),
                        Triple("gpu", "GPU · Adreno 740", 680000000),
                    ).forEach { (k, label, max) ->
                        val v = draft[k] ?: max
                        val isGpu = k == "gpu"
                        val step = if (isGpu) 25_000_000 else 100_000
                        val text = if (isGpu) "$label · ${v / 1_000_000} MHz" else "$label · ${ghz(v)} GHz"
                        StepBar(text, v / max.toFloat(), t.v[3].copy(alpha = 0.42f), height = 52.dp,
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
                T("El perfil cambia automáticamente al abrir cada juego. Marca tus favoritos en Consola › Juegos.", 15.sp, FontWeight.Medium, t.mu)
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
            "auto" -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val ctA by com.nikalbazu.ids.core.ClusterTune.state.collectAsState()
                if (Device.ctLinked(s)) ToggleCard("Auto Tune de ClusterTune", "Toca para abrir su ajuste rápido. Aquí ves su estado real.",
                    ctA.autoTune, height = 96.dp) { Device.clusterTune("tuner") }
                else ToggleCard("Auto Tune (experimental)", "Instala ClusterTune para el Auto Tune real con medición de FPS.",
                    s.autoTune, height = 96.dp) { Store.update { it.copy(autoTune = !it.autoTune) } }
                val autoItems = listOf(
                    Triple("boot", "Aplicar al encender", "Carga tu perfil después de reiniciar"),
                    Triple("sleep", "Perfil al dormir", "Usa Batería con la pantalla apagada"),
                    Triple("minf", "Proteger velocidad mínima", "No se tocan las frecuencias mínimas"),
                    Triple("tile", "Acceso en ajustes rápidos", "Botón “Panel IDS” en la barra de Android"),
                )
                Grid(2, autoItems.size, 12.dp) { i ->
                    val (k, name, hint) = autoItems[i]
                    ToggleCard(name, hint, k in s.automation, Modifier.weight(1f), 94.dp) {
                        Store.update { st -> st.copy(automation = if (k in st.automation) st.automation - k else st.automation + k) }
                    }
                }
            }
            "fan" -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(
                        Triple("Velocidad", tele.fanRpm?.toString() ?: "—", "rpm") to ((tele.fanRpm ?: 0) / 6000f),
                        Triple("Chip", deg(tele.socC), "°C") to ((tele.socC ?: 0f) / chipScaleC()),
                        tele.skinC?.let { sk -> Triple("Carcasa", deg(sk), "°C") to (sk / ((tele.skinThrottleC ?: 50f) + 10f)) }
                            ?: (Triple("Batería", deg(tele.batteryC), "°C") to ((tele.batteryC ?: 0f) / 60f)),
                    ).forEachIndexed { i, (info, frac) ->
                        Row(Modifier.weight(1f).card(t, listOf(2, 4, 1)[i]).padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Ring(info.second, info.third, frac, t.v[listOf(2, 4, 1)[i]], 92.dp, 10.dp, 22.sp, 12.5.sp, t.track)
                            T(info.first, 18.sp, FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().card(t).padding(10.dp)) {
                    SegRow(listOf("Silencio", "Auto", "Inteligente", "Máx", "Personalizado"), s.fan, height = 50.dp, size = 14.5.sp) { Device.setFan(it) }
                }
                val th = throttleC().toInt()
                T((if (tele.throttleC != null) "Tu Thor empieza a frenar el chip a $th °C" else "Referencia: el chip empieza a frenar cerca de $th °C") +
                    (tele.skinThrottleC?.let { " · la carcasa, a ${it.toInt()} °C" } ?: "") + ".", 14.5.sp, FontWeight.Medium, t.mu, maxLines = 2)
                if (s.fan == "Inteligente") {
                    val now by Store.fanNow.collectAsState()
                    T("Inteligente ajusta el ventilador según el chip: bajo ${th - 35} °C Silencio, ${th - 35}–${th - 20} °C Auto y sobre ${th - 20} °C Máx. Ahora: " + now.ifBlank { "leyendo…" },
                        14.5.sp, FontWeight.Medium, t.mu, maxLines = 3)
                }
                Card {
                    val custom = s.fan == "Personalizado"
                    T("Curva del ventilador · " + if (custom) "desliza o toca + / −" else "elige Personalizado para editar", 15.sp, FontWeight.SemiBold, t.mu)
                    var curve by remember(s.curve) { mutableStateOf(s.curve) }
                    fun save(list: List<Int>) = Store.update { st -> st.copy(fan = "Personalizado", curve = list) }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf(40, 50, 60, 70, 80).forEachIndexed { i, temp ->
                            val v = curve.getOrElse(i) { 50 }
                            fun bump(d: Int) = save(curve.toMutableList().also { it[i] = (it[i] + d).coerceIn(0, 100) })
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Pill("+", false, Modifier.fillMaxWidth(), 38.dp, 19.sp) { bump(5) }
                                VBar("$v%", v / 100f, t.v[2].copy(alpha = 0.45f), Modifier.fillMaxWidth().height(136.dp),
                                    onSlide = { f -> curve = curve.toMutableList().also { it[i] = (f * 100).toInt() } },
                                    onRelease = { save(curve) })
                                Pill("−", false, Modifier.fillMaxWidth(), 38.dp, 19.sp) { bump(-5) }
                                T("$temp °C", 15.sp, FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            else -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth().card(t, 1).padding(horizontal = 22.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Ring("${tele.batteryPct}", "%", tele.batteryPct / 100f, t.v[1], 110.dp, 12.dp, 32.sp, 15.sp)
                    val left = tele.minutesLeft?.let { "${it / 60} h ${it % 60} min restantes" } ?: if (tele.charging) "Cargando" else "Calculando…"
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        T(left, 20.sp, FontWeight.ExtraBold)
                        T("Consumo ${tele.watts?.let { String.format(java.util.Locale("es"), "%.1f W", it) } ?: "—"} · ${deg(tele.batteryC)}C", 15.5.sp, FontWeight.SemiBold, t.mu)
                    }
                }
                val items = listOf(
                    Triple("lim", "Límite de carga", when (val m = Device.chargeLimitMode()) { "off" -> "Apagado · toca para 80 %"; "80" -> "80 % de AYN · más en Consola › Accesos"; else -> "Personalizado $m % · cámbialo en Consola › Accesos" }),
                    Triple("low", "Ahorro automático al 20 %", "Pasa a 60 Hz y perfil Batería"),
                    Triple("warn", "Aviso de batería baja", "En la pantalla de abajo, sin cortar"),
                    Triple("night", "Carga nocturna", "De 23:00 a 7:00 se queda en 80 % (si no tienes otro límite)"),
                )
                Grid(2, items.size, 12.dp) { i ->
                    val (k, name, hint) = items[i]
                    val on = if (k == "lim") Device.chargeLimitMode() != "off" else k in s.battery
                    ToggleCard(name, hint, on, Modifier.weight(1f), 96.dp) {
                        if (k == "lim") Device.setChargeLimit(if (on) "off" else "80")
                        else Store.update { st -> st.copy(battery = if (k in st.battery) st.battery - k else st.battery + k) }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------ 3. CONSOLA
// Luces RGB completas para ambos sticks + Accesos/Controles + Juegos + Temporizador.
@Composable
fun ConsolaScreen() {
    val t = LocalTok.current
    val s by Store.settings.collectAsState()
    val nav by Store.nav.collectAsState()
    val apps = rememberApps()
    val tab = if (nav.conTab in setOf("led", "quick", "games", "tools")) nav.conTab else "led"

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Title("Consola")
        Tabs(
            listOf("led" to "Luces RGB", "quick" to "Accesos", "games" to "Juegos", "tools" to "Herramientas"),
            tab,
        ) { id -> Store.nav { it.copy(conTab = id) } }

        when (tab) {
            "led" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Card(Modifier.weight(1.65f)) {
                        T("Toca un stick para elegir su color", 14.5.sp, FontWeight.SemiBold, t.mu)
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            listOf("l" to "Izquierdo", "r" to "Derecho").forEach { (k, name) ->
                                val color = Color(if (k == "l") s.ledL else if (s.ledSame) s.ledL else s.ledR)
                                val active = s.ledSame || nav.ledSide == k
                                Column(Modifier.tap { Store.nav { it.copy(ledSide = k) } }, horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(Modifier.size(116.dp).border(3.dp, if (active) t.sel else Color.Transparent, CircleShape).padding(6.dp)
                                        .border(10.dp, if (s.effect == "Apagadas") Color(0xFF353742) else color, CircleShape)
                                        .padding(10.dp).clip(CircleShape).background(t.track))
                                    T(name, 16.sp, FontWeight.Bold)
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Pill((if (s.ledSame) "●  " else "○  ") + "Mismo color en los dos", s.ledSame, Modifier.fillMaxWidth(), 46.dp, 14.5.sp) {
                            Store.update { it.copy(ledSame = !it.ledSame, ledR = if (!it.ledSame) it.ledL else it.ledR) }
                            Device.applyLeds()
                        }
                    }
                    Column(Modifier.weight(2.55f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Card {
                            T("Color · " + if (s.ledSame) "ambos sticks" else if (nav.ledSide == "l") "stick izquierdo" else "stick derecho", 15.sp, FontWeight.SemiBold, t.mu)
                            val cur = if (nav.ledSide == "l" || s.ledSame) s.ledL else s.ledR
                            var live by remember(cur) { mutableStateOf(Color(cur)) }
                            var lastSent by remember { mutableStateOf(0L) }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                ColorWheel(live, Modifier.size(180.dp)) { c, final ->
                                    live = c
                                    val now = System.currentTimeMillis()
                                    if (final || now - lastSent > 100) {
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
                            StepBar("Intensidad del color · $inten %", inten / 100f, live.copy(alpha = 0.55f), height = 48.dp,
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
                            StepBar("Brillo de las luces · $ledB %", ledB / 100f, t.v[4].copy(alpha = 0.45f), height = 48.dp,
                                onMinus = {}, onPlus = {},
                                onSlide = { f -> ledB = (f * 100).toInt().coerceIn(1, 100) },
                                onRelease = { Store.update { it.copy(ledBright = ledB) }; Device.applyLeds() })
                        }
                        Card {
                            T("Efecto", 15.sp, FontWeight.SemiBold, t.mu)
                            val fx = listOf("Fijo", "Respirar", "Arcoíris", "Según batería", "Según temperatura", "Apagadas")
                            Grid(3, fx.size, 8.dp) { i ->
                                Pill(fx[i], s.effect == fx[i], Modifier.weight(1f), 44.dp, 14.sp) {
                                    Store.update { it.copy(effect = fx[i]) }; Device.applyLeds()
                                }
                            }
                        }
                    }
                }
            }
            "quick" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                QuickEditor()
                // Ajustes reales de AYN (antes solo se guardaban en IDS y no llegaban a la consola)
                val ayn by com.nikalbazu.ids.core.Ayn.values.collectAsState()
                val trig = remember(ayn, s.trig) { Device.trigger() }
                Row(Modifier.fillMaxWidth().card(t).padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    T("Gatillos L2/R2", 16.5.sp, FontWeight.Bold, modifier = Modifier.width(180.dp))
                    SegRow(Device.TRIG, trig, Modifier.weight(1f), 46.dp) { o -> Device.setTrigger(o) }
                }
                var vib by remember(ayn["vibrate_strength_value"], s.vib) { mutableIntStateOf(Device.vibStrength()) }
                StepBar("Fuerza de vibración · $vib %", vib / 100f, t.v[3].copy(alpha = 0.45f), height = 50.dp,
                    onMinus = {}, onPlus = {}, onSlide = { f -> vib = (f * 100).toInt() }, onRelease = { Device.setVibStrength(vib) })
                T("Los botones de AYN (Auto lock, Estilo de control…) se enseñan una vez en la pantalla de arriba: Aprender botones de AYN.",
                    14.5.sp, FontWeight.Medium, t.mu, maxLines = 3)
            }
            "games" -> {
                val favs = apps.filter { it.pkg in s.favorites }
                val selected = apps.firstOrNull { it.pkg == nav.selectedGame } ?: favs.firstOrNull() ?: apps.firstOrNull()
                if (favs.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    favs.take(6).forEach { a ->
                        Column(Modifier.weight(1f).tap { Device.launch(a.pkg, 0) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            AppIcon(a, 62)
                            T(a.label, 13.5.sp, FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                    repeat(6 - favs.take(6).size) { Spacer(Modifier.weight(1f)) }
                }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    LazyColumn(Modifier.weight(1.75f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(apps, key = { it.pkg }) { a ->
                            val on = a.pkg == selected?.pkg
                            val shape = RoundedCornerShape(18.dp)
                            Row(Modifier.fillMaxWidth().height(64.dp).then(if (on) Modifier.background(t.sel, shape) else Modifier.background(t.track, shape))
                                .clip(shape).tap { Store.nav { it.copy(selectedGame = a.pkg) } }.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                AppIcon(a, 42)
                                T(a.label, 15.5.sp, FontWeight.Bold, if (on) t.selTx else t.tx, Modifier.weight(1f), maxLines = 1)
                                if (a.pkg in s.favorites) T("★", 18.sp, FontWeight.Bold, if (on) t.selTx else t.v[4])
                            }
                        }
                    }
                    if (selected != null) {
                        val p = s.games[selected.pkg] ?: GameProfile()
                        fun set(block: (GameProfile) -> GameProfile) = Store.update { st -> st.copy(games = st.games + (selected.pkg to block(st.games[selected.pkg] ?: GameProfile()))) }
                        Card(Modifier.weight(3f).fillMaxHeight().verticalScroll(rememberScrollState()), gap = 10.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                AppIcon(selected, 52)
                                T(selected.label, 21.sp, FontWeight.ExtraBold, modifier = Modifier.weight(1f), maxLines = 1)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Pill("Abrir arriba", true, Modifier.weight(1f), 44.dp, 14.5.sp) { Device.launch(selected.pkg, 0) }
                                Pill("Abrir abajo", false, Modifier.weight(1f), 44.dp, 14.5.sp) { Device.launch(selected.pkg, PanelService.instance?.bottomDisplayId() ?: 0) }
                                Pill(if (selected.pkg in s.favorites) "★ Favorito" else "☆ Favorito", selected.pkg in s.favorites, Modifier.weight(1f), 44.dp, 14.5.sp) {
                                    Store.update { st -> st.copy(favorites = if (selected.pkg in st.favorites) st.favorites - selected.pkg else st.favorites + selected.pkg) }
                                }
                            }
                            T("Refresco", 14.sp, FontWeight.SemiBold, t.mu)
                            SegRow(listOf("60 Hz", "120 Hz"), p.hz, height = 42.dp, size = 14.5.sp) { o -> set { it.copy(hz = o) } }
                            T("Rendimiento", 14.sp, FontWeight.SemiBold, t.mu)
                            SegRow(Device.PERF_NAMES, p.perf, height = 42.dp, size = 14.5.sp) { o -> set { it.copy(perf = o) } }
                            T("Ventilador", 14.sp, FontWeight.SemiBold, t.mu)
                            SegRow(listOf("Silencio", "Inteligente", "Máx"), p.fan, height = 42.dp, size = 14.5.sp) { o -> set { it.copy(fan = o) } }
                            T("CPU/GPU: ${p.ct} (Rendimiento › Por juego)", 14.sp, FontWeight.Medium, t.mu)
                        }
                    }
                }
            }
            else -> {
                val endsAt by Store.timerEndsAt.collectAsState()
                val swRun by Store.swRunning.collectAsState()
                val swStart by Store.swStartedAt.collectAsState()
                val swAccum by Store.swAccumMs.collectAsState()
                var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
                LaunchedEffect(endsAt, swRun) {
                    while (endsAt > 0 || swRun) {
                        now = System.currentTimeMillis()
                        delay(if (swRun) 100 else 1000)
                    }
                }
                val swElapsedMs = swAccum + if (swRun) (now - swStart).coerceAtLeast(0L) else 0L
                val swTotalSec = swElapsedMs / 1000L
                val swTenths = (swElapsedMs % 1000L) / 100L
                val remain = if (endsAt > 0) ((endsAt - now) / 1000).coerceAtLeast(0) else s.timerMin * 60L

                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Acciones rápidas de herramientas
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(
                            Triple("Captura", "Pantalla de arriba") { Device.screenshot() },
                            Triple("Cerrar juego", "Sin salir al inicio") { Device.closeGame() },
                            Triple("Liberar RAM", "Cierra apps de fondo") { Device.freeRam() },
                        ).forEach { (name, hint, action) ->
                            Column(Modifier.weight(1f).height(88.dp).card(t).tap(action).padding(horizontal = 16.dp), verticalArrangement = Arrangement.Center) {
                                T(name, 17.sp, FontWeight.Bold, maxLines = 1)
                                T(hint, 13.sp, FontWeight.Medium, t.mu, maxLines = 1)
                            }
                        }
                    }

                    // Temporizador de sesión + Cronómetro lado a lado
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Card(Modifier.weight(1f), accent = 3) {
                            T("Temporizador de sesión", 16.5.sp, FontWeight.Bold)
                            T(String.format("%02d:%02d:%02d", remain / 3600, (remain % 3600) / 60, remain % 60), 46.sp, FontWeight.Black, num = true, maxLines = 1)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(15, 30, 60, 120).forEach { m ->
                                    Pill(if (m < 60) "${m}m" else "${m / 60}h", s.timerMin == m && endsAt == 0L, Modifier.weight(1f), 42.dp, 13.5.sp) {
                                        Store.update { it.copy(timerMin = m) }
                                    }
                                }
                            }
                            Pill(if (endsAt > 0) "Detener temporizador" else "Iniciar temporizador", true, Modifier.fillMaxWidth(), 46.dp, 14.5.sp) {
                                Store.timerEndsAt.value = if (endsAt > 0) 0 else System.currentTimeMillis() + s.timerMin * 60_000L
                            }
                        }

                        Card(Modifier.weight(1f), accent = 2) {
                            T("Cronómetro", 16.5.sp, FontWeight.Bold)
                            T(String.format("%02d:%02d.%d", swTotalSec / 60, swTotalSec % 60, swTenths), 46.sp, FontWeight.Black, num = true, maxLines = 1)
                            T(if (swRun) "Corriendo en segundo plano" else if (swElapsedMs > 0) "En pausa" else "Listo para medir", 13.5.sp, FontWeight.Medium, t.mu)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Pill(if (swRun) "Pausar" else if (swElapsedMs > 0) "Seguir" else "Iniciar", true, Modifier.weight(1f), 46.dp, 14.5.sp) {
                                    if (swRun) {
                                        Store.swAccumMs.value = swAccum + (System.currentTimeMillis() - swStart).coerceAtLeast(0L)
                                        Store.swRunning.value = false
                                    } else {
                                        Store.swStartedAt.value = System.currentTimeMillis()
                                        Store.swRunning.value = true
                                    }
                                }
                                Pill("Reiniciar", false, Modifier.weight(0.8f), 46.dp, 14.5.sp) {
                                    Store.swRunning.value = false
                                    Store.swAccumMs.value = 0L
                                    Store.swStartedAt.value = 0L
                                }
                            }
                        }
                    }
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

// ------------------------------------------------------------ 4. AJUSTES (Personalizar)
@Composable
fun PersonalizarScreen() {
    val ctx = LocalContext.current
    val t = LocalTok.current
    val s by Store.settings.collectAsState()
    val normSize = if (s.size == "Pequeña") "Compacta" else s.size
    val aynStatus = when (s.stockMode) {
        "block" -> "Apagado (puede romper el apagado con botón AYN)"
        "hide" -> "Solo ocultar (recomendado)"
        else -> "Normal"
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Title("Ajustes")
        Card {
            T("Escala de lectura", 17.5.sp, FontWeight.Bold)
            T("Ajusta el tamaño general de textos, controles y tarjetas en ambas pantallas.", 14.sp, FontWeight.Medium, t.mu)
            SegRow(listOf("Compacta", "Normal", "Grande"), normSize, height = 48.dp, size = 15.5.sp) { o ->
                Store.update { it.copy(size = o) }
            }
        }

        // Acceso directo al estado del panel de AYN
        Row(
            Modifier.fillMaxWidth().card(t, 2).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(Ico.SHIELD, t.v[2], 26.dp, 2.2f)
            Column(Modifier.weight(1f)) {
                T("Panel de AYN · $aynStatus", 17.sp, FontWeight.ExtraBold)
                T("Configura el bloqueo del panel original, inicio automático o botones de AYN.", 13.5.sp, FontWeight.Medium, t.mu)
            }
            Pill("Configurar ›", true, Modifier.width(150.dp), 46.dp, 14.5.sp) {
                runCatching { ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }

        Card {
            T("Tarjetas del Panel principal", 17.5.sp, FontWeight.Bold)
            T("Mueve, gira, cambia de tamaño o agrega tarjetas (FPS, Temperatura, ClusterTune, Luces, Reloj…).", 14.sp, FontWeight.Medium, t.mu)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill("Editar tarjetas", true, Modifier.weight(1f), 46.dp) { Store.nav { it.copy(sec = "inicio") }; Store.editing.value = true }
                Pill("Restablecer Panel", false, Modifier.weight(1f), 46.dp) { Store.update { it.copy(layout = com.nikalbazu.ids.core.Grid.DEFAULT) }; Store.toast("Panel restablecido") }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(
                Triple("Negro puro", "OLED · máximo contraste", false),
                Triple("Aurora claro", "Tonos claros y suaves", true),
            ).forEach { (name, hint, light) ->
                val on = s.design == name
                val shape = RoundedCornerShape(22.dp)
                Row(
                    Modifier.weight(1f).height(90.dp).clip(shape)
                        .background(if (light) Color(0xFFF3F0EB) else Color(0xFF121319), shape)
                        .border(if (on) 2.5.dp else 1.dp, if (on) t.sel else t.line, shape)
                        .tap { Store.update { it.copy(design = name) } }.padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val fg = if (light) Color(0xFF23222B) else Color(0xFFF5F4F0)
                    T(if (on) "●" else "○", 20.sp, FontWeight.Bold, fg)
                    Column {
                        T(name, 17.5.sp, FontWeight.Bold, fg)
                        T(hint, 13.5.sp, FontWeight.Medium, fg.copy(alpha = 0.72f))
                    }
                }
            }
        }

        Card {
            T("Tipografía", 17.5.sp, FontWeight.Bold)
            val names = FONTS.keys.toList()
            Grid(3, names.size, 10.dp) { i ->
                val n = names[i]
                val on = s.font == n
                val fam = remember(n) { fontFamily(ctx, n) }
                val shape = RoundedCornerShape(18.dp)
                Column(
                    Modifier.weight(1f).height(84.dp).clip(shape).background(if (on) t.sel else t.track, shape)
                        .tap { Store.update { it.copy(font = n) } },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    androidx.compose.foundation.text.BasicText("Aa", style = TextStyle(color = if (on) t.selTx else t.tx, fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFamily = fam))
                    androidx.compose.foundation.text.BasicText(n, maxLines = 1, style = TextStyle(color = if (on) t.selTx else t.tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = fam))
                }
            }
            LabeledSeg("Números", listOf("Igual al texto", "Fuente técnica"), if (s.techNumbers) "Fuente técnica" else "Igual al texto", 116.dp, 44.dp) { o ->
                Store.update { it.copy(techNumbers = o == "Fuente técnica") }
            }
        }

        Card {
            T("Paleta de colores", 17.sp, FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PALETTES.forEach { (name, pair) ->
                    val on = s.palette == name
                    val shape = RoundedCornerShape(20.dp)
                    Column(
                        Modifier.weight(1f).height(92.dp).clip(shape).background(Color.Black, shape)
                            .border(if (on) 2.5.dp else 1.dp, if (on) pair.second else Color(0xFF272936), shape)
                            .tap { Store.update { it.copy(palette = name) } }.padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0, 1, 3).forEach { i -> Box(Modifier.size(22.dp).border(2.5.dp, pair.first[i], CircleShape)) }
                        }
                        T(name, 16.sp, FontWeight.Bold, Color(0xFFF5F4F0), maxLines = 1)
                    }
                }
            }
        }
    }
}
