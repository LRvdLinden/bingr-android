package nl.lrvdlinden.bingr

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Build 201: verplichte update. De functie `app-update` (publiek, zonder login) zegt of deze build te oud is
 * (`{ok, required, min_build, url}`). Bij `required` staat er een blokkerend scherm met één knop "Download update".
 * Controle bij het starten en bij terugkeer naar de voorgrond, hooguit één keer per uur, buiten de hoofdthread met een
 * timeout van 5 seconden. Fail-open: een netwerkfout, 5xx, timeout of ongeldig antwoord laat de stand ongewijzigd en toont
 * nooit een popup. Pure logica in Build201Logic.Update.
 */
object AppUpdate {
    /** Het scherm "Update beschikbaar" staat over alles heen. */
    var required by mutableStateOf(false)
        private set
    /** Adres van de download (altijd https). */
    var url by mutableStateOf(Build201Logic.Update.DEFAULT_URL)
        private set

    private var lastCheck: Long? = null
    @Volatile private var running = false

    private val platform: String get() = if (AppState.isTV) "androidtv" else "android"

    fun checkIfDue() {
        if (!Secrets.accountsConfigured || running) return
        val now = System.currentTimeMillis()
        if (!Build201Logic.Update.due(now, lastCheck)) return
        lastCheck = now
        running = true
        AppScope.launch {
            try { check() } catch (e: CancellationException) { throw e } catch (_: Throwable) { } finally { running = false }
        }
    }

    private suspend fun check() {
        val build = BuildConfig.VERSION_CODE
        val body = buildJsonObject { put("platform", platform); put("build", build) }.toString()
        val r = withTimeoutOrNull(Build201Logic.Update.TIMEOUT_MS) {
            Http.request(
                Secrets.supabaseUrl + "/functions/v1/app-update", method = "POST",
                headers = mapOf("apikey" to Secrets.supabaseAnonKey, "Accept" to "application/json"), jsonBody = body,
            )
        } ?: return
        val j = runCatching { Http.json.parseToJsonElement(r.body) }.getOrNull()
        val res = Build201Logic.Update.interpret(r.code, j.jB("ok"), j.jB("required"), j.jI("min_build"), j.jS("url")) ?: return
        url = Build201Logic.Update.downloadUrl(res.url)
        required = Build201Logic.Update.mustUpdate(res, build)
    }
}
