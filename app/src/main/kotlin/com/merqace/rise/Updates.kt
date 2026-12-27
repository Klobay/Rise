package com.merqace.rise

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object Latest : UpdateState
    data object Offline : UpdateState
    data class Found(val version: String, val url: String, val size: Long) : UpdateState
    data class Loading(val version: String, val percent: Int) : UpdateState
    data class Ready(val version: String, val file: File) : UpdateState
}

object Updates {
    private const val LATEST = "https://api.github.com/repos/Klobay/Rise/releases/latest"
    private const val TRUSTED = "https://github.com/Klobay/Rise/releases/download/"
    private val flow = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> get() = flow

    suspend fun check() {
        flow.value = UpdateState.Checking
        flow.value = withContext(Dispatchers.IO) {
            runCatching {
                val connection = connect(LATEST)
                try {
                    when (connection.responseCode) {
                        404 -> UpdateState.Latest
                        200 -> parse(connection.inputStream.bufferedReader().use { it.readText() })
                        else -> UpdateState.Offline
                    }
                } finally {
                    connection.disconnect()
                }
            }.getOrDefault(UpdateState.Offline)
        }
    }

    private fun parse(text: String): UpdateState {
        val release = JSONObject(text)
        val version = release.getString("tag_name").removePrefix("v")
        if (!isNewer(version, BuildConfig.VERSION_NAME)) return UpdateState.Latest
        val assets = release.getJSONArray("assets")
        val apk = List(assets.length(), assets::getJSONObject).firstOrNull { it.getString("name").endsWith(".apk") } ?: return UpdateState.Latest
        val url = apk.getString("browser_download_url")
        if (!url.startsWith(TRUSTED, ignoreCase = true)) return UpdateState.Latest
        return UpdateState.Found(version, url, apk.getLong("size"))
    }

    suspend fun download(context: Context, found: UpdateState.Found) {
        flow.value = UpdateState.Loading(found.version, 0)
        flow.value = withContext(Dispatchers.IO) {
            runCatching {
                val folder = File(context.cacheDir, "updates").apply { deleteRecursively(); mkdirs() }
                val file = File(folder, "Rise-${found.version.filter { it.isLetterOrDigit() || it == '.' }}.apk")
                val connection = connect(found.url)
                try {
                    check(connection.responseCode == 200)
                    connection.inputStream.use { input ->
                        file.outputStream().use { output ->
                            val buffer = ByteArray(32 * 1024)
                            var total = 0L
                            while (true) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                output.write(buffer, 0, n)
                                total += n
                                flow.value = UpdateState.Loading(found.version, (total * 100 / found.size.coerceAtLeast(1)).toInt().coerceIn(0, 100))
                            }
                            check(total == found.size)
                        }
                    }
                } finally {
                    connection.disconnect()
                }
                UpdateState.Ready(found.version, file)
            }.getOrDefault(UpdateState.Offline)
        }
    }

    fun install(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "com.merqace.rise.files", file)
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    private fun connect(address: String) = (URL(address).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 20_000
        setRequestProperty("User-Agent", "Rise/${BuildConfig.VERSION_NAME}")
    }
}
