package org.agnelli.foodadvisor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.format.DateTimeFormatter
import java.util.Locale

/** « 72,4 » : un poids avec une décimale, virgule française. */
fun kilos(v: Double): String = String.format(Locale.FRANCE, "%.1f", v)

private fun nombre(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()

// ================================================================== menu du bas

enum class Onglet(val nom: String) { JOURNEE("Aujourd'hui"), SPORT("Sport"), POIDS("Poids"), PROFIL("Profil") }

@Composable
fun BarreNavigation(actif: Onglet, surOnglet: (Onglet) -> Unit) {
    val p = LocalPalette.current
    NavigationBar(containerColor = p.carte, tonalElevation = 0.dp) {
        Onglet.entries.forEach { o ->
            val icone = when (o) {
                Onglet.JOURNEE -> Icons.Filled.Home
                Onglet.SPORT -> Icons.Filled.FitnessCenter
                Onglet.POIDS -> Icons.Filled.MonitorWeight
                Onglet.PROFIL -> Icons.Filled.Person
            }
            NavigationBarItem(
                selected = o == actif, onClick = { surOnglet(o) },
                icon = { Icon(icone, null) },
                label = { Text(o.nom, fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = p.rose, selectedTextColor = p.rose, indicatorColor = p.rosePale,
                    unselectedIconColor = p.texte2, unselectedTextColor = p.texte2,
                ),
            )
        }
    }
}

// ================================================================== bandeau de mise à jour

@Composable
fun BandeauMiseAJour(v: MiseAJour.Version, progression: Float?, surMettreAJour: () -> Unit) {
    val p = LocalPalette.current
    Carte(Modifier.fillMaxWidth(), bord = p.accent, fondCarte = p.accentPale) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.SystemUpdate, null, tint = p.accent)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Nouvelle version ${v.nom}", color = p.texte, fontWeight = FontWeight.ExtraBold)
                if (v.notes.isNotBlank()) Text(v.notes, color = p.texte2, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        when {
            progression == null -> BoutonPrincipal("Mettre à jour", Modifier.fillMaxWidth(), action = surMettreAJour)
            progression < 0f -> {
                Text("Le téléchargement a échoué.", color = p.danger, fontSize = 13.sp)
                BoutonPrincipal("Réessayer", Modifier.fillMaxWidth(), action = surMettreAJour)
            }
            progression < 1f -> {
                Text("Téléchargement : ${Math.round(progression * 100)} %", color = p.texte2, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(progress = { progression }, modifier = Modifier.fillMaxWidth().clip(CircleShape), color = p.accent, trackColor = p.carte)
            }
            else -> BoutonPrincipal("Installer", Modifier.fillMaxWidth(), action = surMettreAJour)
        }
    }
}

// ================================================================== profil et objectifs

@Composable
fun EcranProfil(
    initial: Profil?,
    poidsActuel: Double?,
    mascotte: Mascotte,
    premierLancement: Boolean,
    /** Objectif fixé à la main, ou null pour suivre l'objectif conseillé. */
    objectifManuel: Int?,
    surEnregistrer: (Profil, Mascotte, Int?) -> Unit,
    surReglages: () -> Unit,
    bas: @Composable () -> Unit,
) {
    val p = LocalPalette.current
    var prenom by remember { mutableStateOf(initial?.prenom ?: "") }
    var femme by remember { mutableStateOf(initial?.femme ?: true) }
    var age by remember { mutableStateOf(initial?.age?.toString() ?: "") }
    var taille by remember { mutableStateOf(initial?.tailleCm?.toString() ?: "") }
    var poids by remember { mutableStateOf((poidsActuel ?: initial?.poidsDepart)?.let { kilos(it) } ?: "") }
    var vise by remember { mutableStateOf(initial?.poidsVise?.let { kilos(it) } ?: "") }
    var activite by remember { mutableStateOf(initial?.activite ?: Activite.LEGER) }
    var choisie by remember { mutableStateOf(mascotte) }
    var erreur by remember { mutableStateOf("") }
    var choisi by remember { mutableStateOf(objectifManuel) }

    val brouillon = run {
        val a = age.trim().toIntOrNull()
        val t = taille.trim().toIntOrNull()
        val kg = nombre(poids)
        val v = nombre(vise)
        if (prenom.isNotBlank() && a != null && a in 12..110 && t != null && t in 100..230 && kg != null && kg in 25.0..300.0 && v != null && v in 25.0..300.0)
            Profil(prenom.trim(), femme, a, t, initial?.poidsDepart ?: kg, v, activite) to kg
        else null
    }

    Column(Modifier.fillMaxSize().background(p.fond).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (premierLancement) "Bienvenue !" else "Mon profil", color = p.texte, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, modifier = Modifier.weight(1f))
            if (!premierLancement) IconButton(surReglages) { Icon(Icons.Filled.Settings, "Réglages", tint = p.texte2) }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MascotteBulle(
                choisie,
                if (premierLancement) "Faisons connaissance !" else "Vos objectifs",
                "Quelques renseignements pour calculer votre objectif du jour.",
            )

            Etiquette("Prénom")
            OutlinedTextField(prenom, { prenom = it; erreur = "" }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), placeholder = { Text("Claire") })

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(true to "Femme", false to "Homme").forEach { (f, nom) ->
                    Puce(nom, femme == f, Modifier.weight(1f)) { femme = f }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ChampNombre("Âge", age, "ans", Modifier.weight(1f)) { age = it }
                ChampNombre("Taille", taille, "cm", Modifier.weight(1f)) { taille = it }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ChampNombre(if (initial == null) "Poids" else "Poids actuel", poids, "kg", Modifier.weight(1f), decimal = true) { poids = it }
                ChampNombre("Poids visé", vise, "kg", Modifier.weight(1f), decimal = true) { vise = it }
            }

            Etiquette("Activité")
            Activite.entries.forEach { a ->
                val oui = a == activite
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(if (oui) p.rosePale else p.carte)
                        .border(2.dp, if (oui) p.rose else p.bordure, RoundedCornerShape(16.dp))
                        .clickable { activite = a }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(a.nom, color = if (oui) p.rose else p.texte, fontWeight = FontWeight.Bold)
                        Text(a.detail, color = p.texte2, fontSize = 12.sp)
                    }
                }
            }

            Etiquette("Ma mascotte")
            Carte(Modifier.fillMaxWidth()) {
                Mascotte.entries.chunked(5).forEach { rang ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        rang.forEach { m ->
                            Box(
                                Modifier.clip(RoundedCornerShape(14.dp))
                                    .background(if (m == choisie) p.rosePale else p.carte)
                                    .border(2.dp, if (m == choisie) p.rose else p.carte, RoundedCornerShape(14.dp))
                                    .clickable { choisie = m }.padding(4.dp),
                            ) { DessinMascotte(m, 52.dp) }
                        }
                    }
                }
            }

            brouillon?.let { (pr, kg) ->
                val conseil = pr.objectifConseille(kg)
                val obj = choisi ?: conseil
                Carte(Modifier.fillMaxWidth(), bord = p.accent, fondCarte = p.accentPale) {
                    Etiquette("Votre objectif du jour", couleur = p.accentFonce)
                    Text("${entier(obj.toDouble())} kcal", color = p.texte, fontWeight = FontWeight.Black, fontSize = 30.sp)
                    Slider(
                        value = obj.toFloat(), onValueChange = { choisi = Math.round(it / 50f) * 50 },
                        valueRange = 1000f..4000f,
                        colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent, inactiveTrackColor = p.carte),
                    )
                    if (choisi != null && choisi != conseil) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Fixé par vous. Conseillé : ${entier(conseil.toDouble())} kcal.", color = p.rose, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            TextButton({ choisi = null }) { Text("Reprendre le conseil", color = p.accentFonce) }
                        }
                    } else {
                        Text("Objectif conseillé, calculé d'après votre profil. Faites glisser pour le changer.", color = p.accentFonce, fontSize = 13.sp)
                    }
                    val ecart = pr.poidsVise - kg
                    Text(
                        when {
                            ecart < -0.5 -> "Pour perdre ${kilos(-ecart)} kg, à raison d'environ 0,5 kg par semaine."
                            ecart > 0.5 -> "Pour prendre ${kilos(ecart)} kg en douceur."
                            else -> "Pour garder votre poids."
                        },
                        color = p.texte2, fontSize = 13.sp,
                    )
                    Text("Dépense estimée : ${entier(pr.depense)} kcal par jour (formule de Mifflin-St Jeor).", color = p.texte2, fontSize = 12.sp)
                }
            }
            if (erreur.isNotEmpty()) Text(erreur, color = p.danger, fontSize = 13.sp)
            Spacer(Modifier.height(4.dp))
        }
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            BoutonPrincipal(if (premierLancement) "C'est parti !" else "Enregistrer", Modifier.fillMaxWidth()) {
                val b = brouillon
                if (b == null) erreur = "Renseignez le prénom, l'âge, la taille, le poids et le poids visé."
                else surEnregistrer(b.first.copy(poidsDepart = if (initial == null) b.second else b.first.poidsDepart), choisie, choisi)
            }
        }
        bas()
    }
}

