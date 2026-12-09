package com.mirrorstore.app.download

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Handles Pause / Resume / Cancel actions tapped directly from the download notification shade.
 */
@AndroidEntryPoint
class DownloadActionReceiver : BroadcastReceiver() {

    @Inject
    lateinit var downloadManager: MirrorDownloadManager

    override fun onReceive(context: Context, intent: Intent) {
        val downloadId = intent.getStringExtra(ApkDownloadWorker.KEY_DOWNLOAD_ID) ?: return
        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        scope.launch {
            try {
                when (intent.action) {
                    ACTION_PAUSE -> downloadManager.pauseDownload(downloadId)
                    ACTION_RESUME -> downloadManager.resumeDownload(downloadId)
                    ACTION_CANCEL -> downloadManager.cancelDownload(downloadId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_PAUSE = "com.mirrorstore.app.action.PAUSE_DOWNLOAD"
        const val ACTION_RESUME = "com.mirrorstore.app.action.RESUME_DOWNLOAD"
        const val ACTION_CANCEL = "com.mirrorstore.app.action.CANCEL_DOWNLOAD"
    }
}
