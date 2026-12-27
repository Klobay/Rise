package com.merqace.rise

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class BuiltInSound(val id: String, val name: String, val res: Int)

object Sounds {
    private const val LIMIT = 60L * 1024 * 1024

    val builtIn = listOf(
        BuiltInSound("first_light", "First light", R.raw.first_light),
        BuiltInSound("bell", "Bell", R.raw.bell),
        BuiltInSound("marimba", "Marimba", R.raw.marimba),
        BuiltInSound("kalimba", "Kalimba", R.raw.kalimba),
        BuiltInSound("harp", "Harp", R.raw.harp),
        BuiltInSound("music_box", "Music box", R.raw.music_box),
        BuiltInSound("pulse", "Pulse", R.raw.pulse),
        BuiltInSound("classic", "Classic", R.raw.classic),
    )

    fun name(id: String, state: AppState) =
        builtIn.find { it.id == id }?.name ?: state.sounds.find { it.id == id }?.name ?: builtIn.first().name

    fun file(context: Context, id: String) = File(folder(context), id)

    private fun folder(context: Context) = File(context.createDeviceProtectedStorageContext().filesDir, "sounds").apply { mkdirs() }

    suspend fun import(context: Context, uri: Uri): CustomSound? = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val target = file(context, id)
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()?.substringBeforeLast('.')?.trim()?.take(60).orEmpty().ifEmpty { "My sound" }
        val copied = runCatching {
            context.contentResolver.openInputStream(uri)!!.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        check(total <= LIMIT)
                        output.write(buffer, 0, n)
                    }
                }
            }
            check(playable(target))
        }.isSuccess
        if (!copied) {
            target.delete()
            return@withContext null
        }
        CustomSound(id, name).also { sound -> Store.update { it.copy(sounds = it.sounds + sound) } }
    }

    fun delete(context: Context, id: String) {
        val fallback = builtIn.first().id
        Store.update { s ->
            s.copy(
                sounds = s.sounds.filter { it.id != id },
                defaultSound = if (s.defaultSound == id) fallback else s.defaultSound,
                alarms = s.alarms.map { if (it.sound == id) it.copy(sound = fallback) else it },
            )
        }
        file(context, id).delete()
    }

    private fun playable(file: File): Boolean {
        val reader = MediaMetadataRetriever()
        return try {
            reader.setDataSource(file.path)
            reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes" &&
                (reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0) > 200
        } catch (_: Exception) {
            false
        } finally {
            runCatching { reader.release() }
        }
    }
}
