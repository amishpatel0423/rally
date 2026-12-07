package com.rally.tracker.data.backup.drive

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** A file in the app's private Drive folder. */
data class DriveFile(val id: String, val modifiedAt: Long)

/** Google said the access token is no longer valid; ask for a new one. */
class DriveUnauthorizedException : IOException("Drive access expired")

/** Reads and writes files in the user's hidden Drive app folder (the drive.appdata scope). */
interface DriveApi {
    suspend fun find(token: String, name: String): DriveFile?
    suspend fun download(token: String, fileId: String): String
    /** Creates [name], or overwrites [existingId] when given. */
    suspend fun upload(token: String, name: String, existingId: String?, content: String): DriveFile
}

/** [DriveApi] over the Drive v3 REST API. */
@Singleton
class RestDriveApi @Inject constructor() : DriveApi {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun find(token: String, name: String): DriveFile? {
        val query = URLEncoder.encode("name = '$name' and trashed = false", "UTF-8")
        val body = request(
            token,
            "GET",
            "$API/files?spaces=appDataFolder&q=$query&orderBy=modifiedTime%20desc&fields=files(id,modifiedTime)",
        )
        val files = json.parseToJsonElement(body).jsonObject["files"]?.jsonArray.orEmpty()
        return files.firstOrNull()?.jsonObject?.toDriveFile()
    }

    override suspend fun download(token: String, fileId: String): String =
        request(token, "GET", "$API/files/$fileId?alt=media")

    override suspend fun upload(token: String, name: String, existingId: String?, content: String): DriveFile {
        val boundary = "rally-${System.nanoTime()}"
        val metadata = if (existingId == null) """{"name":"$name","parents":["appDataFolder"]}""" else """{"name":"$name"}"""
        val multipart = buildString {
            append("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$metadata\r\n")
            append("--$boundary\r\nContent-Type: application/json\r\n\r\n$content\r\n")
            append("--$boundary--")
        }
        val url = if (existingId == null) "$UPLOAD/files" else "$UPLOAD/files/$existingId"
        val body = request(
            token,
            if (existingId == null) "POST" else "PATCH",
            "$url?uploadType=multipart&fields=id,modifiedTime",
            multipart.encodeToByteArray(),
            "multipart/related; boundary=$boundary",
        )
        return json.parseToJsonElement(body).jsonObject.toDriveFile()
    }

    private fun JsonObject.toDriveFile() = DriveFile(
        id = getValue("id").jsonPrimitive.content,
        modifiedAt = this["modifiedTime"]?.jsonPrimitive?.content
            ?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: 0L,
    )

    private suspend fun request(
        token: String,
        method: String,
        url: String,
        body: ByteArray? = null,
        contentType: String? = null,
    ): String = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            // HttpURLConnection has no PATCH; Google accepts the override header.
            connection.requestMethod = if (method == "PATCH") "POST" else method
            if (method == "PATCH") connection.setRequestProperty("X-HTTP-Method-Override", "PATCH")
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            if (body != null) {
                connection.doOutput = true
                contentType?.let { connection.setRequestProperty("Content-Type", it) }
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            }
            val code = connection.responseCode
            if (code == 401) throw DriveUnauthorizedException()
            if (code !in 200..299) {
                val error = connection.errorStream?.use { it.readBytes().decodeToString() }.orEmpty()
                throw IOException("Drive returned $code ${error.take(200)}")
            }
            connection.inputStream.use { it.readBytes().decodeToString() }
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val API = "https://www.googleapis.com/drive/v3"
        const val UPLOAD = "https://www.googleapis.com/upload/drive/v3"
    }
}
