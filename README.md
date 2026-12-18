# KaloPix

Application Android en français : photographiez votre assiette, l'application reconnaît les aliments,
estime les portions et calcule les calories. **Tout se passe sur le téléphone** : les photos ne le quittent pas.

Site et téléchargement : <https://kalopix.agnelli.org>

<p align="center">
  <img src="site/captures/journee.webp" width="230" alt="Écran du jour">
  <img src="site/captures/analyse.webp" width="230" alt="Analyse d'une assiette">
  <img src="site/captures/mascottes.webp" width="230" alt="Thèmes et mascottes">
</p>

## Ce que fait l'application

- **Quatre façons d'entrer un repas** : photo, photo de la galerie (l'heure de la prise de vue devient l'heure
  du repas), dictée (« ce midi, des lentilles et deux saucisses »), recette déjà enregistrée.
- **Analyse sur le téléphone** par Gemma 4 (E4B, plus précis, ou E2B, plus rapide), avec le moteur LiteRT-LM
  de Google. Le modèle propose les aliments et leurs grammes ; vous corrigez d'un geste.
- **Calories** tirées de la table CIQUAL 2025 de l'ANSES (3 341 aliments), jamais inventées par le modèle.
- **Code-barres** des produits emballés, par Open Food Facts.
- **Sport** : près de 150 sports (vos favoris en tête), séances programmées chaque semaine avec une simple
  question « Êtes-vous bien allé au sport ? », calories dépensées notées (ajout à l'objectif du jour au choix,
  éteint par défaut), rappel du soir au choix.
- **Profil et objectif** calculé (formule de Mifflin-St Jeor) ou fixé à la main ; **pesées** et courbe de poids.
- **Thèmes** Girly ou Sombre, dix mascottes au choix ; mises à jour proposées automatiquement.

## Compiler

Projet Android Gradle (Kotlin 2.4, Jetpack Compose, `compileSdk` 34, `minSdk` 26, arm64) :

```bash
gradle assembleRelease
```

Sans fichier `/keystore/keystore.properties`, l'APK est signé avec la clé de débogage.
Le modèle Gemma (2,6 à 3,7 Go) n'est pas dans le dépôt : l'application le télécharge au premier lancement.

## Sources des données

- **Table CIQUAL 2025**, ANSES, licence CC BY 4.0 — doi:[10.5281/zenodo.17550132](https://doi.org/10.5281/zenodo.17550132).
  Réduite par `outils/construire_ciqual.py` dans `app/src/main/assets/ciqual.tsv`.
- **Gemma 4 E4B et E2B**, Google, licence Apache 2.0, fichiers LiteRT de la communauté `litert-community` sur Hugging Face.
- **Open Food Facts**, licence ODbL : un appel par code-barres lu, produit gardé ensuite sur le téléphone.
- **Intensités des sports** : *Compendium of Physical Activities* (2024), valeurs MET ; calories estimées
  par (MET − 1) × poids × durée, sans la dépense de repos déjà comptée dans l'objectif.
- Lecture des codes-barres : **ZXing Android Embedded** (Apache 2.0).

## Avertissement

Les valeurs affichées sont des estimations indicatives : les portions et les graisses cachées restent la
principale source d'erreur. L'application ne remplace pas l'avis d'un professionnel de santé.

## Licence

MIT — voir [LICENSE](LICENSE).
