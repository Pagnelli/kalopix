package org.agnelli.foodadvisor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * « Mes assiettes » : les repas déjà enregistrés, un par plat, le plus récent d'abord.
 * Toucher un plat le reprend à l'heure actuelle, aliments et grammes compris, sans nouvelle analyse.
 */
@Composable
fun EcranAlbum(repas: List<Repas>, surChoisir: (Repas) -> Unit, surRetour: () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().background(p.fond).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(surRetour) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour", tint = p.accent) }
            Text("Mes assiettes", color = p.texte, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
        }
        Text(
            "Un plat déjà mangé ? Touchez-le : il est repris avec ses aliments, à l'heure actuelle.",
            color = p.texte2, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
        )
        if (repas.isEmpty()) {
            Text("Aucun repas enregistré pour l'instant.", color = p.texte2, modifier = Modifier.padding(18.dp))
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f).padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(repas, key = { it.id }) { r ->
                Column(
                    Modifier.clip(RoundedCornerShape(18.dp)).background(p.carte)
                        .border(2.dp, p.bordure, RoundedCornerShape(18.dp))
                        .clickable { surChoisir(r) },
                ) {
                    Vignette(r.photo, 400, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)))
                    Column(Modifier.padding(10.dp)) {
                        Text(
                            r.plat.ifBlank { r.lignes.joinToString(", ") { it.nom.substringBefore(',') } },
                            color = p.texte, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        Text("${entier(r.kcal)} kcal", color = p.rose, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

/** Les recettes enregistrées, avec recherche ; un appui long propose la suppression. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun EcranRecettes(recettes: List<Recette>, surChoisir: (Recette) -> Unit, surSupprimer: (Recette) -> Unit, surRetour: () -> Unit) {
    val p = LocalPalette.current
    var requete by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    var aSupprimer by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Recette?>(null) }
    val visibles = recettes.filter { requete.isBlank() || Ciqual.normaliser(it.nom).contains(Ciqual.normaliser(requete)) }
    Column(Modifier.fillMaxSize().background(p.fond).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(surRetour) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour", tint = p.accent) }
            Text("Mes recettes", color = p.texte, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
        }
        androidx.compose.material3.OutlinedTextField(
            value = requete, onValueChange = { requete = it }, singleLine = true,
            placeholder = { Text("Chercher une recette") },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = RoundedCornerShape(16.dp),
        )
        if (recettes.isEmpty()) {
            Text(
                "Aucune recette pour l'instant. Sur un repas, touchez « Enregistrer comme recette » pour le garder ici.",
                color = p.texte2, fontSize = 14.sp, modifier = Modifier.padding(18.dp),
            )
        }
        androidx.compose.foundation.lazy.LazyColumn(
            Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(visibles.size, key = { visibles[it].id }) { i ->
                val r = visibles[i]
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.carte)
                        .border(2.dp, p.bordure, RoundedCornerShape(18.dp))
                        .combinedClickable(onClick = { surChoisir(r) }, onLongClick = { aSupprimer = r })
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Vignette(r.photo, 160, Modifier.padding(end = 12.dp).aspectRatio(1f).fillMaxWidth(0.18f).clip(RoundedCornerShape(12.dp)))
                    Column(Modifier.weight(1f)) {
                        Text(r.nom, color = p.texte, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(r.lignes.joinToString(", ") { it.nom.substringBefore(',') }, color = p.texte2, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("${entier(r.kcal)} kcal", color = p.rose, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                }
            }
        }
    }
    aSupprimer?.let { r ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { aSupprimer = null },
            title = { Text("Supprimer cette recette ?") },
            text = { Text("« ${r.nom} » sera retirée de vos recettes. Les repas déjà enregistrés ne changent pas.") },
            confirmButton = { androidx.compose.material3.TextButton({ surSupprimer(r); aSupprimer = null }) { Text("Supprimer", color = p.danger) } },
            dismissButton = { androidx.compose.material3.TextButton({ aSupprimer = null }) { Text("Garder") } },
        )
    }
}
