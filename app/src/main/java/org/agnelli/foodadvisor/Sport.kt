package org.agnelli.foodadvisor

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * Un sport de la liste : intensité en MET (Compendium of Physical Activities, 2024).
 * Code 0 : sport saisi à la main, absent de la liste.
 */
data class Sport(val code: Int, val nom: String, val met: Double, val categorie: String = "", val mots: String = "") {
    companion object {
        /** Sport tapé à la main : intensité moyenne, les calories restent modifiables. */
        fun libre(nom: String) = Sport(0, nom.trim().replaceFirstChar { it.titlecase() }, 4.0, "Autre")
    }
}

/** La liste des sports, lue une fois dans assets/sports.tsv. */
object Sports {
    @Volatile private var liste: List<Sport>? = null

    fun tous(c: Context): List<Sport> {
        liste?.let { return it }
        synchronized(this) {
            liste?.let { return it }
            val l = c.assets.open("sports.tsv").bufferedReader(Charsets.UTF_8).readLines().drop(1)
                .mapNotNull { ligne ->
                    val t = ligne.split('\t')
                    if (t.size < 4) null
                    else Sport(t[0].toInt(), t[1], t[2].toDouble(), t[3], t.getOrElse(4) { "" })
                }
            liste = l
            return l
        }
    }

    fun parCode(c: Context, code: Int) = tous(c).firstOrNull { it.code == code }

    /**
     * Recherche par les premières lettres (« pil » → Pilates) ou par une description
     * (« cours avec élastiques ») : chaque mot tapé est cherché au début des mots du nom,
     * puis dans les mots associés.
     */
    fun chercher(c: Context, requete: String): List<Sport> {
        val mots = Ciqual.normaliser(requete).split(' ').filter { it.isNotEmpty() }
        if (mots.isEmpty()) return tous(c).sortedBy { Ciqual.normaliser(it.nom) }
        return tous(c).mapNotNull { s ->
            val nom = Ciqual.normaliser(s.nom).split(' ')
            val assoc = Ciqual.normaliser(s.mots + " " + s.categorie).split(' ')
            var score = 0
            var trouves = 0
            mots.forEachIndexed { i, m ->
                val dansNom = nom.any { it.startsWith(m) }
                val dansAssoc = m.length >= 3 && assoc.any { it.startsWith(m) || (m.length >= 5 && it.startsWith(m.take(5))) }
                if (dansNom) { score += if (i == 0 && nom.first().startsWith(m)) 6 else 4; trouves++ }
                else if (dansAssoc) { score += 2; trouves++ }
            }
            if (trouves == 0) null else s to (score * 10 + trouves * 3 - nom.size)
        }.sortedByDescending { it.second }.map { it.first }
    }
}

/** Calories dépensées au-delà du repos (déjà compté dans l'objectif) : (MET − 1) × kg × heures. */
fun kcalSport(met: Double, kg: Double, minutes: Int): Int =
    ((met - 1.0).coerceAtLeast(0.5) * kg * minutes / 60.0).roundToInt()

enum class StatutSeance(val id: String) {
    FAITE("faite"), ANNULEE("annulee");

    companion object { fun parId(id: String?) = entries.firstOrNull { it.id == id } ?: FAITE }
}

/** Une séance du journal : faite, ou annulée quand une séance programmée n'a pas eu lieu. */
data class Seance(
    val id: Long,
    val quand: Long,
    val sportCode: Int,
    val nom: String,
    val met: Double,
    val minutes: Int,
    val kcal: Int,
    val statut: StatutSeance = StatutSeance.FAITE,
    /** Le programme dont elle vient : la séance prévue ce jour-là est alors confirmée. */
    val programme: Long? = null,
) {
    val jour: LocalDate get() = Instant.ofEpochMilli(quand).atZone(ZoneId.systemDefault()).toLocalDate()
    val faite get() = statut == StatutSeance.FAITE
}