@Composable
private fun Puce(texte: String, choisie: Boolean, modifier: Modifier = Modifier, action: () -> Unit) {
    val p = LocalPalette.current
    Box(
        modifier.clip(RoundedCornerShape(14.dp))
            .background(if (choisie) p.rosePale else p.carte)
            .border(2.dp, if (choisie) p.rose else p.bordure, RoundedCornerShape(14.dp))
            .clickable(onClick = action).padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(texte, color = if (choisie) p.rose else p.texte2, fontWeight = FontWeight.Bold) }
}

@Composable
private fun ChampNombre(nom: String, valeur: String, unite: String, modifier: Modifier, decimal: Boolean = false, changer: (String) -> Unit) {
    OutlinedTextField(
        value = valeur, onValueChange = changer, singleLine = true, modifier = modifier,
        label = { Text(nom) }, suffix = { Text(unite) }, shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
    )
}

// ================================================================== poids et pesées

private val formatCourt = DateTimeFormatter.ofPattern("d MMM", Locale.FRANCE)
private val formatLong = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRANCE)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EcranPoids(
    profil: Profil?,
    pesees: List<Pesee>,
    mascotte: Mascotte,
    surAjouter: (Double) -> Unit,
    surSupprimer: (Pesee) -> Unit,
    bas: @Composable () -> Unit,
) {
    val p = LocalPalette.current
    var saisie by remember { mutableStateOf(false) }
    var aSupprimer by remember { mutableStateOf<Pesee?>(null) }
    val actuel = pesees.lastOrNull()?.kg ?: profil?.poidsDepart
    val depart = pesees.firstOrNull()?.kg ?: profil?.poidsDepart

    Column(Modifier.fillMaxSize().background(p.fond).statusBarsPadding().navigationBarsPadding()) {
        Text("Mon poids", color = p.texte, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, modifier = Modifier.padding(start = 18.dp, top = 14.dp, bottom = 6.dp))
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val vise = profil?.poidsVise
            val titre = when {
                actuel == null -> "Première pesée ?"
                depart != null && actuel < depart - 0.05 -> "Bravo${profil?.prenom?.let { " $it" } ?: ""} !"
                else -> "On continue${profil?.prenom?.let { ", $it" } ?: ""} !"
            }
            val detail = when {
                actuel == null -> "Enregistrez votre poids pour suivre votre courbe."
                vise == null -> "Dernière pesée : ${kilos(actuel)} kg."
                kotlin.math.abs(actuel - vise) < 0.3 -> "Objectif atteint : ${kilos(actuel)} kg."
                depart != null && actuel < depart - 0.05 -> "Vous avez perdu ${kilos(depart - actuel)} kg depuis le début. Encore ${kilos(kotlin.math.abs(actuel - vise))} kg."
                else -> "Encore ${kilos(kotlin.math.abs(actuel - vise))} kg pour atteindre ${kilos(vise)} kg."
            }
            MascotteBulle(mascotte, titre, detail)

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Chiffre("Actuel", actuel?.let { "${kilos(it)} kg" } ?: "—", Modifier.weight(1f))
                Chiffre("Objectif", vise?.let { "${kilos(it)} kg" } ?: "—", Modifier.weight(1f))
                val ecart = if (actuel != null && depart != null) actuel - depart else null
                Chiffre("Depuis le début", ecart?.let { (if (it > 0) "+" else if (it < 0) "−" else "") + "${kilos(kotlin.math.abs(it))} kg" } ?: "—", Modifier.weight(1f))
            }

            Carte(Modifier.fillMaxWidth()) {
                Etiquette("Ma courbe")
                Spacer(Modifier.height(8.dp))
                if (pesees.size < 2) {
                    Text("La courbe apparaît à partir de deux pesées.", color = p.texte2, fontSize = 13.sp)
                } else {
                    Courbe(pesees, vise)
                }
            }

            Etiquette("Pesées")
            pesees.reversed().forEach { pe ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.carte)
                        .border(2.dp, p.bordure, RoundedCornerShape(16.dp))
                        .combinedClickable(onClick = {}, onLongClick = { aSupprimer = pe })
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(pe.jour.format(formatLong).replaceFirstChar { it.titlecase(Locale.FRANCE) }, color = p.texte, modifier = Modifier.weight(1f), fontSize = 14.sp)
                    Text("${kilos(pe.kg)} kg", color = p.rose, fontWeight = FontWeight.ExtraBold)
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            BoutonPrincipal("Nouvelle pesée", Modifier.fillMaxWidth(), Icons.Filled.Add) { saisie = true }
        }
        bas()
    }

    if (saisie) {
        var texte by remember { mutableStateOf(actuel?.let { kilos(it) } ?: "") }
        val v = nombre(texte)
        AlertDialog(
            onDismissRequest = { saisie = false },
            title = { Text("Pesée du jour") },
            text = {
                OutlinedTextField(
                    texte, { texte = it }, singleLine = true, suffix = { Text("kg") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = v == null || v !in 25.0..300.0,
                )
            },
            confirmButton = {
                TextButton({ if (v != null && v in 25.0..300.0) { surAjouter(v); saisie = false } }) { Text("Enregistrer", color = p.accent) }
            },
            dismissButton = { TextButton({ saisie = false }) { Text("Annuler") } },
        )
    }
    aSupprimer?.let { pe ->
        AlertDialog(
            onDismissRequest = { aSupprimer = null },
            title = { Text("Supprimer cette pesée ?") },
            text = { Text("${pe.jour.format(formatLong)} : ${kilos(pe.kg)} kg.") },
            confirmButton = { TextButton({ surSupprimer(pe); aSupprimer = null }) { Text("Supprimer", color = p.danger) } },
            dismissButton = { TextButton({ aSupprimer = null }) { Text("Garder") } },
        )
    }
}

