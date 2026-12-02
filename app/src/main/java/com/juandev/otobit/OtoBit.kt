package com.juandev.otobit

import android.app.Application
import com.juandev.otobit.data.repository.ArtistPhotoQueue
import com.juandev.otobit.domain.repository.TagWriter
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class OtoBit: Application() {

    @Inject lateinit var tagWriter: TagWriter
    @Inject lateinit var photoQueue: ArtistPhotoQueue

    override fun onCreate() {
        super.onCreate()
        // A tag write the last process didn't finish leaves a damaged file: put the original back as soon as possible.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { tagWriter.recoverInterrupted() }
        photoQueue.start()
    }
}
