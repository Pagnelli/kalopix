package org.agnelli.foodadvisor

import android.app.DownloadManager
import android.content.Context
import android.os.SystemClock
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import org.json.JSONObject
import java.io.File

/** Les deux modèles proposés : même famille, même moteur, l'un plus précis, l'autre plus rapide. */
enum class Gemma(val id: String, val nom: String, val detail: String, val url: String, val octets: Long, val taille: String) {
    E4B(
        "gemma4-e4b", "Gemma 4 E4B", "Plus précis : recommandé",
        "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/main/gemma-4-E4B-it.litertlm",
        3_659_530_240L, "3,7 Go",
    ),
    E2B(
        "gemma4-e2b", "Gemma 4 E2B", "Deux à trois fois plus rapide, un peu moins fin",
        "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
        2_588_147_712L, "2,6 Go",
    );

    companion object {
        fun parId(id: String?) = entries.firstOrNull { it.id == id } ?: E4B
    }
}

/**
 * Les fichiers des modèles (Apache 2.0, communauté LiteRT de Google), téléchargés hors de l'APK.
 * Le modèle choisi dans les réglages est [actuel] ; chaque modèle a son propre téléchargement.
 */
object ModeleVision {
    @Volatile var actuel: Gemma = Gemma.E4B

    val NOM: String get() = actuel.nom

    fun dossier(c: Context): File = (c.getExternalFilesDir("models") ?: File(c.filesDir, "models")).apply { mkdirs() }
    fun fichier(c: Context, m: Gemma = actuel) = File(dossier(c), m.id + ".litertlm")
    private fun partiel(c: Context, m: Gemma) = File(dossier(c), m.id + ".litertlm.telechargement")

    fun installe(c: Context, m: Gemma = actuel): Boolean {
        verifier(c, m)
        return fichier(c, m).length() == m.octets
    }

    private fun prefs(c: Context) = c.getSharedPreferences("telechargement", Context.MODE_PRIVATE)
    private fun gestionnaire(c: Context) = c.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    // la 0.5 rangeait le téléchargement de E4B sous « id » et « erreur » : mêmes clés, rien n'est perdu
    private fun cleId(m: Gemma) = if (m == Gemma.E4B) "id" else "id-${m.id}"
    private fun cleErreur(m: Gemma) = if (m == Gemma.E4B) "erreur" else "erreur-${m.id}"

    class Suivi(val statut: Int, val recu: Long, val total: Long, val raison: Int)

    private fun suivi(c: Context, m: Gemma): Suivi? {
        val id = prefs(c).getLong(cleId(m), -1L).takeIf { it >= 0 } ?: return null
        return runCatching {
            gestionnaire(c).query(DownloadManager.Query().setFilterById(id))?.use { cur ->
                if (!cur.moveToFirst()) return null
                Suivi(
                    cur.getInt(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                    cur.getLong(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                    cur.getLong(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)),
                    cur.getInt(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)),
                )
            }
        }.getOrNull()
    }

    /** Termine un téléchargement fini ou échoué : renommage, ou message d'erreur gardé. */
    fun verifier(c: Context, m: Gemma = actuel) {
        val id = prefs(c).getLong(cleId(m), -1L).takeIf { it >= 0 } ?: return
        val s = suivi(c, m)
        when {
            s == null -> prefs(c).edit().remove(cleId(m)).putString(cleErreur(m), "téléchargement interrompu, relancez-le").apply()
            s.statut == DownloadManager.STATUS_SUCCESSFUL -> {
                val p = partiel(c, m)
                if (p.length() == m.octets && p.renameTo(fichier(c, m))) {
                    prefs(c).edit().remove(cleId(m)).remove(cleErreur(m)).apply()
                } else {
                    p.delete()
                    prefs(c).edit().remove(cleId(m)).putString(cleErreur(m), "fichier incomplet, relancez le téléchargement").apply()
                }
            }
            s.statut == DownloadManager.STATUS_FAILED -> {
                gestionnaire(c).remove(id)
                partiel(c, m).delete()
                prefs(c).edit().remove(cleId(m)).putString(cleErreur(m), "échec du téléchargement (${s.raison})").apply()
            }
        }
    }

