package nl.lrvdlinden.bingr

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class HttpException(val code: Int, message: String) : Exception(message)

/** Netwerk: één OkHttp-client, JSON via kotlinx.serialization. Alles op Dispatchers.IO. */
object Http {
    /**
     * build 97: uit BuildConfig in plaats van vast in de code. Bewust alleen de versie ("Bingr v1.0.0", zoals altijd):
     * IPTV-panelen en de server zien zo precies dezelfde User-Agent; het buildnummer gaat apart mee (app_version).
     */
    val USER_AGENT: String = "Bingr v" + BuildConfig.VERSION_NAME
    val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true; explicitNulls = false }
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        // screenshotmodus (alleen de screenshot-build, ScreenshotMode.kt): geen netwerk
        .addInterceptor { chain ->
            if (Screenshots.isActive) throw java.io.IOException("Screenshot mode: no network")
            // build 141: belastingmodus (alleen de rooktest-build): ook geen netwerk
            if (BuildConfig.STRESS) throw java.io.IOException("Stress mode: no network")
            chain.proceed(chain.request())
        }
        .build()

    /** [retryAfter] (build 154): `Retry-After` in seconden (bij een 429), null = niet meegegeven. */
    data class Response(val code: Int, val body: String, val bytes: ByteArray? = null, val retryAfter: Long? = null) {
        val ok: Boolean get() = code in 200..299
    }

    suspend fun request(
        url: String,
        method: String = "GET",
        headers: Map<String, String> = emptyMap(),
        jsonBody: String? = null,
        formBody: Map<String, String>? = null,
        raw: Boolean = false,
    ): Response = withContext(Dispatchers.IO) {
        val b = Request.Builder().url(url).header("User-Agent", USER_AGENT)
        headers.forEach { (k, v) -> b.header(k, v) }
        when {
            jsonBody != null -> b.method(method, jsonBody.toRequestBody("application/json".toMediaType()))
            formBody != null -> b.method(method, formBody.entries.joinToString("&") {
                java.net.URLEncoder.encode(it.key, "UTF-8") + "=" + java.net.URLEncoder.encode(it.value, "UTF-8")
            }.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            method != "GET" -> b.method(method, ByteArray(0).toRequestBody(null))
        }
        client.newCall(b.build()).execute().use { r ->
            if (raw) { val bytes = r.body?.bytes() ?: ByteArray(0); Response(r.code, "", bytes) }
            else Response(r.code, r.body?.string() ?: "", retryAfter = r.header("Retry-After")?.trim()?.toLongOrNull())
        }
    }

    /**
     * Build 225: antwoord van [save]. [sha256] = vingerafdruk (hex) van de ontvangen bytes, [charset] uit Content-Type
     * (standaard UTF-8), [head] = begin van het antwoord bij een foutstatus (voor de foutmelding).
     */
    class Saved(val code: Int, val sha256: String, val bytes: Long, val charset: String, val head: String = "") {
        val ok: Boolean get() = code in 200..299
    }

    /**
     * Build 225: GET naar een bestand in plaats van een String (grote Xtream-lijsten: tientallen MB), met een SHA-256 over de
     * bytes tijdens het binnenhalen. Zo staat er tijdens het downloaden niets in het geheugen en kan er vergeleken worden met
     * de vorige keer voordat er iets ingelezen wordt. Bij een foutstatus wordt [dest] niet geschreven. Nooit loggen (de URL
     * bevat inloggegevens).
     */
    suspend fun save(url: String, dest: java.io.File, headers: Map<String, String> = emptyMap()): Saved = withContext(Dispatchers.IO) {
        val b = Request.Builder().url(url).header("User-Agent", USER_AGENT)
        headers.forEach { (k, v) -> b.header(k, v) }
        client.newCall(b.build()).execute().use { r ->
            val body = r.body
            if (!r.isSuccessful || body == null) {
                return@use Saved(r.code, "", 0, "UTF-8", runCatching { r.peekBody(400).string().take(200) }.getOrDefault(""))
            }
            val md = java.security.MessageDigest.getInstance("SHA-256")
            var total = 0L
            try {
                dest.parentFile?.mkdirs()
                dest.outputStream().buffered(64 * 1024).use { out ->
                    body.byteStream().use { ins ->
                        val buf = ByteArray(32 * 1024)
                        while (true) {
                            val n = ins.read(buf)
                            if (n < 0) break
                            md.update(buf, 0, n); out.write(buf, 0, n); total += n
                        }
                    }
                }
            } catch (e: Throwable) {
                runCatching { dest.delete() }
                throw e
            }
            Saved(r.code, Build225Logic.Fingerprint.hex(md.digest()), total, body.contentType()?.charset()?.name() ?: "UTF-8")
        }
    }

    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String {
        val r = request(url, headers = headers)
        if (!r.ok) throw HttpException(r.code, "HTTP ${r.code}")
        return r.body
    }

    suspend fun bytes(url: String, headers: Map<String, String> = emptyMap()): ByteArray {
        val r = request(url, headers = headers, raw = true)
        if (!r.ok) throw HttpException(r.code, "HTTP ${r.code}")
        return r.bytes ?: ByteArray(0)
    }

    inline fun <reified T> decode(s: String): T = json.decodeFromString(s)

    fun enc(s: String): String = java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")
}
