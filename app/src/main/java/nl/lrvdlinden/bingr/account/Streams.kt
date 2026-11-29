package nl.lrvdlinden.bingr

import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Tegelijk kijken (build 51, docs/ACCOUNT.md): per apparaat telt één stream. De speler (of multiview) is de
 * eigenaar; [begin] stuurt stream_start, elke 30 s volgt stream_ping (ook bij pauze), [end] stuurt stream_stop.
 * Naar de achtergrond zonder beeld-in-beeld of Chromecast = stream_stop; terug naar de voorgrond = opnieuw starten.
 * Netwerkfouten blokkeren nooit; alleen een 403 stream_limit stopt het afspelen via [Owner.onBlocked].
 * Alle aanvragen gaan op volgorde door één wachtrij, zodat stop en start bij zappen niet door elkaar lopen.
 */
object StreamSession {
    /** [seriesId]/[seriesTitle] (build 68, statistieken): bij een aflevering de serie waar hij bij hoort. */
    data class Info(
        val title: String, val kind: String, val contentId: String,
        val seriesId: String? = null, val seriesTitle: String? = null,
    )

    /** [onActivation] (build 167): stream_start gaf 403 activation_required; afspelen stoppen (het scherm Activeer Lifetime komt erover). */
    class Owner(val info: () -> Info, val onBlocked: (Account.StreamList) -> Unit, val onActivation: () -> Unit = {},
                /** build 171: radio speelt door op de achtergrond (geen stream_stop bij ON_STOP) */
                val background: Boolean = false,
                /** build 171: gestopt vanaf een ander apparaat (naam, "" = onbekend): stoppen, niet opnieuw starten */
                val onRemoteStop: (String) -> Unit = {})

    private var owner: Owner? = null
    /** Op de achtergrond gezet: stream_stop is al verstuurd. */
    private var suspended = false
    private var pingJob: Job? = null
    private val queue = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private var observing = false

    init {
        AppScope.launch {
            for (op in queue) {
                // build 97: een CancellationException uit één aanvraag (bijv. een withTimeout) stopte de wachtrij voor
                // altijd; alleen echt stoppen als deze coroutine zelf geannuleerd is, anders gewoon door
                val failure = runCatching { op() }.exceptionOrNull()
                if (failure is kotlinx.coroutines.CancellationException && !isActive) throw failure
            }
        }
    }

    private val enabled: Boolean get() = Account.isSignedIn && Account.configured

    private fun enqueue(op: suspend () -> Unit) { queue.trySend(op) }

    fun begin(o: Owner) {
        installObserver()
        owner = o
        suspended = false
        if (!enabled) return
        val info = o.info()
        enqueue { startNow(o, info) }
        startPing()
    }

    fun end(o: Owner) {
        if (owner !== o) return
        owner = null
        pingJob?.cancel(); pingJob = null
        if (suspended) { suspended = false; return }
        if (enabled) enqueue { Account.streamStop() }
    }

    private suspend fun startNow(o: Owner, info: Info) {
        if (owner !== o || suspended) return
        val p = Store.activeProfile
        val r = Account.streamStart(p?.id ?: Store.activeProfileID ?: "", p?.name ?: "", info.title, info.kind, info.contentId,
            info.seriesId, info.seriesTitle)
        if (r is Account.StreamStart.Limit && owner === o) {
            owner = null
            pingJob?.cancel(); pingJob = null
            o.onBlocked(r.list)
        }
        // build 201: geen bruikbaar antwoord (netwerkfout, 5xx, 401, timeout): alleen doorspelen op een geldig bewaard recht
        if (r is Account.StreamStart.Failed && owner === o && !Entitlements.streamFailureAllowed()) {
            owner = null
            pingJob?.cancel(); pingJob = null
            o.onActivation()
            return
        }
        if (r is Account.StreamStart.ActivationRequired && owner === o) {
            owner = null
            pingJob?.cancel(); pingJob = null
            o.onActivation()
            Activation.streamBlocked()
        }
    }

    private fun startPing() {
        pingJob?.cancel()
        pingJob = AppScope.launch {
            while (isActive) {
                delay(30_000L)
                val o = owner ?: break
                if (suspended || !enabled) continue
                enqueue { ping(o) }
            }
        }
    }

    private suspend fun ping(o: Owner) {
        if (owner !== o || suspended) return
        val info = o.info()
        // false = de server telt deze stream niet meer (bijv. te lange pauze): opnieuw starten
        Account.lastRemoteStopBy = null
        if (Account.streamPing(info.title) == false && owner === o) {
            val by = Account.lastRemoteStopBy
            if (by != null) {
                Account.lastRemoteStopBy = null
                owner = null
                pingJob?.cancel(); pingJob = null
                o.onRemoteStop(by)
                return
            }
            startNow(o, info)
        }
    }

    private fun installObserver() {
        if (observing) return
        observing = true
        runCatching {
            androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.addObserver(
                androidx.lifecycle.LifecycleEventObserver { _, e ->
                    when (e) {
                        androidx.lifecycle.Lifecycle.Event.ON_STOP -> {
                            if (owner != null && owner?.background != true && !suspended && !AppState.inPiP && !Casting.connected) {
                                suspended = true
                                if (enabled) enqueue { Account.streamStop() }
                            }
                        }
                        androidx.lifecycle.Lifecycle.Event.ON_START -> {
                            val o = owner
                            if (o != null && suspended) {
                                suspended = false
                                if (enabled) { val info = o.info(); enqueue { startNow(o, info) } }
                            }
                        }
                        else -> {}
                    }
                }
            )
        }
    }
}