    fun telecharger(c: Context, m: Gemma = actuel) {
        if (installe(c, m) || enTelechargement(c, m)) return
        partiel(c, m).delete()
        val r = DownloadManager.Request(android.net.Uri.parse(m.url))
            .setTitle("KaloPix · ${m.nom}")
            .setDescription("Modèle d'intelligence artificielle, ${m.taille}")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(false)
            .setAllowedOverRoaming(false)
            .setDestinationUri(android.net.Uri.fromFile(partiel(c, m)))
        val id = gestionnaire(c).enqueue(r)
        prefs(c).edit().putLong(cleId(m), id).remove(cleErreur(m)).apply()
    }

    fun enTelechargement(c: Context, m: Gemma = actuel): Boolean {
        verifier(c, m)
        return prefs(c).getLong(cleId(m), -1L) >= 0
    }

    fun progression(c: Context, m: Gemma = actuel): Float {
        val s = suivi(c, m) ?: return 0f
        return (s.recu.toFloat() / (if (s.total > 0) s.total else m.octets)).coerceIn(0f, 1f)
    }

    fun annuler(c: Context, m: Gemma = actuel) {
        val id = prefs(c).getLong(cleId(m), -1L)
        if (id >= 0) runCatching { gestionnaire(c).remove(id) }
        prefs(c).edit().remove(cleId(m)).apply()
        partiel(c, m).delete()
    }

    /** Libère la place d'un modèle qui ne sert plus. */
    fun supprimer(c: Context, m: Gemma) {
        if (Analyseur.charge == m) Analyseur.liberer()
        annuler(c, m)
        fichier(c, m).delete()
    }

    fun erreur(c: Context, m: Gemma = actuel): String? = prefs(c).getString(cleErreur(m), null)
}

/** Ce que le modèle a vu sur l'assiette. */
data class Propose(val nom: String, val grammes: Int, val confiance: String)

data class Proposition(
    val plat: String,
    val aliments: List<Propose>,
    val matiereGrasse: Int,
    val secondes: Double,
    val materiel: String,
    /** Dictée : moment du repas (« dejeuner »…), heure « 12:30 » et décalage en jours (-1 : hier), si la phrase les dit. */
    val moment: String = "",
    val heure: String = "",
    val decalageJours: Int = 0,
)

/** Gemma 4 E4B sur le téléphone : la photo et la consigne entrent, une liste d'aliments en JSON sort. */
object Analyseur {
    private var moteur: Engine? = null
    @Volatile var materiel: String = ""
        private set
    /** Modèle chargé en mémoire ; un autre choix dans les réglages oblige à recharger. */
    @Volatile var charge: Gemma? = null
        private set

    private const val SYSTEME =
        "Tu es diététicien. Tu estimes le contenu d'une assiette à partir d'une photo. " +
            "Tu réponds uniquement par un objet JSON valide, sans texte autour et sans bloc de code."

    private const val DEMANDE = """Regarde la photo.
Règle 1. Un plat composé courant se donne EN ENTIER, comme un seul aliment, sans le découper en ingrédients : pizza, hamburger, sandwich, quiche, tarte salée, lasagnes, croque-monsieur, kebab, couscous, paella, hachis parmentier. Exemples de noms : « Pizza jambon fromage », « Pizza margherita », « Hamburger », « Quiche lorraine », « Lasagnes à la viande ».
Règle 2. Une assiette faite d'éléments séparés se liste élément par élément : viande ou poisson, féculent, légume, sauce, pain, fromage, dessert, boisson. Ne liste jamais l'huile ou le beurre de cuisson comme un aliment : ils vont seulement dans "matiere_grasse".
Pour chaque aliment, donne :
- "nom" : un nom français simple, à la manière de la table CIQUAL (exemples : « Riz blanc, cuit », « Poulet, filet, grillé », « Haricot vert, cuit », « Frites », « Sauce béarnaise ») ;
- "grammes" : le poids estimé de la portion visible ;
- "confiance" : "haute", "moyenne" ou "faible".
Repères de poids : une assiette plate mesure environ 26 cm ; une pizza entière de 30 cm pèse 400 à 500 g, une part 100 à 150 g ; un hamburger, 200 à 250 g ; une portion de riz cuit, 150 à 250 g ; un steak, 100 à 150 g ; une tranche de pain, 30 g.
Ajoute "matiere_grasse" : les grammes probables d'huile ou de beurre de cuisson invisibles (5 à 10 g en général), seulement pour un aliment poêlé, sauté ou frit à la maison ; 0 pour un plat composé (règle 1) et dans le doute.
Ajoute "plat" : le nom du plat en quelques mots.
Réponds exactement dans ce format :
{"plat":"…","aliments":[{"nom":"…","grammes":0,"confiance":"haute"}],"matiere_grasse":0}"""

