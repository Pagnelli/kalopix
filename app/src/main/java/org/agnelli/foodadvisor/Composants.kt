package org.agnelli.foodadvisor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.util.Locale

/** Nombre entier avec une espace fine pour les milliers : « 1 959 ». */
fun entier(v: Double): String = String.format(Locale.FRANCE, "%,d", Math.round(v)).replace(',', ' ').replace(' ', ' ')

@Composable
fun Carte(
    modifier: Modifier = Modifier,
    bord: Color? = null,
    fondCarte: Color? = null,
    contenu: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalPalette.current
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(fondCarte ?: p.carte)
            .border(2.dp, bord ?: p.bordure, RoundedCornerShape(20.dp))
            .padding(16.dp),
        content = contenu,
    )
}

/** Petite étiquette en capitales espacées, comme dans les maquettes. */
@Composable
fun Etiquette(texte: String, couleur: Color? = null, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Text(
        texte.uppercase(Locale.FRANCE), modifier = modifier, color = couleur ?: p.texte2,
        fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp,
    )
}

/** Gros bouton plein, avec une ombre franche dessous : l'action principale de l'écran. */
@Composable
fun BoutonPrincipal(
    texte: String,
    modifier: Modifier = Modifier,
    icone: ImageVector? = null,
    couleur: Color? = null,
    couleurFoncee: Color? = null,
    action: () -> Unit,
) {
    val p = LocalPalette.current
    val forme = RoundedCornerShape(18.dp)
    Box(
        modifier
            .height(58.dp)
            .clip(forme)
            .background(couleurFoncee ?: p.accentFonce)
            .clickable(onClick = action)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(53.dp)
                .clip(forme)
                .background(couleur ?: p.accent),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icone != null) {
                Icon(icone, null, tint = Color.White, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(texte.uppercase(Locale.FRANCE), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, letterSpacing = 1.sp)
        }
    }
}

/** Tuile carrée du bas de l'écran du jour : icône et mot ; la principale est pleine. */
@Composable
fun Tuile(texte: String, icone: ImageVector, modifier: Modifier = Modifier, principale: Boolean = false, action: () -> Unit) {
    val p = LocalPalette.current
    val forme = RoundedCornerShape(18.dp)
    Column(
        modifier
            .height(70.dp)
            .clip(forme)
            .background(if (principale) p.accent else p.carte)
            .border(2.dp, if (principale) p.accentFonce else p.bordure, forme)
            .clickable(onClick = action),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icone, null, tint = if (principale) Color.White else p.accent, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(4.dp))
        Text(texte, color = if (principale) Color.White else p.texte, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
    }
}

/** Bouton blanc bordé, pour l'action d'à côté. */
@Composable
fun BoutonSecondaire(texte: String, modifier: Modifier = Modifier, icone: ImageVector? = null, action: () -> Unit) {
    val p = LocalPalette.current
    val forme = RoundedCornerShape(18.dp)
    Row(
        modifier
            .height(58.dp)
            .clip(forme)
            .background(p.carte)
            .border(2.dp, p.bordure, forme)
            .clickable(onClick = action),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icone != null) {
            Icon(icone, null, tint = p.accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(texte.uppercase(Locale.FRANCE), color = p.accent, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, letterSpacing = 1.sp)
    }
}

/** La mascotte et sa bulle. */
@Composable
fun MascotteBulle(m: Mascotte, titre: String, detail: String) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        DessinMascotte(m, 84.dp)
        Spacer(Modifier.width(10.dp))
        Carte(Modifier.weight(1f)) {
            Text(titre, color = p.texte, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, lineHeight = 22.sp)
            if (detail.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(detail, color = p.texte2, fontSize = 14.sp, lineHeight = 19.sp)
            }
        }
    }
}

