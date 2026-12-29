package fr.meteoverif

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.io.File

/**
 * Nettoie le téléchargement de mise à jour uniquement après que Android a confirmé
 * le remplacement réussi de cette application.
 */
class UpdateInstalledReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        val prefs = context.getSharedPreferences("meteo_preferences", Context.MODE_PRIVATE)
        val downloadId = prefs.getLong("update_download_id", -1L)
        if (downloadId < 0L) return

        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
        val removed = runCatching { manager?.remove(downloadId) ?: 0L }.getOrDefault(0L)
        if (removed <= 0L) return

        // Le fichier source est dans le répertoire externe privé de l'application.
        // Le fichier de préparation FileProvider est dans le cache interne.
        runCatching {
            File(context.cacheDir, "updates/MeteoVerif-update-install.apk").delete()
        }
        runCatching {
            File(context.cacheDir, "MeteoVerif-update-cleanup.apk").delete()
        }
        prefs.edit()
            .remove("update_download_id")
            .remove("pending_update_uri")
            .remove("update_permission_prompted")
            .remove("update_expected_sha256")
            .apply()
    }
}
