package com.nikalbazu.ids.priv

import android.content.Context
import android.os.Process
import com.nikalbazu.ids.core.ErrorReporter
import com.nikalbazu.ids.core.Store
import java.io.File
import java.util.concurrent.Executors

/**
 * Comunicación con el ayudante con privilegios (assets/ids_helper.sh).
 * La app deja órdenes en archivos "cmd_*" y el ayudante deja los datos en "tele.txt".
 */
object Helper {
    private lateinit var dir: File
    val folder: File get() = dir
    private lateinit var ctx: Context
    private var lastLaunch = 0L
    var method: String = "ninguno"; private set
    private const val VERSION = "30"
    /** Se llama cuando se (re)inicia el ayudante: un ayudante nuevo no sabe qué luces/efecto había. */
    var onLaunch: (() -> Unit)? = null
    private var lastKeyMtime = 0L
    private var lastKeyCached: KeyEvt? = null
    @Volatile private var verifiedAt = 0L
    /** Todo lo que toca archivos va en segundo plano para que el panel nunca se trabe. */
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "ids-helper").apply { isDaemon = true } }

    fun init(context: Context) {
        ctx = context.applicationContext
        dir = File(ctx.getExternalFilesDir(null), "h").apply { mkdirs() }
    }

    private val rootPath get() = "/data/media/0/Android/data/${ctx.packageName}/files/h/ids_helper.sh"

    /** Telemetría reciente = ayudante vivo. */
    /** Vivo = latido reciente (lo escribe un hilo aparte del ayudante, aunque esté ocupado). */
    fun alive(): Boolean {
        val now = System.currentTimeMillis()
        val hb = File(dir, "hb"); val tele = File(dir, "tele.txt")
        return (hb.exists() && now - hb.lastModified() < 10_000) || (tele.exists() && now - tele.lastModified() < 10_000)
    }

    fun ensureRunning() {
        val t0 = System.currentTimeMillis()
        if (t0 - verifiedAt < 4000) return
        if (alive() && readTelemetry()["v"] == VERSION) { verifiedAt = t0; return }
        val now = System.currentTimeMillis()
        if (now - lastLaunch < 8000) return
        lastLaunch = now
        try {
            val script = File(dir, "ids_helper.sh")
            val content = ctx.assets.open("ids_helper.sh").use { it.readBytes() }
            if (!script.exists() || !script.readBytes().contentEquals(content)) script.writeBytes(content)
            val cmd = "setsid sh $rootPath ${Process.myUid()} </dev/null >/dev/null 2>&1 &"
            method = when {
                PServer.launch(cmd) -> "servicio de la Thor"
                PServer.launchWithSu(cmd) -> "root"
                else -> "ninguno"
            }
            if (method != "ninguno") onLaunch?.invoke()
        } catch (e: Throwable) {
            ErrorReporter.report("Helper.ensureRunning", e)
        }
    }

    fun send(vararg lines: String) {
        if (lines.isEmpty()) return
        val text = lines.joinToString("\n", postfix = "\n")
        io.execute {
            ensureRunning()
            runCatching {
                val name = "${System.nanoTime()}"
                val tmp = File(dir, "tmp_$name")
                tmp.writeText(text)
                tmp.renameTo(File(dir, "cmd_$name"))
            }.onFailure { ErrorReporter.report("Helper.send", it) }
        }
    }

    /** Ajustes del sistema guardados por la orden "snap": "espacio:clave" → valor. */
    fun readSnap(n: Int): Map<String, String> = runCatching {
        File(dir, "snap_$n.txt").readLines().mapNotNull { line ->
            val i = line.indexOf('=')
            if (i <= 0) null else line.substring(0, i) to line.substring(i + 1)
        }.toMap()
    }.getOrDefault(emptyMap())

    fun snapAge(n: Int): Long = File(dir, "snap_$n.txt").let { if (it.exists()) System.currentTimeMillis() - it.lastModified() else Long.MAX_VALUE }

    data class ProbeEntry(val display: String, val pkg: String, val comp: String, val type: String)

    /** Ventanas visibles por pantalla ("pantalla paquete componente tipo") y procesos de AYN ("proc nombre"). */
    fun readProbe(n: Int): List<Pair<String, String>> = readProbeDetailed(n).map { it.display to it.pkg }

    fun readProbeDetailed(n: Int): List<ProbeEntry> = runCatching {
        File(dir, "probe_$n.txt").readLines().mapNotNull { l ->
            val p = l.trim().split(" ")
            if (p.size >= 2) ProbeEntry(p[0], p[1], p.getOrElse(2) { "-" }, p.getOrElse(3) { "-" }) else null
        }
    }.getOrDefault(emptyList())

    fun probeAge(n: Int): Long = File(dir, "probe_$n.txt").let { if (it.exists()) System.currentTimeMillis() - it.lastModified() else Long.MAX_VALUE }

    /** Resultado de "Quitar para siempre": paquete → ok / fallo / noexiste. */
    fun readBlock(): List<Pair<String, String>> = runCatching {
        File(dir, "block.txt").readLines().mapNotNull { l -> l.trim().split(" ").takeIf { it.size == 2 }?.let { it[0] to it[1] } }
    }.getOrDefault(emptyList())

    fun auditDone(): Boolean = File(dir, "audit.ok").let { it.exists() && System.currentTimeMillis() - it.lastModified() < 30 * 60_000 }

    /** Las líneas OK / FALLA de la revisión. */
    fun auditSummary(): String = runCatching {
        File(dir, "revision.txt").readLines().filter { it.startsWith("OK") || it.startsWith("FALLA") }.joinToString("\n")
    }.getOrDefault("").ifBlank { "Listo. Abre Descargas › IDS › revision.txt" }

    fun readRestore(): String? = runCatching { File(dir, "restore.txt").readText().trim() }.getOrNull()

    fun readDiag(): String = runCatching { File(dir, "diag.txt").readText() }.getOrDefault("")

    fun stop() = send("thaw", "stop")

    fun readTelemetry(): Map<String, String> = runCatching {
        File(dir, "tele.txt").readLines().mapNotNull { line ->
            val i = line.indexOf('=')
            if (i <= 0) null else line.substring(0, i) to line.substring(i + 1).trim()
        }.toMap()
    }.getOrDefault(emptyMap())

    /** Tecla vista por el ayudante. kind: "tap" / "hold" (botón AYN) o "down" (cualquier otra, para aprender). */
    data class KeyEvt(val code: String, val stamp: String, val kind: String)

    /** Última tecla física vista por el ayudante. Solo lee el archivo si cambió (antes lo leía 20 veces por segundo). */
    fun lastKey(): KeyEvt? = runCatching {
        val f = File(dir, "key.evt")
        val m = f.lastModified()
        if (m == 0L) return null
        // Si no cambió hace rato, se reutiliza lo leído. Recién cambiado se relee siempre (por si el reloj del
        // archivo es grueso y llegan dos pulsaciones en el mismo segundo).
        if (m == lastKeyMtime && lastKeyCached != null && System.currentTimeMillis() - m > 3000) return lastKeyCached
        val parts = f.readText().trim().split(" ")
        val k = if (parts.size >= 2) KeyEvt(parts[0], parts[1], parts.getOrElse(2) { "down" }) else null
        lastKeyMtime = m; lastKeyCached = k
        k
    }.getOrNull()

    fun statusText(): String = when {
        alive() -> "Conectado (${method.takeIf { it != "ninguno" } ?: "activo"})"
        PServer.available -> "Servicio de la Thor disponible, iniciando…"
        else -> "Sin acceso al servicio de la Thor"
    }.also { Store.tele.value = Store.tele.value.copy(helperAlive = alive()) }
}
