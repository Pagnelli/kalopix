package org.agnelli.foodadvisor

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val formatJour = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRANCE)
private val formatHeure = DateTimeFormatter.ofPattern("HH 'h' mm", Locale.FRANCE)
private val formatDateHeure = DateTimeFormatter.ofPattern("EEEE d MMMM 'à' HH 'h' mm", Locale.FRANCE)

fun heure(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(formatHeure)
fun dateHeure(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(formatDateHeure)

fun nomJour(j: LocalDate): String {
    val aujourdhui = LocalDate.now()
    return when (j) {
        aujourdhui -> "Aujourd'hui"
        aujourdhui.minusDays(1) -> "Hier"
        else -> j.format(formatJour).replaceFirstChar { it.titlecase(Locale.FRANCE) }
    }
}

@Composable
fun Vignette(chemin: String?, taille: Int, modifier: Modifier) {
    val p = LocalPalette.current
    val image = remember(chemin, taille) { chemin?.let { Photos.vignette(it, taille)?.asImageBitmap() } }
    if (image != null) {
        Image(image, null, modifier = modifier, contentScale = ContentScale.Crop)
    } else {
        Box(modifier.background(p.piste), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Edit, null, tint = p.texte2)
        }
    }
}

// ================================================================== journée

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EcranJournee(
    jour: LocalDate,
    repas: List<Repas>,
    semaine: List<Pair<LocalDate, Double>>,
    objectif: Int,
    mascotte: Mascotte,
    surJour: (Long) -> Unit,
    surPhoto: () -> Unit,
    surGalerie: () -> Unit,
    surSaisie: () -> Unit,
    surDicter: () -> Unit,
    surRecettes: () -> Unit,
    surOuvrir: (Repas) -> Unit,
    surSupprimer: (Repas) -> Unit,
    surReglages: () -> Unit,
    prenom: String = "",
    entete: @Composable () -> Unit = {},
    bas: @Composable () -> Unit = {},
    /** Calories du sport déjà comprises dans [objectif]. */
    kcalSportJour: Int = 0,
    sport: @Composable () -> Unit = {},
) {
    val p = LocalPalette.current
    val kcal = repas.sumOf { it.kcal }
    val glu = repas.sumOf { r -> r.lignes.sumOf { it.glucides } }
    val pro = repas.sumOf { r -> r.lignes.sumOf { it.proteines } }
    val lip = repas.sumOf { r -> r.lignes.sumOf { it.lipides } }
    var aSupprimer by remember { mutableStateOf<Repas?>(null) }

    Column(Modifier.fillMaxSize().background(p.fond).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ surJour(-1) }) { Icon(Icons.Filled.ChevronLeft, "Jour précédent", tint = p.accent) }
            Text(
                nomJour(jour), modifier = Modifier.weight(1f), color = p.texte,
                fontWeight = FontWeight.ExtraBold, fontSize = 20.sp,
            )
            if (jour < LocalDate.now()) IconButton({ surJour(1) }) { Icon(Icons.Filled.ChevronRight, "Jour suivant", tint = p.accent) }
            IconButton(surReglages) { Icon(Icons.Filled.Settings, "Réglages", tint = p.texte2) }
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            entete()
            val reste = objectif - kcal
            val (titre, detail) = when {
                repas.isEmpty() -> (if (prenom.isBlank()) "Bonjour !" else "Bonjour $prenom !") to "Photographiez votre assiette : je m'occupe du reste."
                reste > 0 -> "Bravo, c'est noté !" to "Il vous reste ${entier(reste)} kcal pour atteindre votre objectif."
                else -> "Objectif atteint !" to "Vous avez dépassé votre objectif de ${entier(-reste)} kcal."
            }
            MascotteBulle(mascotte, titre, detail)

            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Anneau(kcal, objectif, glu, pro, lip)
            }
            if (kcalSportJour > 0) Text(
                "Objectif du jour : ${entier((objectif - kcalSportJour).toDouble())} kcal + ${kcalSportJour} kcal de sport",
                color = p.accentFonce, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            CartesNutriments(glu, pro, lip, objectif)

            Carte(Modifier.fillMaxWidth()) {
                Etiquette("Cette semaine")
                Spacer(Modifier.height(10.dp))
                Semaine(semaine, objectif, jour)
            }

            Etiquette("Repas du jour")
            if (repas.isEmpty()) {
                Text("Aucun repas enregistré pour ce jour.", color = p.texte2, fontSize = 14.sp)
            }
            repas.forEach { r ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(p.carte)
                        .border(2.dp, p.bordure, RoundedCornerShape(20.dp))
                        .combinedClickable(onClick = { surOuvrir(r) }, onLongClick = { aSupprimer = r })
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Vignette(r.photo, 160, Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${r.type.nom} · ${heure(r.quand)}", color = p.texte2, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(
                            r.plat.ifBlank { r.lignes.joinToString(", ") { it.nom.substringBefore(',') } },
                            color = p.texte, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        "${entier(r.kcal)} kcal", color = p.rose, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(p.rosePale).padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            TextButton(surSaisie) { Text("Saisir un repas sans photo", color = p.accent, fontWeight = FontWeight.Bold) }
            sport()
            Spacer(Modifier.height(4.dp))
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tuile("Photo", Icons.Filled.CameraAlt, Modifier.weight(1f), principale = true, action = surPhoto)
            Tuile("Galerie", Icons.Filled.PhotoLibrary, Modifier.weight(1f), action = surGalerie)
            Tuile("Dicter", Icons.Filled.Mic, Modifier.weight(1f), action = surDicter)
            Tuile("Recettes", Icons.Filled.MenuBook, Modifier.weight(1f), action = surRecettes)
        }
        bas()
    }

    aSupprimer?.let { r ->
        AlertDialog(
            onDismissRequest = { aSupprimer = null },
            title = { Text("Supprimer ce repas ?") },
            text = { Text("${r.type.nom} de ${heure(r.quand)}, ${entier(r.kcal)} kcal. La photo sera effacée aussi.") },
            confirmButton = { TextButton({ surSupprimer(r); aSupprimer = null }) { Text("Supprimer", color = p.danger) } },
            dismissButton = { TextButton({ aSupprimer = null }) { Text("Garder") } },
        )
    }
}

