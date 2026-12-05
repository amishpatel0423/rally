package com.rally.tracker.data.backup

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

class BackupFormatException(message: String) : Exception(message)

/** JSON encoding for [BackupFile]s, with schema validation on the way in. */
object BackupCodec {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(file: BackupFile): String = json.encodeToString(BackupFile.serializer(), file)

    /** Parses and validates a backup. Throws [BackupFormatException] with a friendly message on failure. */
    fun decode(text: String): BackupFile {
        val file = try {
            json.decodeFromString(BackupFile.serializer(), text)
        } catch (_: SerializationException) {
            throw BackupFormatException("This doesn't look like a Rally backup file.")
        } catch (_: IllegalArgumentException) {
            throw BackupFormatException("This doesn't look like a Rally backup file.")
        }
        if (file.app != "Rally") throw BackupFormatException("This file wasn't made by Rally.")
        if (file.schemaVersion < 1) throw BackupFormatException("This backup is damaged (unknown version).")
        if (file.schemaVersion > BackupFile.CURRENT_SCHEMA) {
            throw BackupFormatException("This backup was made by a newer version of Rally. Update the app, then try again.")
        }
        return file
    }
}
