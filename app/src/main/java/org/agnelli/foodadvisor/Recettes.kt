package org.agnelli.foodadvisor

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Une recette : un repas gardé sous un nom, pour le reprendre d'un geste. */
data class Recette(val id: Long, val nom: String, val photo: String?, val lignes: List<Ligne>) {
    val kcal get() = lignes.sumOf { it.kcal }
}

/** Les recettes, dans un fichier JSON privé, par ordre alphabétique. */
object Recettes {
    @Volatile private var cache: List<Recette>? = null

    private fun fichier(c: Context) = File(c.filesDir, "recettes.json")

    @Synchronized
    fun toutes(c: Context): List<Recette> {
        cache?.let { return it }
        val f = fichier(c)
        val liste = if (!f.exists()) emptyList() else runCatching {
            val a = JSONArray(f.readText())
            (0 until a.length()).map { lire(a.getJSONObject(it)) }
        }.getOrElse { emptyList() }
        cache = liste.sortedBy { Ciqual.normaliser(it.nom) }
        return cache!!
    }

    /** Une recette du même nom est remplacée. */
    @Synchronized
    fun enregistrer(c: Context, r: Recette) =
        ecrire(c, (toutes(c).filter { !it.nom.equals(r.nom, ignoreCase = true) } + r).sortedBy { Ciqual.normaliser(it.nom) })

    @Synchronized
    fun supprimer(c: Context, r: Recette) {
        r.photo?.let { File(it).delete() }
        ecrire(c, toutes(c).filter { it.id != r.id })
    }

    private fun ecrire(c: Context, liste: List<Recette>) {
        val a = JSONArray()
        liste.forEach { r ->
            a.put(
                JSONObject().put("id", r.id).put("nom", r.nom).put("photo", r.photo ?: "")
                    .put("lignes", JSONArray().apply {
                        r.lignes.forEach {
                            put(
                                JSONObject().put("code", it.code).put("nom", it.nom).put("grammes", it.grammes)
                                    .put("kcal100", it.kcal100).put("p100", it.proteines100).put("g100", it.glucides100)
                                    .put("l100", it.lipides100)
                            )
                        }
                    })
            )
        }
        val f = fichier(c)
        val tmp = File(f.path + ".tmp")
        tmp.writeText(a.toString())
        tmp.renameTo(f)
        cache = liste
    }

    private fun lire(o: JSONObject): Recette {
        val la = o.optJSONArray("lignes") ?: JSONArray()
        return Recette(
            o.getLong("id"), o.optString("nom"), o.optString("photo").ifBlank { null },
            (0 until la.length()).map {
                val l = la.getJSONObject(it)
                Ligne(
                    l.optInt("code"), l.optString("nom"), l.optInt("grammes"), l.optDouble("kcal100", 0.0),
                    l.optDouble("p100", 0.0), l.optDouble("g100", 0.0), l.optDouble("l100", 0.0),
                )
            },
        )
    }
}
