package org.agnelli.foodadvisor

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.compose.material3.OutlinedTextField
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Les écrans de l'application. */
sealed interface Vue {
    data object Journee : Vue
    data object Analyse : Vue
    /** Remplacer la ligne [index] du brouillon, ou en ajouter une si index vaut -1. */
    data class Choix(val index: Int) : Vue
    data object Reglages : Vue
    data object Poids : Vue
    data object Profil : Vue
    /** « Mes assiettes » : reprendre un plat déjà enregistré. */
    data object Album : Vue
    data object Recettes : Vue
}

class MainActivity : ComponentActivity() {
    private var vue by mutableStateOf<Vue>(Vue.Journee)
    private var jour by mutableStateOf(LocalDate.now())
    private var brouillon by mutableStateOf<Brouillon?>(null)
    private var palette by mutableStateOf(Girly)
    private var mascotte by mutableStateOf(Mascotte.FRAISE)
    private var objectif by mutableIntStateOf(2000)
    /** Incrémenté à chaque changement du journal : les écrans relisent alors les repas. */
    private var version by mutableIntStateOf(0)

    private var modeleInstalle by mutableStateOf(false)
    private var enTelechargement by mutableStateOf(false)
    private var progression by mutableFloatStateOf(0f)
    private var tick by mutableIntStateOf(0)
    private var modeleChoisi by mutableStateOf(Gemma.E4B)

    private var profil by mutableStateOf<Profil?>(null)
    /** Mise à jour proposée par kalopix.agnelli.org, et sa progression (null : pas commencée). */
    private var maj by mutableStateOf<MiseAJour.Version?>(null)
    private var majProgression by mutableStateOf<Float?>(null)
    private var choixGalerie by mutableStateOf(false)
    /** Ligne que le code-barres remplacera (-1 : ajout). */
    private var cibleScan = -1
    /** Nom proposé pour « Enregistrer comme recette », null quand la fenêtre est fermée. */
    private var nomRecette by mutableStateOf<String?>(null)
    /** Saisie au clavier quand la reconnaissance vocale manque, null quand la fenêtre est fermée. */
    private var saisieDictee by mutableStateOf<String?>(null)
    private var etatMaj by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        palette = palette(Reglages.theme(this))
        mascotte = Mascotte.parId(Reglages.mascotte(this))
        objectif = Reglages.objectif(this)
        modeleChoisi = Gemma.parId(Reglages.modele(this))
        ModeleVision.actuel = modeleChoisi
        // la table se lit en tâche de fond dès le lancement : la première recherche est immédiate
        lifecycleScope.launch(Dispatchers.Default) { Ciqual.charger(this@MainActivity) }
        lireEtatModele()
        profil = Profils.lire(this)
        // premier lancement : on fait connaissance avant tout
        if (profil == null) vue = Vue.Profil
        maj = MiseAJour.disponible(this)
        recevoirPartage(intent)

