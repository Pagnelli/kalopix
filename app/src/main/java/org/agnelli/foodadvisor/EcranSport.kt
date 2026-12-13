package org.agnelli.foodadvisor

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** Ce que l'écran de saisie édite : une séance du journal, ou un programme de la semaine. */
data class FicheSport(
    /** Séance ou programme existant ; 0 pour un nouveau. */
    val id: Long = 0,
    val sport: Sport? = null,
    val quand: Long = System.currentTimeMillis(),
    val minutes: Int = 60,
    /** Calories saisies ; null : calcul d'après l'intensité, le poids et la durée. */
    val kcal: Int? = null,
    val repeter: Boolean = false,
    val jours: Set<DayOfWeek> = emptySet(),
    /** Le programme d'où vient la séance (réponse « Oui, mais autrement »). */
    val programme: Long? = null,
    /** On édite le programme lui-même, pas une séance. */
    val modeProgramme: Boolean = false,
)

private fun jourCourt(d: DayOfWeek) = d.getDisplayName(TextStyle.SHORT, Locale.FRANCE).trimEnd('.').replaceFirstChar { it.titlecase(Locale.FRANCE) }
private fun jourLong(d: DayOfWeek) = d.getDisplayName(TextStyle.FULL, Locale.FRANCE)

fun duree(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${"%02d".format(minutes % 60)}"
}

fun heureMinutes(m: Int) = "${m / 60} h ${"%02d".format(m % 60)}"

fun joursTexte(jours: Set<DayOfWeek>): String = when {
    jours.size == 7 -> "tous les jours"
    jours.isEmpty() -> "aucun jour"
    else -> "le " + jours.sorted().joinToString(", ") { jourLong(it) }
}

