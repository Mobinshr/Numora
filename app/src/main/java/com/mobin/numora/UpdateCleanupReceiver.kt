package com.mobin.numora

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Environment
import java.io.File

class UpdateCleanupReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val preferences = context.getSharedPreferences("numora_data", Context.MODE_PRIVATE)
        val downloadId = preferences.getLong("update_download_id", -1L)
        if (downloadId > 0L) {
            runCatching {
                (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).remove(downloadId)
            }
        }
        context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.let { File(it, "Numora-update.apk").delete() }
        preferences.edit()
            .remove("update_download_id")
            .remove("pending_update_url")
            .remove("pending_update_sha256")
            .remove("pending_update_package")
            .remove("pending_update_version_code")
            .apply()
    }
}