// ================================================================== analyse

enum class EtatAnalyse { SANS, EN_COURS, FINIE, ERREUR }

/** Le repas en cours de saisie : nouveau ou repris du journal. */
data class Brouillon(
    val id: Long,
    val photo: String?,
    val quand: Long,
    val type: TypeRepas,
    val plat: String = "",
    val lignes: List<Ligne> = emptyList(),
    val etat: EtatAnalyse = EtatAnalyse.SANS,
    val message: String = "",
    val dateTrouvee: Boolean = true,
    val existant: Boolean = false,
    val modele: String = "",
) {
    fun versRepas() = Repas(id, quand, type, photo, plat, lignes.filter { !it.aChoisir && it.grammes > 0 }, modele)
}

@Composable
fun EcranAnalyse(
    b: Brouillon,
    mascotte: Mascotte,
    surRetour: () -> Unit,
    surType: (TypeRepas) -> Unit,
    surDate: () -> Unit,
    surGrammes: (Int, Int) -> Unit,
    surChoisir: (Int) -> Unit,
    surRetirer: (Int) -> Unit,
    surAjouter: () -> Unit,
    surScanner: () -> Unit,
    surRecette: () -> Unit,
    surReanalyser: () -> Unit,
    surEnregistrer: () -> Unit,
) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().background(p.fond).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(surRetour) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour", tint = p.accent) }
            Text(if (b.existant) "Modifier le repas" else "Votre assiette", color = p.texte, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.weight(1f))
            if (b.photo != null && b.etat != EtatAnalyse.EN_COURS) {
                IconButton(surReanalyser) { Icon(Icons.Filled.Refresh, "Analyser à nouveau", tint = p.texte2) }
            }
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (b.photo != null) {
                Vignette(b.photo, 1000, Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(22.dp)))
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable(onClick = surDate)) {
                Text(dateHeure(b.quand).replaceFirstChar { it.titlecase(Locale.FRANCE) }, color = p.texte, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Filled.Edit, "Changer la date", tint = p.accent, modifier = Modifier.size(16.dp))
            }
            if (!b.dateTrouvee) {
                Text("Heure de la photo introuvable : vérifiez l'heure du repas.", color = p.rose, fontSize = 12.sp)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TypeRepas.entries.forEach { t ->
                    val choisi = t == b.type
                    Text(
                        t.nom, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        color = if (choisi) p.rose else p.texte2,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (choisi) p.rosePale else p.carte)
                            .border(2.dp, if (choisi) p.rose else p.bordure, RoundedCornerShape(12.dp))
                            .clickable { surType(t) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            when (b.etat) {
                EtatAnalyse.EN_COURS -> Carte(Modifier.fillMaxWidth(), bord = p.accent, fondCarte = p.accentPale) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DessinMascotte(mascotte, 56.dp)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Je regarde votre assiette…", color = p.texte, fontWeight = FontWeight.ExtraBold)
                            Text("${ModeleVision.NOM}, sur le téléphone. Quelques secondes.", color = p.texte2, fontSize = 13.sp)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth().clip(CircleShape), color = p.accent, trackColor = p.carte)
                }
                EtatAnalyse.ERREUR -> Carte(Modifier.fillMaxWidth(), bord = p.rose, fondCarte = p.rosePale) {
                    Text("L'analyse n'a pas abouti", color = p.texte, fontWeight = FontWeight.ExtraBold)
                    Text(b.message, color = p.texte2, fontSize = 13.sp)
                    Text("Vous pouvez saisir les aliments vous-même.", color = p.texte2, fontSize = 13.sp)
                }
                else -> {
                    if (b.plat.isNotBlank()) Text(b.plat.replaceFirstChar { it.titlecase(Locale.FRANCE) }, color = p.texte, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    if (b.message.isNotBlank()) Text(b.message, color = p.texte2, fontSize = 12.sp)
                }
            }

            b.lignes.forEachIndexed { i, l ->
                Carte(Modifier.fillMaxWidth(), bord = if (l.aChoisir) p.rose else null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable { surChoisir(i) }) {
                            Text(
                                if (l.aChoisir) "« ${l.nom} » : choisir dans la table" else l.nom,
                                color = if (l.aChoisir) p.rose else p.texte, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                            )
                            if (l.propose.isNotBlank() && !l.aChoisir && l.propose != l.nom) {
                                Text("vu : ${l.propose}", color = p.texte2, fontSize = 12.sp)
                            }
                        }
                        Confiance(l.confiance)
                        IconButton({ surRetirer(i) }) { Icon(Icons.Filled.Close, "Retirer", tint = p.texte2) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${l.grammes} g", color = p.texte, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, modifier = Modifier.width(64.dp))
                        Slider(
                            value = l.grammes.toFloat(), onValueChange = { surGrammes(i, (Math.round(it / 5f) * 5)) },
                            valueRange = 0f..600f, modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent, inactiveTrackColor = p.piste),
                        )
                        Text(
                            if (l.aChoisir) "?" else "${entier(l.kcal)} kcal", color = p.rose, fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp, modifier = Modifier.width(76.dp).padding(start = 8.dp),
                        )
                    }
                }
            }

            Row(
                Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = surAjouter).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Add, null, tint = p.accent)
                Spacer(Modifier.width(6.dp))
                Text("Ajouter un aliment", color = p.accent, fontWeight = FontWeight.Bold)
            }
            Row(
                Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = surScanner).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.QrCodeScanner, null, tint = p.accent)
                Spacer(Modifier.width(6.dp))
                Text("Scanner un code-barres", color = p.accent, fontWeight = FontWeight.Bold)
            }
            if (b.lignes.any { !it.aChoisir }) Row(
                Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = surRecette).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Bookmark, null, tint = p.rose)
                Spacer(Modifier.width(6.dp))
                Text("Enregistrer comme recette", color = p.rose, fontWeight = FontWeight.Bold)
            }

            if (b.lignes.isNotEmpty()) {
                val bonnes = b.lignes.filter { !it.aChoisir }
                CartesNutriments(bonnes.sumOf { it.glucides }, bonnes.sumOf { it.proteines }, bonnes.sumOf { it.lipides })
            }
            Spacer(Modifier.height(4.dp))
        }

        val total = b.lignes.filter { !it.aChoisir }.sumOf { it.kcal }
        Column(Modifier.fillMaxWidth().background(p.carte).padding(16.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Etiquette("Total estimé", modifier = Modifier.weight(1f))
                Text("${entier(total)} kcal", color = p.texte, fontWeight = FontWeight.Black, fontSize = 26.sp)
            }
            Spacer(Modifier.height(10.dp))
            BoutonPrincipal("Enregistrer", Modifier.fillMaxWidth(), action = surEnregistrer)
        }
    }
}

