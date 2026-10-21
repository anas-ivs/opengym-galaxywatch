package com.anasivs.opengymwatch

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.anasivs.opengymwatch.data.ApiException
import com.anasivs.opengymwatch.data.Repository
import com.anasivs.opengymwatch.data.Snapshot
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.IOException

sealed interface UiState {
    data object Loading : UiState
    data class Unpaired(val lastServer: String? = null, val busy: Boolean = false, val error: String? = null) : UiState
    data class Paired(
        val userName: String,
        val server: String,
        val snapshot: Snapshot?,
        val syncing: Boolean,
        val lastSync: Long,
        val error: String?
    ) : UiState
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(app)
    private val _state = MutableStateFlow<UiState>(UiState.Loading)
    val state: StateFlow<UiState> = _state.asStateFlow()
    private var refreshJob: Job? = null

    init {
        viewModelScope.launch {
            val p = repo.pairing.first()
            if (p == null) {
                _state.value = UiState.Unpaired(lastServer = repo.lastServer.first())
            } else {
                _state.value = UiState.Paired(p.userName, p.base, repo.cached(), syncing = false, lastSync = repo.lastSync.first(), error = null)
                refresh()
            }
        }
    }

    fun pair(server: String, code: String) {
        viewModelScope.launch {
            _state.value = UiState.Unpaired(lastServer = server, busy = true)
            try {
                val p = repo.pair(server, code)
                _state.value = UiState.Paired(p.userName, p.base, null, syncing = false, lastSync = 0L, error = null)
                refresh()
            } catch (e: Exception) {
                _state.value = UiState.Unpaired(lastServer = server, error = describe(e, server))
            }
        }
    }

    fun refresh(force: Boolean = false) {
        val cur = _state.value as? UiState.Paired ?: return
        if (refreshJob?.isActive == true) return
        _state.value = cur.copy(syncing = true, error = null)
        refreshJob = viewModelScope.launch {
            try {
                val snap = repo.refresh(force)
                val now = _state.value as? UiState.Paired ?: return@launch
                _state.value = now.copy(snapshot = snap ?: now.snapshot, syncing = false, lastSync = repo.lastSync.first(), error = null)
            } catch (e: Exception) {
                val now = _state.value as? UiState.Paired ?: return@launch
                _state.value = now.copy(syncing = false, error = describe(e, now.server))
            }
        }
    }

    fun unpair() {
        viewModelScope.launch {
            val server = (_state.value as? UiState.Paired)?.server
            repo.unpair()
            _state.value = UiState.Unpaired(lastServer = server)
        }
    }

    /** The server's own words where it has them; plain words for the two failures a person can fix. */
    private fun describe(e: Exception, server: String): String = when (e) {
        is ApiException -> when {
            e.code == "pair-invalid" || (e.status == 400 && e.message?.contains("code") == true) ->
                "That code didn't work. Codes last 5 minutes and work once, so grab a fresh one."
            e.status == 401 -> "This watch is no longer signed in. Pair it again."
            else -> e.message ?: "Server error"
        }
        is IOException -> "Could not reach $server. Check the address and the watch's connection."
        else -> e.message ?: "Something went wrong"
    }
}