@Composable
private fun Chiffre(nom: String, valeur: String, modifier: Modifier) {
    val p = LocalPalette.current
    Carte(modifier) {
        Text(valeur, color = p.texte, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
        Text(nom, color = p.texte2, fontSize = 12.sp)
    }
}

/** Courbe des pesées dans le temps, ligne pointillée rose du poids visé. */
@Composable
private fun Courbe(pesees: List<Pesee>, vise: Double?) {
    val p = LocalPalette.current
    val valeurs = pesees.map { it.kg } + listOfNotNull(vise)
    val bas = (valeurs.min() - 1.0)
    val haut = (valeurs.max() + 1.0)
    val t0 = pesees.first().quand
    val t1 = maxOf(pesees.last().quand, t0 + 1)
    Column {
        Canvas(Modifier.fillMaxWidth().height(170.dp)) {
            fun x(t: Long) = 12f + (size.width - 24f) * ((t - t0).toFloat() / (t1 - t0))
            fun y(kg: Double) = 8f + (size.height - 16f) * (1f - ((kg - bas) / (haut - bas)).toFloat())
            if (vise != null) {
                drawLine(p.rose, Offset(0f, y(vise)), Offset(size.width, y(vise)), 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))
            }
            val trace = Path()
            pesees.forEachIndexed { i, pe -> if (i == 0) trace.moveTo(x(pe.quand), y(pe.kg)) else trace.lineTo(x(pe.quand), y(pe.kg)) }
            drawPath(trace, p.accent, style = Stroke(width = 6f, cap = StrokeCap.Round))
            pesees.forEach { pe ->
                drawCircle(p.carte, 11f, Offset(x(pe.quand), y(pe.kg)))
                drawCircle(p.accent, 11f, Offset(x(pe.quand), y(pe.kg)), style = Stroke(5f))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Text(pesees.first().jour.format(formatCourt), color = p.texte2, fontSize = 12.sp, modifier = Modifier.weight(1f))
            if (vise != null) Text("objectif ${kilos(vise)} kg", color = p.rose, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text(pesees.last().jour.format(formatCourt), color = p.texte2, fontSize = 12.sp)
        }
    }
}

/** Tant que Gemma n'est pas sur le téléphone : la carte qui propose de l'installer, puis la progression. */
@Composable
fun BandeauModele(enTelechargement: Boolean, progression: Float, erreur: String?, surTelecharger: () -> Unit) {
    val p = LocalPalette.current
    Carte(Modifier.fillMaxWidth(), bord = p.rose, fondCarte = p.rosePale) {
        Text("Installer l'intelligence artificielle", color = p.texte, fontWeight = FontWeight.ExtraBold)
        Text(
            "Une seule fois : ${ModeleVision.NOM} (${ModeleVision.actuel.taille}) reconnaît vos assiettes et comprend la dictée, sans rien envoyer sur Internet. " +
                "Le téléchargement attend le Wi-Fi. En attendant, la saisie à la main et les codes-barres fonctionnent.",
            color = p.texte2, fontSize = 13.sp,
        )
        Spacer(Modifier.height(10.dp))
        if (enTelechargement) {
            Text("Téléchargement : ${Math.round(progression * 100)} %", color = p.texte2, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(progress = { progression }, modifier = Modifier.fillMaxWidth().clip(CircleShape), color = p.rose, trackColor = p.carte)
        } else {
            if (erreur != null) Text(erreur, color = p.danger, fontSize = 12.sp)
            BoutonPrincipal("Télécharger (${ModeleVision.actuel.taille})", Modifier.fillMaxWidth(), action = surTelecharger)
        }
    }
}
