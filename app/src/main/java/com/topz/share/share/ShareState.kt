package com.topz.share.share

import com.topz.share.model.SharedItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

data class ShareUiState(
    val starting: Boolean = false,
    val running: Boolean = false,
    val qrPayload: String? = null,
    val host: String? = null,
    val port: Int = 0,
    val items: List<SharedItem> = emptyList(),
    /** itemId -> bytes na naipadala na */
    val sent: Map<Int, Long> = emptyMap(),
    val done: Set<Int> = emptySet(),
    val error: String? = null,
) {
    val active: Boolean get() = starting || running
}

/** Pinagsasaluhang state ng Activity at ShareService (nasa iisang process). */
object ShareState {
    val state = MutableStateFlow(ShareUiState())

    @Volatile
    private var pending: List<SharedItem> = emptyList()

    fun setPending(items: List<SharedItem>) {
        pending = items
    }

    fun takePending(): List<SharedItem> {
        val p = pending
        pending = emptyList()
        return p
    }

    fun reset() {
        state.value = ShareUiState()
    }

    fun onProgress(id: Int, sent: Long) {
        state.update { it.copy(sent = it.sent + (id to sent)) }
    }

    fun onDone(id: Int) {
        state.update { it.copy(done = it.done + id) }
    }
}
