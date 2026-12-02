package com.juandev.otobit.data.repository

import kotlinx.coroutines.flow.retry
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.catch
import android.util.Log
import android.net.NetworkCapabilities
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

/** [done] of [total] artists looked up since the queue was last empty; [waitsFor] is the kind of connection there is while it holds back what is left. */
data class PhotoProgress(val done: Int = 0, val total: Int = 0, val waitsFor: Net? = null) {
    val running: Boolean get() = done < total
    val label: String get() = when (waitsFor) {
        Net.NONE -> "${total - done} photos wait for internet"
        Net.METERED -> "${total - done} photos wait for unmetered Wi-Fi"
        else -> "Finding photos $done of $total"
    }
}

/** What the internet connection, if there is a working one, may be used for. */
enum class Net { NONE, METERED, FREE }

/**
 * Looks up the photo of every artist of the library in the background, [WORKERS] at a time and only while online (an
 * offline attempt would make the artist wait a day). Artists on screen go first; on mobile data only they are asked. What
 * is fresh is not asked again, so an interrupted run goes on where it stopped the next time the app opens.
 */
@Singleton
class ArtistPhotoQueue(
    private val songs: SongRepository,
    private val profiles: ArtistProfileRepository,
    net: Flow<Net>,
    private val scope: CoroutineScope,
    private val now: () -> Long,
    private val report: (Throwable) -> Unit,
) {
    @Inject
    constructor(songs: SongRepository, profiles: ArtistProfileRepository, @ApplicationContext context: Context) : this(
        songs, profiles, context.netFlow(), CoroutineScope(SupervisorJob() + Dispatchers.Default), System::currentTimeMillis,
        { Log.w("ArtistPhotoQueue", "Artist photos", it) },
    )

    // A network that can't be watched may be a paid one.
    private val net = net.catch { report(it); emit(Net.METERED) }

    private val lock = Any()
    private val waiting = LinkedHashMap<String, String>() // artistKey -> name, in order
    private val checked = HashMap<String, Long>() // artistKey -> when it was last checked
    private var onScreen: Set<String> = emptySet()
    private var active = 0
    private var failures = 0
    private var started = false
    /** Changes whenever there may be something new to take. */
    private val changes = MutableStateFlow(0)

    private val _progress = MutableStateFlow(PhotoProgress())
    val progress: StateFlow<PhotoProgress> = _progress

    fun start() {
        synchronized(lock) { if (started) return else started = true }
        repeat(WORKERS) { scope.launch { work() } }
        scope.launch {
            songs.observeArtists().map { list -> list.map { it.name } }.distinctUntilChanged()
                .onEach { check(it) }
                .retry { report(it); delay(RETRY_MS); true }
                .collect()
        }
    }

    /** [names] are on screen: they go first, and the ones not checked for a while are checked again. */
    fun prioritize(names: List<String>) {
        synchronized(lock) { onScreen = names.mapTo(LinkedHashSet()) { artistKey(it) } }
        changes.update { it + 1 }
        scope.launch {
            try {
                check(synchronized(lock) { names.filter { artistKey(it) in checked } })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                report(e)
            }
        }
    }

    private suspend fun check(names: List<String>) {
        val due = synchronized(lock) {
            names.filter { name ->
                val key = artistKey(name)
                val at = checked[key]
                (key !in waiting && (at == null || now() - at > RECHECK_MS)).also { if (it) checked[key] = now() }
            }
        }
        if (due.isEmpty()) return
        val stale = try {
            profiles.stale(due).toSet()
        } catch (e: Exception) {
            synchronized(lock) { due.forEach { checked[artistKey(it)] = NEVER } }
            throw e
        }
        synchronized(lock) {
            val added = due.filter { it in stale && waiting.putIfAbsent(artistKey(it), it) == null }.size
            if (added > 0) _progress.update { if (it.running) it.copy(total = it.total + added) else PhotoProgress(0, added) }
        }
        changes.update { it + 1 }
    }

    /** The next artist the connection allows; an artist on screen goes before the rest. */
    private fun next(net: Net): String? = when (net) {
        Net.NONE -> null
        Net.METERED -> onScreen.firstOrNull { it in waiting }
        Net.FREE -> onScreen.firstOrNull { it in waiting } ?: waiting.keys.firstOrNull()
    }

    private suspend fun work() {
        while (true) {
            val open = net.combine(changes) { n, _ -> n }.first { n ->
                synchronized(lock) {
                    val free = next(n) != null
                    _progress.update { it.copy(waitsFor = n.takeIf { !free && active == 0 && waiting.isNotEmpty() }) }
                    free
                }
            }
            val name = synchronized(lock) { next(open)?.let { active++; waiting.remove(it) } } ?: continue
            val reached = try {
                profiles.refreshIfStale(name)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // One artist that can't be stored must not stop the others.
                report(e)
                true // the services are fine
            }
            val pause = synchronized(lock) {
                active--
                failures = if (reached) 0 else failures + 1
                _progress.update { it.copy(done = it.done + 1) }
                // Services that don't answer are asked more and more slowly.
                (PAUSE_MS shl failures.coerceAtMost(MAX_DOUBLINGS))
            }
            delay(pause)
        }
    }

    companion object {
        const val WORKERS = 3
        private const val PAUSE_MS = 300L
        private const val MAX_DOUBLINGS = 5 // about 10 s: one service that is down slows the others only a little
        private const val RETRY_MS = 30_000L
        private const val NEVER = Long.MIN_VALUE / 2
        private const val RECHECK_MS = 60 * 60 * 1000L
    }
}

/** Only a network that really reaches the internet counts: a Wi-Fi that asks to sign in does not. */
private fun Context.netFlow(): Flow<Net> = callbackFlow {
    val manager = getSystemService(ConnectivityManager::class.java)
    fun of(caps: NetworkCapabilities?) = when {
        caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) != true -> Net.NONE
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) -> Net.FREE
        else -> Net.METERED
    }
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { trySend(of(caps)) }
        override fun onLost(network: Network) { trySend(Net.NONE) }
    }
    trySend(of(manager.getNetworkCapabilities(manager.activeNetwork)))
    manager.registerDefaultNetworkCallback(callback)
    awaitClose { manager.unregisterNetworkCallback(callback) }
}.distinctUntilChanged()
