package org.agnelli.foodadvisor

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Produits emballés par leur code-barres, base Open Food Facts (licence ODbL).
 * Un appel par code lu, jamais en série ; chaque produit trouvé est gardé sur le téléphone
 * et ne se redemande pas. Les valeurs sont celles de l'étiquette, pour 100 g.
 */
object OpenFoodFacts {
    /** Code des lignes venues d'Open Food Facts : négatif, pour ne jamais croiser un code CIQUAL. */
    const val CODE = -1

    data class Produit(
        val ean: String,
        val nom: String,
        val kcal: Double,
        val proteines: Double,
        val glucides: Double,
        val lipides: Double,
        /** Portion indiquée sur l'emballage, en grammes, ou null. */
        val portion: Int?,
    ) {
        fun ligne(grammes: Int = portion ?: 100) =
            Ligne(CODE, nom, grammes, kcal, proteines, glucides, lipides, "code-barres $ean", "")
    }

    private fun cache(c: Context) = c.getSharedPreferences("open-food-facts", Context.MODE_PRIVATE)

    /** Le produit, depuis le téléphone s'il a déjà été lu, sinon depuis Open Food Facts. Hors du fil principal. */
    fun chercher(c: Context, ean: String): Produit {
        val code = ean.filter { it.isDigit() }
        if (code.length < 8) throw IllegalStateException("code-barres illisible : $ean")
        cache(c).getString(code, null)?.let { s -> runCatching { lire(code, JSONObject(s)) }.getOrNull()?.let { return it } }

        val adresse = "https://world.openfoodfacts.org/api/v2/product/$code.json" +
            "?fields=product_name_fr,product_name,generic_name_fr,brands,nutriments,serving_quantity"
        val cx = URL(adresse).openConnection() as HttpURLConnection
        cx.connectTimeout = 10_000
        cx.readTimeout = 10_000
        // Open Food Facts demande un nom d'application ; aucune donnée personnelle n'est envoyée
        cx.setRequestProperty("User-Agent", "KaloPix/${BuildConfig.VERSION_NAME} (Android)")
        val code404 = cx.responseCode == 404
        val texte = try {
            (if (code404) cx.errorStream else cx.inputStream)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
        } finally {
            cx.disconnect()
        }
        val o = runCatching { JSONObject(texte) }.getOrNull()
        if (code404 || o == null || o.optInt("status") != 1) {
            throw IllegalStateException("produit $code absent d'Open Food Facts : choisissez l'aliment dans la table")
        }
        val p = o.getJSONObject("product")
        val produit = lire(code, p)
        cache(c).edit().putString(code, p.toString()).apply()
        return produit
    }

    private fun lire(ean: String, p: JSONObject): Produit {
        val n = p.optJSONObject("nutriments") ?: JSONObject()
        val kcal = n.optDouble("energy-kcal_100g", Double.NaN).takeIf { !it.isNaN() }
            ?: n.optDouble("energy_100g", Double.NaN).takeIf { !it.isNaN() }?.let { it / 4.184 }
            ?: throw IllegalStateException("produit $ean sans valeur énergétique dans Open Food Facts")
        val nom = listOf("product_name_fr", "product_name", "generic_name_fr").map { p.optString(it).trim() }.firstOrNull { it.isNotEmpty() } ?: "Produit $ean"
        val marque = p.optString("brands").split(',').firstOrNull()?.trim().orEmpty()
        return Produit(
            ean, if (marque.isNotEmpty() && !nom.contains(marque, ignoreCase = true)) "$nom ($marque)" else nom,
            kcal, n.optDouble("proteins_100g", 0.0), n.optDouble("carbohydrates_100g", 0.0), n.optDouble("fat_100g", 0.0),
            p.optDouble("serving_quantity", Double.NaN).takeIf { !it.isNaN() && it in 1.0..2000.0 }?.toInt(),
        )
    }
}
