package org.agnelli.foodadvisor

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Mises à jour depuis kalopix.agnelli.org. Le serveur publie version.json :
 * {"versionCode", "versionName", "fichier", "octets", "notes"} et l'APK dans apk/.
 * L'application télécharge l'APK elle-même ; Android demande ensuite de confirmer l'installation.
 */
object MiseAJour {
    const val SITE = "https://kalopix.agnelli.org/"
    private const val INTERVALLE = 3_600_000L

    data class Version(val code: Int, val nom: String, val url: String, val octets: Long, val notes: String)

    private fun prefs(c: Context) = c.getSharedPreferences("mise-a-jour", Context.MODE_PRIVATE)
    private fun gestionnaire(c: Context) = c.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    /** Version plus récente que celle installée, ou null. Appel réseau : hors du fil principal. */
    fun verifier(c: Context, forcer: Boolean = false): Version? {
        val p = prefs(c)
        if (!forcer && System.currentTimeMillis() - p.getLong("derniere", 0L) < INTERVALLE) return disponible(c)
        runCatching {
            val cx = URL(SITE + "version.json").openConnection() as HttpURLConnection
            cx.connectTimeout = 8_000
            cx.readTimeout = 8_000
            cx.useCaches = false
            cx.setRequestProperty("User-Agent", "KaloPix/${BuildConfig.VERSION_NAME} (Android)")
            val o = try {
                JSONObject(cx.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
            } finally {
                cx.disconnect()
            }
            p.edit().putLong("derniere", System.currentTimeMillis()).putString("json", o.toString()).apply()
        }
        return disponible(c)
    }

    /** Ce que la dernière vérification a trouvé, sans appel réseau. */
    fun disponible(c: Context): Version? {
        val o = prefs(c).getString("json", null)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return null
        val fichier = o.optString("fichier")
        val v = Version(o.optInt("versionCode"), o.optString("versionName"), SITE + "apk/" + fichier, o.optLong("octets"), o.optString("notes"))
        return v.takeIf { it.code > BuildConfig.VERSION_CODE && fichier.endsWith(".apk") }
    }

    private fun fichier(c: Context, v: Version) =
        File((c.getExternalFilesDir("maj") ?: File(c.filesDir, "maj")).apply { mkdirs() }, "kalopix-${v.nom}.apk")

    /** Lance le téléchargement de l'APK par le gestionnaire d'Android. */
    fun telecharger(c: Context, v: Version) {
        val f = fichier(c, v)
        if (f.length() == v.octets && v.octets > 0) return
        // les APK des versions précédentes ne servent plus
        f.parentFile?.listFiles()?.filter { it.name.endsWith(".apk") }?.forEach { it.delete() }
        val r = DownloadManager.Request(Uri.parse(v.url))
            .setTitle("KaloPix ${v.nom}")
            .setDescription("Mise à jour de l'application")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setDestinationUri(Uri.fromFile(f))
        // l'identifiant du téléchargement est rangé avec sa version : celui d'une version précédente ne compte plus
        prefs(c).edit().putLong("telechargement", gestionnaire(c).enqueue(r)).putString("telechargement-version", v.nom).apply()
    }

    /**
     * Progression de 0 à 1 ; 1 seulement quand le fichier de CETTE version est complet sur le téléphone ;
     * -1 en cas d'échec. (Bogue jusqu'à la 0.11 : le téléchargement réussi de la version précédente comptait,
     * et l'installeur s'ouvrait sur un fichier absent.)
     */
    fun progression(c: Context, v: Version): Float {
        val f = fichier(c, v)
        if (v.octets > 0 && f.length() == v.octets) return 1f
        val p = prefs(c)
        if (p.getString("telechargement-version", null) != v.nom) return 0f
        val id = p.getLong("telechargement", -1L).takeIf { it >= 0 } ?: return 0f
        return runCatching {
            gestionnaire(c).query(DownloadManager.Query().setFilterById(id))?.use { cur ->
                if (!cur.moveToFirst()) return 0f
                val statut = cur.getInt(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                val recu = cur.getLong(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                when (statut) {
                    DownloadManager.STATUS_FAILED -> -1f
                    // terminé mais fichier incomplet ou absent : échec, on retéléchargera
                    DownloadManager.STATUS_SUCCESSFUL -> if (fichierPret(c, v)) 1f else -1f
                    else -> if (v.octets > 0) (recu.toFloat() / v.octets).coerceIn(0f, 0.99f) else 0f
                }
            } ?: 0f
        }.getOrElse { 0f }
    }

    /** Le fichier de cette version est-il complet sur le téléphone ? */
    fun fichierPret(c: Context, v: Version): Boolean {
        val f = fichier(c, v)
        return f.isFile && f.length() > 0 && (v.octets <= 0 || f.length() == v.octets)
    }

    /**
     * Ouvre l'installeur d'Android sur l'APK téléchargé. La première fois, Android demande
     * d'autoriser KaloPix à installer des applications : on ouvre alors ce réglage.
     */
    fun installer(c: Context, v: Version): Boolean {
        if (Build.VERSION.SDK_INT >= 26 && !c.packageManager.canRequestPackageInstalls()) {
            c.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return false
        }
        if (!fichierPret(c, v)) return false
        val uri = FileProvider.getUriForFile(c, c.packageName + ".fichiers", fichier(c, v))
        c.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return true
    }
}
