package com.juandev.otobit.data.local

import android.content.Context
import android.media.MediaScannerConnection
import android.os.storage.StorageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** The system notices most new files by itself, not all: one copied from a computer may stay unknown until a scan. */
class MediaRescan @Inject constructor(@ApplicationContext private val context: Context) {

    /** Scans the phone's storage and every card; a storage that doesn't answer is left behind after a while. */
    suspend fun scanAll() {
        val storages = context.getSystemService(StorageManager::class.java).storageVolumes.mapNotNull { it.directory }
        for (folder in storages) withTimeoutOrNull(TIMEOUT_MS) {
            suspendCancellableCoroutine { done ->
                MediaScannerConnection.scanFile(context, arrayOf(folder.path), null) { _, _ -> if (done.isActive) done.resume(Unit) }
            }
        }
    }

    private companion object { const val TIMEOUT_MS = 120_000L }
}
