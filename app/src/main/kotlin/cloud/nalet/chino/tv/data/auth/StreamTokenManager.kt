package cloud.nalet.chino.tv.data.auth

import cloud.nalet.chino.tv.data.api.ChinoApi
import cloud.nalet.chino.tv.data.api.StreamTokenResponse
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant

/**
 * Caches the chino-api-minted `?stream=` HMAC token across all consumers (poster
 * URLs, backdrop URLs, the video player). chino-api signs them with TTL ~6 h so we
 * mint once per account and re-mint a few minutes before expiry.
 *
 * The chino-api endpoint requires a valid OIDC bearer (the Retrofit auth interceptor
 * sends the active account's), so a token is that account's: it carries the
 * account's rights, an age cap among them. The token is therefore kept for the
 * choice of the account it was minted for alone. When another account is chosen
 * on who's watching, the next [valid] mints one for that account (change P.C16 of
 * the specification): nobody's streams and pictures are served under another
 * person's rights.
 *
 * The choice is read before the request and again after it: the bearer is read
 * on the HTTP client's own thread, so another account chosen in between, even
 * one chosen and left again, could otherwise label its token with the first. A
 * token whose choice changed while it was asked for is never kept or handed
 * out; it is asked for again.
 *
 * A play builds its links once, as it starts, and asks for them until it
 * ends: it asks for a token that lasts as long ([validFor]). A token the
 * server refused is forgotten ([refused]), whatever its expiry says: the
 * server's signing key changed, or this TV's clock runs behind.
 */
class StreamTokenManager(
    private val activeChoice: () -> ActiveChoice,
    /** The wall clock a token's life is told by. Tests pass their own. */
    private val now: () -> Long = System::currentTimeMillis,
    private val mint: suspend () -> StreamTokenResponse,
) {
    /** [activeChoice] says who is active when a token is asked for, and which
     *  choice of them: the choice the token is kept for. */
    constructor(api: ChinoApi, activeChoice: () -> ActiveChoice) : this(activeChoice = activeChoice, mint = { api.mintStreamToken() })

    /** A token, the choice it was minted for and when it runs out. One
     *  immutable value, so a reader never sees a token of one account with the
     *  account or expiry of another. */
    private data class Minted(val token: String, val choice: ActiveChoice, val expiresAtEpochMillis: Long, val mintedAtEpochMillis: Long)

    private val mutex = Mutex()

    /** The cached token; null while there is none. */
    @Volatile
    private var minted: Minted? = null

    /** The cached token, where it is [choice]'s and has more than [SLACK_MS]
     *  and at least [lifeMs] of its life left - or was minted within the
     *  last [FRESH_MS]: none the server signs lives longer, so a play longer
     *  than a token's life takes the one just minted, and callers asking at
     *  once share it. */
    private fun cached(choice: ActiveChoice, lifeMs: Long): String? {
        val kept = minted?.takeIf { it.choice == choice } ?: return null
        val at = now()
        val left = kept.expiresAtEpochMillis - at
        val fresh = at - kept.mintedAtEpochMillis in 0 until FRESH_MS
        return kept.token.takeIf { left > SLACK_MS && (left >= lifeMs || fresh) }
    }

    /**
     * Returns a valid stream token of the active account. Blocking, so call it
     * off the main thread (`withContext(Dispatchers.IO)`): it reads the account
     * store and, the first time for a choice, asks chino-api.
     */
    fun valid(): String = validFor(0L)

    /**
     * A token of the active account with [lifeMs] of its life left at least:
     * for links built once and asked for that long, a play's. The kept one
     * where it lives that long, else a new one, which is kept from then on.
     * A new one is handed out whatever its life: there is none fresher.
     * Blocking, as [valid].
     */
    fun validFor(lifeMs: Long): String = runBlocking {
        cached(activeChoice(), lifeMs)?.let { return@runBlocking it }
        mutex.withLock {
            repeat(MINT_ATTEMPTS) {
                val choice = activeChoice()
                cached(choice, lifeMs)?.let { return@runBlocking it }
                // Another account's token, or an old one: gone before the request, so
                // a request that fails leaves no token of somebody else's behind.
                minted = null
                val resp = mint()
                // Chosen anew while the token was asked for: whose bearer it was
                // asked with is not known, so it is neither kept nor handed out.
                if (activeChoice() != choice) return@repeat
                val mintedAt = now()
                val expiresAt = resp.expiresAt
                    ?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
                    ?: (mintedAt + 6L * 60 * 60 * 1000)
                minted = Minted(resp.token, choice, expiresAt, mintedAt)
                return@runBlocking resp.token
            }
            throw IllegalStateException("the active account changed while its stream token was asked for")
        }
    }

    /** Forgets the token: the account it was minted for is signed out. The
     *  next [valid] mints one for whoever is signed in then. */
    suspend fun clear() {
        mutex.withLock { minted = null }
    }

    /** The server refused [token] (a 401 on a link signed with it): it is
     *  forgotten where it is the one kept, so the next token asked for is a
     *  new one. A newer one kept since is left as it is. */
    suspend fun refused(token: String) {
        mutex.withLock { if (minted?.token == token) minted = null }
    }

    companion object {
        private const val SLACK_MS = 5L * 60 * 1000 // refresh 5 min before expiry
        private const val MINT_ATTEMPTS = 3
        private const val FRESH_MS = 60L * 1000
    }
}
