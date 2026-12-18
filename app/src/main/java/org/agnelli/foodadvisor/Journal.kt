package org.agnelli.foodadvisor

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Les quatre moments de la journée ; le moment se déduit de l'heure de la photo. */
enum class TypeRepas(val id: String, val nom: String) {
    PETIT_DEJEUNER("petit-dejeuner", "Petit-déjeuner"),
    DEJEUNER("dejeuner", "Déjeuner"),
    GOUTER("gouter", "Goûter"),
    DINER("diner", "Dîner");

    companion object {
        fun parId(id: String?) = entries.firstOrNull { it.id == id } ?: DEJEUNER

        fun selonHeure(heure: Int, minute: Int): TypeRepas {
            val m = heure * 60 + minute
            return when {
                m < 10 * 60 + 30 -> PETIT_DEJEUNER
                m < 15 * 60 -> DEJEUNER
                m < 18 * 60 + 30 -> GOUTER
                else -> DINER
            }
        }
    }
}

/** Un aliment de l'assiette : code CIQUAL, poids en grammes et valeurs pour 100 g recopiées. */
data class Ligne(
    val code: Int,
    val nom: String,
    val grammes: Int,
    val kcal100: Double,
    val proteines100: Double,
    val glucides100: Double,
    val lipides100: Double,
    /** Nom proposé par le modèle, gardé pour comprendre une erreur de rapprochement. */
    val propose: String = "",
    /** « haute », « moyenne » ou « faible », selon le modèle ; vide pour une saisie à la main. */
    val confiance: String = "",
) {
    val kcal get() = grammes * kcal100 / 100.0
    val proteines get() = grammes * proteines100 / 100.0
    val glucides get() = grammes * glucides100 / 100.0
    val lipides get() = grammes * lipides100 / 100.0
    val aChoisir get() = code == 0

    companion object {
        fun depuis(a: Aliment, grammes: Int, propose: String = "", confiance: String = "") =
            Ligne(a.code, a.nom, grammes, a.kcal, a.proteines, a.glucides, a.lipides, propose, confiance)

        /** Le modèle a vu un aliment absent de la table : la ligne attend un choix. */
        fun inconnue(propose: String, grammes: Int, confiance: String) =
            Ligne(0, propose, grammes, 0.0, 0.0, 0.0, 0.0, propose, confiance)
    }
}

data class Repas(
    val id: Long,
    val quand: Long,
    val type: TypeRepas,
    val photo: String?,
    val plat: String,
    val lignes: List<Ligne>,
    val modele: String = "",
) {
    val kcal get() = lignes.sumOf { it.kcal }
    val jour: LocalDate get() = Instant.ofEpochMilli(quand).atZone(ZoneId.systemDefault()).toLocalDate()
}

/** Le journal des repas, dans un seul fichier JSON privé de l'application. */
object Journal {
    @Volatile private var cache: List<Repas>? = null

    private fun fichier(c: Context) = File(c.filesDir, "journal.json")

    @Synchronized
    fun tous(c: Context): List<Repas> {
        cache?.let { return it }
        val f = fichier(c)
        val liste = if (!f.exists()) emptyList() else runCatching {
            val a = JSONArray(f.readText())
            (0 until a.length()).map { lire(a.getJSONObject(it)) }
        }.getOrElse { emptyList() }
        cache = liste.sortedBy { it.quand }
        return cache!!
    }

    @Synchronized
    fun enregistrer(c: Context, r: Repas) {
        val liste = tous(c).filter { it.id != r.id } + r
        ecrire(c, liste.sortedBy { it.quand })
    }

    @Synchronized
    fun supprimer(c: Context, id: Long) {
        val r = tous(c).firstOrNull { it.id == id } ?: return
        r.photo?.let { File(it).delete() }
        ecrire(c, tous(c).filter { it.id != id })
    }

    fun duJour(c: Context, jour: LocalDate) = tous(c).filter { it.jour == jour }

    fun kcalDuJour(c: Context, jour: LocalDate) = duJour(c, jour).sumOf { it.kcal }

    private fun ecrire(c: Context, liste: List<Repas>) {
        val a = JSONArray()
        liste.forEach { a.put(json(it)) }
        val f = fichier(c)
        val tmp = File(f.path + ".tmp")
        tmp.writeText(a.toString())
        tmp.renameTo(f)
        cache = liste
    }

    private fun json(r: Repas) = JSONObject()
        .put("id", r.id).put("quand", r.quand).put("type", r.type.id)
        .put("photo", r.photo ?: "").put("plat", r.plat).put("modele", r.modele)
        .put("lignes", JSONArray().apply {
            r.lignes.forEach {
                put(
                    JSONObject().put("code", it.code).put("nom", it.nom).put("grammes", it.grammes)
                        .put("kcal100", it.kcal100).put("p100", it.proteines100).put("g100", it.glucides100)
                        .put("l100", it.lipides100).put("propose", it.propose).put("confiance", it.confiance)
                )
            }
        })

    private fun lire(o: JSONObject): Repas {
        val la = o.optJSONArray("lignes") ?: JSONArray()
        val lignes = (0 until la.length()).map {
            val l = la.getJSONObject(it)
            Ligne(
                l.optInt("code"), l.optString("nom"), l.optInt("grammes"), l.optDouble("kcal100", 0.0),
                l.optDouble("p100", 0.0), l.optDouble("g100", 0.0), l.optDouble("l100", 0.0),
                l.optString("propose"), l.optString("confiance"),
            )
        }
        return Repas(
            o.getLong("id"), o.getLong("quand"), TypeRepas.parId(o.optString("type")),
            o.optString("photo").ifBlank { null }, o.optString("plat"), lignes, o.optString("modele"),
        )
    }
}

/** Réglages : thème, objectif du jour. */
object Reglages {
    private fun p(c: Context) = c.getSharedPreferences("reglages", Context.MODE_PRIVATE)

    fun theme(c: Context): String = p(c).getString("theme", "girly") ?: "girly"
    fun theme(c: Context, v: String) = p(c).edit().putString("theme", v).apply()

    fun mascotte(c: Context): String = p(c).getString("mascotte", "fraise") ?: "fraise"
    fun mascotte(c: Context, v: String) = p(c).edit().putString("mascotte", v).apply()

    /** Vrai quand l'objectif a été fixé à la main : il n'est plus recalculé d'après le profil. */
    fun objectifManuel(c: Context): Boolean = p(c).getBoolean("objectif-manuel", false)
    fun objectifManuel(c: Context, v: Boolean) = p(c).edit().putBoolean("objectif-manuel", v).apply()

    fun modele(c: Context): String = p(c).getString("modele", Gemma.E4B.id) ?: Gemma.E4B.id
    fun modele(c: Context, v: String) = p(c).edit().putString("modele", v).apply()

    fun objectif(c: Context): Int = p(c).getInt("objectif", 2000)
    fun objectif(c: Context, v: Int) = p(c).edit().putInt("objectif", v).apply()

    /** Vrai : les calories du sport s'ajoutent à l'objectif du jour. Éteint par défaut (décision de Philippe, 13/12/2026). */
    fun sportAjoute(c: Context): Boolean = p(c).getBoolean("sport-ajoute", false)
    fun sportAjoute(c: Context, v: Boolean) = p(c).edit().putBoolean("sport-ajoute", v).apply()

    /** Notification du soir pour les séances prévues sans réponse. */
    fun rappelSport(c: Context): Boolean = p(c).getBoolean("rappel-sport", false)
    fun rappelSport(c: Context, v: Boolean) = p(c).edit().putBoolean("rappel-sport", v).apply()
}
