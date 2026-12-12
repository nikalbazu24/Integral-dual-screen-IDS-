package com.nikalbazu.ids.priv

import android.app.ActivityOptions
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.provider.Settings as SysSettings
import com.nikalbazu.ids.core.ErrorReporter
import com.nikalbazu.ids.core.Freq
import com.nikalbazu.ids.core.GameProfile
import com.nikalbazu.ids.core.Store

/** Acciones sobre la consola. Las que requieren privilegios pasan por el ayudante. */
object Device {
    private lateinit var ctx: Context

    fun init(context: Context) { ctx = context.applicationContext }

    // Valores que usa el sistema de AYN en Settings.System
    private val FAN = mapOf("Silencio" to 1, "Auto" to 4, "Máx" to 5, "Personalizado" to 6)
    // Modos de rendimiento propios de AYN (performance_mode), con sus nombres de fábrica
    val PERF_NAMES = listOf("Standard", "Performance", "High Performance")
    private val PERF = mapOf("Standard" to 0, "Performance" to 1, "High Performance" to 2)
    /** Nombres viejos de IDS → nombres de AYN. */
    fun perfName(old: String): String = when (old) { "Ahorro" -> "Standard"; "Equilibrado" -> "Performance"; "Rendimiento", "Máximo" -> "High Performance"; else -> old }

    /** Momento del último cambio hecho desde IDS (para no pisarlo con una lectura vieja). */
    @Volatile var lastSet = 0L

    fun setFan(mode: String) {
        lastSet = System.currentTimeMillis()
        Store.update { it.copy(fan = mode) }
        if (mode == "Inteligente") { smartLevel = -1; smartTick(Store.tele.value.socC) }
        else { Store.fanNow.value = ""; FAN[mode]?.let { putSys("fan_mode", it.toString()) } }
    }

    // ---- Ventilador inteligente: sube solo cuando el chip se calienta ----
    // Umbrales según la consola (freno del chip, ~95 °C): Silencio bajo freno−35, Auto hasta freno−20, Máx sobre eso.
    // Sube al instante; baja solo si se enfrió 4 °C bajo el umbral durante 20 s (para que no "bombee").
    private val SMART = listOf("Silencio" to 1, "Auto" to 4, "Máx" to 5)
    private var smartLevel = -1
    private var coolSince = 0L

    fun smartTick(c: Float?) {
        if (Store.settings.value.fan != "Inteligente" || c == null || c <= 0f) return
        val th = com.nikalbazu.ids.ui.throttleC()
        val hi = th - 20f; val mid = th - 35f
        val want = when { c >= hi -> 2; c >= mid -> 1; else -> 0 }
        val now = System.currentTimeMillis()
        val next = when {
            smartLevel < 0 || want > smartLevel -> { coolSince = 0L; want }
            want < smartLevel -> {
                val limit = if (smartLevel == 2) hi - 4f else mid - 4f
                if (c > limit) { coolSince = 0L; smartLevel }
                else { if (coolSince == 0L) coolSince = now; if (now - coolSince >= 20_000) { coolSince = 0L; smartLevel - 1 } else smartLevel }
            }
            else -> { coolSince = 0L; smartLevel }
        }
        if (next != smartLevel) {
            val first = smartLevel < 0
            smartLevel = next
            putSys("fan_mode", SMART[next].second.toString())
            if (!first) Store.log("Chip a ${c.toInt()} °C → ventilador en ${SMART[next].first}", "Ventilador")
        }
        Store.fanNow.value = SMART[smartLevel].first
    }

    fun setPerf(mode: String) {
        lastSet = System.currentTimeMillis()
        Store.update { it.copy(perf = mode) }
        PERF[mode]?.let { putSys("performance_mode", it.toString()) } // al instante, sin la fila del ayudante
    }

    fun setHz(mode: String) {
        Store.update { it.copy(hz = mode) }
        val hz = if (mode.startsWith("60")) 60 else 120
        if (!PServer.oneway("settings put system peak_refresh_rate $hz.0;settings put system min_refresh_rate $hz.0")) Helper.send("hz $hz")
    }

