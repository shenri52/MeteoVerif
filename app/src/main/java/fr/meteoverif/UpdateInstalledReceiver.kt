package fr.meteoverif

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Environment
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

        // La mise à jour a été installée : supprimer l'entrée DownloadManager si elle
        // existe encore, puis effacer aussi le fichier privé en cas d'entrée déjà expirée.
        if (downloadId >= 0L) {
            val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            runCatching { manager?.remove(downloadId) }
        }
        runCatching {
            File(
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                "MeteoVerif-update.apk"
            ).delete()
        }

        // Nettoyage indépendant de la présence de l'identifiant DownloadManager.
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