// ================================================================== choix d'un aliment

@Composable
fun EcranChoix(
    depart: String,
    chercher: (String) -> List<Aliment>,
    surScanner: () -> Unit,
    surChoisi: (Aliment) -> Unit,
    surRetour: () -> Unit,
) {
    val p = LocalPalette.current
    var requete by remember { mutableStateOf(depart) }
    val resultats = remember(requete) { chercher(requete) }
    // à chaque nouvelle recherche, la liste revient en haut : sinon elle reste accrochée
    // au premier résultat de la recherche précédente et cache le meilleur
    val defilement = androidx.compose.foundation.lazy.rememberLazyListState()
    androidx.compose.runtime.LaunchedEffect(resultats) { defilement.scrollToItem(0) }
    Column(Modifier.fillMaxSize().background(p.fond).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(surRetour) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour", tint = p.accent) }
            Text("Choisir un aliment", color = p.texte, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
        }
        OutlinedTextField(
            value = requete, onValueChange = { requete = it }, singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, null, tint = p.texte2) },
            placeholder = { Text("riz cuit, pomme, yaourt…") },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            shape = RoundedCornerShape(16.dp),
        )
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = surScanner).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.QrCodeScanner, null, tint = p.accent)
            Spacer(Modifier.width(6.dp))
            Text("Scanner un code-barres (produit emballé)", color = p.accent, fontWeight = FontWeight.Bold)
        }
        Text(
            "Table CIQUAL 2025 de l'ANSES · calories pour 100 g", color = p.texte2, fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp),
        )
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), state = defilement, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(resultats, key = { it.code }) { a ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(p.carte)
                        .border(2.dp, p.bordure, RoundedCornerShape(16.dp))
                        .clickable { surChoisi(a) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(a.nom, color = p.texte, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(a.groupe, color = p.texte2, fontSize = 12.sp)
                    }
                    Text("${entier(a.kcal)} kcal", color = p.rose, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                }
            }
        }
    }
}