    private const val DEMANDE_DICTEE = """Voici ce qu'une personne dit avoir mangé, dicté à voix haute (la reconnaissance vocale peut avoir fait des fautes) :
« %s »
Liste chaque aliment ou plat cité, avec les mêmes règles qu'une photo :
- un plat composé courant (pizza, hamburger, sandwich, quiche, lasagnes, couscous…) se donne en entier, comme un seul aliment ;
- "nom" : un nom français simple, à la manière de la table CIQUAL (« Lentille, cuite », « Saucisse de Toulouse, cuite », « Yaourt nature ») ;
- "grammes" : le poids dit par la personne, sinon une portion habituelle (une saucisse de Toulouse cuite : 100 g ; un yaourt : 125 g ; une pomme : 150 g ; une assiette de lentilles cuites : 250 g ; un verre : 200 g) ;
- "confiance" : "haute" si la quantité est dite, sinon "moyenne".
Ajoute "matiere_grasse" : 0, sauf si la personne parle d'huile, de beurre ou de friture.
Ajoute "plat" : un nom court pour le repas.
Ajoute "moment" : "petit-dejeuner", "dejeuner", "gouter" ou "diner" si la phrase le dit (« ce midi » : dejeuner ; « ce soir » : diner), sinon "".
Ajoute "heure" : l'heure dite, au format "12:30", sinon "".
Ajoute "jour" : -1 si la personne dit « hier », sinon 0.
Réponds exactement dans ce format :
{"plat":"…","aliments":[{"nom":"…","grammes":0,"confiance":"haute"}],"matiere_grasse":0,"moment":"","heure":"","jour":0}"""

    /** Rang de la première configuration à essayer ; il avance quand une configuration échoue en calcul. */
    private var depart = 0

    // la puce graphique d'abord, le processeur en secours ; la vision suit le même ordre
    private val essais
        get() = listOf(
            Triple(Backend.GPU(), Backend.GPU(), "GPU"),
            Triple(Backend.CPU(), Backend.GPU(), "CPU + vision GPU"),
            Triple(Backend.CPU(), Backend.CPU(), "CPU"),
        )

    @Synchronized
    private fun charger(c: Context): Engine {
        if (charge != null && charge != ModeleVision.actuel) { liberer(); depart = 0 }
        moteur?.let { return it }
        val f = ModeleVision.fichier(c)
        if (!f.canRead()) throw IllegalStateException("le fichier du modèle n'est pas lisible : supprimez-le et téléchargez-le dans les réglages")
        val chemin = f.absolutePath
        val cache = File(c.cacheDir, "litertlm").apply { mkdirs() }.absolutePath
        var derniere: Throwable? = null
        for ((rang, essai) in essais.withIndex()) {
            if (rang < depart) continue
            val (texte, vision, nom) = essai
            try {
                val e = Engine(
                    EngineConfig(
                        modelPath = chemin, backend = texte, visionBackend = vision,
                        maxNumTokens = 4096, maxNumImages = 1, cacheDir = cache,
                    )
                )
                e.initialize()
                moteur = e
                charge = ModeleVision.actuel
                materiel = nom
                depart = rang
                return e
            } catch (t: Throwable) {
                derniere = t
            }
        }
        throw IllegalStateException("le modèle ne se charge pas : ${derniere?.message ?: "erreur inconnue"}", derniere)
    }

    @Synchronized
    fun liberer() {
        runCatching { moteur?.close() }
        moteur = null
        charge = null
    }

    /**
     * Analyse la photo. Une configuration qui se charge peut encore échouer au premier calcul
     * (bibliothèque graphique refusée) : on passe alors à la suivante, jusqu'au processeur seul.
     */
    @Synchronized
    fun analyser(c: Context, jpeg: ByteArray): Proposition =
        executer(c, Contents.of(Content.ImageBytes(jpeg), Content.Text(DEMANDE)), "la photo")

