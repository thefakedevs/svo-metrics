package ru.lavafrai.svogame.metrics.timeline

import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import java.util.zip.GZIPOutputStream

/** Explicit server configuration only. Keep the token out of logs and redirects. */
object TimelineUploader {
    fun isConfigured(apiUrl: String, secret: String): Boolean =
        apiUrl.isNotBlank() && secret.isNotBlank() && secret != "secret" &&
            !apiUrl.startsWith("https://example.com/")

    fun post(apiUrl: String, secret: String, gameId: String, timelineFile: Path): Int =
        send(apiUrl, secret, gameId, timelineFile, false)

    fun postPositions(apiUrl: String, secret: String, gameId: String, positions: Path): Int =
        send(apiUrl, secret, gameId, positions, true)

    private fun send(apiUrl: String, secret: String, gameId: String, file: Path, positions: Boolean): Int {
        require(isConfigured(apiUrl, secret))
        val root = apiUrl.trimEnd('/').removeSuffix("/timeline")
        val resource = if (positions) "positions" else "timeline"
        val url = URI.create("$root/$resource/${UUID.fromString(gameId)}")
        require(url.scheme == "https" || (url.scheme == "http" && url.host in setOf("localhost", "127.0.0.1", "[::1]"))) {
            "Use HTTPS for remote metrics uploads"
        }
        require(url.userInfo == null && url.query == null && url.fragment == null)
        val connection = url.toURL().openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.doOutput = true
            connection.connectTimeout = 15_000
            connection.readTimeout = 120_000
            if (positions) connection.setChunkedStreamingMode(65536)
            else connection.setFixedLengthStreamingMode(Files.size(file))
            connection.setRequestProperty("Content-Type", if (positions) "application/gzip" else "application/x-ndjson")
            connection.setRequestProperty("Authorization", secret)
            Files.newInputStream(file).use { input ->
                connection.outputStream.use { output ->
                    if (positions) GZIPOutputStream(output, 65536).use { input.copyTo(it) }
                    else input.copyTo(output)
                }
            }
            return connection.responseCode
        } finally {
            connection.disconnect()
        }
    }
}
