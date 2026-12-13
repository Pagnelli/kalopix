package org.agnelli.foodadvisor

import android.content.Context
import java.text.Normalizer

/** Un aliment de la table CIQUAL : valeurs pour 100 g. */
data class Aliment(
    val code: Int,
    val nom: String,
    val groupe: String,
    val kcal: Double,
    val proteines: Double,
    val glucides: Double,
    val lipides: Double,
    val fibres: Double,
) {
    /** Mots normalisés du nom, calculés une fois au chargement, pour la recherche. */
    @Transient internal var mots: List<String> = emptyList()
}

/**
 * Table CIQUAL 2025 de l'ANSES (licence CC BY 4.0), réduite à 3 341 aliments dans assets/ciqual.tsv
 * par outils/construire_ciqual.py. Les calories viennent toujours d'ici, jamais du modèle d'IA.
 */
object Ciqual {
    @Volatile private var tous: List<Aliment>? = null
    private var index: Map<Int, Aliment> = emptyMap()

    /** Huile végétale (aliment moyen) : matière grasse de cuisson invisible sur la photo. */
    const val CODE_HUILE = 17001

    fun charger(c: Context): List<Aliment> {
        tous?.let { return it }
        synchronized(this) {
            tous?.let { return it }
            val liste = ArrayList<Aliment>(3400)
            c.assets.open("ciqual.tsv").bufferedReader(Charsets.UTF_8).useLines { lignes ->
                for (l in lignes) {
                    if (l.startsWith("#") || l.startsWith("code\t")) continue
                    val p = l.split('\t')
                    if (p.size < 8) continue
                    val code = p[0].toIntOrNull() ?: continue
                    val kcal = p[3].toDoubleOrNull() ?: continue
                    val a = Aliment(
                        code, p[1], p[2], kcal,
                        p[4].toDoubleOrNull() ?: 0.0, p[5].toDoubleOrNull() ?: 0.0,
                        p[6].toDoubleOrNull() ?: 0.0, p[7].toDoubleOrNull() ?: 0.0,
                    )
                    a.mots = mots(a.nom)
                    liste += a
                }
            }
            index = liste.associateBy { it.code }
            tous = liste
            return liste
        }
    }

    fun parCode(c: Context, code: Int): Aliment? {
        charger(c)
        return index[code]
    }

    // ---- recherche approchée ------------------------------------------------------------------

    private val vides = setOf(
        "de", "du", "des", "la", "le", "les", "au", "aux", "et", "en", "avec", "un", "une",
        "ou", "type", "moyen", "aliment", "portion", "assiette",
    )

    /** Ces mots désignent un état que le modèle ne voit presque jamais sur une assiette servie. */
    private val etatsRares = setOf("cru", "sec", "seche", "deshydrate", "poudre", "surgele", "appertise", "conserve", "egoutte")

    /** Variantes commerciales : écartées sauf si la demande les cite. */
    private val variantes = setOf("bio", "label", "rouge", "enrichi", "allege", "reduit")

    fun normaliser(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace("œ", "oe")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    fun mots(s: String): List<String> =
        normaliser(s).split(' ').filter { it.length > 1 && it !in vides }.map(::racine)

    private fun racine(m: String) = if (m.length > 3 && (m.endsWith("s") || m.endsWith("x"))) m.dropLast(1) else m

    /** Aliments les plus proches d'un nom libre (« riz blanc cuit »), le meilleur d'abord. */
    fun chercher(c: Context, requete: String, n: Int = 40): List<Aliment> {
        val q = mots(requete)
        if (q.isEmpty()) return emptyList()
        val qs = q.toSet()
        return charger(c).asSequence()
            .map { it to score(q, qs, it.mots) }
            .filter { it.second > 0.5 }
            .sortedByDescending { it.second }
            .take(n)
            .map { it.first }
            .toList()
    }

    fun meilleur(c: Context, nom: String): Aliment? = chercher(c, nom, 1).firstOrNull()

    /** Mots de cuisson ou d'état : utiles pour départager, trop faibles pour décider seuls. */
    private val faibles = setOf("cuit", "cuite", "cuisine", "chaud", "froid", "nature", "maison", "fait", "entier", "entiere", "part", "tranche")

    private fun score(q: List<String>, qs: Set<String>, m: List<String>): Double {
        if (m.isEmpty()) return 0.0
        var s = 0.0
        var trouves = 0
        var forts = 0
        for (w in q) {
            when {
                w in faibles -> if (w in m) s += 0.5
                w in m -> { s += 2.0; trouves++; forts++ }
                w.length >= 3 && m.any { it.startsWith(w) || (it.length >= 4 && w.startsWith(it)) } -> { s += 1.0; trouves++ }
            }
        }
        if (trouves == 0 || forts + trouves == 0) return 0.0
        val premier = q.firstOrNull { it !in faibles } ?: q[0]
        if (m[0] == premier || m[0].startsWith(premier)) s += 1.5
        for (x in m) {
            if (x in etatsRares && x !in qs) s -= 1.2
            if (x in variantes && x !in qs) s -= 0.6
        }
        s -= 0.08 * (m.size - trouves) // à score égal, le nom le plus simple l'emporte
        s += 0.5 * trouves / q.size
        return s
    }
}
