package com.nikalbazu.ids.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nikalbazu.ids.core.Store
import com.nikalbazu.ids.priv.Device
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Panel rápido (Accesos) editable: el usuario elige qué botones ve y en qué orden.
 * Lo usan la tarjeta "Accesos" del inicio y la pestaña Consola › Accesos (donde se edita).
 */
object Quick {
    enum class Kind { TOGGLE, ACTION, MENU }

    /** [key] = nombre del interruptor en Device (para TOGGLE). */
    data class Item(val id: String, val label: String, val ico: String, val kind: Kind, val col: Int, val key: String = "")

    private val BASE = listOf(
        Item("dps", "Carga directa", Ico.POWER, Kind.TOGGLE, 4, "Direct power supply"),
        Item("land", "Horizontal", Ico.LAND, Kind.TOGGLE, 2, "Force landscape"),
        Item("shot", "Captura", Ico.SHOT, Kind.ACTION, 3),
        Item("ram", "Limpiar RAM", Ico.RAM, Kind.ACTION, 1),
        Item("save", "Ahorro batería", Ico.ECO, Kind.TOGGLE, 2, "Ahorro de batería"),
        Item("keep", "Pantalla activa", Ico.SUN, Kind.TOGGLE, 4, "Mantener pantalla"),
        Item("fan", "Ventilador", Ico.FAN, Kind.MENU, 2),
        Item("lim", "Carga", Ico.LIMIT, Kind.MENU, 1),
        Item("wifi", "Wi‑Fi", Ico.WIFI, Kind.TOGGLE, 0, "Wi‑Fi"),
        Item("bt", "Bluetooth", Ico.BT, Kind.TOGGLE, 0, "Bluetooth"),
        Item("dnd", "No molestar", Ico.MOON, Kind.TOGGLE, 3, "No molestar"),
        Item("led", "Luz sticks", Ico.BULB, Kind.TOGGLE, 2, "Luz ambiental"),
        Item("kill", "Cerrar juego", Ico.XCLOSE, Kind.ACTION, 4),
        Item("hz", "60/120 Hz", Ico.HZ, Kind.ACTION, 1),
        Item("mouse", "Ratón virtual", Ico.MOUSE, Kind.TOGGLE, 3, "Ratón virtual"),
        Item("keymap", "Mapeo teclas", Ico.KEYS, Kind.TOGGLE, 3, "Mapeo de teclas"),
        Item("home", "Bloqueo Home", Ico.HOME, Kind.TOGGLE, 1, "Bloqueo Home"),
        Item("vib", "Vibración", Ico.VIBE, Kind.TOGGLE, 2, "Vibración"),
    )

    /** Todos los botones posibles: los fijos + los botones de AYN (aprendidos o por aprender). */
    fun all(): List<Item> = BASE + Device.STOCK_BUTTONS.mapIndexed { i, n ->
        Item("ayn:$n", n, if (i == 0) Ico.LOCK else if (i == 1) Ico.STYLE else Ico.BTN, Kind.TOGGLE, i % 5, n)
    }

    fun item(id: String): Item? = all().firstOrNull { it.id == id }

    /** Menú abierto en Consola › Accesos: "fan" (ventilador) o "lim" (carga). */
    val menu = MutableStateFlow<String?>(null)

    fun label(it: Item, s: com.nikalbazu.ids.core.Settings): String = when (it.id) {
        "fan" -> s.fan
        "lim" -> when {
            Device.states.value["Direct power supply"] == true -> "Carga directa"
            Device.chargeLimitMode() != "off" -> when (val m = Device.chargeLimitMode()) { "80" -> "Límite 80 %"; else -> "Límite $m %" }
            Device.powerMode()?.let { it != "Sin límite" } == true -> "Carga ${Device.powerMode()}"
            else -> "Carga"
        }
        "hz" -> s.hz
        else -> it.label
    }

    fun isOn(it: Item, states: Map<String, Boolean>): Boolean = when (it.kind) {
        Kind.TOGGLE -> states[it.key] ?: false
        Kind.MENU -> it.id == "lim" && (Device.chargeLimitMode() != "off" || states["Direct power supply"] == true ||
            Device.powerMode()?.let { m -> m != "Sin límite" } == true)
        Kind.ACTION -> false
    }

