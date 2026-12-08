package nl.lrvdlinden.bingr

import android.app.ActivityManager
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * Build 225 (Android): de Android-kant van [Build225Logic] (de logica en de tests staan daar).
 */

/** Apparaat met weinig geheugen (Android Go, tv-boxen en Fire TV-sticks met een kleine heap): lichtere instellingen. */
object Device225 {
    @Volatile private var cached: Boolean? = null

    fun of(ctx: Context): Boolean = cached ?: runCatching {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        Build225Logic.Device.isLow(am.isLowRamDevice, am.memoryClass)
    }.getOrDefault(false).also { cached = it }

    val low: Boolean get() = of(AppState.appContext)
}

/**
 * Waar de gebruiker nu is (tabblad van het hoofdscherm), voor [Playlists]: een veranderde catalogus verschijnt niet midden in
 * Live TV, de gids of de speler (zie [Build225Logic.Publish]). Main.kt zet [tab]; buiten het hoofdscherm telt het niet.
 */
object Ui225 {
    var tab by mutableIntStateOf(0)
}

/**
 * Build 225: houdt bij een verversing bij of de download gelijk was aan de vorige geslaagde import. [force] = handmatig
 * vernieuwen: de controle wordt overgeslagen (er wordt dan altijd ingelezen). Na het ophalen: [unchanged] = niets te doen,
 * [stored] = de vingerafdrukken die na het geslaagd wegschrijven bewaard worden (null = niets bewaren, ook de oude wissen).
 */
class Fetch225(val force: Boolean) {
    @Volatile var unchanged: Boolean = false
    @Volatile var stored: Build225Logic.Fingerprint.Stored? = null
}
