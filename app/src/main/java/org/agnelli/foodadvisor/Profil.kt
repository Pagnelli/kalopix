package org.agnelli.foodadvisor

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/** Niveau d'activité : coefficient appliqué au métabolisme de base. */
enum class Activite(val id: String, val nom: String, val detail: String, val facteur: Double) {
    SEDENTAIRE("sedentaire", "Sédentaire", "Bureau, peu de marche", 1.2),
    LEGER("leger", "Peu actif", "Marche, sport 1 à 2 fois par semaine", 1.375),
    ACTIF("actif", "Actif", "Sport 3 à 5 fois par semaine", 1.55),
    TRES_ACTIF("tres-actif", "Très actif", "Sport intense ou métier physique", 1.725);

    companion object {
        fun parId(id: String?) = entries.firstOrNull { it.id == id } ?: LEGER
    }
}

/** Ce que la personne a dit d'elle au premier lancement ; modifiable dans le profil. */
data class Profil(
    val prenom: String,
    val femme: Boolean,
    val age: Int,
    val tailleCm: Int,
    val poidsDepart: Double,
    val poidsVise: Double,
    val activite: Activite,
) {
    /** Métabolisme de base, formule de Mifflin-St Jeor. */
    val metabolisme: Double get() = 10 * poidsDepart + 6.25 * tailleCm - 5 * age + if (femme) -161 else 5

    /** Dépense du jour, activité comprise. */
    val depense: Double get() = metabolisme * activite.facteur

    /**
     * Objectif conseillé : 500 kcal de moins pour perdre (environ 0,5 kg par semaine),
     * 300 de plus pour prendre, jamais sous 1 200 kcal (femme) ou 1 500 kcal (homme).
     */
    fun objectifConseille(poidsActuel: Double = poidsDepart): Int {
        val ecart = poidsVise - poidsActuel
        val cible = when {
            ecart < -0.5 -> depense - 500
            ecart > 0.5 -> depense + 300
            else -> depense
        }
        val plancher = if (femme) 1200.0 else 1500.0
        return (maxOf(cible, plancher) / 50).roundToInt() * 50
    }
}

object Profils {
    private fun p(c: Context) = c.getSharedPreferences("profil", Context.MODE_PRIVATE)

    fun lire(c: Context): Profil? {
        val s = p(c)
        if (!s.contains("prenom")) return null
        return Profil(
            s.getString("prenom", "") ?: "", s.getBoolean("femme", true), s.getInt("age", 40),
            s.getInt("taille", 165), s.getFloat("poids", 70f).toDouble(), s.getFloat("vise", 65f).toDouble(),
            Activite.parId(s.getString("activite", null)),
        )
    }

    fun ecrire(c: Context, v: Profil) {
        p(c).edit()
            .putString("prenom", v.prenom.trim()).putBoolean("femme", v.femme).putInt("age", v.age)
            .putInt("taille", v.tailleCm).putFloat("poids", v.poidsDepart.toFloat()).putFloat("vise", v.poidsVise.toFloat())
            .putString("activite", v.activite.id).apply()
    }
}

/** Une pesée : le jour et le poids en kilos. */
data class Pesee(val quand: Long, val kg: Double) {
    val jour: LocalDate get() = Instant.ofEpochMilli(quand).atZone(ZoneId.systemDefault()).toLocalDate()
}

/** Les pesées, dans un fichier JSON privé, de la plus ancienne à la plus récente. */
object Pesees {
    @Volatile private var cache: List<Pesee>? = null

    private fun fichier(c: Context) = File(c.filesDir, "pesees.json")

    @Synchronized
    fun toutes(c: Context): List<Pesee> {
        cache?.let { return it }
        val f = fichier(c)
        val liste = if (!f.exists()) emptyList() else runCatching {
            val a = JSONArray(f.readText())
            (0 until a.length()).map { a.getJSONObject(it).let { o -> Pesee(o.getLong("quand"), o.getDouble("kg")) } }
        }.getOrElse { emptyList() }
        cache = liste.sortedBy { it.quand }
        return cache!!
    }

    /** Une seule pesée par jour : la nouvelle remplace celle du même jour. */
    @Synchronized
    fun ajouter(c: Context, p: Pesee) = ecrire(c, (toutes(c).filter { it.jour != p.jour } + p).sortedBy { it.quand })

    @Synchronized
    fun supprimer(c: Context, p: Pesee) = ecrire(c, toutes(c).filter { it.quand != p.quand })

    fun derniere(c: Context): Pesee? = toutes(c).lastOrNull()

    private fun ecrire(c: Context, liste: List<Pesee>) {
        val a = JSONArray()
        liste.forEach { a.put(JSONObject().put("quand", it.quand).put("kg", it.kg)) }
        val f = fichier(c)
        val tmp = File(f.path + ".tmp")
        tmp.writeText(a.toString())
        tmp.renameTo(f)
        cache = liste
    }
}
