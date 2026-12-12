package com.nikalbazu.ids.panel

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.os.BatteryManager
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings as SysSettings
import com.nikalbazu.ids.MainActivity
import com.nikalbazu.ids.R
import com.nikalbazu.ids.core.ErrorReporter
import com.nikalbazu.ids.core.Store
import com.nikalbazu.ids.core.safeComp
import com.nikalbazu.ids.core.safeStock
import com.nikalbazu.ids.priv.Device
import com.nikalbazu.ids.priv.Helper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Servicio que mantiene el panel, escucha el botón AYN y lee los datos de la consola. */
class PanelService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var host: OverlayHost? = null
    private var lastKeyStamp: String? = null
    private var lastFg: String? = null
    private var beforeSleepCt: String? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_SCREEN_ON) {
                Helper.ensureRunning()
                val st = Store.settings.value
                if (st.stockMode == "block") Helper.send("hide on", "blockperm")
                else if (st.stockMode == "hide") Helper.send("hide on")
                if (Store.panelVisible.value) {
                    scope.launch { delay(300); show() }
                }
            }
            // Con la pantalla apagada no tiene sentido animar las luces: se pausa y se retoma al despertar
            if (i.action == Intent.ACTION_SCREEN_OFF) {
                Store.screenOn.value = false
                Helper.send("screen off") // el ayudante pasa a reposo: sin telemetría y revisando 1 vez por segundo
                com.nikalbazu.ids.priv.Leds.pause()
            }
            if (i.action == Intent.ACTION_SCREEN_ON) {
                Store.screenOn.value = true
                Helper.send("screen on")
                Device.applyLeds(force = true)
            }
            if ("sleep" !in Store.settings.value.automation) return
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    beforeSleepCt = Store.settings.value.ct
                    Device.applyCaps("Batería"); Store.log("Pantalla apagada → perfil Batería", "Dormir")
                }
                Intent.ACTION_SCREEN_ON -> beforeSleepCt?.let { Device.applyCaps(it); beforeSleepCt = null }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        startForeground(1, notification())
        host = OverlayHost(this)
        Helper.onLaunch = {
            // Un ayudante nuevo no sabe qué efecto de luces ni qué juego había
            Device.applyLeds(force = true)
            Store.foreground.value?.let { Helper.send("fg $it") }
        }
        Helper.ensureRunning()
        com.nikalbazu.ids.core.Ayn.start(this)
        Device.readVendorModes()
        registerReceiver(screenReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON)
        })
        // Limpia paquetes y componentes para nunca tocar lanzadores, teclado ni luces/ventilador de AYN
        Store.update {
            it.copy(
                stockPackages = it.stockPackages.filter { p -> safeStock(p) },
                stockComponents = it.stockComponents.filter { c -> safeComp(c) },
            )
        }
        syncStockLists()
        if (Store.needsThaw) {
            Store.needsThaw = false
            Helper.send("thaw", "restoreall")
        }
        Store.settings.value.aynKey.takeIf { it.isNotBlank() }?.let { Helper.send("aynkey $it") }
        applyStockMode(Store.settings.value.stockMode)
        com.nikalbazu.ids.core.Updater.check(this)
        lastKeyStamp = Helper.lastKey()?.stamp
        Device.applyLeds()
        Helper.send("diag")
        loops()
    }

    private fun syncStockLists() {
        Helper.send("stockclear", "compclear")
        Store.settings.value.stockPackages.forEach { Helper.send("stockadd $it") }
        Store.settings.value.stockComponents.forEach { Helper.send("compadd $it") }
    }

    fun applyStockMode(mode: String) {
        when (mode) {
            "block" -> Helper.send("thaw", "hide on", "blockperm")
            "hide" -> Helper.send("thaw", "unblockperm", "hide on")
            else -> Helper.send("thaw", "unblockperm", "hide off")
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> toggle()
            ACTION_SHOW -> show()
            ACTION_HIDE -> host?.hide()
            ACTION_BOOT -> {
                if (Store.settings.value.openOnBoot && SysSettings.canDrawOverlays(this)) {
                    scope.launch { delay(900); show() }
                }
            }
            ACTION_APPLY_STOCK -> {
                syncStockLists()
                applyStockMode(Store.settings.value.stockMode)
            }
        }
        return START_STICKY
    }

    /** Al cerrar IDS desde recientes el servicio sigue vivo; si el sistema lo mata, se vuelve a levantar. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        runCatching { startForegroundService(Intent(this, PanelService::class.java)) }
    }

    private fun show() {
        if (!SysSettings.canDrawOverlays(this)) { Store.toast("Falta el permiso para mostrarse sobre otras apps"); return }
        runCatching { host?.show() }.onFailure { ErrorReporter.report("PanelService.show", it) }
        scope.launch(Dispatchers.IO) { runCatching { refreshTelemetry() } }
    }

    private fun toggle() {
        if (!SysSettings.canDrawOverlays(this)) return
        runCatching { host?.toggle() }.onFailure { ErrorReporter.report("PanelService.toggle", it) }
    }

    fun setFocusable(f: Boolean) = host?.setFocusable(f)
    fun bottomDisplayId(): Int = host?.displayId ?: -1

    private fun loops() {
        // Cualquier cambio de AYN (barra, panel de AYN) se refleja al instante en los botones
        scope.launch { com.nikalbazu.ids.core.Ayn.values.collect { Device.refreshStates(); Device.onAynChanged(it) } }
        // Botón AYN: el ayudante ya distingue toque (abre/cierra IDS) de mantener (apaga la pantalla de abajo).
        scope.launch {
            while (isActive) {
                val k = withContext(Dispatchers.IO) { Helper.lastKey() }
                if (k != null && k.stamp != lastKeyStamp) {
                    lastKeyStamp = k.stamp
                    val aynKey = Store.settings.value.aynKey
                    if (Store.learningKey.value) {
                        Store.update { it.copy(aynKey = k.code) }
                        Helper.send("aynkey ${k.code}")
                        Store.learningKey.value = false
                        Store.toast("Botón guardado: ${k.code}")
                    } else if (Store.learningSetting.value != null) {
                        // Aprendiendo un botón: el botón AYN abre el panel de fábrica, IDS no se mete
                    } else if (k.code == aynKey && aynKey.isNotBlank()) {
                        when (k.kind) {
                            "hold" -> holdAyn()
                            "tap" -> tapAyn()
                            // Ayudante de una versión anterior (solo avisaba al presionar): se trata como toque
                            else -> { tapAyn(); if (Store.settings.value.stockMode != "off") Helper.send("hidestock") }
                        }
                    }
                }
                // Con la consola en reposo nadie aprieta el botón AYN tan seguido: se revisa mucho menos
                delay(if (Store.screenOn.value) 60 else 600)
            }
        }
        // Datos en vivo: 1 s con panel abierto, 3 s con panel cerrado para ahorrar CPU y batería mientras juegas
        scope.launch {
            while (isActive) {
                if (!Store.screenOn.value) { delay(1000); continue } // consola en reposo: no se mide nada
                val open = Store.panelVisible.value
                runCatching { withContext(Dispatchers.IO) { refreshTelemetry() } }
                    .onFailure { ErrorReporter.report("telemetría", it) }
                tickTimer()
                Device.smartTick(Store.tele.value.socC)
                if (ledTick % 600 == 5) com.nikalbazu.ids.core.Updater.check(this@PanelService)
                if (!open && ledTick % 5 == 0) com.nikalbazu.ids.core.Updater.installIfReady()
                if (open && ledTick % 2 == 0) Device.refreshStates()
                ledTick++
                val fx = Store.settings.value.effect
                if ((fx == "Según temperatura" && ledTick % 5 == 0) || (fx == "Según batería" && ledTick % 60 == 0)) Device.applyLeds()
                delay(if (open) 1000L else 4000L)
            }
        }
        // App en primer plano → perfil por juego
        scope.launch {
            while (isActive) {
                if (!Store.screenOn.value) { delay(2000); continue }
                val fg = withContext(Dispatchers.IO) { Apps.foreground(this@PanelService) }
                if (fg != null && fg != lastFg && fg != packageName) {
                    lastFg = fg
                    Store.foreground.value = fg
                    Helper.send("fg $fg") // el ayudante mide los FPS de ESTA app
                    Store.settings.value.games[fg]?.let { Device.applyGameProfile(fg, it) }
                }
                delay(3000)
            }
        }
    }

    /** Toque del botón AYN: abre o cierra IDS (con la pantalla de abajo "apagada" no hace nada, como en AYN). */
    private fun tapAyn() {
        if (Store.bottomOff.value) return
        if (Store.detectingStock.value) detectStock() else toggle()
    }

    /** La consola apagó la pantalla de abajo por su cuenta: el próximo "mantener" la enciende ella misma. */
    private var aynTurnedOff = false

    /**
     * Mantener el botón AYN: apaga o enciende la pantalla de abajo.
     * Si la consola la apaga de verdad, IDS no hace nada más. Si no, IDS la deja en negro puro (en OLED eso es
     * pantalla apagada) e ignora los toques, hasta que vuelvas a mantener el botón.
     */
    private fun holdAyn() {
        if (Store.bottomOff.value) { host?.blackout(false); return }
        if (aynTurnedOff) { aynTurnedOff = false; return }
        host?.hide()
        scope.launch {
            delay(700)
            val off = runCatching {
                getSystemService(android.hardware.display.DisplayManager::class.java)
                    .getDisplay(host?.displayId ?: Device.bottomDisplayId())?.state == android.view.Display.STATE_OFF
            }.getOrDefault(false)
            if (off) aynTurnedOff = true else host?.blackout(true)
        }
    }

    private var lastBaseline = 0L

    /** Detecta exactamente qué paquete o componente apareció en la pantalla de abajo al presionar el botón AYN. */
    private fun detectStock() {
        scope.launch {
            delay(650)
            Helper.send("probe 2")
            var waited = 0
            while (Helper.probeAge(2) > 2500 && waited < 4000) { delay(200); waited += 200 }
            val before = withContext(Dispatchers.IO) { Helper.readProbeDetailed(1) }
            val beforeKeys = before.map { Triple(it.display, it.pkg, it.comp) }.toSet()
            val after = withContext(Dispatchers.IO) { Helper.readProbeDetailed(2) }
            val keywords = Regex("odin|ayn|tcc|dualscreen|dual|controlcenter|assistant", RegexOption.IGNORE_CASE)

            val appeared = after.filter { e ->
                e.display != "proc" && e.display != "0" && e.pkg != packageName &&
                    (Triple(e.display, e.pkg, e.comp) !in beforeKeys || keywords.containsMatchIn(e.pkg) || keywords.containsMatchIn(e.comp))
            }
            Store.lastProbeInfo.value = appeared.joinToString("\n") { "d${it.display}: ${it.pkg} (${it.comp} · ${it.type})" }

            val freshPkgs = appeared.map { it.pkg }.distinct()
                .filter { safeStock(it) && it !in Store.settings.value.stockPackages && Regex("^[a-zA-Z0-9._]+$").matches(it) }

            val freshComps = appeared.map { it.comp }.distinct()
                .filter { safeComp(it) && it !in Store.settings.value.stockComponents }

            if (freshPkgs.isNotEmpty() || freshComps.isNotEmpty()) {
                Store.update {
                    it.copy(
                        stockPackages = (it.stockPackages + freshPkgs).distinct(),
                        stockComponents = (it.stockComponents + freshComps).distinct(),
                    )
                }
                freshPkgs.forEach { Helper.send("stockadd $it") }
                freshComps.forEach { Helper.send("compadd $it") }
                applyStockMode(Store.settings.value.stockMode)
                val summary = (freshPkgs + freshComps).joinToString()
                Store.log("Panel de AYN detectado: $summary", "AYN")
                Store.toast("Panel detectado: $summary")
            } else {
                Store.toast("No apareció un panel nuevo. Si estaba bloqueado, prueba primero en modo Normal.")
            }
            Store.detectingStock.value = false
            Helper.send("probe 1")
        }
    }

    private fun refreshTelemetry() {
        val st0 = Store.settings.value
        if (Store.detectingStock.value && System.currentTimeMillis() - lastBaseline > 5_000) {
            lastBaseline = System.currentTimeMillis(); Helper.send("probe 1")
        }
        Helper.ensureRunning()
        val m = Helper.readTelemetry()
        val bm = getSystemService(BatteryManager::class.java)
        val sticky = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val tempTenths = sticky?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val mv = sticky?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val status = sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val plugged = (sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val ua = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val uah = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        val amps = if (abs(ua) > 20000) abs(ua) / 1_000_000f else abs(ua) / 1000f
        val watts = if (mv > 0 && amps > 0f) amps * mv / 1000f else null
        val ampHours = if (uah > 0) uah / 1_000_000f else null
        val minutes = if (!charging && ampHours != null && amps > 0.05f) (ampHours / amps * 60).toInt() else null

        val mi = ActivityManager.MemoryInfo()
        getSystemService(ActivityManager::class.java).getMemoryInfo(mi)
        val gb = 1024f * 1024f * 1024f

        fun i(k: String) = m[k]?.toIntOrNull()
        fun l(k: String) = m[k]?.toLongOrNull()
        fun fl(k: String) = m[k]?.toFloatOrNull()
        // Chip: el núcleo más caliente según el sistema térmico de la Thor (si no está, el promedio de sensores de antes)
        fun c(k: String) = fl(k)?.takeIf { it in 1f..150f }
        val soc = c("th_cpu") ?: i("soc")?.takeIf { it > 0 }?.let { if (it > 1000) it / 1000f else it.toFloat() }
        val fpsRaw = fl("fps")?.takeIf { it in 1f..240f }
        if (fpsRaw != null) lastFpsAt = System.currentTimeMillis()
        val prev = Store.tele.value
        val nextHist = if (fpsRaw != null) (prev.fpsHistory + fpsRaw).takeLast(24) else prev.fpsHistory
        Store.tele.value = prev.copy(
            // Sin lectura nueva en 3 s (juego cerrado, en pausa): se muestra "—" en vez del último número
            fps = fpsRaw ?: prev.fps.takeIf { System.currentTimeMillis() - lastFpsAt < 3000 },
            fpsHistory = nextHist,
            socC = soc ?: prev.socC,
            batteryC = tempTenths / 10f,
            batteryPct = pct,
            charging = charging,
            plugged = plugged,
            watts = watts,
            batV = if (mv > 0) mv / 1000f else prev.batV,
            batA = amps,
            usbV = l("usbv")?.takeIf { it > 0 }?.let { if (it > 100_000) it / 1_000_000f else if (it > 1000) it / 1000f else it.toFloat() }?.takeIf { it in 0.5f..25f },
            usbA = l("usbi")?.let { kotlin.math.abs(it) }?.takeIf { it > 0 }?.let { if (it > 20_000) it / 1_000_000f else it / 1000f }?.takeIf { it < 10f },
            minutesLeft = minutes,
            cpuCur = listOf("0", "3", "7").mapNotNull { p -> i("cur$p")?.let { p to it } }.toMap(),
            cpuMax = listOf("0", "3", "7").mapNotNull { p -> i("max$p")?.let { p to it } }.toMap(),
            cpuHw = listOf("0", "3", "7").mapNotNull { p -> i("hw$p")?.let { p to it } }.toMap(),
            gpuHz = l("gpu"), gpuMaxHz = l("gpumax"), gpuLoad = i("gpuload"),
            fanRpm = i("fan"),
            ramUsedGb = (mi.totalMem - mi.availMem) / gb, ramTotalGb = mi.totalMem / gb,
            backlights = m["bl"].orEmpty().split(',').filter { it.isNotBlank() },
            blPct = m.filterKeys { it.startsWith("blp_") }.mapNotNull { (k, v) -> v.toIntOrNull()?.let { k.removePrefix("blp_") to it } }.toMap(),
            leds = m["leds"].orEmpty().split(',').filter { it.isNotBlank() },
            helperAlive = Helper.alive(),
            maxTodayC = maxOf(prev.maxTodayC, soc ?: 0f),
            skinC = c("th_skin") ?: prev.skinC,
            gpuC = c("th_gpu") ?: prev.gpuC,
            throttleC = c("thr_cpu") ?: prev.throttleC,
            throttleMaxC = c("thr_cpu_max") ?: prev.throttleMaxC,
            skinThrottleC = c("thr_skin") ?: prev.skinThrottleC,
        )
        com.nikalbazu.ids.core.ClusterTune.refresh(this, Helper.folder)
        val ayn = com.nikalbazu.ids.core.Ayn.values.value
        if (ayn.isNotEmpty()) {
            if (!ledsSynced) { ledsSynced = true; Device.syncLedsFromSystem() }
            val fanName = mapOf("0" to "Apagado", "1" to "Silencio", "4" to "Auto", "5" to "Máx", "6" to "Personalizado")[ayn["fan_mode"]]
            val perfName = ayn["performance_mode"]?.toIntOrNull()?.let { Device.PERF_NAMES.getOrNull(it) }
            val cur = Store.settings.value
            if (System.currentTimeMillis() - Device.lastSet > 6000 && ((fanName != null && cur.fan != "Inteligente" && fanName != cur.fan) || (perfName != null && perfName != cur.perf)))
                Store.update { it.copy(fan = if (it.fan == "Inteligente" || fanName == null) it.fan else fanName, perf = perfName ?: it.perf) }
        }
        Device.chargeTick(pct, plugged)
        val st = Store.settings.value
        if ("low" in st.battery && !charging && pct in 1..20 && !lowApplied) {
            lowApplied = true
            Device.setHz("60 Hz"); Device.applyCaps("Batería")
            Store.log("Batería al $pct % → ahorro automático", "Batería")
            Store.toast("Batería baja: se activó el ahorro")
        }
        if (pct > 25 || charging) lowApplied = false
        // Aviso de batería baja: una vez al 15 % y otra al 5 %, sin cortar lo que estés haciendo
        if ("warn" in st.battery && !plugged) {
            val lvl = when { pct in 1..5 -> 5; pct in 6..15 -> 15; else -> 0 }
            if (lvl > 0 && lvl != warnedAt) { warnedAt = lvl; Store.toast("Batería al $pct % · conecta el cargador"); Store.log("Aviso: batería al $pct %", "Batería") }
        }
        if (plugged || pct > 20) warnedAt = 0
    }
    private var warnedAt = 0
    private var lastFpsAt = 0L
    private var lowApplied = false
    private var ledsSynced = false
    private var ledTick = 0

    private fun tickTimer() {
        val end = Store.timerEndsAt.value
        if (end > 0 && System.currentTimeMillis() >= end) {
            Store.timerEndsAt.value = 0
            Store.toast("¡Se acabó el tiempo de juego!")
            runCatching {
                getSystemService(Vibrator::class.java).vibrate(
                    VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400, 200, 600), -1))
            }
        }
    }

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("panel", "Panel IDS", NotificationManager.IMPORTANCE_MIN))
        val toggle = PendingIntent.getService(this, 1,
            Intent(this, PanelService::class.java).setAction(ACTION_TOGGLE), PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, "panel")
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle("Integral Dual Screen activo")
            .setContentText("Toca para mostrar u ocultar el panel")
            .setContentIntent(toggle)
            .addAction(Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_tile), "Ajustes", open).build())
            .setOngoing(true)
            .build()
    }

    /** El sistema necesita memoria (un juego cargando o compilando): IDS suelta lo que puede volver a armar. */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) Apps.clear()
    }

    override fun onDestroy() {
        instance = null
        runCatching { unregisterReceiver(screenReceiver) }
        if (Store.settings.value.replaceStock) Helper.send("thaw")
        host?.destroy()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_TOGGLE = "ids.TOGGLE"
        const val ACTION_SHOW = "ids.SHOW"
        const val ACTION_HIDE = "ids.HIDE"
        const val ACTION_BOOT = "ids.BOOT"
        const val ACTION_APPLY_STOCK = "ids.APPLY_STOCK"
        @Volatile var instance: PanelService? = null

        fun send(ctx: Context, action: String? = null) {
            val i = Intent(ctx, PanelService::class.java)
            if (action != null) i.action = action
            ctx.startForegroundService(i)
        }
    }
}