/** Une séance qui revient chaque semaine, les jours choisis, à la même heure. */
data class Programme(
    val id: Long,
    val sportCode: Int,
    val nom: String,
    val met: Double,
    val jours: Set<DayOfWeek>,
    /** Minutes depuis minuit. */
    val heure: Int,
    val minutes: Int,
    /** Calories saisies ; null : calcul d'après le poids du jour. */
    val kcal: Int?,
    /** Premier jour où la séance est prévue. */
    val debut: LocalDate,
) {
    val sport get() = Sport(sportCode, nom, met)
    fun moment(j: LocalDate): Long = j.atTime(LocalTime.of(heure / 60, heure % 60)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
}

/** Une séance prévue par un programme, un jour donné, pas encore confirmée. */
data class Prevue(val programme: Programme, val jour: LocalDate) {
    val quand get() = programme.moment(jour)
}

/** Séances et programmes, dans un seul fichier JSON privé de l'application. */
object Entrainements {
    private var seancesCache: List<Seance>? = null
    private var programmesCache: List<Programme>? = null

    private fun fichier(c: Context) = File(c.filesDir, "sport.json")

    @Synchronized
    private fun charger(c: Context) {
        if (seancesCache != null) return
        val f = fichier(c)
        val o = if (f.exists()) runCatching { JSONObject(f.readText()) }.getOrNull() else null
        val sa = o?.optJSONArray("seances") ?: JSONArray()
        val pa = o?.optJSONArray("programmes") ?: JSONArray()
        seancesCache = (0 until sa.length()).map { lireSeance(sa.getJSONObject(it)) }.sortedBy { it.quand }
        programmesCache = (0 until pa.length()).map { lireProgramme(pa.getJSONObject(it)) }
    }

    @Synchronized fun seances(c: Context): List<Seance> { charger(c); return seancesCache!! }
    @Synchronized fun programmes(c: Context): List<Programme> { charger(c); return programmesCache!! }

    @Synchronized
    fun enregistrer(c: Context, s: Seance) {
        // une seule réponse par séance prévue et par jour
        val reste = seances(c).filter { it.id != s.id && !(s.programme != null && it.programme == s.programme && it.jour == s.jour) }
        ecrire(c, (reste + s).sortedBy { it.quand }, programmes(c))
    }

    @Synchronized
    fun supprimer(c: Context, s: Seance) = ecrire(c, seances(c).filter { it.id != s.id }, programmes(c))

    @Synchronized
    fun enregistrer(c: Context, p: Programme) = ecrire(c, seances(c), programmes(c).filter { it.id != p.id } + p)

    /** Les séances déjà faites gardent leurs chiffres ; seules les prochaines disparaissent. */
    @Synchronized
    fun supprimer(c: Context, p: Programme) = ecrire(c, seances(c), programmes(c).filter { it.id != p.id })

    /** Réponse à une séance prévue : faite (avec les chiffres du programme) ou pas faite. */
    fun repondre(c: Context, pv: Prevue, faite: Boolean) {
        val pr = pv.programme
        val kcal = if (faite) pr.kcal ?: kcalSport(pr.met, kgPourSport(c), pr.minutes) else 0
        enregistrer(
            c, Seance(
                nouvelId(), pv.quand, pr.sportCode, pr.nom, pr.met, pr.minutes, kcal,
                if (faite) StatutSeance.FAITE else StatutSeance.ANNULEE, pr.id,
            )
        )
    }

    private var dernierId = 0L

    /** Identifiant unique, même pour deux réponses dans la même milliseconde. */
    @Synchronized
    fun nouvelId(): Long {
        dernierId = maxOf(dernierId + 1, System.currentTimeMillis())
        return dernierId
    }

    fun duJour(c: Context, j: LocalDate) = seances(c).filter { it.jour == j }

    fun kcalDuJour(c: Context, j: LocalDate) = duJour(c, j).filter { it.faite }.sumOf { it.kcal }

    /** Séances prévues ce jour-là et encore sans réponse. */
    fun prevues(c: Context, j: LocalDate): List<Prevue> {
        val repondus = duJour(c, j).mapNotNull { it.programme }.toSet()
        return programmes(c).filter { j.dayOfWeek in it.jours && !j.isBefore(it.debut) && it.id !in repondus }
            .map { Prevue(it, j) }.sortedBy { it.programme.heure }
    }

    /** La question « Êtes-vous allé au sport ? » : séances d'hier, et celles d'aujourd'hui dont l'heure est passée. */
    fun aConfirmer(c: Context, maintenant: Long = System.currentTimeMillis()): List<Prevue> {
        val aujourdhui = LocalDate.now()
        return prevues(c, aujourdhui.minusDays(1)) + prevues(c, aujourdhui).filter { it.quand <= maintenant }
    }

    /**
     * Les sports favoris : ceux des programmes et des séances faites, les plus pratiqués d'abord.
     * Ce sont eux que l'écran de saisie montre en premier.
     */
    fun favoris(c: Context, nombre: Int = 6): List<Sport> {
        val compte = LinkedHashMap<String, Pair<Sport, Double>>()
        fun ajouter(s: Sport, poids: Double) {
            val cle = s.nom.lowercase()
            val avant = compte[cle]
            compte[cle] = s to ((avant?.second ?: 0.0) + poids)
        }
        programmes(c).forEach { ajouter(it.sport, 3.0) }
        val depuis = System.currentTimeMillis() - 90L * 24 * 3600 * 1000
        seances(c).filter { it.faite }.forEach { ajouter(Sport(it.sportCode, it.nom, it.met), if (it.quand > depuis) 1.0 else 0.3) }
        return compte.values.sortedByDescending { it.second }.map { it.first }.take(nombre)
    }

    private fun ecrire(c: Context, seances: List<Seance>, programmes: List<Programme>) {
        val o = JSONObject()
            .put("seances", JSONArray().apply { seances.forEach { put(json(it)) } })
            .put("programmes", JSONArray().apply { programmes.forEach { put(json(it)) } })
        val f = fichier(c)
        val tmp = File(f.path + ".tmp")
        tmp.writeText(o.toString())
        tmp.renameTo(f)
        seancesCache = seances
        programmesCache = programmes
    }

    private fun json(s: Seance) = JSONObject()
        .put("id", s.id).put("quand", s.quand).put("code", s.sportCode).put("nom", s.nom).put("met", s.met)
        .put("minutes", s.minutes).put("kcal", s.kcal).put("statut", s.statut.id).put("programme", s.programme ?: 0L)

    private fun lireSeance(o: JSONObject) = Seance(
        o.getLong("id"), o.getLong("quand"), o.optInt("code"), o.optString("nom"), o.optDouble("met", 4.0),
        o.optInt("minutes"), o.optInt("kcal"), StatutSeance.parId(o.optString("statut")),
        o.optLong("programme").takeIf { it != 0L },
    )

    private fun json(p: Programme) = JSONObject()
        .put("id", p.id).put("code", p.sportCode).put("nom", p.nom).put("met", p.met)
        .put("jours", JSONArray().apply { p.jours.sorted().forEach { put(it.value) } })
        .put("heure", p.heure).put("minutes", p.minutes).put("kcal", p.kcal ?: -1).put("debut", p.debut.toString())

    private fun lireProgramme(o: JSONObject): Programme {
        val ja = o.optJSONArray("jours") ?: JSONArray()
        return Programme(
            o.getLong("id"), o.optInt("code"), o.optString("nom"), o.optDouble("met", 4.0),
            (0 until ja.length()).map { DayOfWeek.of(ja.getInt(it)) }.toSet(),
            o.optInt("heure", 9 * 60), o.optInt("minutes", 60), o.optInt("kcal", -1).takeIf { it >= 0 },
            runCatching { LocalDate.parse(o.optString("debut")) }.getOrElse { LocalDate.now() },
        )
    }
}
