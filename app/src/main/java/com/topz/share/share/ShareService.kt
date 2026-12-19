package com.topz.share.share

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.topz.share.MainActivity
import com.topz.share.model.SharedItem
import com.topz.share.net.NetUtil
import com.topz.share.net.ShareServer
import com.topz.share.net.TlsIdentity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service na nagpapatakbo ng [ShareServer] para hindi mapatay ng Android
 * habang may nagda-download galing sa phone na ito.
 */
class ShareService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var server: ShareServer? = null
    private var notifyJob: Job? = null
    private var started = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Pagbabahagi ng file",
            NotificationManager.IMPORTANCE_LOW,
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSharing()
            return START_NOT_STICKY
        }
        if (!started) {
            started = true
            beginSharing()
        }
        return START_NOT_STICKY
    }

    private fun beginSharing() {
        // Kailangang tawagin agad ang startForeground pagkatapos ng startForegroundService.
        ServiceCompat.startForeground(
            this,
            NOTIF_ID,
            buildNotification(ShareUiState(starting = true)),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )

        val items = ShareState.takePending()
        if (items.isEmpty()) {
            stopSharing()
            return
        }

        notifyJob = scope.launch {
            ShareState.state.collect { st ->
                getSystemService(NotificationManager::class.java)
                    .notify(NOTIF_ID, buildNotification(st))
            }
        }

        scope.launch(Dispatchers.IO) {
            try {
                val identity = TlsIdentity.load()
                val host = NetUtil.localIpv4()
                    ?: throw IllegalStateException(
                        "Walang nakitang Wi-Fi o hotspot. Kumonekta sa Wi-Fi o buksan ang hotspot, tapos subukan ulit.",
                    )
                val token = Tokens.newToken()
                val srv = ShareServer(
                    context = applicationContext,
                    items = items,
                    token = token,
                    sslContext = identity.sslContext,
                    onProgress = ShareState::onProgress,
                    onDone = ShareState::onDone,
                )
                val port = srv.start()
                server = srv
                val payload = QrPayload(host, port, token, identity.fingerprintHex)
                ShareState.state.value = ShareUiState(
                    running = true,
                    qrPayload = payload.encode(),
                    host = host,
                    port = port,
                    items = items,
                )
            } catch (e: Exception) {
                ShareState.state.value = ShareUiState(error = e.message ?: "Hindi masimulan ang pagbabahagi.")
                launch(Dispatchers.Main) { stopSharing(keepState = true) }
            }
        }
    }

    private fun stopSharing(keepState: Boolean = false) {
        // Itigil muna ang pag-update ng notification, para hindi ito mabuhay ulit pagkatapos tanggalin.
        notifyJob?.cancel()
        notifyJob = null
        server?.stop()
        server = null
        if (!keepState) ShareState.reset()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        getSystemService(NotificationManager::class.java).cancel(NOTIF_ID)
        stopSelf()
    }

    override fun onDestroy() {
        server?.stop()
        server = null
        scope.cancel()
        super.onDestroy()
    }

    private fun buildNotification(st: ShareUiState): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, ShareService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("Topz Share")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(0, "Itigil", stop)

        if (st.starting || st.items.isEmpty()) {
            builder.setContentText("Naghahanda...")
        } else {
            val total = st.items.sumOf { maxOf(it.size, 0L) }
            val sent = st.items.sumOf {
                if (it.id in st.done) maxOf(it.size, 0L) else minOf(st.sent[it.id] ?: 0L, maxOf(it.size, 0L))
            }
            builder.setContentText("Nagbabahagi ng ${st.items.size} file")
            if (total > 0) {
                builder.setProgress(100, (sent * 100 / total).toInt(), false)
            }
        }
        return builder.build()
    }

    companion object {
        const val ACTION_STOP = "com.topz.share.STOP"
        private const val CHANNEL_ID = "sharing"
        private const val NOTIF_ID = 1

        fun start(context: Context, items: List<SharedItem>) {
            ShareState.setPending(items)
            ShareState.state.value = ShareUiState(starting = true, items = items)
            ContextCompat.startForegroundService(context, Intent(context, ShareService::class.java))
        }

        fun stop(context: Context) {
            context.startService(Intent(context, ShareService::class.java).setAction(ACTION_STOP))
        }
    }
}
