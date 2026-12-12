package com.nikalbazu.ids

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings as SysSettings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nikalbazu.ids.core.ErrorReporter
import com.nikalbazu.ids.core.Store
import com.nikalbazu.ids.panel.Apps
import com.nikalbazu.ids.panel.PanelService
import com.nikalbazu.ids.priv.Device
import com.nikalbazu.ids.priv.Helper
import com.nikalbazu.ids.priv.PServer
import com.nikalbazu.ids.ui.Card
import com.nikalbazu.ids.ui.Ico
import com.nikalbazu.ids.ui.Icon
import com.nikalbazu.ids.ui.LocalTok
import com.nikalbazu.ids.ui.Pill
import com.nikalbazu.ids.ui.SegRow
import com.nikalbazu.ids.ui.T
import com.nikalbazu.ids.ui.Title
import com.nikalbazu.ids.ui.ToggleCard
import com.nikalbazu.ids.ui.buildTok
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Pantalla de arriba: preparación, reemplazo del panel de AYN y ajustes avanzados. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.BLUETOOTH_CONNECT), 1)
        }
        PanelService.send(this)
        setContent { Setup() }
    }

    override fun onResume() {
        super.onResume()
        PanelService.send(this)
    }
}

@Composable
private fun Setup() {
    val ctx = LocalContext.current
    val s by Store.settings.collectAsState()
    val learning by Store.learningKey.collectAsState()
    val visible by Store.panelVisible.collectAsState()
    val learningName by Store.learningSetting.collectAsState()
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var toastText by remember { mutableStateOf("") }
    var showDiag by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { delay(1500); tick++ } }
    val tok = remember(s.design, s.palette, s.font, s.techNumbers) { buildTok(ctx, s) }
    val normSize = if (s.size == "Pequeña") "Compacta" else s.size
    val baseW = when (normSize) {
        "Compacta" -> 1240f
        "Grande" -> 980f
        else -> 1100f
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(tok.bg)) {
        val density = Density(constraints.maxWidth.coerceAtLeast(360) / baseW, 1f)
        CompositionLocalProvider(LocalDensity provides density, LocalTok provides tok) {
            val t = tok
            val overlay = remember(tick) { SysSettings.canDrawOverlays(ctx) }
            val usage = remember(tick) { Apps.hasUsageAccess(ctx) }
            val helper = remember(tick) { Helper.statusText() }
            val helperOk = remember(tick) { Helper.alive() }
            val pserver = remember(tick) { PServer.available }
            val reports = remember(tick) { ErrorReporter.pending().size }
            val diag = remember(tick) { Helper.readDiag() }
            var blockRes by remember(tick) { mutableStateOf(Helper.readBlock()) }

            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Encabezado limpio
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Title("Integral Dual Screen")
                            val badgeShape = RoundedCornerShape(14.dp)
                            val col = if (helperOk) t.v[1] else t.v[0]
                            Box(
                                Modifier.clip(badgeShape).background(col.copy(alpha = 0.16f)).border(1.dp, col.copy(alpha = 0.45f), badgeShape)
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                            ) {
                                T(if (helperOk) "Sistema conectado" else "Sin conexión", 13.5.sp, FontWeight.Bold, col, maxLines = 1)
                            }
                        }
                        T("v${BuildConfig.VERSION_NAME} · Panel principal para la pantalla inferior", 16.sp, FontWeight.Medium, t.mu)
                    }
                    Pill(if (visible) "Ocultar panel" else "Mostrar panel abajo", true, Modifier.width(240.dp), 54.dp, 16.5.sp) {
                        PanelService.send(ctx, PanelService.ACTION_TOGGLE)
                    }
                }

                // Bloque principal en 2 columnas: Preparación + Panel de AYN
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(0.95f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Card {
                            T("1 · Preparación", 20.sp, FontWeight.ExtraBold)
                            Check("Mostrarse sobre otras apps", overlay, "Dar permiso") {
                                ctx.startActivity(Intent(SysSettings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
                            }
                            Check("Acceso a uso (perfiles por juego)", usage, "Dar permiso") {
                                ctx.startActivity(Intent(SysSettings.ACTION_USAGE_ACCESS_SETTINGS))
                            }
                            Check("Servicio interno de la Thor", pserver, null) {}
                            T("Estado: $helper", 14.5.sp, FontWeight.Medium, t.mu)
                        }
                        Card {
                            T("Escala de lectura", 19.sp, FontWeight.ExtraBold)
                            T("Ajusta el tamaño de textos y botones en ambas pantallas.", 14.5.sp, FontWeight.Medium, t.mu)
                            SegRow(listOf("Compacta", "Normal", "Grande"), normSize, height = 48.dp, size = 15.sp) { o ->
                                Store.update { it.copy(size = o) }
                            }
                        }
                    }

                    Card(Modifier.weight(1.25f), accent = 2) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Ico.SHIELD, t.v[2], 24.dp, 2.2f)
                            T("2 · Panel principal y botón AYN", 20.sp, FontWeight.ExtraBold)
                        }

                        // Aprender botón físico AYN
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f)) {
                                T(if (s.aynKey.isBlank()) "Botón AYN sin asignar" else "Botón asignado: ${s.aynKey}", 16.sp, FontWeight.Bold)
                                T("Toca Aprender y presiona una vez el botón AYN para abrir/cerrar IDS.", 13.5.sp, FontWeight.Medium, t.mu)
                            }
                            Pill(if (learning) "Presiona AYN…" else "Aprender botón", learning, Modifier.width(180.dp), 46.dp, 14.5.sp) {
                                Store.learningKey.value = !learning
                                Helper.ensureRunning()
                            }
                        }

                        // Selector claro y único de control sobre el panel de AYN
                        val modeLabel = when (s.stockMode) {
                            "block" -> "Apagar AYN"
                            "hide" -> "Solo ocultar"
                            else -> "Normal"
                        }
                        T("Control del panel original de AYN", 15.sp, FontWeight.SemiBold, t.mu)
                        SegRow(listOf("Normal", "Solo ocultar", "Apagar AYN"), modeLabel, height = 48.dp, size = 15.sp) { pick ->
                            val mode = when (pick) {
                                "Apagar AYN" -> "block"
                                "Solo ocultar" -> "hide"
                                else -> "off"
                            }
                            Store.update {
                                it.copy(
                                    stockMode = mode,
                                    hideStock = mode != "off",
                                    blockStock = mode == "block",
                                    permStock = mode == "block",
                                    replaceStock = false,
                                )
                            }
                            PanelService.send(ctx, PanelService.ACTION_APPLY_STOCK)
                            scope.launch { delay(1800); blockRes = Helper.readBlock() }
                        }
                        T(
                            when (s.stockMode) {
                                "block" -> "Bloquea el overlay y desactiva solo el panel de AYN (sin tocar luces, ventilador, launcher ni teclado) para que IDS mande como predeterminado."
                                "hide" -> "Recomendado. Deja las apps de AYN activas y cierra su panel al instante cuando tocas el botón AYN. Mantenerlo apretado sigue apagando la pantalla de abajo."
                                else -> "El panel original de AYN queda sin cambios."
                            },
                            14.sp, FontWeight.Medium, t.mu, maxLines = 3,
                        )

                        ToggleCard(
                            "Abrir IDS automáticamente al encender",
                            "Muestra IDS como panel predeterminado en la pantalla inferior al iniciar la consola.",
                            s.openOnBoot,
                            height = 84.dp,
                        ) {
                            Store.update { it.copy(openOnBoot = !it.openOnBoot) }
                        }

                        val detecting by Store.detectingStock.collectAsState()
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Pill(if (detecting) "Presiona el botón AYN…" else "Detectar panel de AYN", detecting, Modifier.weight(1f), 46.dp, 14.5.sp) {
                                val next = !detecting
                                Store.detectingStock.value = next
                                if (next) {
                                    // Desbloquea momentáneamente para poder ver qué ventana abre el botón AYN
                                    Helper.send("tempunblock", "probe 1")
                                    Store.toast("Ahora presiona el botón AYN una vez")
                                } else {
                                    PanelService.send(ctx, PanelService.ACTION_APPLY_STOCK)
                                }
                            }
                            Pill("Restaurar panel AYN", false, Modifier.weight(1f), 46.dp, 14.5.sp) {
                                Store.update { it.copy(stockMode = "off", hideStock = false, blockStock = false, permStock = false, replaceStock = false) }
                                Helper.send("restoreall")
                                blockRes = emptyList()
                                scope.launch {
                                    delay(2000)
                                    val r = Helper.readRestore()
                                    Store.toast(if (r.isNullOrBlank()) "No había nada desactivado" else "Panel de AYN restaurado")
                                }
                            }
                        }

                        val targets = (listOf("com.odin.dualscreen.assistant") + s.stockPackages + s.stockComponents).distinct()
                        val probeInfo by Store.lastProbeInfo.collectAsState()
                        T("Objetivos detectados: ${targets.joinToString()}", 13.5.sp, FontWeight.Medium, t.mu, maxLines = 2)
                        if (probeInfo.isNotBlank()) T("Ventanas vistas abajo:\n$probeInfo", 13.sp, FontWeight.SemiBold, t.v[2], maxLines = 5)
                        if (blockRes.isNotEmpty() && s.stockMode == "block") {
                            T(
                                blockRes.joinToString("\n") { (pkg, r) ->
                                    when (r) {
                                        "ok" -> "✓ $pkg desactivado (luces y ventilador intactos)"
                                        "overlay" -> "✓ $pkg overlay bloqueado sin detener servicios"
                                        "fallo" -> "✗ $pkg no se dejó desactivar"
                                        else -> "· $pkg no instalado en esta consola"
                                    }
                                },
                                13.5.sp, FontWeight.SemiBold, if (blockRes.any { it.second == "ok" || it.second == "overlay" }) t.v[1] else t.v[0], maxLines = 5,
                            )
                        }
                    }
                }

                // Aprender botones de AYN
                Card {
                    T("3 · Aprender botones de AYN", 20.sp, FontWeight.ExtraBold)
                    T(
                        if (learningName == null)
                            "Toca Aprender en un botón, abre el panel de AYN abajo, toca ese botón una vez y vuelve aquí a tocar “Ya lo toqué”."
                        else "Ahora toca “$learningName” en el panel de AYN una vez y vuelve aquí a tocar “Ya lo toqué”.",
                        14.5.sp, FontWeight.Medium, t.mu, maxLines = 3,
                    )
                    if (learningName != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Pill("Ya lo toqué", true, Modifier.weight(1f), 48.dp) {
                            val name = learningName ?: return@Pill
                            Helper.send("snap 2")
                            scope.launch {
                                var waited = 0
                                while (Helper.snapAge(2) > 4000 && waited < 8000) { delay(400); waited += 400 }
                                val n = Device.finishLearning(name)
                                Store.learningSetting.value = null
                                PanelService.send(ctx, PanelService.ACTION_APPLY_STOCK)
                                Store.toast(if (n > 0) "Listo: “$name” aprendido" else "No se detectó cambio. Prueba otra vez.")
                                toastText = if (n > 0) "“$name” aprendido ($n ajuste${if (n > 1) "s" else ""})" else "No se detectó cambio en “$name”."
                            }
                        }
                        Pill("Cancelar", false, Modifier.width(170.dp), 48.dp) {
                            Store.learningSetting.value = null
                            PanelService.send(ctx, PanelService.ACTION_APPLY_STOCK)
                        }
                    }
                    if (toastText.isNotEmpty()) T(toastText, 15.sp, FontWeight.Bold, t.v[1])
                    if (s.learned.isNotEmpty()) Pill("Compartir lo aprendido con la comunidad", true, Modifier.fillMaxWidth(), 48.dp) {
                        com.nikalbazu.ids.core.Community.shareUrl()?.let { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))) }
                    }
                    Device.STOCK_BUTTONS.forEach { name ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            val community by com.nikalbazu.ids.core.Community.buttons.collectAsState()
                            val mine = s.learned[name]
                            val learned = mine ?: community[name]
                            T(if (learned != null) "●" else "○", 18.sp, FontWeight.Bold, if (learned != null) t.v[1] else t.mu)
                            Column(Modifier.weight(1f)) {
                                T(name, 16.sp, FontWeight.Bold)
                                T(
                                    when {
                                        mine != null -> "Aprendido · " + mine.on.keys.joinToString { it.substringAfter(':') }
                                        learned != null -> "Incluido por la comunidad"
                                        else -> "Sin aprender"
                                    },
                                    13.5.sp, FontWeight.Medium, t.mu, maxLines = 1,
                                )
                            }
                            Pill("Aprender", learningName == name, Modifier.width(140.dp), 42.dp, 14.5.sp) {
                                Helper.send("tempunblock", "thaw", "snap 1")
                                Store.learningSetting.value = name
                                toastText = "El panel de AYN quedó libre por un momento: presiona el botón AYN, toca “$name” y vuelve aquí."
                            }
                            if (learned != null) Pill("Invertir", false, Modifier.width(116.dp), 42.dp, 14.5.sp) { Device.invert(name); Store.toast("“$name” invertido") }
                            if (mine != null) Pill("Olvidar", false, Modifier.width(116.dp), 42.dp, 14.5.sp) { Device.forget(name) }
                        }
                    }
                }

                // Actualizaciones y pantalla secundaria
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Card(Modifier.weight(1.1f), accent = 1) {
                        val upd by com.nikalbazu.ids.core.Updater.status.collectAsState()
                        val official = remember { com.nikalbazu.ids.core.Updater.official(ctx) }
                        T("Actualizaciones", 19.sp, FontWeight.ExtraBold)
                        T("v${com.nikalbazu.ids.core.Updater.version()} · " + (if (official) "firma oficial ✓" else "firma de prueba"), 15.5.sp, FontWeight.Bold)
                        T(upd, 14.sp, FontWeight.Medium, t.mu, maxLines = 3)
                        val manual by com.nikalbazu.ids.core.Updater.manual.collectAsState()
                        if (manual) Pill("Abrir Releases para instalar a mano", false, Modifier.fillMaxWidth(), 44.dp, 14.5.sp) {
                            com.nikalbazu.ids.core.Updater.openReleases(ctx)
                        }
                        val log = remember(tick) { com.nikalbazu.ids.core.Updater.lastInstallLog() }
                        if (log.contains("INCOMPATIBLE") || log.contains("SIGNATURE")) {
                            T("Firma distinta: restaura el panel de AYN, desinstala IDS una vez e instala la versión oficial desde Releases.", 14.sp, FontWeight.SemiBold, t.v[0], maxLines = 3)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill("Buscar", true, Modifier.weight(1f), 46.dp, 14.5.sp) { com.nikalbazu.ids.core.Updater.check(ctx, force = true) }
                            Pill((if (s.autoUpdate) "● " else "○ ") + "Auto", s.autoUpdate, Modifier.weight(1f), 46.dp, 14.5.sp) { Store.update { it.copy(autoUpdate = !it.autoUpdate) } }
                            Pill("Instalar", false, Modifier.weight(1f), 46.dp, 14.5.sp) { com.nikalbazu.ids.core.Updater.installIfReady() }
                        }
                    }
                    Card(Modifier.weight(0.9f)) {
                        T("Pantalla inferior", 19.sp, FontWeight.ExtraBold)
                        val displays = remember(tick) { ctx.getSystemService(DisplayManager::class.java).displays.toList() }
                        displays.forEach { d ->
                            Pill("${d.displayId} · ${d.name} (${d.mode.physicalWidth}×${d.mode.physicalHeight})",
                                s.bottomDisplay == d.displayId, Modifier.fillMaxWidth(), 44.dp, 14.sp) {
                                Store.update { it.copy(bottomDisplay = d.displayId) }
                            }
                        }
                        T("Si no eliges, se usa automáticamente la pantalla secundaria.", 13.5.sp, FontWeight.Medium, t.mu)
                    }
                }

                // Herramientas avanzadas y diagnóstico (plegable para mantener la portada pulcra)
                Pill(if (showDiag) "Ocultar diagnóstico y opciones avanzadas ▲" else "Mostrar diagnóstico y opciones avanzadas ▼", false, Modifier.fillMaxWidth(), 48.dp, 15.sp) {
                    showDiag = !showDiag
                }

                if (showDiag) {
                    Card {
                        T("Revisión completa de la consola", 19.sp, FontWeight.ExtraBold)
                        T("Prueba ventilador, rendimiento, brillo, CPU/GPU y luces (~20 s). Guarda el reporte en Descargas › IDS › revision.txt.", 14.5.sp, FontWeight.Medium, t.mu, maxLines = 3)
                        var auditing by remember { mutableStateOf(false) }
                        val auditDone = remember(tick) { Helper.auditDone() }
                        Pill(if (auditing && !auditDone) "Revisando… no cierres la app" else "Ejecutar revisión", !auditing || auditDone, Modifier.fillMaxWidth(), 48.dp) {
                            auditing = true; Helper.send("audit")
                        }
                        if (auditing && auditDone) {
                            val res = remember(tick) { Helper.auditSummary() }
                            T(res, 13.5.sp, FontWeight.SemiBold, if (res.contains("FALLA")) t.v[0] else t.v[1], maxLines = 20)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Card(Modifier.weight(1.2f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                T("Diagnóstico de luces", 18.sp, FontWeight.Bold, modifier = Modifier.weight(1f))
                                Pill("Actualizar", false, Modifier.width(140.dp), 42.dp, 14.sp) { Helper.send("diag") }
                            }
                            T(diag.ifBlank { "Sin datos aún." }, 13.5.sp, FontWeight.Medium, t.mu, maxLines = 18)
                        }
                        Card(Modifier.weight(0.8f)) {
                            T("Soporte", 18.sp, FontWeight.Bold)
                            T("Errores pendientes: $reports", 14.5.sp, FontWeight.Medium, t.mu)
                            Pill("Ver Releases en GitHub", false, Modifier.fillMaxWidth(), 46.dp, 14.5.sp) {
                                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${BuildConfig.REPO}/releases")))
                            }
                            Pill("Reiniciar conexión", false, Modifier.fillMaxWidth(), 46.dp, 14.5.sp) {
                                Helper.stop(); Helper.ensureRunning()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Check(name: String, ok: Boolean, action: String?, onClick: () -> Unit) {
    val t = LocalTok.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val col = if (ok) t.v[1] else t.v[0]
        Box(Modifier.size(28.dp).clip(CircleShape).background(col.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            if (ok) Icon(Ico.CHECK, col, 16.dp, 2.5f) else T("!", 15.sp, FontWeight.ExtraBold, col)
        }
        T(name, 15.5.sp, FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (!ok && action != null) Pill(action, false, Modifier.width(150.dp), 42.dp, 14.sp, onClick)
    }
}
