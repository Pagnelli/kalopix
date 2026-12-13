package org.agnelli.foodadvisor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Photos des assiettes : prise de vue, import depuis la galerie, réduction pour le modèle. */
object Photos {
    fun dossier(c: Context) = File(c.filesDir, "photos").apply { mkdirs() }

    /** Fichier où l'appareil photo écrit la prise de vue, avant copie dans le journal. */
    fun fichierPrise(c: Context) = File(File(c.cacheDir, "prises").apply { mkdirs() }, "prise.jpg")

    fun uriPrise(c: Context): Uri = FileProvider.getUriForFile(c, c.packageName + ".fichiers", fichierPrise(c))

    /** Photo gardée dans le journal, heure du repas et image réduite pour le modèle. */
    class Importee(val chemin: String, val quand: Long, val pourModele: ByteArray, val dateTrouvee: Boolean)

    /**
     * Copie la photo dans le journal. Une photo de la galerie garde l'heure de la prise de vue
     * (EXIF, sinon la médiathèque) : une assiette photographiée à midi se saisit le soir.
     */
    fun importer(c: Context, source: Uri, depuisGalerie: Boolean): Importee {
        val octets = c.contentResolver.openInputStream(source)?.use { it.readBytes() }
            ?: throw IllegalStateException("photo illisible")
        val exif = runCatching { ExifInterface(ByteArrayInputStream(octets)) }.getOrNull()
        val dateGalerie = if (depuisGalerie) dateExif(exif) ?: dateMediatheque(c, source) else null
        val quand = dateGalerie ?: System.currentTimeMillis()

        val image = tourner(decoder(octets, 1600) ?: throw IllegalStateException("format d'image inconnu"), exif?.rotationDegrees ?: 0)
        val f = File(dossier(c), "${System.currentTimeMillis()}.jpg")
        f.outputStream().use { reduire(image, 1280).compress(Bitmap.CompressFormat.JPEG, 85, it) }
        val pourModele = ByteArrayOutputStream().also { reduire(image, 896).compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
        return Importee(f.absolutePath, quand, pourModele, dateGalerie != null)
    }

    /** Image réduite pour l'affichage (vignettes, en-tête de l'analyse). */
    fun vignette(chemin: String, cote: Int): Bitmap? = runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(chemin, o)
        var ech = 1
        while (maxOf(o.outWidth, o.outHeight) / (ech * 2) >= cote) ech *= 2
        BitmapFactory.decodeFile(chemin, BitmapFactory.Options().apply { inSampleSize = ech })
    }.getOrNull()

    /** Copie réduite d'une photo du journal, pour un plat repris depuis « Mes assiettes ». */
    fun copieReduite(c: Context, chemin: String?, cote: Int = 640): String? {
        chemin ?: return null
        val b = vignette(chemin, cote) ?: return null
        val f = File(dossier(c), "${System.currentTimeMillis()}-reprise.jpg")
        f.outputStream().use { reduire(b, cote).compress(Bitmap.CompressFormat.JPEG, 80, it) }
        return f.absolutePath
    }

    /** Relit pour le modèle une photo déjà rangée dans le journal (nouvelle analyse). */
    fun pourModele(chemin: String): ByteArray? {
        val b = vignette(chemin, 896) ?: return null
        return ByteArrayOutputStream().also { reduire(b, 896).compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }

    private fun decoder(octets: ByteArray, cote: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(octets, 0, octets.size, o)
        var ech = 1
        while (maxOf(o.outWidth, o.outHeight) / (ech * 2) >= cote) ech *= 2
        return BitmapFactory.decodeByteArray(octets, 0, octets.size, BitmapFactory.Options().apply { inSampleSize = ech })
    }

    private fun tourner(b: Bitmap, degres: Int): Bitmap {
        if (degres == 0) return b
        val m = Matrix().apply { postRotate(degres.toFloat()) }
        return Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
    }

    private fun reduire(b: Bitmap, cote: Int): Bitmap {
        val grand = maxOf(b.width, b.height)
        if (grand <= cote) return b
        val r = cote.toFloat() / grand
        return Bitmap.createScaledBitmap(b, (b.width * r).toInt(), (b.height * r).toInt(), true)
    }

    private val formatExif = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")

    /** Heure locale de la prise de vue, telle que l'appareil l'a écrite. */
    private fun dateExif(exif: ExifInterface?): Long? {
        exif ?: return null
        val s = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
            ?: exif.getAttribute(ExifInterface.TAG_DATETIME) ?: return null
        return runCatching {
            LocalDateTime.parse(s.trim(), formatExif).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }.getOrNull()
    }

    private fun dateMediatheque(c: Context, uri: Uri): Long? = runCatching {
        c.contentResolver.query(uri, arrayOf(MediaStore.Images.ImageColumns.DATE_TAKEN), null, null, null)?.use {
            if (it.moveToFirst() && !it.isNull(0)) it.getLong(0).takeIf { v -> v > 0 } else null
        }
    }.getOrNull()
}