    fun run(it: Item) {
        when (it.id) {
            "shot" -> Device.screenshot()
            "ram" -> Device.cleanMemory()
            "kill" -> Device.closeGame()
            "hz" -> Device.setHz(if (Store.settings.value.hz.startsWith("60")) "120 Hz" else "60 Hz")
            "lim", "fan" -> {
                menu.value = if (menu.value == it.id) null else it.id
                Store.nav { n -> n.copy(sec = "consola", conTab = "quick") }
            }
            else -> Device.toggle(it.key)
        }
    }
}

/** Un botón del panel. En modo edición muestra el "−" rojo para quitarlo. */
@Composable
fun QuickButton(
    item: Quick.Item, label: String, on: Boolean, modifier: Modifier, iconOnly: Boolean = false,
    icoSize: Dp = 26.dp, labelSp: Float = 14.5f, editing: Boolean = false, picked: Boolean = false,
    onRemove: () -> Unit = {}, onClick: () -> Unit,
) {
    val t = LocalTok.current
    val hl = on || picked
    val shape = RoundedCornerShape(16.dp)
    val bg by animateColorAsState(if (hl) t.sel else t.track, tween(150), label = "qBg")
    val fg by animateColorAsState(if (hl) t.selTx else t.tx, tween(150), label = "qFg")
    val ic by animateColorAsState(if (hl) t.selTx else t.v[item.col % t.v.size], tween(150), label = "qIco")
    Box(modifier) {
        Row(
            Modifier.fillMaxSize().clip(shape).background(bg)
                .border(if (picked) 2.dp else 1.dp, if (picked) t.selTx.copy(alpha = 0.5f) else if (hl) Color.Transparent else Color.White.copy(alpha = 0.06f), shape)
                .tap(onClick).padding(horizontal = if (iconOnly) 4.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            Icon(item.ico, ic, icoSize, 2.2f)
            if (!iconOnly) T(label, labelSp.sp, FontWeight.Bold, fg, maxLines = 1)
        }
        if (editing) Box(
            Modifier.align(Alignment.TopEnd).offset(6.dp, (-6).dp).size(26.dp).clip(CircleShape)
                .background(Color(0xFFF0605A)).tap(onRemove),
            contentAlignment = Alignment.Center,
        ) { T("−", 17.sp, FontWeight.ExtraBold, Color(0xFF2A0807), maxLines = 1) }
    }
}

/** Pestaña Consola › Accesos: el panel con su editor y el menú del límite de carga. */
@Composable
fun QuickEditor() {
    val t = LocalTok.current
    val s by Store.settings.collectAsState()
    val states by Device.states.collectAsState()
    val menu by Quick.menu.collectAsState()
    var editing by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { Device.refreshStates() }
    val items = s.quick.mapNotNull { Quick.item(it) }

    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T("Panel rápido", 18.sp, FontWeight.ExtraBold, modifier = Modifier.weight(1f), maxLines = 1)
            Pill(if (editing) "Listo" else "Editar", editing, Modifier.width(130.dp), 44.dp, 15.sp) { editing = !editing; picked = null }
        }
        if (items.isEmpty()) T("Sin botones. Toca Editar y agrega los que quieras.", 15.sp, FontWeight.Medium, t.mu)
        Grid(4, items.size, 10.dp) { i ->
            val it = items[i]
            QuickButton(
                it, Quick.label(it, s), !editing && Quick.isOn(it, states), Modifier.weight(1f).height(74.dp),
                editing = editing, picked = (editing && picked == it.id) || (!editing && menu == it.id),
                onRemove = { Store.update { st -> st.copy(quick = st.quick - it.id) }; if (picked == it.id) picked = null },
            ) {
                if (editing) picked = if (picked == it.id) null else it.id else Quick.run(it)
            }
        }
        if (editing) {
            val p = picked
            if (p != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                T("Mover «${Quick.item(p)?.label ?: p}»", 15.sp, FontWeight.SemiBold, t.mu, Modifier.weight(1f), maxLines = 1)
                fun move(d: Int) = Store.update { st ->
                    val l = st.quick.toMutableList(); val i = l.indexOf(p); val j = i + d
                    if (i < 0 || j !in l.indices) st else { l[i] = l[j]; l[j] = p; st.copy(quick = l) }
                }
                Pill("← Antes", false, Modifier.width(130.dp), 44.dp, 15.sp) { move(-1) }
                Pill("Después →", false, Modifier.width(130.dp), 44.dp, 15.sp) { move(1) }
            } else T("Toca el − rojo para quitar · toca un botón para cambiarlo de lugar.", 14.5.sp, FontWeight.Medium, t.mu, maxLines = 2)
        }
    }

    if (editing) {
        val rest = Quick.all().filter { it.id !in s.quick }
        Card {
            Row {
                T("Agregar funciones", 17.sp, FontWeight.ExtraBold, modifier = Modifier.weight(1f), maxLines = 1)
                T("${rest.size} disponibles", 14.5.sp, FontWeight.Medium, t.mu, maxLines = 1)
            }
            Grid(3, rest.size, 10.dp) { i ->
                val it = rest[i]
                Row(
                    Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(14.dp)).background(t.track)
                        .border(1.dp, t.line, RoundedCornerShape(14.dp))
                        .tap { Store.update { st -> st.copy(quick = st.quick + it.id) } }.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Ico.PLUS, t.sel, 20.dp, 2.4f)
                    Icon(it.ico, t.v[it.col % t.v.size], 22.dp, 2.1f)
                    T(it.label, 15.sp, FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }

    when {
        menu == "fan" -> FanCard { Quick.menu.value = null }
        menu == "lim" -> ChargeCard(closable = true) { Quick.menu.value = null }
        "lim" !in s.quick -> ChargeCard(closable = false) {}
    }
}

/** Menú del ventilador (los mismos modos que Consola › Ventilador). */
@Composable
fun FanCard(onClose: () -> Unit) {
    val t = LocalTok.current
    val s by Store.settings.collectAsState()
    val now by Store.fanNow.collectAsState()
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Ico.FAN, t.v[2], 24.dp)
            Spacer(Modifier.width(10.dp))
            T("Ventilador", 18.sp, FontWeight.ExtraBold, modifier = Modifier.weight(1f), maxLines = 1)
            Pill("Cerrar", false, Modifier.width(110.dp), 42.dp, 14.5.sp, onClose)
        }
        SegRow(listOf("Silencio", "Auto", "Inteligente", "Máx", "Personalizado"), s.fan, height = 50.dp, size = 14.sp) { Device.setFan(it) }
        T(when (s.fan) {
            "Silencio" -> "Silencioso (Quiet de AYN)."
            "Auto" -> "Automático de AYN (Smart)."
            "Inteligente" -> "IDS lo sube según la temperatura real del chip." + (if (now.isNotBlank()) " Ahora: $now." else "")
            "Máx" -> "Al máximo (Sports de AYN)."
            else -> "Tu curva, editable en Consola › Ventilador."
        }, 14.5.sp, FontWeight.Medium, t.mu, maxLines = 2)
    }
}

