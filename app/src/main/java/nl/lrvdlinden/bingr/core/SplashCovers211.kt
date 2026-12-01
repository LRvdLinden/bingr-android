package nl.lrvdlinden.bingr

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Build 211: de echte covers van de 10 populairste films en series van de week voor de splash en het inlogscherm.
 * De server (`splash-covers`, publiek, zonder login, TMDB-sleutel alleen daar) geeft de lijst; de app bewaart hem lokaal en
 * ververst hem hooguit eens per 24 uur. Fail-open: bij een fout blijft de oude lijst staan; zonder lijst vallen de schermen
 * terug op covers uit je eigen bibliotheek (= SplashCovers211.swift).
 */
object SplashCovers211 {
    private const val KEY = "splash.top"
    private const val STAMP = "splash.top.at"
    @Volatile private var running = false

    fun stored(): List<String> = runCatching {
        Http.json.decodeFromString(ListSerializer(String.serializer()), Prefs.string(KEY) ?: "[]")
    }.getOrDefault(emptyList())

    fun due(): Boolean = SplashCovers211Logic.due(stored().isNotEmpty(), Prefs.long(STAMP, 0), System.currentTimeMillis())

    private fun posters(j: kotlinx.serialization.json.JsonElement?, k: String): List<String?> =
        ((j as? JsonObject)?.get(k) as? JsonArray)?.map { (it as? JsonObject)?.get("poster")?.jsonPrimitive?.contentOrNull } ?: emptyList()

    /** Ophalen en bewaren; true = er staat nu een (nieuwe) lijst. Bij een fout verandert er niets. */
    suspend fun refresh(timeoutMs: Long = 5000): Boolean {
        if (!Secrets.accountsConfigured || running) return false
        running = true
        try {
            val r = withTimeoutOrNull(timeoutMs) {
                Http.request(Secrets.supabaseUrl + "/functions/v1/splash-covers",
                    headers = mapOf("apikey" to Secrets.supabaseAnonKey, "Accept" to "application/json"))
            } ?: return false
            if (r.code != 200) return false
            val j = runCatching { Http.json.parseToJsonElement(r.body) }.getOrNull() ?: return false
            if ((j as? JsonObject)?.get("ok")?.jsonPrimitive?.booleanOrNull != true) return false
            val list = SplashCovers211Logic.merge(posters(j, "movies"), posters(j, "tv"))
            if (list.isEmpty()) return false
            Prefs.put(KEY, Http.json.encodeToString(ListSerializer(String.serializer()), list))
            Prefs.put(STAMP, System.currentTimeMillis())
            return true
        } catch (e: CancellationException) { throw e } catch (_: Throwable) { return false } finally { running = false }
    }

    /** Bij het starten: alleen als de lijst oud is of ontbreekt; wacht niet. */
    fun refreshInBackground() { if (due()) AppScope.launch { refresh() } }
}
