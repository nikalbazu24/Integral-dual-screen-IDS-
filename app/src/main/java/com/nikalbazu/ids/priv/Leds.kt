package com.nikalbazu.ids.priv

import android.graphics.Color
import kotlin.math.PI
import kotlin.math.cos

/**
 * Motor de las luces de los sticks.
 *
 * Escribe DIRECTO en el chip de luces de la Thor (SN3112, uno por stick, dos zonas cada uno) por el servicio
 * interno PServerBinder, sin pasar por la fila del ayudante (que también hace telemetría y otras tareas lentas
 * y atrasaba los colores). Solo importa el ÚLTIMO color pedido: si mueves la rueda rápido no se acumula nada.
 *
 * - Fijo: se escribe al instante y se reafirma cada 0,5 s durante 4 s (por si AYN pone su color encima justo
 *   después) y luego cada 3 s.
 * - Respirar / arcoíris: se dibujan aquí mismo, ~14 cuadros por segundo.
 * - Los ajustes de AYN (color, brillo, encendido) se guardan una sola vez cuando dejas de cambiar (0,7 s),
 *   para que la barra y el panel de AYN muestren lo mismo.
 *
 * La Thor ignora el campo de brillo del chip, así que el brillo se aplica bajando R, G y B.
 */
object Leds {
    const val FIJO = 0
    const val RESPIRAR = 1
    const val ARCOIRIS = 2

    /** Colores en 0xRRGGBB, brillo 1–100. */
    data class Target(val on: Boolean, val left: Int, val right: Int, val bright: Int, val fx: Int = FIJO)

    val available: Boolean get() = PServer.available

    @Volatile private var target: Target? = null
    @Volatile private var changedAt = 0L
    @Volatile private var settingsDirty = false
    private val lock = Object()
    private var thread: Thread? = null

    /** Lo último que IDS guardó en los ajustes de AYN, para distinguir sus cambios de los del usuario. */
    @Volatile var wroteColor: String? = null; private set
    @Volatile var wroteEnabled: String? = null; private set
    @Volatile var wroteAt = 0L; private set

    fun set(t: Target) {
        target = t
        changedAt = System.currentTimeMillis()
        settingsDirty = true
        start()
        synchronized(lock) { lock.notifyAll() }
    }

    /** ¿Estos valores de AYN son los que escribió IDS? */
    fun isOurs(color: String?, enabled: String?): Boolean {
        val t = target ?: return true
        if (!t.on) return enabled?.trim() == "0,0"
        return enabled?.trim() == "1,1" && color?.trim().equals(wroteColor, ignoreCase = true)
    }

    @Synchronized private fun start() {
        if (thread != null) return
        thread = Thread({ loop() }, "ids-leds").apply { isDaemon = true; start() }
    }

    private fun loop() {
        var lastCmd = ""
        var lastWrite = 0L
        while (true) {
            val t = target
            val now = System.currentTimeMillis()
            val since = now - changedAt
            if (t != null) {
                val (cl, cr) = frame(t, now)
                val cmd = command(cl, cr)
                val every = if (since < 4000) 500 else 3000
                if (cmd != lastCmd || now - lastWrite >= every) {
                    if (PServer.oneway(cmd)) { lastCmd = cmd; lastWrite = now }
                }
                if (settingsDirty && since >= 700) { settingsDirty = false; writeSettings(t) }
            }
            val wait = when {
                t == null -> 2000L
                t.on && t.fx != FIJO -> 70L
                settingsDirty || since < 4000 -> 100L
                else -> 1000L
            }
            synchronized(lock) { runCatching { lock.wait(wait) } }
        }
    }

    private fun scale(c: Int, pct: Int): Int {
        val r = ((c shr 16) and 0xFF) * pct / 100
        val g = ((c shr 8) and 0xFF) * pct / 100
        val b = (c and 0xFF) * pct / 100
        return (r shl 16) or (g shl 8) or b
    }

    /** Color de cada stick en este instante (ya con brillo). */
    private fun frame(t: Target, now: Long): Pair<Int, Int> {
        if (!t.on) return 0 to 0
        return when (t.fx) {
            RESPIRAR -> {
                val k = 0.27 + 0.73 * (0.5 + 0.5 * cos(2 * PI * (now % 2600) / 2600.0))
                val p = (t.bright * k).toInt().coerceIn(0, 100)
                scale(t.left, p) to scale(t.right, p)
            }
            ARCOIRIS -> {
                val c = Color.HSVToColor(floatArrayOf((now % 6000) / 6000f * 360f, 1f, 1f)) and 0xFFFFFF
                val s = scale(c, t.bright)
                s to s
            }
            else -> scale(t.left, t.bright) to scale(t.right, t.bright)
        }
    }

    private fun rgb(c: Int) = "${(c shr 16) and 0xFF}:${(c shr 8) and 0xFF}:${c and 0xFF}"

    /** Una sola orden para las 4 zonas (cabe holgado en los 255 bytes que acepta el servicio). */
    private fun command(l: Int, r: Int): String {
        val a = rgb(l); val b = rgb(r)
        return "cd /sys/class&&echo 1-$a:255>sn3112l/led/brightness&&echo 2-$a:255>sn3112l/led/brightness" +
            "&&echo 1-$b:255>sn3112r/led/brightness&&echo 2-$b:255>sn3112r/led/brightness"
    }

    private fun hex(c: Int) = String.format("#ff%06X", c and 0xFFFFFF)

    private fun writeSettings(t: Target) {
        val cmd = if (!t.on) {
            wroteEnabled = "0,0"
            "settings put system joystick_light_enabled 0,0"
        } else {
            val col = "${hex(t.left)},${hex(t.right)}"
            val bf = if (t.bright >= 100) "1.0" else String.format(java.util.Locale.US, "0.%02d", t.bright)
            wroteColor = col; wroteEnabled = "1,1"
            "settings put system joystick_led_light_picker_color '$col'&&settings put system led_light_brightness_percent $bf" +
                "&&settings put system joystick_light_enabled 1,1"
        }
        wroteAt = System.currentTimeMillis()
        PServer.oneway(cmd)
        // AYN reacciona a estos ajustes y puede escribir su versión en el chip: se reafirma el nuestro 4 s más.
        changedAt = System.currentTimeMillis()
    }
}
