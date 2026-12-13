# Noms conservés : traces de plantage lisibles.
-dontobfuscate

# Code de l'application : petit, gardé entier par prudence (JSON, états Compose).
-keep class org.agnelli.foodadvisor.** { *; }

# LiteRT-LM (IA locale) : classes appelées depuis le code natif et sérialisées par Gson.
-keep class com.google.ai.edge.litertlm.** { *; }
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**

# Fonctions Kotlin passées au code natif : interfaces et méthodes invoke intactes.
-keep interface kotlin.jvm.functions.** { *; }
-keepclassmembers class * implements kotlin.jvm.functions.Function* { *; }
