package com.anasivs.opengymwatch.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/** One place that owns the pairing, the server calls and the cached document. */
class Repository(context: Context) {
    private val prefs = Prefs(context.applicationContext)
    private val api = OpenGymApi()
    private val cache = StateCache(context.applicationContext)

    val pairing: Flow<Pairing?> = prefs.pairing
    val lastServer: Flow<String?> = prefs.lastServer
    val lastSync: Flow<Long> = prefs.lastSync

    suspend fun cached(): Snapshot? = cache.read()?.let { runCatching { StateParser.parse(it) }.getOrNull() }

    /** Redeems the code at the server and keeps the token. Throws [ApiException] or an IO error. */
    suspend fun pair(rawServer: String, rawCode: String): Pairing {
        val base = OpenGymApi.normalizeServer(rawServer)
            ?: throw ApiException(0, "Enter a valid server address, like gym.example.com", "bad-url")
        val code = OpenGymApi.normalizeCode(rawCode)
        if (code.length != 8) throw ApiException(0, "A pairing code has 8 letters and digits.", "bad-code")
        val p = api.redeem(base, code)
        cache.clear()
        prefs.savePairing(p)
        return p
    }

    /**
     * Pulls the document when the server's revision moved (or when forced / nothing cached).
     * Renews the token when the server offers one. Returns null when the watch is not paired.
     */
    suspend fun refresh(force: Boolean = false): Snapshot? {
        val p = prefs.pairing.first() ?: return null
        val me = api.me(p)
        me.renewedToken?.let { prefs.saveToken(it) }
        val current = me.renewedToken?.let { p.copy(token = it) } ?: p

        val remoteRev = api.rev(current)
        val cachedJson = cache.read()
        if (!force && cachedJson != null && remoteRev == prefs.rev.first()) {
            prefs.saveSynced(remoteRev, System.currentTimeMillis())
            return StateParser.parse(cachedJson)
        }
        val d = api.data(current)
        val now = System.currentTimeMillis()
        if (d.stateJson == null) {
            cache.clear()
            prefs.saveSynced(d.rev, now)
            return Snapshot.EMPTY
        }
        cache.write(d.stateJson)
        prefs.saveSynced(d.rev, now)
        return StateParser.parse(d.stateJson)
    }

    suspend fun unpair() {
        cache.clear()
        prefs.unpair()
    }
}
