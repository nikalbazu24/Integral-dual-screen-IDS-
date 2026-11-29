package com.nikalbazu.ids.panel

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.nikalbazu.ids.core.Store
import com.nikalbazu.ids.priv.Device

/** Al encender la consola o actualizar IDS: inicia el servicio, aplica el perfil y abre IDS si está como predeterminado. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        runCatching {
            PanelService.send(context, PanelService.ACTION_BOOT)
            if ("boot" in Store.settings.value.automation && Store.settings.value.ct != "Stock") {
                Device.applyCaps(Store.settings.value.ct, Store.settings.value.caps)
            }
        }
    }
}
