package org.agnelli.foodadvisor

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Le rappel du soir : à 20 h, une notification par séance prévue encore sans réponse,
 * avec les boutons « Oui » et « Non ». Réglage dans l'onglet Sport, éteint par défaut.
 */
object RappelSport {
    private const val CANAL = "rappel-sport"
    const val ACTION_RAPPEL = "org.agnelli.foodadvisor.RAPPEL_SPORT"
    const val ACTION_OUI = "org.agnelli.foodadvisor.SPORT_OUI"
    const val ACTION_NON = "org.agnelli.foodadvisor.SPORT_NON"
    private val HEURE = LocalTime.of(20, 0)

    private fun declencheur(c: Context) = PendingIntent.getBroadcast(
        c, 0, Intent(c, RecepteurRappel::class.java).setAction(ACTION_RAPPEL),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Pose (ou retire) l'alarme quotidienne selon le réglage. */
    fun programmer(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(declencheur(c))
        if (!Reglages.rappelSport(c)) return
        var t = LocalDateTime.of(LocalDate.now(), HEURE)
        if (t.isBefore(LocalDateTime.now())) t = t.plusDays(1)
        val ms = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        am.setInexactRepeating(AlarmManager.RTC_WAKEUP, ms, AlarmManager.INTERVAL_DAY, declencheur(c))
    }

    fun notifier(c: Context) {
        val liste = Entrainements.aConfirmer(c)
        if (liste.isEmpty()) return
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CANAL) == null) {
            nm.createNotificationChannel(NotificationChannel(CANAL, "Séances de sport", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val ouvrir = PendingIntent.getActivity(
            c, 1, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        liste.forEach { pv ->
            val num = numero(pv)
            fun reponse(action: String) = PendingIntent.getBroadcast(
                c, num * 2 + if (action == ACTION_OUI) 1 else 0,
                Intent(c, RecepteurRappel::class.java).setAction(action)
                    .putExtra("programme", pv.programme.id).putExtra("jour", pv.jour.toEpochDay()),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val n = NotificationCompat.Builder(c, CANAL)
                .setSmallIcon(R.drawable.ic_notif_sport)
                .setContentTitle("${pv.programme.nom}, ${nomJour(pv.jour).lowercase()} à ${heureMinutes(pv.programme.heure)}")
                .setContentText("Êtes-vous bien allé au sport ?")
                .setContentIntent(ouvrir)
                .setAutoCancel(true)
                .addAction(0, "Oui", reponse(ACTION_OUI))
                .addAction(0, "Non", reponse(ACTION_NON))
                .build()
            runCatching { NotificationManagerCompat.from(c).notify(num, n) }
        }
    }

    fun numero(pv: Prevue) = (pv.programme.id xor pv.jour.toEpochDay()).hashCode() and 0x3fffffff

    fun retirer(c: Context, pv: Prevue) = NotificationManagerCompat.from(c).cancel(numero(pv))
}

class RecepteurRappel : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        when (i.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> RappelSport.programmer(c)
            RappelSport.ACTION_RAPPEL -> RappelSport.notifier(c)
            RappelSport.ACTION_OUI, RappelSport.ACTION_NON -> {
                val id = i.getLongExtra("programme", 0L)
                val jour = LocalDate.ofEpochDay(i.getLongExtra("jour", LocalDate.now().toEpochDay()))
                val pv = Entrainements.prevues(c, jour).firstOrNull { it.programme.id == id }
                if (pv != null) {
                    Entrainements.repondre(c, pv, faite = i.action == RappelSport.ACTION_OUI)
                    RappelSport.retirer(c, pv)
                }
            }
        }
    }
}