    /** Analyse une phrase dictée : mêmes règles et même format qu'une photo, plus le moment du repas. */
    @Synchronized
    fun analyserDictee(c: Context, phrase: String): Proposition =
        executer(c, Contents.of(Content.Text(DEMANDE_DICTEE.format(phrase.replace("»", "").replace("«", "")))), "la phrase")

    private fun executer(c: Context, demande: Contents, quoi: String): Proposition {
        if (!ModeleVision.installe(c)) throw IllegalStateException("modèle absent : installez-le dans les réglages")
        var derniere: Throwable? = null
        while (depart < essais.size) {
            val calcul = try {
                calculer(c, demande)
            } catch (t: Throwable) {
                derniere = t
                liberer()
                depart++
                null
            }
            // une réponse mal formée ne vient pas du matériel : elle ne fait pas changer de configuration
            if (calcul != null) return lire(calcul.first, calcul.second)
        }
        depart = 0
        throw IllegalStateException("le modèle n'a pas pu analyser $quoi : ${derniere?.message ?: "erreur inconnue"}", derniere)
    }

    private fun calculer(c: Context, demande: Contents): Pair<String, Double> {
        val e = charger(c)
        val conv = e.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(SYSTEME),
                samplerConfig = SamplerConfig(40, 0.95, 0.2, 0),
            )
        )
        try {
            val t0 = SystemClock.elapsedRealtime()
            val msg = conv.sendMessage(demande)
            val texte = msg.contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }
            val s = (SystemClock.elapsedRealtime() - t0) / 1000.0
            return texte to s
        } finally {
            conv.close()
        }
    }

    /** Lit la réponse : le premier objet JSON trouvé, même entouré de texte ou d'un bloc de code. */
    internal fun lire(texte: String, secondes: Double): Proposition {
        val debut = texte.indexOf('{')
        val fin = texte.lastIndexOf('}')
        if (debut < 0 || fin <= debut) throw IllegalStateException("réponse illisible du modèle : ${texte.take(200)}")
        val o = JSONObject(texte.substring(debut, fin + 1))
        val a = o.optJSONArray("aliments")
        val aliments = if (a == null) emptyList() else (0 until a.length()).mapNotNull {
            val x = a.optJSONObject(it) ?: return@mapNotNull null
            val nom = x.optString("nom").trim()
            if (nom.isEmpty()) null else Propose(nom, x.optDouble("grammes", 100.0).toInt().coerceIn(1, 2000), x.optString("confiance"))
        }
        return Proposition(
            o.optString("plat").trim(), aliments,
            o.optDouble("matiere_grasse", 0.0).toInt().coerceIn(0, 100), secondes, materiel,
            o.optString("moment").trim(), o.optString("heure").trim(), o.optInt("jour", 0).coerceIn(-7, 0),
        )
    }

    /** Rapproche chaque aliment vu d'un aliment de la table CIQUAL ; ajoute la matière grasse cachée. */
    fun enLignes(c: Context, p: Proposition): List<Ligne> {
        val lignes = p.aliments.map { v ->
            Ciqual.meilleur(c, v.nom)?.let { Ligne.depuis(it, v.grammes, v.nom, v.confiance) }
                ?: Ligne.inconnue(v.nom, v.grammes, v.confiance)
        }.toMutableList()
        // un plat composé contient déjà sa matière grasse ; une huile ou un beurre déjà listé non plus :
        // la matière grasse n'est comptée qu'une fois, et au plus 10 g (deux cuillères à café)
        val groupes = lignes.map { Ciqual.parCode(c, it.code)?.groupe }
        val compose = "Entrées et plats composés" in groupes
        val grasDejaListe = "Matières grasses" in groupes
        if (p.matiereGrasse > 0 && !compose && !grasDejaListe) {
            Ciqual.parCode(c, Ciqual.CODE_HUILE)?.let {
                lignes += Ligne.depuis(it, minOf(p.matiereGrasse, 10), "matière grasse de cuisson", "faible")
            }
        }
        return lignes
    }
}
