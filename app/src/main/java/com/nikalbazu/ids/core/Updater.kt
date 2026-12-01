package com.nikalbazu.ids.core

import android.content.Context
import android.content.pm.PackageManager
import com.nikalbazu.ids.BuildConfig
import com.nikalbazu.ids.priv.Helper
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors

/**
 * Actualizador automático con firma única oficial: busca la última versión en GitHub Releases,
 * la descarga con progreso y la instala en segundo plano con el ayudante (sin preguntar).
 */
object Updater {
    /** Huella única de la llave oficial del proyecto (signing/ids-release.p12). */
    const val OFFICIAL_SHA256 = "089B787295E36BBE38D93256F1D93680965A52D983483F3712A67FD720AFB9CC"

    val status = MutableStateFlow("Sin revisar todavía")
    val pending = MutableStateFlow<String?>(null)
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "ids-update").apply { isDaemon = true } }
    @Volatile private var lastCheck = 0L
    @Volatile private var busy = false

    fun version(): String = BuildConfig.VERSION_NAME

    fun signature(ctx: Context): String = runCatching {
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        val cert = info.signingInfo.apkContentsSigners.first().toByteArray()
        MessageDigest.getInstance("SHA-256").digest(cert).joinToString("") { "%02X".format(it) }
    }.getOrDefault("")

    fun official(ctx: Context) = signature(ctx) == OFFICIAL_SHA256

    private fun newer(tag: String, cur: String): Boolean {
        val a = tag.removePrefix("v").split('.').map { it.toIntOrNull() ?: 0 }
        val b = cur.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** force = el usuario tocó "Buscar". */
    fun check(ctx: Context, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (busy) return
        if (!force && (now - lastCheck < 2 * 3600_000L || !Store.settings.value.autoUpdate)) return
        lastCheck = now
        busy = true
        io.execute {
            try {
                runCatching {
                    status.value = "Buscando versión nueva…"
                    val c = URL("https://api.github.com/repos/${BuildConfig.REPO}/releases/latest").openConnection() as HttpURLConnection
                    c.connectTimeout = 10_000; c.readTimeout = 15_000
                    c.setRequestProperty("Accept", "application/vnd.github+json")
                    val j = JSONObject(c.inputStream.bufferedReader().readText())
                    val tag = j.optString("tag_name")
                    val assets = j.optJSONArray("assets")
                    val apk = (0 until (assets?.length() ?: 0)).map { assets!!.getJSONObject(it) }.firstOrNull { it.optString("name").endsWith(".apk") }
                    if (!newer(tag, version()) || apk == null) {
                        status.value = "Tienes la última versión (v${version()})"
                        return@runCatching
                    }
                    status.value = "Descargando $tag…"
                    val out = File(Helper.folder, "update.apk")
                    val tmp = File(Helper.folder, "update.part")
                    val dl = (URL(apk.getString("browser_download_url")).openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = true; connectTimeout = 15_000; readTimeout = 60_000
                    }
                    val total = dl.contentLengthLong.coerceAtLeast(apk.optLong("size", 0L))
                    var got = 0L
                    var lastPct = -1
                    dl.inputStream.use { inp ->
                        tmp.outputStream().use { fos ->
                            val buf = ByteArray(32 * 1024)
                            while (true) {
                                val n = inp.read(buf)
                                if (n <= 0) break
                                fos.write(buf, 0, n)
                                got += n
                                if (total > 0) {
                                    val pct = ((got * 100) / total).toInt().coerceIn(0, 100)
                                    if (pct != lastPct && (pct % 10 == 0 || pct == 100)) {
                                        lastPct = pct
                                        status.value = "Descargando $tag · $pct %"
                                    }
                                }
                            }
                        }
                    }
                    if (tmp.length() < 1_000_000L) {
                        tmp.delete()
                        status.value = "Descarga incompleta, se reintentará"
                        return@runCatching
                    }
                    if (out.exists()) out.delete()
                    tmp.renameTo(out)
                    pending.value = tag
                    status.value = "$tag lista: se instala sola al cerrar el panel"
                    Store.toast("Actualización $tag descargada")
                }.onFailure { status.value = "No se pudo revisar: ${it.message ?: "sin conexión"}" }
            } finally {
                busy = false
            }
        }
    }

    /** Instala si ya hay un APK descargado. */
    fun installIfReady() {
        val out = File(Helper.folder, "update.apk")
        val tag = pending.value ?: if (out.exists() && out.length() > 1_000_000L) "nueva versión" else return
        if (!Helper.alive()) { status.value = "$tag descargada · falta conexión con el sistema"; return }
        pending.value = null
        status.value = "Instalando $tag…"
        File(Helper.folder, "update.log").delete()
        Helper.send("selfupdate")
        watch(tag)
    }

    /**
     * Vigila la instalación: si va bien, Android cierra y reabre IDS solo. Si falla o no responde,
     * lo dice (antes quedaba "Instalando…" para siempre) y deja la copia en Descargas › IDS.
     */
    private fun watch(tag: String) = Thread {
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < 180_000) {
            Thread.sleep(2000)
            val log = lastInstallLog()
            if (log.contains("fin rc=") && !log.contains("Success")) {
                val why = log.lines().firstOrNull { it.contains("Failure") || it.contains("Error") || it.contains("Exception") }
                    ?.substringAfter("[")?.substringBefore("]")?.take(80)
                status.value = "No se pudo instalar $tag" + (why?.let { ": $it" } ?: "") + ". Instálala a mano (Descargas › IDS)."
                manual.value = true
                ErrorReporter.report("Updater.install", Exception("Instalación falló: ${log.take(400)}"))
                return@Thread
            }
            if (!Helper.alive() && System.currentTimeMillis() - start > 30_000 && log.isEmpty()) break
        }
        if (status.value.startsWith("Instalando")) {
            status.value = "La instalación de $tag no respondió. Instálala a mano (Descargas › IDS o Releases)."
            manual.value = true
        }
    }.apply { isDaemon = true }.start()

    /** Hay que instalar a mano (se muestra el botón para abrir Releases). */
    val manual = MutableStateFlow(false)

    fun openReleases(ctx: Context) = runCatching {
        ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
            android.net.Uri.parse("https://github.com/${BuildConfig.REPO}/releases/latest")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Resultado de la última instalación. */
    fun lastInstallLog(): String = runCatching { File(Helper.folder, "update.log").readText().trim() }.getOrDefault("")
}
