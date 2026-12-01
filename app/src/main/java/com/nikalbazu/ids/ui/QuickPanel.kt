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
        Item("lim", "Límite carga", Ico.LIMIT, Kind.MENU, 1),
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

    /** Abre el menú del límite de carga (desde cualquier pantalla). */
    val limMenu = MutableStateFlow(false)

    fun label(it: Item, s: com.nikalbazu.ids.core.Settings): String = when (it.id) {
        "lim" -> when (val m = Device.chargeLimitMode()) { "off" -> "Sin límite"; "80" -> "Límite 80 %"; else -> "Límite $m %" }
        "hz" -> s.hz
        else -> it.label
    }

    fun isOn(it: Item, states: Map<String, Boolean>): Boolean = when (it.kind) {
        Kind.TOGGLE -> states[it.key] ?: false
        Kind.MENU -> Device.chargeLimitMode() != "off"
        Kind.ACTION -> false
    }

    fun run(it: Item) {
        when (it.id) {
            "shot" -> Device.screenshot()
            "ram" -> Device.cleanMemory()
            "kill" -> Device.closeGame()
            "hz" -> Device.setHz(if (Store.settings.value.hz.startsWith("60")) "120 Hz" else "60 Hz")
            "lim" -> {
                limMenu.value = true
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
    val limOpen by Quick.limMenu.collectAsState()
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
                editing = editing, picked = editing && picked == it.id,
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

    if (limOpen || "lim" !in s.quick) ChargeLimitCard(closable = limOpen && "lim" in s.quick) { Quick.limMenu.value = false }
}

/** Menú del límite de carga: apagado, 80 % de AYN o un % propio. */
@Composable
fun ChargeLimitCard(closable: Boolean, onClose: () -> Unit) {
    val t = LocalTok.current
    val s by Store.settings.collectAsState()
    val tele by Store.tele.collectAsState()
    val mode = Device.chargeLimitMode()
    var pct by remember(s.chargeLimit) { mutableIntStateOf(s.chargeLimit.toIntOrNull() ?: 85) }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Ico.LIMIT, t.v[1], 24.dp)
            Spacer(Modifier.width(10.dp))
            T("Límite de carga", 18.sp, FontWeight.ExtraBold, modifier = Modifier.weight(1f), maxLines = 1)
            if (closable) Pill("Cerrar", false, Modifier.width(110.dp), 42.dp, 14.5.sp, onClose)
        }
        @Composable
        fun Opt(id: String, title: String, hint: String) {
            val sel = if (id == "cu") mode.toIntOrNull() != null else mode == id
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (sel) t.sel.copy(alpha = 0.18f) else t.track)
                    .border(if (sel) 2.dp else 1.dp, if (sel) t.sel else t.line, RoundedCornerShape(16.dp))
                    .tap { Device.setChargeLimit(if (id == "cu") pct.toString() else id) }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(Modifier.size(20.dp).clip(CircleShape).background(if (sel) t.sel else Color.Transparent).border(2.dp, if (sel) t.sel else t.mu, CircleShape))
                Column(Modifier.weight(1f)) {
                    T(title, 16.5.sp, FontWeight.Bold, maxLines = 1)
                    T(hint, 13.5.sp, FontWeight.Medium, t.mu, maxLines = 2)
                }
            }
        }
        Opt("off", "Apagado", "Carga normal hasta 100 %.")
        Opt("80", "80 % (de AYN)", "El límite que trae la Thor de fábrica.")
        Opt("cu", "Personalizado · $pct %", "Al llegar, la consola sigue enchufada pero deja de cargar la batería (usa la carga directa).")
        StepBar("Límite personalizado · $pct %", (pct - 50) / 45f, t.v[1].copy(alpha = 0.45f), height = 48.dp,
            onMinus = {}, onPlus = {},
            onSlide = { f -> pct = (50 + (f * 45 / 5).toInt() * 5).coerceIn(50, 95) },
            onRelease = { Device.setChargeLimit(pct.toString()) })
        val st = if (tele.plugged) (if (tele.charging) "Enchufada · cargando" else "Enchufada · sin cargar") else "Sin enchufar"
        T("Ahora: ${tele.batteryPct} % · $st", 14.5.sp, FontWeight.Medium, t.mu, maxLines = 1)
    }
}
