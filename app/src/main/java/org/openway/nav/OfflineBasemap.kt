package org.openway.nav

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal object OfflineBasemap {
    const val region = "Centro de São Paulo"
    const val attribution = "© OpenStreetMap · Protomaps"

    fun style(dark: Boolean, archiveUri: String): String {
        val land = if (dark) "#202b34" else "#f2eee5"
        val park = if (dark) "#273e38" else "#d9e8cb"
        val water = if (dark) "#315267" else "#abcddf"
        val building = if (dark) "#3a4750" else "#e1d7cb"
        val casing = if (dark) "#182128" else "#c9beb0"
        val street = if (dark) "#697782" else "#ffffff"
        val major = if (dark) "#b49168" else "#f9dca9"
        return """
            {
              "version":8,
              "sources":{
                "pilot":{
                  "type":"vector",
                  "url":"pmtiles://$archiveUri",
                  "attribution":"© OpenStreetMap · Protomaps"
                }
              },
              "layers":[
                {"id":"background","type":"background","paint":{"background-color":"$land"}},
                {"id":"nature","type":"fill","source":"pilot","source-layer":"landcover",
                 "paint":{"fill-color":"$park"}},
                {"id":"parks","type":"fill","source":"pilot","source-layer":"landuse",
                 "filter":["in",["get","kind"],["literal",["park","garden","forest","nature_reserve","recreation_ground"]]],
                 "paint":{"fill-color":"$park"}},
                {"id":"water","type":"fill","source":"pilot","source-layer":"water",
                 "paint":{"fill-color":"$water"}},
                {"id":"buildings","type":"fill","source":"pilot","source-layer":"buildings","minzoom":14,
                 "paint":{"fill-color":"$building"}},
                {"id":"street-casing","type":"line","source":"pilot","source-layer":"roads",
                 "filter":["in",["get","kind"],["literal",["highway","major_road","minor_road"]]],
                 "layout":{"line-cap":"round","line-join":"round"},
                 "paint":{"line-color":"$casing","line-width":["interpolate",["linear"],["zoom"],10,1.5,15,5,18,14]}},
                {"id":"streets","type":"line","source":"pilot","source-layer":"roads",
                 "filter":["in",["get","kind"],["literal",["highway","major_road","minor_road"]]],
                 "layout":{"line-cap":"round","line-join":"round"},
                 "paint":{"line-color":["match",["get","kind"],["highway","major_road"],"$major","$street"],
                          "line-width":["interpolate",["linear"],["zoom"],10,0.7,15,3.4,18,11]}}
              ]
            }
        """.trimIndent()
    }
}

internal suspend fun offlineArchiveUri(context: Context): String? =
    withContext(Dispatchers.IO) {
        val archive = File(context.noBackupFilesDir, "centro-sp-20261215.pmtiles")
        if (!archive.isFile) {
            val atomic = AtomicFile(archive)
            val output = try { atomic.startWrite() } catch (_: IOException) { return@withContext null }
            try {
                context.assets.open("centro-sp.pmtiles").use { it.copyTo(output) }
                atomic.finishWrite(output)
            } catch (_: IOException) {
                atomic.failWrite(output)
                return@withContext null
            }
        }
        Uri.fromFile(archive).toString()
    }
