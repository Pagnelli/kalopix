package org.agnelli.foodadvisor

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Les mascottes, découpées dans une planche d'illustrations par outils/decouper_mascottes.py ;
 * le choix se fait dans les réglages.
 */
enum class Mascotte(val id: String, val nom: String, val image: Int) {
    FRAISE("fraise", "Fraise", R.drawable.mascotte_fraise),
    AVOCAT("avocat", "Avocat", R.drawable.mascotte_avocat),
    POMME("pomme", "Pomme", R.drawable.mascotte_pomme),
    BANANE("banane", "Banane", R.drawable.mascotte_banane),
    ORANGE("orange", "Orange", R.drawable.mascotte_orange),
    CITRON("citron", "Citron", R.drawable.mascotte_citron),
    POIRE("poire", "Poire", R.drawable.mascotte_poire),
    TOMATE("tomate", "Tomate", R.drawable.mascotte_tomate),
    CAROTTE("carotte", "Carotte", R.drawable.mascotte_carotte),
    BROCOLI("brocoli", "Brocoli", R.drawable.mascotte_brocoli);

    companion object {
        fun parId(id: String?) = entries.firstOrNull { it.id == id } ?: FRAISE
    }
}

@Composable
fun DessinMascotte(m: Mascotte, taille: Dp = 72.dp, modifier: Modifier = Modifier) {
    Image(painterResource(m.image), m.nom, modifier.size(taille))
}