// ================================================================== saisie d'une séance

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EcranSeance(
    initiale: FicheSport,
    favoris: List<Sport>,
    chercher: (String) -> List<Sport>,
    kg: Double,
    surEnregistrer: (FicheSport) -> Unit,
    surSupprimer: (() -> Unit)?,
    surRetour: () -> Unit,
) {
    val p = LocalPalette.current
    var f by remember(initiale) { mutableStateOf(initiale) }
    var choisir by remember(initiale) { mutableStateOf(initiale.sport == null) }
    var confirmerSuppression by remember { mutableStateOf(false) }

    if (choisir) {
        ChoixSport(
            favoris = favoris, chercher = chercher, kg = kg,
            surChoisi = { s -> f = f.copy(sport = s); choisir = false },
            surRetour = { if (f.sport == null) surRetour() else choisir = false },
        )
        return
    }
    val sport = f.sport ?: return
    val calcule = kcalSport(sport.met, kg, f.minutes)
    val ctx = LocalContext.current
    val titre = when {
        f.modeProgramme && f.id == 0L -> "Programmer une séance"
        f.modeProgramme -> "Séance de la semaine"
        f.id == 0L -> "Ajouter une séance"
        else -> "Modifier la séance"
    }

    Column(Modifier.fillMaxSize().background(p.fond).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(surRetour) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour", tint = p.accent) }
            Text(titre, color = p.texte, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.weight(1f))
            if (surSupprimer != null) IconButton({ confirmerSuppression = true }) { Icon(Icons.Filled.Delete, "Supprimer", tint = p.danger) }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Carte(Modifier.fillMaxWidth().clickable { choisir = true }) {
                Etiquette("Sport")
                Spacer(Modifier.height(4.dp))
                Text(sport.nom, color = p.texte, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                Text("Toucher pour changer de sport", color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }

            if (!f.modeProgramme) {
                Carte(Modifier.fillMaxWidth().clickable {
                    val t = LocalDateTime.ofInstant(Instant.ofEpochMilli(f.quand), ZoneId.systemDefault())
                    DatePickerDialog(ctx, { _, a, m, j ->
                        TimePickerDialog(ctx, { _, h, mn ->
                            val ms = LocalDateTime.of(a, m + 1, j, h, mn).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                            f = f.copy(quand = minOf(ms, System.currentTimeMillis()))
                        }, t.hour, t.minute, true).show()
                    }, t.year, t.monthValue - 1, t.dayOfMonth).apply { datePicker.maxDate = System.currentTimeMillis() }.show()
                }) {
                    Etiquette("Quand")
                    Spacer(Modifier.height(4.dp))
                    Text(dateHeure(f.quand).replaceFirstChar { it.titlecase(Locale.FRANCE) }, color = p.texte, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }

            Carte(Modifier.fillMaxWidth()) {
                Etiquette("Durée")
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ f = f.copy(minutes = (f.minutes - 5).coerceAtLeast(5)) }) { Text("− 5", color = p.accent, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp) }
                    Text(duree(f.minutes), color = p.texte, fontWeight = FontWeight.Black, fontSize = 26.sp, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    TextButton({ f = f.copy(minutes = (f.minutes + 5).coerceAtMost(600)) }) { Text("+ 5", color = p.accent, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp) }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(15, 30, 45, 60, 90, 120).forEach { m -> Pastille(duree(m), f.minutes == m) { f = f.copy(minutes = m) } }
                }
            }

            Carte(Modifier.fillMaxWidth()) {
                Etiquette("Calories dépensées")
                Spacer(Modifier.height(6.dp))
                var texte by remember(f.kcal, calcule) { mutableStateOf((f.kcal ?: calcule).toString()) }
                OutlinedTextField(
                    value = texte,
                    onValueChange = { v ->
                        texte = v.filter { it.isDigit() }.take(4)
                        f = f.copy(kcal = texte.toIntOrNull())
                    },
                    singleLine = true, suffix = { Text("kcal") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                )
                Spacer(Modifier.height(4.dp))
                if (f.kcal == null || f.kcal == calcule) {
                    Text(
                        "Estimé pour ${entier(kg)} kg : intensité ${"%.1f".format(Locale.FRANCE, sport.met)} MET, " +
                            "sans la dépense de repos déjà comptée dans votre objectif. Corrigez avec le chiffre de votre montre si vous l'avez.",
                        color = p.texte2, fontSize = 12.sp, lineHeight = 16.sp,
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Chiffre saisi à la main.", color = p.texte2, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        TextButton({ f = f.copy(kcal = null) }) { Text("Estimer ($calcule kcal)", color = p.accent, fontWeight = FontWeight.Bold) }
                    }
                }
            }

            // répétition : toujours pour un programme, au choix pour une séance nouvelle
            val repetitionPossible = f.modeProgramme || (f.id == 0L && f.programme == null)
            if (repetitionPossible) {
                Carte(Modifier.fillMaxWidth(), bord = if (f.repeter || f.modeProgramme) p.accent else null) {
                    if (!f.modeProgramme) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Repeat, null, tint = p.accent)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Chaque semaine", color = p.texte, fontWeight = FontWeight.ExtraBold)
                                Text("La séance s'ajoutera d'elle-même ; il suffira de confirmer.", color = p.texte2, fontSize = 12.sp)
                            }
                            Switch(
                                checked = f.repeter,
                                onCheckedChange = { v ->
                                    val jourDeLaSeance = Instant.ofEpochMilli(f.quand).atZone(ZoneId.systemDefault()).dayOfWeek
                                    f = f.copy(repeter = v, jours = if (v && f.jours.isEmpty()) setOf(jourDeLaSeance) else f.jours)
                                },
                                colors = SwitchDefaults.colors(checkedTrackColor = p.accent),
                            )
                        }
                    } else {
                        Etiquette("Chaque semaine")
                    }
                    if (f.repeter || f.modeProgramme) {
                        Spacer(Modifier.height(10.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            DayOfWeek.entries.forEach { d ->
                                Pastille(jourCourt(d), d in f.jours) {
                                    f = f.copy(jours = if (d in f.jours) f.jours - d else f.jours + d)
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        val t = Instant.ofEpochMilli(f.quand).atZone(ZoneId.systemDefault())
                        Row(
                            Modifier.clip(RoundedCornerShape(12.dp)).clickable {
                                TimePickerDialog(ctx, { _, h, mn ->
                                    val ms = t.toLocalDate().atTime(h, mn).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                                    f = f.copy(quand = ms)
                                }, t.hour, t.minute, true).show()
                            }.padding(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("À ", color = p.texte2)
                            Text(heureMinutes(t.hour * 60 + t.minute), color = p.accent, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                            Text("  (toucher pour changer)", color = p.texte2, fontSize = 12.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        Column(Modifier.fillMaxWidth().background(p.carte).padding(16.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Etiquette(if (f.modeProgramme) "Par séance" else "Dépensé", modifier = Modifier.weight(1f))
                Text("${f.kcal ?: calcule} kcal", color = p.texte, fontWeight = FontWeight.Black, fontSize = 26.sp)
            }
            Spacer(Modifier.height(10.dp))
            BoutonPrincipal("Enregistrer", Modifier.fillMaxWidth()) {
                if ((f.repeter || f.modeProgramme) && f.jours.isEmpty()) {
                    android.widget.Toast.makeText(ctx, "Choisissez au moins un jour de la semaine.", android.widget.Toast.LENGTH_LONG).show()
                } else surEnregistrer(f)
            }
        }
    }

    if (confirmerSuppression && surSupprimer != null) {
        AlertDialog(
            onDismissRequest = { confirmerSuppression = false },
            title = { Text(if (f.modeProgramme) "Ne plus programmer cette séance ?" else "Supprimer cette séance ?") },
            text = {
                Text(
                    if (f.modeProgramme) "${sport.nom}, ${joursTexte(f.jours)}. Les séances déjà faites restent dans le journal."
                    else "${sport.nom}, ${duree(f.minutes)}, ${f.kcal ?: calcule} kcal."
                )
            },
            confirmButton = { TextButton({ confirmerSuppression = false; surSupprimer() }) { Text("Supprimer", color = p.danger) } },
            dismissButton = { TextButton({ confirmerSuppression = false }) { Text("Garder") } },
        )
    }
}

/** Petit bouton arrondi à cocher : une durée, un jour de la semaine. */
@Composable
fun Pastille(texte: String, choisie: Boolean, action: () -> Unit) {
    val p = LocalPalette.current
    Text(
        texte,
        color = if (choisie) Color.White else p.texte,
        fontWeight = FontWeight.Bold, fontSize = 14.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (choisie) p.accent else p.piste)
            .clickable(onClick = action)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

/** Choix du sport : les favoris d'abord, puis la recherche par les premières lettres ou par une description. */
@Composable
fun ChoixSport(
    favoris: List<Sport>,
    chercher: (String) -> List<Sport>,
    kg: Double,
    surChoisi: (Sport) -> Unit,
    surRetour: () -> Unit,
) {
    val p = LocalPalette.current
    var requete by remember { mutableStateOf("") }
    val resultats = remember(requete) { chercher(requete) }
    val defilement = rememberLazyListState()
    LaunchedEffect(resultats) { defilement.scrollToItem(0) }
    Column(Modifier.fillMaxSize().background(p.fond).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(surRetour) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour", tint = p.accent) }
            Text("Choisir un sport", color = p.texte, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
        }
        OutlinedTextField(
            value = requete, onValueChange = { requete = it }, singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, null, tint = p.texte2) },
            placeholder = { Text("pilates, vélo… ou « cours avec élastiques »") },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            shape = RoundedCornerShape(16.dp),
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), state = defilement, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (requete.isBlank() && favoris.isNotEmpty()) {
                item { Etiquette("Vos sports", couleur = p.rose) }
                items(favoris, key = { "fav-" + it.nom }) { s -> LigneSport(s, kg, favori = true) { surChoisi(s) } }
                item { Spacer(Modifier.height(6.dp)); Etiquette("Tous les sports") }
            }
            if (requete.isNotBlank()) {
                item {
                    Text(
                        "Ajouter « ${requete.trim()} » comme nouveau sport",
                        color = p.accent, fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { surChoisi(Sport.libre(requete)) }.padding(10.dp),
                    )
                }
            }
            items(resultats, key = { "s-" + it.code }) { s -> LigneSport(s, kg) { surChoisi(s) } }
            item {
                Text(
                    "Intensités : Compendium of Physical Activities (2024).",
                    color = p.texte2, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun LigneSport(s: Sport, kg: Double, favori: Boolean = false, action: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (favori) p.rosePale else p.carte)
            .border(2.dp, if (favori) p.rose.copy(alpha = 0.35f) else p.bordure, RoundedCornerShape(16.dp))
            .clickable(onClick = action)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (favori) { Icon(Icons.Filled.Star, null, tint = p.rose, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        Column(Modifier.weight(1f)) {
            Text(s.nom, color = p.texte, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            if (s.categorie.isNotBlank()) Text(s.categorie, color = p.texte2, fontSize = 12.sp)
        }
        Text("${kcalSport(s.met, kg, 60)} kcal/h", color = p.rose, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
    }
}

// ================================================================== onglet Sport

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EcranSport(
    programmes: List<Programme>,
    recentes: List<Seance>,
    kg: Double,
    mascotte: Mascotte,
    sportAjoute: Boolean,
    rappel: Boolean,
    surAjouter: () -> Unit,
    surProgrammer: () -> Unit,
    surOuvrirProgramme: (Programme) -> Unit,
    surOuvrirSeance: (Seance) -> Unit,
    surSportAjoute: (Boolean) -> Unit,
    surRappel: (Boolean) -> Unit,
    bas: @Composable () -> Unit,
) {
    val p = LocalPalette.current
    val lundi = LocalDate.now().with(DayOfWeek.MONDAY)
    val semaine = recentes.filter { it.faite && !it.jour.isBefore(lundi) }
    Column(Modifier.fillMaxSize().background(p.fond).statusBarsPadding().navigationBarsPadding()) {
        Text(
            "Sport", color = p.texte, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
        )
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            MascotteBulle(
                mascotte,
                if (semaine.isEmpty()) "On bouge cette semaine ?" else "Bravo, ${semaine.size} séance${if (semaine.size > 1) "s" else ""} cette semaine !",
                if (semaine.isEmpty()) "Programmez vos séances habituelles : je vous demanderai simplement si elles ont eu lieu."
                else "${duree(semaine.sumOf { it.minutes })} de sport, ${entier(semaine.sumOf { it.kcal }.toDouble())} kcal dépensées depuis lundi.",
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BoutonPrincipal("Séance", Modifier.weight(1f), icone = Icons.Filled.Add, action = surAjouter)
                BoutonSecondaire("Programmer", Modifier.weight(1f), icone = Icons.Filled.Repeat, action = surProgrammer)
            }

            Etiquette("Ma semaine type")
            if (programmes.isEmpty()) {
                Text("Aucune séance programmée. Exemple : Pilates le mercredi à 9 h.", color = p.texte2, fontSize = 14.sp)
            }
            DayOfWeek.entries.forEach { d ->
                val duJour = programmes.filter { d in it.jours }.sortedBy { it.heure }
                if (duJour.isNotEmpty()) {
                    Carte(Modifier.fillMaxWidth()) {
                        Text(jourLong(d).replaceFirstChar { it.titlecase(Locale.FRANCE) }, color = p.accentFonce, fontWeight = FontWeight.ExtraBold)
                        duJour.forEach { pr ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { surOuvrirProgramme(pr) }.padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(heureMinutes(pr.heure), color = p.texte2, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.width(58.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(pr.nom, color = p.texte, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(duree(pr.minutes), color = p.texte2, fontSize = 12.sp)
                                }
                                Text("${pr.kcal ?: kcalSport(pr.met, kg, pr.minutes)} kcal", color = p.rose, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }

            Etiquette("Dernières séances")
            if (recentes.isEmpty()) Text("Aucune séance enregistrée.", color = p.texte2, fontSize = 14.sp)
            recentes.sortedByDescending { it.quand }.take(20).forEach { s -> LigneSeance(s) { surOuvrirSeance(s) } }

            Etiquette("Réglages du sport")
            Carte(Modifier.fillMaxWidth()) {
                LigneInterrupteur(
                    "Ajouter le sport à mon objectif",
                    "Les calories dépensées augmentent ce que vous pouvez manger ce jour-là.",
                    sportAjoute, surSportAjoute,
                )
                Spacer(Modifier.height(10.dp))
                LigneInterrupteur(
                    "Me le demander le soir",
                    "Une notification à 20 h si une séance prévue attend votre réponse.",
                    rappel, surRappel,
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        bas()
    }
}

@Composable
private fun LigneInterrupteur(titre: String, detail: String, valeur: Boolean, surChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(titre, color = p.texte, fontWeight = FontWeight.ExtraBold)
            Text(detail, color = p.texte2, fontSize = 12.sp, lineHeight = 16.sp)
        }
        Spacer(Modifier.width(8.dp))
        Switch(valeur, surChange, colors = SwitchDefaults.colors(checkedTrackColor = p.accent))
    }
}

/** Une séance dans une liste : sport, jour et durée, calories. */
@Composable
fun LigneSeance(s: Seance, action: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(p.carte)
            .border(2.dp, p.bordure, RoundedCornerShape(20.dp))
            .clickable(onClick = action)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.FitnessCenter, null, tint = if (s.faite) p.accent else p.texte2, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "${nomJour(s.jour)} · ${heure(s.quand)}" + if (s.faite) " · ${duree(s.minutes)}" else " · pas faite",
                color = p.texte2, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            )
            Text(s.nom, color = if (s.faite) p.texte else p.texte2, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (s.faite) Text(
            "${s.kcal} kcal", color = p.accentFonce, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(p.accentPale).padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

// ================================================================== dans l'écran du jour

/** La question du jour même ou du lendemain : « Êtes-vous allé au Pilates ? » */
@Composable
fun CarteConfirmation(prevues: List<Prevue>, surOui: (Prevue) -> Unit, surNon: (Prevue) -> Unit, surAutrement: (Prevue) -> Unit) {
    val p = LocalPalette.current
    prevues.forEach { pv ->
        Carte(Modifier.fillMaxWidth(), bord = p.accent, fondCarte = p.accentPale) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.FitnessCenter, null, tint = p.accentFonce)
                Spacer(Modifier.width(8.dp))
                Text(
                    "${pv.programme.nom}, ${nomJour(pv.jour).lowercase(Locale.FRANCE)} à ${heureMinutes(pv.programme.heure)} : " +
                        "êtes-vous bien allé au sport ?",
                    color = p.texte, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, lineHeight = 20.sp,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Pastille("Oui", true) { surOui(pv) }
                Pastille("Non", false) { surNon(pv) }
                TextButton({ surAutrement(pv) }) { Text("Oui, mais autrement", color = p.accentFonce, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** Le sport du jour : séances faites, puis séances prévues plus tard. */
@Composable
fun SectionSport(
    seances: List<Seance>,
    prevues: List<Prevue>,
    kg: Double,
    surAjouter: () -> Unit,
    surOuvrir: (Seance) -> Unit,
    surOui: (Prevue) -> Unit,
) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Etiquette("Sport du jour", modifier = Modifier.weight(1f))
        TextButton(surAjouter) {
            Icon(Icons.Filled.Add, null, tint = p.accent, modifier = Modifier.size(18.dp))
            Text("Séance", color = p.accent, fontWeight = FontWeight.Bold)
        }
    }
    if (seances.isEmpty() && prevues.isEmpty()) Text("Pas de sport enregistré pour ce jour.", color = p.texte2, fontSize = 14.sp)
    seances.forEach { s -> LigneSeance(s) { surOuvrir(s) } }
    prevues.forEach { pv ->
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .border(2.dp, p.bordure, RoundedCornerShape(20.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.FitnessCenter, null, tint = p.texte2, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Prévue à ${heureMinutes(pv.programme.heure)} · ${duree(pv.programme.minutes)}", color = p.texte2, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(pv.programme.nom, color = p.texte, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Pastille("Fait", false) { surOui(pv) }
        }
    }
}

/** Nombre de kilos pour le calcul : la dernière pesée, sinon le poids du profil, sinon 70 kg. */
fun kgPourSport(c: android.content.Context): Double =
    Pesees.derniere(c)?.kg ?: Profils.lire(c)?.poidsDepart ?: 70.0
