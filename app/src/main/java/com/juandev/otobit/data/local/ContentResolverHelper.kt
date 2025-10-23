package com.juandev.otobit.data.local

import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.WorkerThread
import androidx.core.net.toUri
import com.juandev.otobit.domain.model.SongData
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ContentResolverHelper @Inject constructor(@ApplicationContext val context: Context) {

    // Define las columnas que se recuperarán de MediaStore para cada archivo de audio.
    private val projection: Array<String> = arrayOf(
        MediaStore.Audio.AudioColumns.DISPLAY_NAME,
        MediaStore.Audio.AudioColumns._ID,
        MediaStore.Audio.AudioColumns.ARTIST,
        MediaStore.Audio.AudioColumns.DATA,
        MediaStore.Audio.AudioColumns.DURATION,
        MediaStore.Audio.AudioColumns.TITLE,
        MediaStore.Audio.Media.ALBUM_ID
    )

    private var defaultSelectionClause: String? =
        "${MediaStore.Audio.AudioColumns.IS_MUSIC} = ? AND ${MediaStore.Audio.Media.MIME_TYPE} NOT IN (?, ?, ?)"
    private var defaultSelectionTypeArgs = arrayOf("1", "audio/amr", "audio/3gpp", "audio/aac")
    private val defaultSortOrder = "${MediaStore.Audio.AudioColumns.TITLE} ASC"


    /**
     * Obtiene la lista de archivos de audio del dispositivo.
     * Esta función está anotada con `@WorkerThread`, lo que indica que debe ejecutarse en un hilo de fondo
     * para no bloquear el hilo principal (UI), ya que la consulta al ContentResolver puede ser una operación larga.
     *
     * @return Una lista de objetos `Audio` que representan los archivos de música encontrados.
     */
    @WorkerThread
    fun getAudioData(): List<SongData> {  // Posible paramnetro para el orden de obtencion
        return queryAudio(
            selection = defaultSelectionClause,
            selectionArgs = defaultSelectionTypeArgs,
            sortOrder = defaultSortOrder
        )
    }

    @WorkerThread
    fun getAudioDataById(songId: Long): SongData? {
        val selection = "${MediaStore.Audio.AudioColumns._ID} = ?"
        val selectionArgs = arrayOf(songId.toString())

        return queryAudio(
            selection = selection,
            selectionArgs = selectionArgs,
            sortOrder = null,
            limit = 1
        ).firstOrNull()
    }

    @WorkerThread
    fun searchAudioByTitle(query: String): List<SongData> {
        val selection = "${MediaStore.Audio.AudioColumns.TITLE} LIKE ?"
        val selectionArgs = arrayOf("%$query%")

        return queryAudio(
            selection = selection,
            selectionArgs = selectionArgs,
            sortOrder = defaultSortOrder
        )
    }

    @WorkerThread
    fun getAudioDataByArtist(artistName: String): List<SongData> {
        // Usamos LIKE para búsquedas parciales del nombre del artista, si se desea
        // O '=' para coincidencias exactas.
        val selection = "${MediaStore.Audio.AudioColumns.ARTIST} LIKE ?"
        val selectionArgs = arrayOf("%$artistName%") // El % es comodín en SQL LIKE
        // Alternativa para coincidencia exacta:
        // val selection = "${MediaStore.Audio.AudioColumns.ARTIST} = ?"
        // val selectionArgs = arrayOf(artistName)

        return queryAudio(
            selection = selection,
            selectionArgs = selectionArgs,
            sortOrder = defaultSortOrder // O podrías ordenar por título, fecha, etc.
        )
    }

    @WorkerThread
    private fun queryAudio(
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?,
        limit: Int? = null
    ): List<SongData> {
        val songList = mutableListOf<SongData>()
        val queryUri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        context.contentResolver.query(
            queryUri,
            projection,
            selection,
            selectionArgs,
            sortOrder
        )?.use { cursor ->
            if (cursor.count == 0) {
                Log.w("ContentResolverHelper", "queryAudio: Cursor is Empty for selection: $selection")
                return songList
            }

            while (cursor.moveToNext()) {
                songList.add(cursorToSongData(cursor))

                if (limit != null && songList.size >= limit) {
                    break
                }
            }
        }
        return songList
    }

    private fun cursorToSongData(cursor: Cursor): SongData {
        val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.AudioColumns._ID)
        val displayNameColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.AudioColumns.DISPLAY_NAME)
        val artistColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.AudioColumns.ARTIST)
        val dataColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.AudioColumns.DATA)
        val durationColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.AudioColumns.DURATION)
        val titleColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.AudioColumns.TITLE)
        val albumIdColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)

        val id = cursor.getLong(idColumn)
        val displayName = cursor.getString(displayNameColumn)
        val artist = cursor.getString(artistColumn)
        val data = cursor.getString(dataColumn)
        val duration = cursor.getInt(durationColumn)
        val title = cursor.getString(titleColumn)
        val albumId = cursor.getLong(albumIdColumn)

        val songUri = ContentUris.withAppendedId(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            id
        )
        val artworkUri = ContentUris.withAppendedId(
            "content://media/external/audio/albumart".toUri(),
            albumId
        )

        return SongData(
            uri = songUri,
            title = title,
            displayName = displayName,
            artist = artist,
            data = data,
            duration = duration,
            id = id,
            artworkImgUri = artworkUri
        )
    }
}