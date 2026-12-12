package com.nikalbazu.ids.priv

import android.graphics.Color
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.cos

/**
 * Motor de las luces de los sticks.
 *
 * Escribe DIRECTO en el chip de luces de la Thor (SN3112, uno por stick, dos zonas cada uno).
 *
 * Por qué cambió (v29): antes un hilo mandaba una orden al servicio interno de la Thor (PServerBinder) cada 3 s
 * para siempre, y ~14 por segundo con respirar/arcoíris. Ese servicio atiende las órdenes DE A UNA, así que
 * cambiar Hz, ventilador o brillo quedaba en la fila detrás de las luces (de ahí la lentitud al activar cosas),
 * y además abría un proceso nuevo por cada orden.
 *
 * Ahora:
 * - Fijo: se escribe una vez y se reafirma solo 3 veces en los 4 s siguientes (por si AYN pone su color encima).
 *   Si después AYN lo cambia, IDS se entera por el ajuste del sistema y lo vuelve a poner (Device.onAynChanged).
 * - Respirar / arcoíris: se calculan los cuadros aquí y el ayudante los dibuja solo, en un único proceso.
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
    private val exec = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "ids-leds").apply { isDaemon = true } }
    private val pending = mutableListOf<ScheduledFuture<*>>()
    private var settingsJob: ScheduledFuture<*>? = null

    /** Lo último que IDS guardó en los ajustes de AYN, para distinguir sus cambios de los del usuario. */
    @Volatile var wroteColor: String? = null; private set
    @Volatile var wroteEnabled: String? = null; private set
    @Volatile var wroteAt = 0L; private set

    /** Pide un estado de luces. Si es el mismo que ya está, no hace nada (antes cada pedido repetía 8 escrituras). */
    fun set(t: Target, force: Boolean = false) {
        if (!force && t == target) return
        target = t
        exec.execute { apply(t) }
    }

    /** Vuelve a escribir el último estado (al despertar la consola o si AYN lo pisó). */
    fun reapply() { target?.let { t -> exec.execute { apply(t) } } }

    /** Detiene la animación (por ejemplo con la pantalla apagada). */
    fun pause() { exec.execute { Helper.send("fxoff") } }

    /** ¿Estos valores de AYN son los que escribió IDS? */
    fun isOurs(color: String?, enabled: String?): Boolean {
        val t = target ?: return true
        if (!t.on) return enabled?.trim() == "0,0"
        return enabled?.trim() == "1,1" && color?.trim().equals(wroteColor, ignoreCase = true)
    }

    private fun apply(t: Target) {
        pending.forEach { it.cancel(false) }; pending.clear()
        if (t.on && t.fx != FIJO) {
            // La animación la dibuja el ayudante; aquí solo se mandan los cuadros una vez.
            Helper.send(animation(t))
        } else {
            Helper.send("fxoff")
            val (cl, cr) = if (t.on) scale(t.left, t.bright) to scale(t.right, t.bright) else 0 to 0
            val cmd = command(cl, cr)
            PServer.oneway(cmd)
            // Tres refuerzos y listo (antes: cada 0,5 s durante 4 s y luego cada 3 s para siempre)
            for (ms in longArrayOf(600, 1800, 4000)) {
                pending += exec.schedule(Runnable { if (target == t) PServer.oneway(cmd) }, ms, TimeUnit.MILLISECONDS)
            }
        }
        settingsJob?.cancel(false)
        settingsJob = exec.schedule(Runnable { if (target == t) writeSettings(t) }, 700, TimeUnit.MILLISECONDS)
    }

    /** "fx msPorCuadro izq,der izq,der ..." con los colores ya escalados por el brillo. */
    fun animation(t: Target): String {
        val frames = when (t.fx) {
            RESPIRAR -> (0 until 18).map { i ->
                val k = 0.27 + 0.73 * (0.5 + 0.5 * cos(2 * PI * i / 18.0))
                val p = (t.bright * k).toInt().coerceIn(0, 100)
                scale(t.left, p) to scale(t.right, p)
            }
            else -> (0 until 24).map { i ->
                val c = Color.HSVToColor(floatArrayOf(i * 15f, 1f, 1f)) and 0xFFFFFF
                val s = scale(c, t.bright)
                s to s
            }
        }
        val ms = if (t.fx == RESPIRAR) 145 else 250
        return "fx $ms " + frames.joinToString(" ") { (l, r) -> "${rgb(l)},${rgb(r)}" }
    }

    private fun scale(c: Int, pct: Int): Int {
        val r = ((c shr 16) and 0xFF) * pct / 100
        val g = ((c shr 8) and 0xFF) * pct / 100
        val b = (c and 0xFF) * pct / 100
        return (r shl 16) or (g shl 8) or b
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
        // AYN reacciona a estos ajustes y puede escribir su versión en el chip: un refuerzo más al rato.
        if (t.on && t.fx == FIJO) {
            val (cl, cr) = scale(t.left, t.bright) to scale(t.right, t.bright)
            val c = command(cl, cr)
            pending += exec.schedule(Runnable { if (target == t) PServer.oneway(c) }, 1200, TimeUnit.MILLISECONDS)
        }
    }
}
