package it.dogior.hadEnough

import android.content.SharedPreferences
import com.lagradost.api.Log
import com.lagradost.cloudstream3.app
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jsoup.nodes.TextNode

/**
 * Ricava il dominio attuale di StreamingCommunity dal canale Telegram ufficiale:
 * prende l'ultimo messaggio che contiene "Nuovo: <dominio>".
 * Se Telegram non risponde usa l'ultimo dominio salvato, altrimenti quello di default.
 */
class DomainResolver(private val sharedPref: SharedPreferences?) {
    companion object {
        private const val TAG = "SCommunity:Domain"
        private const val CHANNEL_URL = "https://t.me/s/Streaming_community_sito"
        private const val PREF_KEY = "domain"
        private const val DEFAULT_DOMAIN = "streamingunity.day"
        private const val REFRESH_INTERVAL_MS = 60 * 60 * 1000L
        private const val FORCED_REFRESH_INTERVAL_MS = 60 * 1000L

        private val NEW_DOMAIN_REGEX = Regex("""Nuovo:\s*(\S+)""", RegexOption.IGNORE_CASE)
        private val HOST_REGEX = Regex("""^[a-z0-9-]+(\.[a-z0-9-]+)*\.[a-z]{2,}$""")
    }

    private val mutex = Mutex()
    private var lastCheck = 0L

    /** Il dominio noto senza fare richieste: salvato o di default. */
    val cachedDomain: String
        get() = sharedPref?.getString(PREF_KEY, null)?.takeIf { HOST_REGEX.matches(it) }
            ?: DEFAULT_DOMAIN

    /**
     * Restituisce il dominio attuale, interrogando il canale al massimo una volta ogni ora.
     * Con force = true (dopo una richiesta fallita) lo rilegge subito, ma non più di una volta al minuto.
     */
    suspend fun resolve(force: Boolean = false): String = mutex.withLock {
        val now = System.currentTimeMillis()
        val interval = if (force) FORCED_REFRESH_INTERVAL_MS else REFRESH_INTERVAL_MS
        if (now - lastCheck < interval) return@withLock cachedDomain
        lastCheck = now

        val fromChannel = runCatching { fetchFromChannel() }
            .onFailure { Log.e(TAG, "Errore nel leggere il canale: ${it.message}") }
            .getOrNull()

        if (fromChannel != null) {
            if (fromChannel != cachedDomain) {
                Log.d(TAG, "Nuovo dominio: $fromChannel")
                sharedPref?.edit()?.putString(PREF_KEY, fromChannel)?.apply()
            }
            fromChannel
        } else {
            cachedDomain
        }
    }

    private suspend fun fetchFromChannel(): String? {
        val document = app.get(
            CHANNEL_URL,
            headers = mapOf("User-Agent" to "Mozilla/5.0"),
            timeout = 15
        ).document

        // Sulla pagina il messaggio più recente è l'ultimo
        return document.select("div.tgme_widget_message_text")
            .asReversed()
            .firstNotNullOfOrNull { message ->
                message.select("br").forEach { it.after(TextNode("\n")) }
                NEW_DOMAIN_REGEX.find(message.wholeText())?.groupValues?.get(1)?.let(::normalize)
            }
    }

    private fun normalize(raw: String): String? {
        val host = raw.trim()
            .replace("[.]", ".")
            .substringAfter("://")
            .substringBefore("/")
            .lowercase()
        return host.takeIf { HOST_REGEX.matches(it) }
    }
}