/** Calories du jour : anneau coloré par nutriment, sur la piste de l'objectif. */
@Composable
fun Anneau(kcal: Double, objectif: Int, glucides: Double, proteines: Double, lipides: Double, taille: Dp = 210.dp) {
    val p = LocalPalette.current
    Box(Modifier.size(taille), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val epais = 18.dp.toPx()
            val cote = size.minDimension - epais
            val coin = Offset((size.width - cote) / 2, (size.height - cote) / 2)
            val zone = Size(cote, cote)
            drawArc(p.piste, 0f, 360f, false, coin, zone, style = Stroke(epais))
            val parts = listOf(glucides * 4 to p.glucides, proteines * 4 to p.proteines, lipides * 9 to p.lipides)
            val somme = parts.sumOf { it.first }
            if (kcal > 0 && somme > 0) {
                val total = (kcal / objectif).coerceAtMost(1.0) * 360.0
                var debut = -90f
                for ((v, c) in parts) {
                    val angle = (v / somme * total).toFloat()
                    if (angle > 0.5f) {
                        drawArc(c, debut, angle, false, coin, zone, style = Stroke(epais, cap = StrokeCap.Butt))
                        debut += angle
                    }
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(entier(kcal), color = p.texte, fontWeight = FontWeight.Black, fontSize = 44.sp)
            Etiquette("kcal sur ${entier(objectif.toDouble())}")
        }
    }
}

/** Trois cartes : glucides, protéines, lipides, en grammes et en part des calories. */
@Composable
fun CartesNutriments(glucides: Double, proteines: Double, lipides: Double, objectif: Int? = null) {
    val p = LocalPalette.current
    val kcal = glucides * 4 + proteines * 4 + lipides * 9
    // cibles du jour : 50 % glucides, 20 % protéines, 30 % lipides de l'objectif
    val cibles = objectif?.let { listOf(it * 0.50 / 4, it * 0.20 / 4, it * 0.30 / 9) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for ((i, q) in listOf(
            Quatre("Glucides", glucides, 4.0, p.glucides),
            Quatre("Protéines", proteines, 4.0, p.proteines),
            Quatre("Lipides", lipides, 9.0, p.lipides),
        ).withIndex()) {
            val (nom, g, fact, c) = q
            Carte(Modifier.weight(1f)) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(c))
                    Spacer(Modifier.height(4.dp))
                    Text("${entier(g)} g", color = p.texte, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    cibles?.let { Text("sur ${entier(it[i])} g", color = p.texte2, fontSize = 11.sp) }
                    Text(nom, color = p.texte2, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    val part = if (kcal > 0) g * fact / kcal * 100 else 0.0
                    Text("${entier(part)} %", color = p.texte2.copy(alpha = 0.7f), fontSize = 12.sp)
                }
            }
        }
    }
}

data class Quatre<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

/** Barres des sept derniers jours, ligne pointillée de l'objectif. */
@Composable
fun Semaine(jours: List<Pair<LocalDate, Double>>, objectif: Int, choisi: LocalDate) {
    val p = LocalPalette.current
    val haut = maxOf(objectif.toDouble() * 1.25, jours.maxOfOrNull { it.second } ?: 0.0)
    Column {
        Canvas(Modifier.fillMaxWidth().height(110.dp)) {
            val n = jours.size
            val pas = size.width / n
            val largeur = pas * 0.56f
            val yObjectif = size.height * (1 - (objectif / haut)).toFloat()
            jours.forEachIndexed { i, (j, v) ->
                val h = (size.height * (v / haut)).toFloat()
                val x = i * pas + (pas - largeur) / 2
                drawRoundRect(p.piste, Offset(x, 0f), Size(largeur, size.height), androidx.compose.ui.geometry.CornerRadius(10f, 10f))
                if (h > 0) {
                    val c = when {
                        v > objectif * 1.1 -> p.rose
                        j == choisi -> p.accent
                        else -> p.accent.copy(alpha = 0.55f)
                    }
                    drawRoundRect(c, Offset(x, size.height - h), Size(largeur, h), androidx.compose.ui.geometry.CornerRadius(10f, 10f))
                }
            }
            drawLine(
                p.texte2, Offset(0f, yObjectif), Offset(size.width, yObjectif), 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
            )
        }
        Row(Modifier.fillMaxWidth()) {
            jours.forEach { (j, _) ->
                Text(
                    j.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, Locale.FRANCE).uppercase(Locale.FRANCE),
                    modifier = Modifier.weight(1f).padding(top = 4.dp), textAlign = TextAlign.Center,
                    color = if (j == choisi) p.texte else p.texte2, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                )
            }
        }
    }
}

/** Pastille de confiance du modèle. */
@Composable
fun Confiance(niveau: String) {
    val p = LocalPalette.current
    val (c, t) = when (niveau.lowercase(Locale.FRANCE)) {
        "haute" -> p.accent to "sûr"
        "moyenne" -> p.glucides to "probable"
        "faible" -> p.rose to "à vérifier"
        else -> return
    }
    Text(
        t, color = c, fontSize = 11.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(c.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}
