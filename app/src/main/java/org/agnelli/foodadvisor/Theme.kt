package org.agnelli.foodadvisor

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Les couleurs d'un thème. Les trois couleurs des nutriments sont les mêmes partout dans l'application. */
data class Palette(
    val id: String,
    val nom: String,
    val sombre: Boolean,
    val fond: Color,
    val carte: Color,
    val bordure: Color,
    val texte: Color,
    val texte2: Color,
    val accent: Color,
    val accentFonce: Color,
    val accentPale: Color,
    val rose: Color,
    val rosePale: Color,
    val glucides: Color,
    val proteines: Color,
    val lipides: Color,
    val piste: Color,
    val danger: Color,
)

/** Thème clair et festif : fond lilas très pâle, cartes blanches, vert vif et rose. */
val Girly = Palette(
    id = "girly", nom = "Girly", sombre = false,
    fond = Color(0xFFF7F1F8), carte = Color(0xFFFFFFFF), bordure = Color(0xFFEDE2EE),
    texte = Color(0xFF1D1A22), texte2 = Color(0xFF8C8495),
    accent = Color(0xFF58CC02), accentFonce = Color(0xFF46A302), accentPale = Color(0xFFE9F8DC),
    rose = Color(0xFFFF4F93), rosePale = Color(0xFFFFE4EF),
    glucides = Color(0xFFF0A23C), proteines = Color(0xFFE85D86), lipides = Color(0xFF8A5CC9),
    piste = Color(0xFFF0E8F1), danger = Color(0xFFE5484D),
)

/** Thème sombre, celui des premières maquettes. */
val Sombre = Palette(
    id = "sombre", nom = "Sombre", sombre = true,
    fond = Color(0xFF0E1012), carte = Color(0xFF171A1D), bordure = Color(0xFF272C31),
    texte = Color(0xFFE8EBED), texte2 = Color(0xFF8D969E),
    accent = Color(0xFF9CCB6B), accentFonce = Color(0xFF6E9A45), accentPale = Color(0xFF1E2A17),
    rose = Color(0xFFE58FB0), rosePale = Color(0xFF2B1C23),
    glucides = Color(0xFFE0A458), proteines = Color(0xFFD96C84), lipides = Color(0xFF9A84D6),
    piste = Color(0xFF23282D), danger = Color(0xFFE5484D),
)

val Palettes = listOf(Girly, Sombre)

fun palette(id: String) = Palettes.firstOrNull { it.id == id } ?: Girly

val LocalPalette = staticCompositionLocalOf { Girly }

@Composable
fun ThemeFood(p: Palette, contenu: @Composable () -> Unit) {
    val schema = if (p.sombre) darkColorScheme(
        primary = p.accent, onPrimary = Color(0xFF0E1012), secondary = p.rose,
        background = p.fond, onBackground = p.texte, surface = p.carte, onSurface = p.texte,
        surfaceVariant = p.piste, onSurfaceVariant = p.texte2, outline = p.bordure, error = p.danger,
    ) else lightColorScheme(
        primary = p.accent, onPrimary = Color.White, secondary = p.rose,
        background = p.fond, onBackground = p.texte, surface = p.carte, onSurface = p.texte,
        surfaceVariant = p.piste, onSurfaceVariant = p.texte2, outline = p.bordure, error = p.danger,
    )
    MaterialTheme(colorScheme = schema) {
        CompositionLocalProvider(LocalPalette provides p) { contenu() }
    }
}