    /** Lee los modos actuales que guarda el sistema de AYN. */
    fun readVendorModes() = runCatching {
        val r = ctx.contentResolver
        val fan = SysSettings.System.getString(r, "fan_mode")?.toIntOrNull()
        val perf = SysSettings.System.getString(r, "performance_mode")?.toIntOrNull()
        Store.update { s ->
            s.copy(
                fan = if (s.fan == "Inteligente") s.fan else FAN.entries.firstOrNull { it.value == fan }?.key ?: s.fan,
                perf = PERF_NAMES.getOrNull(perf ?: -1) ?: s.perf,
            )
        }
    }

    // ---- Brillo y volumen (0-100) ----
    fun topBrightness(): Int = runCatching {
        SysSettings.System.getInt(ctx.contentResolver, SysSettings.System.SCREEN_BRIGHTNESS) * 100 / 255
    }.getOrDefault(50)

    /**
     * Brillo de arriba, al instante por el servicio de la Thor. Apaga el brillo automático: con él prendido,
     * Android ignora el valor manual (igual que al mover la barra de brillo del sistema en modo manual).
     */
    fun setTopBrightness(pct: Int) {
        val v = (pct.coerceIn(1, 100) * 255) / 100
        if (!PServer.oneway("settings put system screen_brightness_mode 0;settings put system screen_brightness $v")) Helper.send("bright $v")
    }

    /** Brillo de la pantalla de abajo en % real (la app lo escala al máximo que acepta esa pantalla). */
    /** Brillo de la pantalla de abajo: igual que AYN, DisplayManager.setBrightness(pantalla de abajo, 0..1). */
    fun setBottomBrightness(pct: Int) {
        val p = pct.coerceIn(1, 100)
        bottomSet = p
        val id = bottomDisplayId()
        val f = String.format(java.util.Locale.US, "%.3f", p / 100f)
        val direct = if (id >= 0 && setBrightnessCode > 0) "service call display $setBrightnessCode i32 $id f $f >/dev/null;" else ""
        if (!PServer.oneway("${direct}settings put system dual_screen_brightness_level $p")) {
            if (direct.isNotEmpty()) Helper.send("dbright $setBrightnessCode $id $f")
            Helper.send("ayn dual_screen_brightness_level $p")
        }
    }
    private var bottomSet = -1
    val bottomPct: Int get() = if (bottomSet > 0) bottomSet else readBottomBrightness()
        ?: com.nikalbazu.ids.core.Ayn.values.value["dual_screen_brightness_level"]?.toIntOrNull() ?: 50

    /** Código interno de "setBrightness" en el servicio de pantallas (se lee una vez). */
    private val setBrightnessCode: Int by lazy {
        runCatching { Class.forName("android.hardware.display.IDisplayManager\$Stub").getDeclaredField("TRANSACTION_setBrightness").apply { isAccessible = true }.getInt(null) }
            .getOrDefault(-1)
    }

    /** La pantalla de abajo es la que no es la principal. */
    fun bottomDisplayId(): Int = runCatching {
        ctx.getSystemService(android.hardware.display.DisplayManager::class.java).displays
            .firstOrNull { it.displayId != android.view.Display.DEFAULT_DISPLAY }?.displayId ?: -1
    }.getOrDefault(-1)

    private fun readBottomBrightness(): Int? = runCatching {
        val id = bottomDisplayId()
        val d = ctx.getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(id) ?: return null
        val info = d.javaClass.getMethod("getBrightnessInfo").invoke(d) ?: return null
        val f = info.javaClass.getField("brightness").getFloat(info)
        (f * 100).toInt().coerceIn(1, 100)
    }.getOrNull()

    private fun bottomBacklight(): String? { val bl = Store.tele.value.backlights; return bl.getOrNull(1) ?: bl.firstOrNull() }

