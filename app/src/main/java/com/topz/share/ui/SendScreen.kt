package com.topz.share.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.topz.share.model.SharedItem
import com.topz.share.share.ShareUiState
import java.util.Locale

@Composable
fun SendScreen(state: ShareUiState, onStop: () -> Unit) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Handa nang magpadala", style = MaterialTheme.typography.headlineSmall)
        }
        item {
            val payload = state.qrPayload
            if (payload != null) {
                QrCode(payload, Modifier.size(260.dp))
            } else {
                CircularProgressIndicator()
            }
        }
        item {
            val where = if (state.host != null) "${state.host}:${state.port}" else "Naghahanda..."
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "I-scan ito sa kabilang phone (Receive). Dapat parehong nakakonekta sa iisang Wi-Fi, " +
                        "o nakakonekta ang isa sa hotspot ng isa.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(where, style = MaterialTheme.typography.labelMedium)
            }
        }
        items(state.items, key = { it.id }) { item ->
            ItemRow(item, state)
        }
        item {
            OutlinedButton(onClick = onStop) { Text("Itigil ang pagbabahagi") }
        }
    }
}

@Composable
private fun ItemRow(item: SharedItem, state: ShareUiState) {
    val finished = item.id in state.done
    val sent = if (finished) maxOf(item.size, 0L) else (state.sent[item.id] ?: 0L)
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (item.size > 0) {
            LinearProgressIndicator(
                progress = { (sent.toFloat() / item.size).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        val sizeText = if (item.size >= 0) formatBytes(item.size) else "Hindi alam ang laki"
        val status = if (finished) " · Tapos na" else if (sent > 0) " · ${formatBytes(sent)} naipadala" else ""
        Text(sizeText + status, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun QrCode(text: String, modifier: Modifier = Modifier) {
    val matrix = remember(text) { createQrMatrix(text) }
    Canvas(modifier = modifier.background(Color.White)) {
        val n = matrix.width
        val cell = size.width / n
        for (y in 0 until matrix.height) {
            for (x in 0 until n) {
                if (matrix.get(x, y)) {
                    drawRect(
                        color = Color.Black,
                        topLeft = Offset(x * cell, y * cell),
                        size = Size(cell + 0.5f, cell + 0.5f),
                    )
                }
            }
        }
    }
}

private fun createQrMatrix(text: String): BitMatrix {
    val hints = mapOf<EncodeHintType, Any>(
        EncodeHintType.MARGIN to 2,
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        EncodeHintType.CHARACTER_SET to "UTF-8",
    )
    return QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
}

fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var i = -1
    do {
        value /= 1024
        i++
    } while (value >= 1024 && i < units.lastIndex)
    return String.format(Locale.US, "%.1f %s", value, units[i])
}