/** Menú de carga: lo que entra ahora, modo, potencia de AYN (9V 2A / 5V 2A) y límite de batería. */
@Composable
fun ChargeCard(closable: Boolean, onClose: () -> Unit) {
    val t = LocalTok.current
    val s by Store.settings.collectAsState()
    val tele by Store.tele.collectAsState()
    val states by Device.states.collectAsState()
    val ayn by com.nikalbazu.ids.core.Ayn.values.collectAsState()
    val learning by Device.learningPower.collectAsState()
    val mode = remember(ayn, s.chargeLimit) { Device.chargeLimitMode() }
    val power = remember(ayn, s.powerVals) { Device.powerMode() }
    val dps = states["Direct power supply"] == true
    var pct by remember(s.chargeLimit) { mutableIntStateOf(s.chargeLimit.toIntOrNull() ?: 85) }
    fun f1(x: Float?) = x?.let { String.format(java.util.Locale("es"), "%.1f", it) } ?: "—"
    val usb = tele.usbV != null && tele.plugged
    val v = if (usb) tele.usbV else tele.batV
    val a = if (usb) tele.usbA else tele.batA
    val w = if (v != null && a != null) v * a else tele.watts
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Ico.LIMIT, t.v[1], 24.dp)
            Spacer(Modifier.width(10.dp))
            T("Carga", 18.sp, FontWeight.ExtraBold, modifier = Modifier.weight(1f), maxLines = 1)
            if (closable) Pill("Cerrar", false, Modifier.width(110.dp), 42.dp, 14.5.sp, onClose)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("Voltaje" to "${f1(v)} V", "Corriente" to "${f1(a)} A", "Potencia" to "${f1(w)} W", "Batería" to "${tele.batteryC?.toInt() ?: "—"} °C").forEach { (k, x) ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(t.track).padding(horizontal = 12.dp, vertical = 10.dp)) {
                    T(k, 13.sp, FontWeight.Medium, t.mu, maxLines = 1)
                    T(x, 19.sp, FontWeight.ExtraBold, num = true, maxLines = 1)
                }
            }
        }
        val st = if (!tele.plugged) "Sin enchufar" else if (dps) "Enchufada · sin cargar la batería (usa el cargador directo)" else if (tele.charging) "Enchufada · cargando" else "Enchufada · sin cargar"
        T("${tele.batteryPct} % · $st" + if (usb) " · datos de la entrada USB" else " · datos de la batería", 14.sp, FontWeight.Medium, t.mu, maxLines = 2)

        T("Modo", 15.sp, FontWeight.SemiBold, t.mu, maxLines = 1)
        SegRow(listOf("Normal", "Carga directa"), if (dps) "Carga directa" else "Normal", height = 46.dp) { o ->
            if ((o == "Carga directa") != dps) Device.toggle("Direct power supply")
        }

        T("Potencia de carga (de AYN)", 15.sp, FontWeight.SemiBold, t.mu, maxLines = 1)
        SegRow(Device.POWER, learning ?: power, height = 46.dp) { Device.setPower(it) }
        val lp = learning
        if (lp != null) Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(t.sel.copy(alpha = 0.15f)).border(1.dp, t.sel, RoundedCornerShape(14.dp)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            T("Para aprender «$lp»: abre el menú de carga de AYN (barra de notificaciones o Ajustes de AYN) y elige «$lp». IDS lo anota solo, una única vez.",
                14.sp, FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 4)
            Pill("Cancelar", false, Modifier.width(110.dp), 42.dp, 14.sp) { Device.cancelLearnPower() }
        } else {
            val missing = Device.POWER.filter { it !in s.powerVals }
            if (missing.isNotEmpty()) T("Por aprender: ${missing.joinToString()}. AYN muestra 9V 2A y 5V 2A cuando la salud de la batería baja de 80 %.",
                13.5.sp, FontWeight.Medium, t.mu, maxLines = 3)
        }

        T("Límite de batería", 15.sp, FontWeight.SemiBold, t.mu, maxLines = 1)
        val limSel = when (mode) { "off" -> "Sin límite"; "80" -> "80 %"; else -> "Personalizado" }
        SegRow(listOf("Sin límite", "80 %", "Personalizado"), limSel, height = 46.dp) { o ->
            Device.setChargeLimit(when (o) { "Sin límite" -> "off"; "80 %" -> "80"; else -> pct.toString() })
        }
        if (limSel == "Personalizado") {
            StepBar("Detener la carga en $pct %", (pct - 50) / 45f, t.v[1].copy(alpha = 0.45f), height = 48.dp,
                onMinus = {}, onPlus = {},
                onSlide = { f -> pct = (50 + (f * 45 / 5).toInt() * 5).coerceIn(50, 95) },
                onRelease = { Device.setChargeLimit(pct.toString()) })
            T("Al llegar, la consola sigue enchufada pero deja de cargar la batería (usa la carga directa).", 13.5.sp, FontWeight.Medium, t.mu, maxLines = 2)
        }
    }
}