    // ---- Volumen ----
    // La Thor tiene DOS controles de volumen: el normal de Android (multimedia) y uno propio de AYN
    // ("secondary_screen_volume_level", 0–15; otro aparte cuando hay audífonos). Lo que se escucha depende de
    // AMBOS: con multimedia al 100 % y el de AYN bajo, casi no suena. Por eso la barra "Volumen" mueve los dos juntos
    // (igual que la barra dual de la app base) y muestra el más bajo de los dos, que es lo que de verdad se oye.
    private fun headphones(): Boolean = runCatching {
        ctx.getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
            it.type in setOf(android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET, android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, android.media.AudioDeviceInfo.TYPE_USB_HEADSET, 26 /* BLE_HEADSET */)
        }
    }.getOrDefault(false)

    private fun ampKey() = if (headphones()) "secondary_screen_volume_level_for_headphones" else "secondary_screen_volume_level"

    /** Volumen propio de AYN, 0–100. */
    fun ampVolume(): Int = runCatching {
        val r = ctx.contentResolver
        val lv = SysSettings.System.getString(r, ampKey())?.toFloatOrNull()
            ?: SysSettings.System.getString(r, "secondary_screen_volume_level")?.toFloatOrNull() ?: 15f
        (lv.coerceIn(0f, 15f) * 100 / 15).toInt()
    }.getOrDefault(100)

    private var lastAmp = -1
    fun setAmpVolume(pct: Int) {
        val lv = (pct.coerceIn(0, 100) * 15 + 50) / 100
        if (lv == lastAmp) return
        lastAmp = lv
        val cmd = "settings put system ${ampKey()} $lv"
        if (!PServer.oneway(cmd)) Helper.send("put system ${ampKey()} $lv")
    }

    /** Volumen de un canal de Android (multimedia, avisos, sistema), 0–100. */
    fun streamVolume(stream: Int): Int = runCatching {
        val am = ctx.getSystemService(AudioManager::class.java)
        val max = am.getStreamMaxVolume(stream).coerceAtLeast(1)
        am.getStreamVolume(stream) * 100 / max
    }.getOrDefault(50)

    fun setStreamVolume(pct: Int, stream: Int) = runCatching {
        val am = ctx.getSystemService(AudioManager::class.java)
        val max = am.getStreamMaxVolume(stream)
        am.setStreamVolume(stream, (pct.coerceIn(0, 100) * max + 50) / 100, 0)
    }

    /** Volumen general (lo que se oye): el menor entre multimedia y el de AYN. */
    fun volume(): Int = minOf(streamVolume(AudioManager.STREAM_MUSIC), ampVolume())

    /** Sube o baja multimedia y el de AYN juntos. */
    fun setVolume(pct: Int) {
        setStreamVolume(pct, AudioManager.STREAM_MUSIC)
        setAmpVolume(pct)
    }

    // ---- Modos de pantalla ----
    fun setScreens(mode: String) {
        Store.update { it.copy(mode = mode) }
        val bl = Store.tele.value.backlights
        val top = bl.getOrNull(0); val bottom = bl.getOrNull(1)
        when (mode) {
            "Dos" -> { setBottomBrightness(bottomPct.coerceAtLeast(20)) }
            "Arriba" -> bottom?.let { Helper.send("blight $it 0") }
            "Abajo" -> top?.let { Helper.send("blight $it 0") }
        }
    }

    // ---- Botones de AYN aprendidos ----
    val STOCK_BUTTONS = listOf("Auto lock", "Estilo de control", "Vibración",
        "Botón extra 1", "Botón extra 2", "Botón extra 3")

    private fun readSetting(full: String): String? = runCatching {
        val ns = full.substringBefore(':'); val key = full.substringAfter(':')
        val r = ctx.contentResolver
        when (ns) {
            "system" -> SysSettings.System.getString(r, key)
            "global" -> SysSettings.Global.getString(r, key)
            else -> SysSettings.Secure.getString(r, key)
        }
    }.getOrNull()

    fun learnedOn(name: String): Boolean {
        val l = com.nikalbazu.ids.core.Community.all()[name] ?: return false
        return l.on.isNotEmpty() && l.on.all { (k, v) -> readSetting(k) == v }
    }

    private fun applyLearned(name: String, turnOn: Boolean) {
        val l = com.nikalbazu.ids.core.Community.all()[name] ?: return
        val target = if (turnOn) l.on else l.off
        Helper.send(*target.map { (k, v) -> "put ${k.substringBefore(':')} ${k.substringAfter(':')} $v" }.toTypedArray())
    }

    /** Diferencia entre las dos fotos de ajustes: lo que cambió al tocar el botón en el panel de AYN. */
    fun finishLearning(name: String): Int {
        val before = Helper.readSnap(1); val after = Helper.readSnap(2)
        val noisy = Regex("brightness|volume|time|timestamp|last_|_count|boot|uptime|alarm|screen_off", RegexOption.IGNORE_CASE)
        val changed = after.filter { (k, v) -> before[k] != v && !noisy.containsMatchIn(k) && v.isNotBlank() && !v.contains(' ') }
        if (changed.isNotEmpty()) {
            val off = changed.mapValues { (k, _) -> before[k] ?: "0" }
            // Si al tocarlo el botón se APAGÓ, la foto de "después" es el estado apagado: se dan vuelta.
            fun offness(m: Map<String, String>) = m.values.count { it == "0" || it.equals("false", true) || it.equals("off", true) }
            val inverted = offness(changed) > offness(off)
            val l = if (inverted) com.nikalbazu.ids.core.Learned(off, changed) else com.nikalbazu.ids.core.Learned(changed, off)
            Store.update { it.copy(learned = it.learned + (name to l)) }
            Store.log("Aprendido: $name (${changed.keys.joinToString { it.substringAfter(':') }})", "AYN")
        }
        return changed.size
    }

    fun forget(name: String) = Store.update { it.copy(learned = it.learned - name) }

    /** Por si un botón aprendido quedó al revés (dice encendido cuando está apagado). */
    fun invert(name: String) = Store.update { s ->
        val l = s.learned[name] ?: com.nikalbazu.ids.core.Community.all()[name] ?: return@update s
        s.copy(learned = s.learned + (name to com.nikalbazu.ids.core.Learned(l.off, l.on)))
    }.also { refreshStates() }

    // ---- Estado de los botones: se lee en segundo plano (nunca en la pantalla), así no hay tirones ----
    val states = kotlinx.coroutines.flow.MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val pending = java.util.concurrent.ConcurrentHashMap<String, Pair<Boolean, Long>>()
    private val stateIo = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "ids-states").apply { isDaemon = true } }
    private val WATCH by lazy { listOf("Wi‑Fi", "Bluetooth", "No molestar", "Ahorro de batería") + AYN_DIRECT.keys }

    fun refreshStates() = stateIo.execute {
        val now = System.currentTimeMillis()
        val names = (WATCH + STOCK_BUTTONS + com.nikalbazu.ids.core.Community.all().keys).distinct()
        states.value = names.associateWith { n ->
            val p = pending[n]
            if (p != null && now < p.second) p.first else { pending.remove(n); isOn(n) }
        }
    }

    // ---- Accesos rápidos ----
    /** Botones que son ajustes directos de AYN: nombre → (ajuste, valor encendido, valor apagado). */
    val AYN_DIRECT = mapOf(
        "Direct power supply" to Triple("is_charging_separation", "1", "0"),
        "Force landscape" to Triple("force_landscape", "1", "0"),
        "Luz ambiental" to Triple("joystick_light_enabled", "1,1", "0,0"),
        "Mantener pantalla" to Triple("keep_screen_on", "1", "0"),
        "Ratón virtual" to Triple("global_gamepad_to_mouse_mode", "1", "0"),
        "Mapeo de teclas" to Triple("key_adapter_enable", "1", "0"),
        "Bloqueo Home" to Triple("prevent_press_home_accidentally", "1", "0"),
        "Vibración" to Triple("vibrate_on", "1", "0"),
    )
    /** Ajustes de AYN que vienen encendidos de fábrica (si nunca se tocaron, no existen en el sistema). */
    private val DEFAULT_ON = setOf("prevent_press_home_accidentally", "vibrate_on")

    /** Escribe un ajuste de AYN al instante (servicio de la Thor); si no está, por el ayudante. */
    fun putSys(key: String, value: String) {
        val pre = if (key == "force_landscape" && value == "0") "wm set-ignore-orientation-request false;" else ""
        if (!PServer.oneway("${pre}settings put system $key '$value'")) Helper.send("put system $key $value")
    }

    // ---- Ahorro de batería (el de Android) ----
    fun saverOn(): Boolean = runCatching { ctx.getSystemService(android.os.PowerManager::class.java).isPowerSaveMode }.getOrDefault(false)
    fun setSaver(on: Boolean) {
        val v = if (on) 1 else 0
        if (!PServer.oneway("cmd power set-mode $v")) Helper.send("saver ${if (on) "on" else "off"}")
    }

    // ---- Límite de carga ----
    /** "off", "80" (el de fábrica de AYN) o un % propio que IDS cumple con la carga directa. */
    fun chargeLimitMode(): String {
        val s = Store.settings.value.chargeLimit
        if (s == "off" && com.nikalbazu.ids.core.Ayn.values.value["percent_80_charge_limit"] == "1") return "80"
        return s
    }

    fun setChargeLimit(mode: String) {
        Store.update { it.copy(chargeLimit = mode) }
        putSys("percent_80_charge_limit", if (mode == "80") "1" else "0")
        if (mode == "off" || mode == "80") releaseLimitDps()
        else chargeTick(Store.tele.value.batteryPct, Store.tele.value.plugged)
    }

    private fun releaseLimitDps() {
        if (Store.settings.value.limitOwns) {
            putSys("is_charging_separation", "0")
            Store.update { it.copy(limitOwns = false) }
        }
    }

    /** Límite propio: al llegar al %, la consola sigue enchufada pero deja de cargar la batería (carga directa). */
    fun chargeTick(pct: Int, plugged: Boolean) {
        val st = Store.settings.value
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        // Carga nocturna: de 23:00 a 7:00 se queda en 80 % (solo si no hay otro límite elegido)
        val night = "night" in st.battery && st.chargeLimit == "off" && chargeLimitMode() == "off" && (hour >= 23 || hour < 7)
        val target = st.chargeLimit.toIntOrNull() ?: (if (night) 80 else null)
        if (target == null) { if (st.limitOwns) releaseLimitDps(); return }
        val owns = Store.settings.value.limitOwns
        val dpsOn = com.nikalbazu.ids.core.Ayn.values.value["is_charging_separation"] == "1"
        when {
            plugged && pct >= target && !dpsOn && !owns -> {
                putSys("is_charging_separation", "1")
                Store.update { it.copy(limitOwns = true) }
                Store.log("Batería al $pct % → deja de cargar (límite $target %${if (night) ", carga nocturna" else ""})", "Carga")
            }
            owns && (!plugged || pct <= target - 3) -> releaseLimitDps()
        }
    }

    // ---- Potencia de carga de AYN (5V 2A / 9V 2A) ----
    // Se guarda en charging_limit_power_limit. Qué número corresponde a cada opción se APRENDE de la consola:
    // el usuario la elige una vez en el menú de carga de AYN y IDS anota el valor (así no se adivina).
    val POWER = listOf("Sin límite", "9V 2A", "5V 2A")
    val learningPower = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    private var powerBaseline: String? = null

    fun powerMode(): String? {
        val v = com.nikalbazu.ids.core.Ayn.values.value["charging_limit_power_limit"] ?: "0"
        return Store.settings.value.powerVals.entries.firstOrNull { it.value == v }?.key
    }

    fun setPower(opt: String) {
        val v = Store.settings.value.powerVals[opt]
        if (v != null) { putSys("charging_limit_power_limit", v); return }
        powerBaseline = com.nikalbazu.ids.core.Ayn.values.value["charging_limit_power_limit"] ?: "0"
        learningPower.value = opt
    }

    fun cancelLearnPower() { learningPower.value = null }

    private fun checkPowerLearning(a: Map<String, String>) {
        val opt = learningPower.value ?: return
        val v = a["charging_limit_power_limit"] ?: return
        if (v == powerBaseline) return
        Store.update { it.copy(powerVals = it.powerVals.filterValues { x -> x != v } + (opt to v)) }
        learningPower.value = null
        Store.toast("Aprendido: $opt")
        Store.log("Potencia de carga «$opt» = $v", "Carga")
    }

    // ---- Gatillos y vibración (ajustes reales de AYN) ----
    val TRIG = listOf("Analógico", "Digital", "Ambos")
    fun trigger(): String = com.nikalbazu.ids.core.Ayn.values.value["trigger_input_mode"]?.toIntOrNull()?.let { TRIG.getOrNull(it) } ?: Store.settings.value.trig
    fun setTrigger(mode: String) {
        Store.update { it.copy(trig = mode) }
        putSys("trigger_input_mode", TRIG.indexOf(mode).coerceAtLeast(0).toString())
    }
    fun vibStrength(): Int = com.nikalbazu.ids.core.Ayn.values.value["vibrate_strength_value"]?.toFloatOrNull()
        ?.let { (it * 100).toInt().coerceIn(0, 100) } ?: Store.settings.value.vib
    fun setVibStrength(pct: Int) {
        Store.update { it.copy(vib = pct) }
        putSys("vibrate_strength_value", String.format(java.util.Locale.US, "%.2f", pct.coerceIn(0, 100) / 100f))
    }

    fun isOn(name: String): Boolean = runCatching {
        AYN_DIRECT[name]?.let { (k, on, _) -> return com.nikalbazu.ids.core.Ayn.values.value[k]?.let { it == on || (k == "joystick_light_enabled" && it.contains('1')) } ?: (k in DEFAULT_ON) }
        if (name == "Ahorro de batería") return saverOn()
        if (name in com.nikalbazu.ids.core.Community.all()) return learnedOn(name)
        when (name) {
            "Wi‑Fi" -> ctx.getSystemService(WifiManager::class.java).isWifiEnabled
            "Bluetooth" -> ctx.getSystemService(BluetoothManager::class.java).adapter?.isEnabled == true
            "No molestar" -> ctx.getSystemService(NotificationManager::class.java).currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
            else -> name in Store.settings.value.toggles
        }
    }.getOrDefault(false)

    fun toggle(name: String) {
        val on = !(states.value[name] ?: isOn(name))
        // Se muestra el cambio al instante; la lectura real lo confirma a los 4 s
        pending[name] = on to System.currentTimeMillis() + 4000
        states.value = states.value + (name to on)
        AYN_DIRECT[name]?.let { (k, onV, offV) ->
            if (k == "joystick_light_enabled") {
                // Primero se guarda el efecto y DESPUÉS se aplica: antes se aplicaba con el efecto viejo
                // ("Apagadas") y la luz nunca volvía a encender desde este botón.
                Store.update { it.copy(effect = if (on) (if (it.effect == "Apagadas") "Fijo" else it.effect) else "Apagadas") }
                applyLeds() // al apagar manda "lights 0", que además detiene respirar/arcoíris
            } else {
                putSys(k, if (on) onV else offV)
                if (k == "is_charging_separation" && Store.settings.value.limitOwns) Store.update { it.copy(limitOwns = false) }
            }
            return
        }
        if (name in com.nikalbazu.ids.core.Community.all()) { applyLearned(name, on); return }
        if (name in STOCK_BUTTONS) { Store.toast("Enséñale este botón: pantalla de arriba › Aprender botones de AYN"); return }
        when (name) {
            "Ahorro de batería" -> { setSaver(on); return }
            "Wi‑Fi" -> Helper.send("wifi " + if (on) "on" else "off")
            "Bluetooth" -> Helper.send("bt " + if (on) "on" else "off")
            "No molestar" -> Helper.send("dnd " + if (on) "on" else "off")
            "Captura" -> { screenshot(); return }
            "Clean memory" -> { cleanMemory(); return }
            else -> Store.toast("Guardado · se conectará a la consola en una próxima versión")
        }
        Store.update { s -> s.copy(toggles = if (on) s.toggles + name else s.toggles - name) }
    }

    fun screenshot() { Helper.send("shot"); Store.toast("Captura guardada en Imágenes › IDS") }
    fun closeGame() { Store.foreground.value?.let { Helper.send("kill $it"); Store.toast("Juego cerrado") } }
    fun freeRam() = cleanMemory()

    /** Clean memory: cierra apps de fondo y avisa cuánta memoria quedó libre. */
    val cleaned = kotlinx.coroutines.flow.MutableStateFlow("")
    fun cleanMemory() {
        val am = ctx.getSystemService(android.app.ActivityManager::class.java)
        fun free(): Long = android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.availMem
        val before = free()
        Helper.send("killbg")
        Thread {
            Thread.sleep(1800)
            val after = free()
            val gb = after / 1_073_741_824f
            val gained = ((after - before).coerceAtLeast(0)) / 1_048_576
            cleaned.value = String.format(java.util.Locale("es"), "Listo · %.1f GB libres", gb)
            Store.toast(if (gained > 0) "Memoria liberada: $gained MB" else "Memoria ya estaba limpia")
            Thread.sleep(6000); cleaned.value = ""
        }.start()
    }

    // ---- ClusterTune ----
    fun applyCaps(name: String, custom: Map<String, Int>? = null) {
        val caps = custom ?: Freq.PROFILES[name] ?: return
        Store.update { it.copy(ct = name, caps = caps) }
        if (ctLinked(Store.settings.value)) return
        if (name == "Stock") {
            Helper.send("capreset 0", "capreset 3", "capreset 7", "gpucap ${Freq.STOCK["gpu"]}")
        } else {
            Helper.send("cap 0 ${caps["s"]}", "cap 3 ${caps["g"]}", "cap 7 ${caps["p"]}", "gpucap ${caps["gpu"]}")
        }
    }

    /** ClusterTune manda si está instalado (salvo que el usuario elija "Esta app"). */
    fun ctLinked(s: com.nikalbazu.ids.core.Settings): Boolean =
        s.ctOwner == "ClusterTune" || (s.ctOwner == "Auto" && com.nikalbazu.ids.core.ClusterTune.state.value.installed)

    /** Abre las ventanitas propias de ClusterTune (elegir perfil / ajuste rápido con Auto Tune). */
    fun clusterTune(what: String) {
        if (!com.nikalbazu.ids.core.ClusterTune.state.value.installed) { Store.toast("ClusterTune no está instalado"); return }
        Helper.send("ctopen $what")
    }

    fun openClusterTune() = runCatching {
        ctx.packageManager.getLaunchIntentForPackage("com.aure.clustertune")?.let {
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(it, ActivityOptions.makeBasic().setLaunchDisplayId(0).toBundle())
        } ?: Store.toast("ClusterTune no está instalado")
    }

    // ---- Perfil por juego ----
    fun applyGameProfile(pkg: String, p: GameProfile) {
        setHz(p.hz); setPerf(p.perf); setFan(p.fan)
        if (p.ct != "Ninguno") applyCaps(p.ct)
        Store.log("Abriste ${label(pkg)} → perfil propio", "Por juego")
    }

    private val labels = java.util.concurrent.ConcurrentHashMap<String, String>()
    fun label(pkg: String): String = labels.getOrPut(pkg) {
        runCatching {
            val pm = ctx.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)
    }

    // ---- Luces de los sticks ----
    private fun rgb(c: Long) = Triple(((c shr 16) and 0xFF).toInt(), ((c shr 8) and 0xFF).toInt(), (c and 0xFF).toInt())

    /** Aplica color, brillo y efecto a los anillos de los sticks. */
    private fun hex6(c: Long) = String.format("%06X", c and 0xFFFFFF)

    private var ledsTookOver = false

    /** Si el usuario cambia las luces desde la barra o el panel de AYN, IDS lo adopta en vez de pisarlo. */
    fun onAynChanged(a: Map<String, String>) {
        checkPowerLearning(a)
        if (!Leds.available || Leds.wroteAt == 0L) return
        if (System.currentTimeMillis() - Leds.wroteAt < 2500) return
        if (Leds.isOurs(a["joystick_led_light_picker_color"], a["joystick_light_enabled"])) return
        syncLedsFromSystem(force = true)
        applyLeds(force = true)
    }

    /** Luces de los sticks: se aplican con los mismos ajustes que usa AYN (también los ve la barra de notificaciones). */
    fun applyLeds(force: Boolean = false) {
        val s = Store.settings.value
        val br = s.ledBright.coerceIn(1, 100)
        if (Leds.available) {
            val cl = (s.ledL and 0xFFFFFF).toInt(); val cr = ((if (s.ledSame) s.ledL else s.ledR) and 0xFFFFFF).toInt()
            Leds.set(force = force || !ledsTookOver, t = when (s.effect) {
                "Apagadas" -> Leds.Target(false, cl, cr, br)
                "Respirar" -> Leds.Target(true, cl, cl, br, Leds.RESPIRAR)
                "Arcoíris" -> Leds.Target(true, cl, cl, br, Leds.ARCOIRIS)
                "Según batería" -> {
                    val p = Store.tele.value.batteryPct.coerceIn(0, 100)
                    val c = ((255 - p * 255 / 100) shl 16) or ((p * 255 / 100) shl 8) or 0x28
                    Leds.Target(true, c, c, br)
                }
                "Según temperatura" -> {
                    // En pasos de 2 °C: así no se reescribe el color por cada décima que cambia el sensor
                    val tc = ((Store.tele.value.socC ?: 40f) / 2f).toInt() * 2f
                    val k = ((tc.coerceIn(30f, 85f) - 30f) / 55f * 255).toInt()
                    val c = (k shl 16) or ((200 - k * 200 / 255) shl 8) or (255 - k)
                    Leds.Target(true, c, c, br)
                }
                else -> Leds.Target(true, cl, cr, br)
            })
            ledsTookOver = true
            return
        }
        // Sin el servicio de la Thor (consolas con root): por el ayudante, como antes
        val l = hex6(s.ledL); val r = hex6(if (s.ledSame) s.ledL else s.ledR)
        when (s.effect) {
            "Apagadas" -> Helper.send("lights 0 000000 000000 0")
            "Respirar" -> Helper.send(Leds.animation(Leds.Target(true, (s.ledL and 0xFFFFFF).toInt(), (s.ledL and 0xFFFFFF).toInt(), br, Leds.RESPIRAR)))
            "Arcoíris" -> Helper.send(Leds.animation(Leds.Target(true, 0, 0, br, Leds.ARCOIRIS)))
            "Según batería" -> {
                val p = Store.tele.value.batteryPct.coerceIn(0, 100)
                val c = String.format("%02X%02X28", 255 - p * 255 / 100, p * 255 / 100)
                Helper.send("lights 1 $c $c $br")
            }
            "Según temperatura" -> {
                val k = (((Store.tele.value.socC ?: 40f).coerceIn(30f, 85f) - 30f) / 55f * 255).toInt()
                val c = String.format("%02X%02X%02X", k, 200 - k * 200 / 255, 255 - k)
                Helper.send("lights 1 $c $c $br")
            }
            else -> Helper.send("lights 1 $l $r $br")
        }
    }

    /** Lee lo que tiene AYN guardado (color, brillo, encendido) para que IDS parta igual que la consola. */
    fun syncLedsFromSystem(force: Boolean = false) {
        val a = com.nikalbazu.ids.core.Ayn.values.value
        // Con respirar/arcoíris el color guardado en el sistema es un paso de la animación, no el elegido.
        if (!force && Store.settings.value.effect in setOf("Respirar", "Arcoíris")) return
        val cols = a["joystick_led_light_picker_color"]?.split(',')?.mapNotNull { c ->
            c.trim().removePrefix("#").takeLast(6).toLongOrNull(16)?.let { 0xFF000000 or it }
        } ?: return
        if (cols.isEmpty()) return
        val br = a["led_light_brightness_percent"]?.toFloatOrNull()?.let { (it * 100).toInt().coerceIn(1, 100) }
        val off = a["joystick_light_enabled"]?.split(',')?.all { it.trim() == "0" } == true
        Store.update { st ->
            st.copy(ledL = cols[0], ledR = cols.getOrElse(1) { cols[0] }, ledSame = cols.getOrElse(1) { cols[0] } == cols[0],
                ledBright = br ?: st.ledBright, effect = if (off) "Apagadas" else if (st.effect == "Apagadas") "Fijo" else st.effect)
        }
    }

    fun launch(pkg: String, displayId: Int) {
        try {
            val i = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
            ctx.startActivity(i, ActivityOptions.makeBasic().setLaunchDisplayId(displayId).toBundle())
        } catch (e: Throwable) {
            ErrorReporter.report("Device.launch", e)
            Store.toast("No se pudo abrir la app")
        }
    }
}