        setContent {
            ThemeFood(palette) {
                SideEffect {
                    window.statusBarColor = palette.fond.toArgb()
                    window.navigationBarColor = palette.fond.toArgb()
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !palette.sombre
                        isAppearanceLightNavigationBars = !palette.sombre
                    }
                }

                val prise = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
                    if (ok) importer(Photos.uriPrise(this), depuisGalerie = false)
                }
                val galerie = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                    if (uri != null) importer(uri, depuisGalerie = true)
                }
                val scan = rememberLauncherForActivityResult(ScanContract()) { r ->
                    r.contents?.let { ajouterCodeBarres(it, cibleScan) }
                }
                val dictee = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
                    val phrase = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
                    if (!phrase.isNullOrBlank()) dicter(phrase)
                }
                val lancerScan = { cible: Int ->
                    cibleScan = cible
                    scan.launch(
                        ScanOptions().setDesiredBarcodeFormats(ScanOptions.EAN_13, ScanOptions.EAN_8, ScanOptions.UPC_A, ScanOptions.UPC_E)
                            .setPrompt("Visez le code-barres du produit").setBeepEnabled(false).setOrientationLocked(false)
                    )
                }
                val lancerDictee = {
                    val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
                        .putExtra(RecognizerIntent.EXTRA_PROMPT, "Qu'avez-vous mangé ? Par exemple : ce midi, des lentilles et deux saucisses")
                    runCatching { dictee.launch(i) }.onFailure { saisieDictee = "" }
                }

                nomRecette?.let { n ->
                    var nom by remember { mutableStateOf(n) }
                    AlertDialog(
                        onDismissRequest = { nomRecette = null },
                        title = { Text("Enregistrer comme recette") },
                        text = { OutlinedTextField(nom, { nom = it }, singleLine = true, label = { Text("Nom de la recette") }) },
                        confirmButton = { TextButton({ if (nom.isNotBlank()) { enregistrerRecette(nom.trim()); nomRecette = null } }) { Text("Enregistrer") } },
                        dismissButton = { TextButton({ nomRecette = null }) { Text("Annuler") } },
                    )
                }
                saisieDictee?.let { d ->
                    var phrase by remember { mutableStateOf(d) }
                    AlertDialog(
                        onDismissRequest = { saisieDictee = null },
                        title = { Text("Qu'avez-vous mangé ?") },
                        text = { OutlinedTextField(phrase, { phrase = it }, label = { Text("ce midi, des lentilles et deux saucisses") }) },
                        confirmButton = { TextButton({ if (phrase.isNotBlank()) { saisieDictee = null; dicter(phrase) } }) { Text("Analyser") } },
                        dismissButton = { TextButton({ saisieDictee = null }) { Text("Annuler") } },
                    )
                }

                BackHandler(vue != Vue.Journee) { retour() }

                // suivi du téléchargement de Gemma, quel que soit l'écran
                LaunchedEffect(enTelechargement) {
                    while (enTelechargement) {
                        delay(2000)
                        lireEtatModele()
                    }
                }

                val onglet = when (vue) {
                    Vue.Poids -> Onglet.POIDS
                    Vue.Profil -> Onglet.PROFIL
                    else -> Onglet.JOURNEE
                }
                val bas: @Composable () -> Unit = {
                    if (profil != null) BarreNavigation(onglet) { o ->
                        vue = when (o) {
                            Onglet.JOURNEE -> Vue.Journee
                            Onglet.POIDS -> Vue.Poids
                            Onglet.PROFIL -> Vue.Profil
                        }
                    }
                }

                // suivi du téléchargement d'une mise à jour, puis ouverture de l'installeur
                LaunchedEffect(majProgression != null && (majProgression ?: 0f) in 0f..0.999f) {
                    val v = maj ?: return@LaunchedEffect
                    while (majProgression != null && (majProgression ?: 0f) in 0f..0.999f) {
                        delay(1000)
                        majProgression = MiseAJour.progression(this@MainActivity, v)
                        if (majProgression == 1f) MiseAJour.installer(this@MainActivity, v)
                    }
                }

                if (choixGalerie) {
                    AlertDialog(
                        onDismissRequest = { choixGalerie = false },
                        title = { Text("Choisir une photo") },
                        text = { Text("Dans l'album du téléphone, ou parmi vos assiettes déjà enregistrées ?") },
                        confirmButton = {
                            TextButton({
                                choixGalerie = false
                                galerie.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }) { Text("Album du téléphone") }
                        },
                        dismissButton = { TextButton({ choixGalerie = false; vue = Vue.Album }) { Text("Mes assiettes") } },
                    )
                }

                when (val v = vue) {
                    Vue.Journee -> {
                        // lire version abonne l'écran : le journal est relu après chaque enregistrement
                        val repas = remember(version, jour) { Journal.duJour(this, jour) }
                        val semaine = remember(version, jour) {
                            (6 downTo 0).map { jour.minusDays(it.toLong()) }.map { it to Journal.kcalDuJour(this, it) }
                        }
                        EcranJournee(
                            jour = jour, repas = repas, semaine = semaine, objectif = objectif, mascotte = mascotte,
                            surJour = { d -> jour = jour.plusDays(d).coerceAtMost(LocalDate.now()) },
                            surPhoto = {
                                runCatching { prise.launch(Photos.uriPrise(this)) }
                                    .onFailure { dire("Aucune application d'appareil photo") }
                            },
                            surGalerie = { choixGalerie = true },
                            surSaisie = { saisieManuelle() },
                            surDicter = { lancerDictee() },
                            surRecettes = { vue = Vue.Recettes },
                            surOuvrir = { r -> ouvrir(r) },
                            surSupprimer = { r -> Journal.supprimer(this, r.id); version++ },
                            surReglages = { lireEtatModele(); vue = Vue.Reglages },
                            prenom = profil?.prenom ?: "",
                            entete = {
                                maj?.let { v ->
                                    BandeauMiseAJour(v, majProgression) { mettreAJour(v) }
                                }
                                if (!modeleInstalle) BandeauModele(remember(tick) { ModeleVision.enTelechargement(this@MainActivity) }, progression, ModeleVision.erreur(this@MainActivity)) {
                                    ModeleVision.telecharger(this@MainActivity); lireEtatModele()
                                }
                            },
                            bas = bas,
                        )
                    }
                    Vue.Poids -> {
                        val pesees = remember(version) { Pesees.toutes(this) }
                        EcranPoids(
                            profil = profil, pesees = pesees, mascotte = mascotte,
                            surAjouter = { kg -> Pesees.ajouter(this, Pesee(System.currentTimeMillis(), kg)); version++ },
                            surSupprimer = { pe -> Pesees.supprimer(this, pe); version++ },
                            bas = bas,
                        )
                    }
                    Vue.Profil -> {
                        val premier = profil == null
                        EcranProfil(
                            initial = profil, poidsActuel = remember(version) { Pesees.derniere(this)?.kg },
                            mascotte = mascotte, premierLancement = premier,
                            objectifManuel = if (Reglages.objectifManuel(this)) objectif else null,
                            surEnregistrer = { pr, m, o -> enregistrerProfil(pr, m, premier, o) },
                            surReglages = { lireEtatModele(); vue = Vue.Reglages },
                            bas = bas,
                        )
                    }
                    Vue.Recettes -> {
                        val liste = remember(version) { Recettes.toutes(this) }
                        EcranRecettes(
                            liste, surChoisir = { r -> reprendreRecette(r) },
                            surSupprimer = { r -> Recettes.supprimer(this, r); version++ },
                            surRetour = { vue = Vue.Journee },
                        )
                    }
                    Vue.Album -> {
                        val tous = remember(version) {
                            Journal.tous(this).sortedByDescending { it.quand }
                                .distinctBy { it.plat.ifBlank { it.lignes.joinToString { l -> l.nom } }.lowercase() }
                        }
                        EcranAlbum(tous, surChoisir = { r -> reprendre(r) }, surRetour = { vue = Vue.Journee })
                    }
                    Vue.Analyse -> {
                        val b = brouillon
                        if (b == null) {
                            LaunchedEffect(Unit) { vue = Vue.Journee }
                            return@ThemeFood
                        }
                        EcranAnalyse(
                            b = b, mascotte = mascotte,
                            surRetour = { retour() },
                            surType = { t -> brouillon = b.copy(type = t) },
                            surDate = { changerDate() },
                            surGrammes = { i, g -> brouillon = b.copy(lignes = b.lignes.mapIndexed { k, l -> if (k == i) l.copy(grammes = g) else l }) },
                            surChoisir = { i -> vue = Vue.Choix(i) },
                            surRetirer = { i -> brouillon = b.copy(lignes = b.lignes.filterIndexed { k, _ -> k != i }) },
                            surAjouter = { vue = Vue.Choix(-1) },
                            surScanner = { lancerScan(-1) },
                            surRecette = { nomRecette = b.plat.ifBlank { b.lignes.firstOrNull()?.nom?.substringBefore(',') ?: "" } },
                            surReanalyser = { reanalyser() },
                            surEnregistrer = { enregistrer() },
                        )
                    }
                    is Vue.Choix -> {
                        val b = brouillon
                        val depart = b?.lignes?.getOrNull(v.index)?.let { it.propose.ifBlank { it.nom } } ?: ""
                        EcranChoix(
                            depart = depart,
                            chercher = { q -> Ciqual.chercher(this, q) },
                            surScanner = { lancerScan(v.index) },
                            surChoisi = { a -> choisi(v.index, a) },
                            surRetour = { vue = Vue.Analyse },
                        )
                    }
                    Vue.Reglages -> {
                        EcranReglages(
                            palette = palette, mascotte = mascotte, objectif = objectif,
                            modeleChoisi = modeleChoisi, tick = tick, materiel = Analyseur.materiel,
                            surPalette = { t -> palette = t; Reglages.theme(this, t.id) },
                            surMascotte = { m -> mascotte = m; Reglages.mascotte(this, m.id) },
                            surObjectif = { o -> objectif = o; Reglages.objectif(this, o); Reglages.objectifManuel(this, true) },
                            surChoisirModele = { m ->
                                modeleChoisi = m; ModeleVision.actuel = m; Reglages.modele(this, m.id)
                                lireEtatModele()
                            },
                            surTelechargerModele = { m -> ModeleVision.telecharger(this, m); lireEtatModele() },
                            surAnnulerModele = { m -> ModeleVision.annuler(this, m); lireEtatModele() },
                            surSupprimerModele = { m -> ModeleVision.supprimer(this, m); lireEtatModele() },
                            surRetour = { vue = if (profil != null) Vue.Profil else Vue.Journee },
                            surVerifierMaj = { verifierMaj() },
                            etatMaj = etatMaj,
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        recevoirPartage(intent)
    }

    /** Photo partagée depuis la galerie ou une autre application : analyse immédiate. */
    private fun recevoirPartage(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val uri = if (android.os.Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
        intent.action = null // une rotation ou un retour ne relance pas l'import
        if (uri != null) importer(uri, depuisGalerie = true)
    }

    override fun onResume() {
        super.onResume()
        lireEtatModele()
        lifecycleScope.launch {
            val v = withContext(Dispatchers.IO) { MiseAJour.verifier(this@MainActivity) }
            if (v?.code != maj?.code) majProgression = null
            maj = v
        }
    }

    private fun verifierMaj() {
        etatMaj = "Recherche…"
        lifecycleScope.launch {
            val v = withContext(Dispatchers.IO) { MiseAJour.verifier(this@MainActivity, forcer = true) }
            maj = v
            etatMaj = if (v != null) "Version ${v.nom} disponible : le bandeau est sur l'écran du jour." else "Vous avez la dernière version."
            if (v != null) majProgression = null
        }
    }

    /** Code-barres lu : le produit vient d'Open Food Facts (ou du téléphone s'il a déjà été lu). */
    private fun ajouterCodeBarres(ean: String, index: Int) {
        lifecycleScope.launch {
            val produit = runCatching { withContext(Dispatchers.IO) { OpenFoodFacts.chercher(this@MainActivity, ean) } }
                .getOrElse { dire(it.message ?: "produit introuvable"); return@launch }
            val maintenant = System.currentTimeMillis()
            val b = brouillon ?: Brouillon(id = maintenant, photo = null, quand = maintenant, type = typeSelon(maintenant), etat = EtatAnalyse.FINIE)
            val l = produit.ligne()
            brouillon = if (index >= 0 && index < b.lignes.size) b.copy(lignes = b.lignes.mapIndexed { k, x -> if (k == index) l.copy(grammes = x.grammes) else x })
            else b.copy(lignes = b.lignes + l)
            vue = Vue.Analyse
            dire("${produit.nom} : ${entier(produit.kcal)} kcal pour 100 g")
        }
    }

    /** Phrase dictée : Gemma en tire les aliments et le moment du repas, puis la suite est celle d'une photo. */
    private fun dicter(phrase: String) {
        val maintenant = System.currentTimeMillis()
        val b = Brouillon(
            id = maintenant, photo = null, quand = maintenant, type = typeSelon(maintenant),
            etat = EtatAnalyse.EN_COURS, message = "« $phrase »",
        )
        brouillon = b
        vue = Vue.Analyse
        lifecycleScope.launch {
            try {
                val (prop, lignes) = withContext(Dispatchers.Default) {
                    val prop = Analyseur.analyserDictee(this@MainActivity, phrase)
                    prop to Analyseur.enLignes(this@MainActivity, prop)
                }
                val actuel = brouillon ?: return@launch
                if (actuel.id != b.id) return@launch
                val quand = momentDicte(prop, maintenant)
                brouillon = actuel.copy(
                    plat = prop.plat, lignes = lignes, etat = EtatAnalyse.FINIE, modele = ModeleVision.NOM,
                    quand = quand, type = TypeRepas.entries.firstOrNull { it.id == prop.moment } ?: typeSelon(quand),
                    message = "« $phrase » · compris par ${ModeleVision.NOM} en ${Math.round(prop.secondes)} s. Vérifiez les grammes.",
                )
            } catch (t: Throwable) {
                val actuel = brouillon ?: return@launch
                if (actuel.id == b.id) brouillon = actuel.copy(etat = EtatAnalyse.ERREUR, message = t.message ?: t.javaClass.simpleName)
            }
        }
    }

    /** Heure du repas dicté : l'heure dite, sinon l'heure habituelle du moment dit, jamais dans le futur. */
    private fun momentDicte(p: Proposition, maintenant: Long): Long {
        val jour = LocalDate.now().plusDays(p.decalageJours.toLong())
        val heure = Regex("(\\d{1,2})[:h](\\d{2})?").find(p.heure)?.let {
            java.time.LocalTime.of(it.groupValues[1].toInt().coerceIn(0, 23), it.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0)
        } ?: when (p.moment) {
            "petit-dejeuner" -> java.time.LocalTime.of(8, 0)
            "dejeuner" -> java.time.LocalTime.of(12, 30)
            "gouter" -> java.time.LocalTime.of(16, 30)
            "diner" -> java.time.LocalTime.of(19, 30)
            else -> null
        }
        if (heure == null && p.decalageJours == 0) return maintenant
        val ms = jour.atTime(heure ?: java.time.LocalTime.of(12, 30)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return minOf(ms, maintenant)
    }

    private fun enregistrerRecette(nom: String) {
        val b = brouillon ?: return
        val lignes = b.lignes.filter { !it.aChoisir && it.grammes > 0 }
        if (lignes.isEmpty()) { dire("Ajoutez au moins un aliment."); return }
        Recettes.enregistrer(this, Recette(System.currentTimeMillis(), nom, Photos.copieReduite(this, b.photo), lignes))
        version++
        dire("Recette « $nom » enregistrée.")
    }

    /** Reprend une recette à l'heure actuelle ; les grammes restent ajustables. */
    private fun reprendreRecette(r: Recette) {
        val maintenant = System.currentTimeMillis()
        brouillon = Brouillon(
            id = maintenant, photo = Photos.copieReduite(this, r.photo), quand = maintenant, type = typeSelon(maintenant),
            plat = r.nom, lignes = r.lignes, etat = EtatAnalyse.FINIE,
            message = "Recette « ${r.nom} » : ajustez les grammes si la portion diffère.",
        )
        vue = Vue.Analyse
    }

    private fun mettreAJour(v: MiseAJour.Version) {
        val etat = MiseAJour.progression(this, v)
        if (etat == 1f) {
            MiseAJour.installer(this, v)
            majProgression = 1f
        } else {
            MiseAJour.telecharger(this, v)
            majProgression = 0f
        }
    }

    private fun enregistrerProfil(pr: Profil, m: Mascotte, premier: Boolean, manuel: Int?) {
        Profils.ecrire(this, pr)
        profil = pr
        mascotte = m
        Reglages.mascotte(this, m.id)
        // le poids saisi devient une pesée du jour s'il change la dernière connue
        val dernier = Pesees.derniere(this)?.kg
        val saisi = if (premier) pr.poidsDepart else null
        if (saisi != null && dernier == null) Pesees.ajouter(this, Pesee(System.currentTimeMillis(), saisi))
        val actuel = Pesees.derniere(this)?.kg ?: pr.poidsDepart
        // objectif fixé à la main, sinon objectif conseillé d'après le profil
        objectif = manuel ?: pr.objectifConseille(actuel)
        Reglages.objectif(this, objectif)
        Reglages.objectifManuel(this, manuel != null)
        version++
        vue = Vue.Journee
        dire(if (premier) "Bienvenue ${pr.prenom} ! Objectif : ${entier(objectif.toDouble())} kcal par jour." else "Profil enregistré.")
    }

    /** Reprend un plat de « Mes assiettes » à l'heure actuelle, avec une copie réduite de sa photo. */
    private fun reprendre(r: Repas) {
        val maintenant = System.currentTimeMillis()
        brouillon = Brouillon(
            id = maintenant, photo = Photos.copieReduite(this, r.photo), quand = maintenant, type = typeSelon(maintenant),
            plat = r.plat, lignes = r.lignes, etat = EtatAnalyse.FINIE, modele = r.modele,
            message = "Plat repris de vos assiettes : ajustez les grammes si la portion diffère.",
        )
        vue = Vue.Analyse
    }

    private fun lireEtatModele() {
        modeleInstalle = ModeleVision.installe(this)
        // un téléchargement en cours, quel que soit le modèle, fait relire les états
        enTelechargement = Gemma.entries.any { !ModeleVision.installe(this, it) && ModeleVision.enTelechargement(this, it) }
        progression = if (!modeleInstalle && ModeleVision.enTelechargement(this)) ModeleVision.progression(this) else 0f
        tick++
    }

    private fun dire(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

    private fun retour() {
        vue = when (vue) {
            is Vue.Choix -> Vue.Analyse
            Vue.Reglages -> if (profil != null) Vue.Profil else Vue.Journee
            else -> Vue.Journee
        }
    }

    private fun typeSelon(ms: Long): TypeRepas {
        val t = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
        return TypeRepas.selonHeure(t.hour, t.minute)
    }

    /** Photo prise ou choisie : copie dans le journal, puis analyse par le modèle. */
    private fun importer(uri: Uri, depuisGalerie: Boolean) {
        lifecycleScope.launch {
            val imp = runCatching { withContext(Dispatchers.IO) { Photos.importer(this@MainActivity, uri, depuisGalerie) } }
                .getOrElse { dire("Photo illisible : ${it.message}"); return@launch }
            val b = Brouillon(
                id = System.currentTimeMillis(), photo = imp.chemin, quand = imp.quand, type = typeSelon(imp.quand),
                etat = EtatAnalyse.EN_COURS, dateTrouvee = !depuisGalerie || imp.dateTrouvee,
            )
            brouillon = b
            vue = Vue.Analyse
            analyser(b.id, imp.pourModele)
        }
    }

    private fun reanalyser() {
        val b = brouillon ?: return
        val chemin = b.photo ?: return
        brouillon = b.copy(etat = EtatAnalyse.EN_COURS, message = "")
        lifecycleScope.launch {
            val jpeg = withContext(Dispatchers.IO) { Photos.pourModele(chemin) }
            if (jpeg == null) {
                brouillon = brouillon?.copy(etat = EtatAnalyse.ERREUR, message = "photo introuvable")
            } else {
                analyser(b.id, jpeg)
            }
        }
    }

    private fun analyser(id: Long, jpeg: ByteArray) {
        lifecycleScope.launch {
            try {
                val (prop, lignes) = withContext(Dispatchers.Default) {
                    val prop = Analyseur.analyser(this@MainActivity, jpeg)
                    prop to Analyseur.enLignes(this@MainActivity, prop)
                }
                val b = brouillon ?: return@launch
                if (b.id != id) return@launch
                brouillon = b.copy(
                    plat = prop.plat, lignes = lignes, etat = EtatAnalyse.FINIE, modele = ModeleVision.NOM,
                    message = if (lignes.isEmpty()) "Aucun aliment reconnu : ajoutez-les à la main."
                    else "Proposé par ${ModeleVision.NOM} en ${Math.round(prop.secondes)} s (${prop.materiel}). Ajustez les grammes.",
                )
            } catch (t: Throwable) {
                val b = brouillon ?: return@launch
                if (b.id == id) brouillon = b.copy(etat = EtatAnalyse.ERREUR, message = t.message ?: t.javaClass.simpleName)
            }
        }
    }

    private fun saisieManuelle() {
        val maintenant = if (jour == LocalDate.now()) System.currentTimeMillis()
        else jour.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        brouillon = Brouillon(id = System.currentTimeMillis(), photo = null, quand = maintenant, type = typeSelon(maintenant))
        vue = Vue.Choix(-1)
    }

    private fun ouvrir(r: Repas) {
        brouillon = Brouillon(
            id = r.id, photo = r.photo, quand = r.quand, type = r.type, plat = r.plat, lignes = r.lignes,
            etat = EtatAnalyse.FINIE, existant = true, modele = r.modele,
        )
        vue = Vue.Analyse
    }

    private fun choisi(index: Int, a: Aliment) {
        val b = brouillon ?: return
        brouillon = if (index >= 0 && index < b.lignes.size) {
            val ancienne = b.lignes[index]
            b.copy(lignes = b.lignes.mapIndexed { k, l -> if (k == index) Ligne.depuis(a, ancienne.grammes, ancienne.propose, ancienne.confiance) else l })
        } else {
            b.copy(lignes = b.lignes + Ligne.depuis(a, 100))
        }
        vue = Vue.Analyse
    }

    private fun changerDate() {
        val b = brouillon ?: return
        val t = LocalDateTime.ofInstant(Instant.ofEpochMilli(b.quand), ZoneId.systemDefault())
        DatePickerDialog(this, { _, a, m, j ->
            TimePickerDialog(this, { _, h, mn ->
                val ms = LocalDateTime.of(a, m + 1, j, h, mn).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                brouillon = brouillon?.copy(quand = ms, type = typeSelon(ms), dateTrouvee = true)
            }, t.hour, t.minute, true).show()
        }, t.year, t.monthValue - 1, t.dayOfMonth).apply {
            datePicker.maxDate = System.currentTimeMillis()
        }.show()
    }

    private fun enregistrer() {
        val b = brouillon ?: return
        if (b.etat == EtatAnalyse.EN_COURS) {
            dire("L'analyse est en cours : attendez quelques secondes.")
            return
        }
        if (b.lignes.any { it.aChoisir }) {
            dire("Un aliment n'a pas été trouvé dans la table : touchez-le pour le choisir, ou retirez-le.")
            return
        }
        val r = b.versRepas()
        if (r.lignes.isEmpty()) {
            dire("Ajoutez au moins un aliment.")
            return
        }
        Journal.enregistrer(this, r)
        jour = r.jour
        version++
        brouillon = null
        vue = Vue.Journee
        dire("${r.type.nom} enregistré : ${entier(r.kcal)} kcal")
    }
}