// ================================================================== réglages

@Composable
fun EcranReglages(
    palette: Palette,
    mascotte: Mascotte,
    objectif: Int,
    modeleChoisi: Gemma,
    /** Change toutes les deux secondes pendant un téléchargement : l'état des modèles est relu. */
    tick: Int,
    materiel: String,
    surPalette: (Palette) -> Unit,
    surMascotte: (Mascotte) -> Unit,
    surObjectif: (Int) -> Unit,
    surChoisirModele: (Gemma) -> Unit,
    surTelechargerModele: (Gemma) -> Unit,
    surAnnulerModele: (Gemma) -> Unit,
    surSupprimerModele: (Gemma) -> Unit,
    surRetour: () -> Unit,
    surVerifierMaj: () -> Unit = {},
    etatMaj: String = "",
) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().background(p.fond).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(surRetour) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour", tint = p.accent) }
            Text("Réglages", color = p.texte, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Etiquette("Thème")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Palettes.forEach { t ->
                    val choisi = t.id == palette.id
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(t.fond)
                            .border(if (choisi) 3.dp else 2.dp, if (choisi) p.rose else p.bordure, RoundedCornerShape(18.dp))
                            .clickable { surPalette(t) }
                            .padding(12.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(t.accent, t.rose, t.glucides, t.lipides).forEach {
                                Box(Modifier.size(14.dp).clip(CircleShape).background(it))
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(t.nom, color = t.texte, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }

            Etiquette("Mascotte")
            Carte(Modifier.fillMaxWidth()) {
                Mascotte.entries.chunked(3).forEach { rang ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        rang.forEach { m ->
                            val choisie = m == mascotte
                            Column(
                                Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (choisie) p.rosePale else p.carte)
                                    .border(2.dp, if (choisie) p.rose else p.carte, RoundedCornerShape(16.dp))
                                    .clickable { surMascotte(m) }
                                    .padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                DessinMascotte(m, 64.dp)
                                Text(m.nom, color = if (choisie) p.rose else p.texte2, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            Etiquette("Objectif du jour")
            Carte(Modifier.fillMaxWidth()) {
                Text("${entier(objectif.toDouble())} kcal", color = p.texte, fontWeight = FontWeight.Black, fontSize = 24.sp)
                Slider(
                    value = objectif.toFloat(), onValueChange = { surObjectif(Math.round(it / 50f) * 50) },
                    valueRange = 1200f..3500f,
                    colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent, inactiveTrackColor = p.piste),
                )
            }

            Etiquette("Intelligence artificielle")
            val ctx = androidx.compose.ui.platform.LocalContext.current
            Gemma.entries.forEach { m ->
                val choisi = m == modeleChoisi
                val installe = remember(tick, m) { ModeleVision.installe(ctx, m) }
                val enCours = remember(tick, m) { !installe && ModeleVision.enTelechargement(ctx, m) }
                val prog = remember(tick, m) { if (enCours) ModeleVision.progression(ctx, m) else 0f }
                val err = remember(tick, m) { ModeleVision.erreur(ctx, m) }
                Carte(Modifier.fillMaxWidth().clickable { surChoisirModele(m) }, bord = if (choisi) p.rose else null, fondCarte = if (choisi) p.rosePale else null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.RadioButton(
                            selected = choisi, onClick = { surChoisirModele(m) },
                            colors = androidx.compose.material3.RadioButtonDefaults.colors(selectedColor = p.rose),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(m.nom, color = p.texte, fontWeight = FontWeight.ExtraBold)
                            Text("${m.detail} · ${m.taille}", color = p.texte2, fontSize = 12.sp)
                        }
                    }
                    when {
                        installe -> {
                            Text("Installé. Les photos restent sur le téléphone.", color = p.accent, fontSize = 13.sp)
                            if (choisi && materiel.isNotBlank()) Text("Dernier calcul : $materiel", color = p.texte2, fontSize = 12.sp)
                            if (!choisi) TextButton({ surSupprimerModele(m) }) { Text("Supprimer pour libérer ${m.taille}", color = p.danger) }
                        }
                        enCours -> {
                            Text("Téléchargement : ${Math.round(prog * 100)} %", color = p.texte2, fontSize = 13.sp)
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(progress = { prog }, modifier = Modifier.fillMaxWidth().clip(CircleShape), color = p.accent, trackColor = p.piste)
                            TextButton({ surAnnulerModele(m) }) { Text("Annuler", color = p.danger) }
                        }
                        else -> {
                            Text("Absent : ${m.taille} à télécharger, en Wi-Fi seulement.", color = p.texte2, fontSize = 13.sp)
                            if (err != null) Text(err, color = p.danger, fontSize = 12.sp)
                            TextButton({ surTelechargerModele(m) }) { Text("Télécharger", color = p.accent, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }

            Text(
                "Calories : table CIQUAL 2025, ANSES (licence CC BY 4.0). Estimations indicatives : " +
                    "les graisses cachées et les portions restent la principale source d'erreur.",
                color = p.texte2, fontSize = 12.sp,
            )
            Etiquette("Mises à jour")
            Carte(Modifier.fillMaxWidth()) {
                Text("Version installée : ${BuildConfig.VERSION_NAME}", color = p.texte, fontWeight = FontWeight.Bold)
                Text("L'application vérifie kalopix.agnelli.org à chaque ouverture, au plus une fois par heure.", color = p.texte2, fontSize = 13.sp)
                if (etatMaj.isNotBlank()) Text(etatMaj, color = p.accentFonce, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                TextButton(surVerifierMaj) { Text("Rechercher une mise à jour", color = p.accent, fontWeight = FontWeight.Bold) }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
