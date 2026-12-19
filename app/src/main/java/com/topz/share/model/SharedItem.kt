package com.topz.share.model

/** Isang file na ibinabahagi ng sender. Ang [uri] ay galing sa system file picker. */
data class SharedItem(
    val id: Int,
    val name: String,
    /** -1 kapag hindi alam ng provider ang laki. */
    val size: Long,
    val mime: String,
    val uri: String,
)
