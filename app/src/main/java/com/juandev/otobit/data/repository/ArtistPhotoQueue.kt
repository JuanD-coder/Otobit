package com.juandev.otobit.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import com.juandev.otobit.domain.model.artistKey
import com.juandev.otobit.domain.repository.ArtistProfileRepository
import com.juandev.otobit.domain.repository.SongRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** [done] of [total] artists looked up since the queue was last empty. */
data class PhotoProgress(val done: Int = 0, val total: Int = 0) {
    val running: Boolean get() = done < total
}

/**
 * Looks up the photo of every artist of the library in the background, [WORKERS] at a time and only while online (an
 * offline attempt would make the artist wait a day). Artists on screen go first. What is fresh is not asked again, so an
 * interrupted run goes on where it stopped the next time the app opens.
 */
@Singleton
class ArtistPhotoQueue(
    private val songs: SongRepository,
    private val profiles: ArtistProfileRepository,
    private val online: Flow<Boolean>,
    private val scope: CoroutineScope,
) {
    @Inject
    constructor(songs: SongRepository, profiles: ArtistProfileRepository, @ApplicationContext context: Context) :
        this(songs, profiles, context.onlineFlow(), CoroutineScope(SupervisorJob() + Dispatchers.Default))

    private val lock = Any()
    private val waiting = LinkedHashMap<String, String>() // artistKey -> name, in order
    private val seen = HashSet<String>()
    private val signal = Channel<Unit>(Channel.UNLIMITED)
    private var started = false

    private val _progress = MutableStateFlow(PhotoProgress())
    val progress: StateFlow<PhotoProgress> = _progress

    fun start() {
        synchronized(lock) { if (started) return else started = true }
        repeat(WORKERS) { scope.launch { work() } }
        scope.launch {
            songs.observeArtists().map { list -> list.map { it.name } }.distinctUntilChanged().collect { names ->
                add(profiles.stale(names.filter { artistKey(it) !in seen }))
            }
        }
    }

    /** Puts [names] at the front, unless they were already looked up. */
    fun prioritize(names: List<String>) {
        synchronized(lock) {
            val first = names.map { artistKey(it) }.mapNotNull { key -> waiting.remove(key)?.let { key to it } }
            val rest = waiting.toList()
            waiting.clear()
            waiting.putAll(first + rest)
        }
    }

    private fun add(names: List<String>) {
        val added = synchronized(lock) {
            names.filter { seen.add(artistKey(it)) }.onEach { waiting[artistKey(it)] = it }.size
        }
        if (added == 0) return
        _progress.update { if (it.running) it.copy(total = it.total + added) else PhotoProgress(0, added) }
        repeat(added) { signal.trySend(Unit) }
    }

    private suspend fun work() {
        for (ping in signal) {
            online.first { it }
            val name = synchronized(lock) { waiting.keys.firstOrNull()?.let { waiting.remove(it) } } ?: continue
            try {
                profiles.refreshIfStale(name)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // One artist that can't be stored must not stop the others.
            }
            _progress.update { it.copy(done = it.done + 1) }
            delay(PAUSE_MS)
        }
    }

    companion object {
        const val WORKERS = 3
        private const val PAUSE_MS = 300L
    }
}

private fun Context.onlineFlow(): Flow<Boolean> = callbackFlow {
    val manager = getSystemService(ConnectivityManager::class.java)
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { trySend(true) }
        override fun onLost(network: Network) { trySend(false) }
    }
    trySend(manager.activeNetwork != null)
    manager.registerDefaultNetworkCallback(callback)
    awaitClose { manager.unregisterNetworkCallback(callback) }
}
