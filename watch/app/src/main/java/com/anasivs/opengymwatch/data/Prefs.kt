package com.anasivs.opengymwatch.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.store: DataStore<Preferences> by preferencesDataStore(name = "opengym")

/** The watch's pairing with one openGym server: the same Bearer token the phone app uses. */
data class Pairing(val base: String, val token: String, val userId: String, val userName: String)

class Prefs(private val context: Context) {
    private object K {
        val SERVER = stringPreferencesKey("server")
        val TOKEN = stringPreferencesKey("token")
        val USER_ID = stringPreferencesKey("userId")
        val USER_NAME = stringPreferencesKey("userName")
        val REV = intPreferencesKey("rev")
        val LAST_SYNC = longPreferencesKey("lastSync")
    }

    val pairing: Flow<Pairing?> = context.store.data.map { p ->
        val base = p[K.SERVER]
        val token = p[K.TOKEN]
        if (base.isNullOrEmpty() || token.isNullOrEmpty()) null
        else Pairing(base, token, p[K.USER_ID] ?: "", p[K.USER_NAME] ?: "")
    }

    /** The last server typed in, kept across a disconnect so re-pairing is one code away. */
    val lastServer: Flow<String?> = context.store.data.map { it[K.SERVER] }
    val rev: Flow<Int> = context.store.data.map { it[K.REV] ?: 0 }
    val lastSync: Flow<Long> = context.store.data.map { it[K.LAST_SYNC] ?: 0L }

    suspend fun savePairing(p: Pairing) = context.store.edit {
        it[K.SERVER] = p.base
        it[K.TOKEN] = p.token
        it[K.USER_ID] = p.userId
        it[K.USER_NAME] = p.userName
        it.remove(K.REV)
        it.remove(K.LAST_SYNC)
    }

    suspend fun saveToken(token: String) = context.store.edit { it[K.TOKEN] = token }

    suspend fun saveSynced(rev: Int, at: Long) = context.store.edit {
        it[K.REV] = rev
        it[K.LAST_SYNC] = at
    }

    /** Drops the token and the user, keeps the server address for the next pairing. */
    suspend fun unpair() = context.store.edit {
        it.remove(K.TOKEN)
        it.remove(K.USER_ID)
        it.remove(K.USER_NAME)
        it.remove(K.REV)
        it.remove(K.LAST_SYNC)
    }
}
