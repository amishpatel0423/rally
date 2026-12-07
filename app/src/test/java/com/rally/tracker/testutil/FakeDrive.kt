package com.rally.tracker.testutil

import android.content.Intent
import com.rally.tracker.data.backup.drive.DriveAccess
import com.rally.tracker.data.backup.drive.DriveApi
import com.rally.tracker.data.backup.drive.DriveAuthorizer
import com.rally.tracker.data.backup.drive.DriveFile
import com.rally.tracker.data.backup.drive.DriveUnauthorizedException
import java.io.IOException

/** In-memory Drive app folder. */
class FakeDriveApi : DriveApi {
    val files = mutableMapOf<String, Pair<String, String>>() // id -> (name, content)
    var offline = false
    /** Tokens Google would reject. */
    val expiredTokens = mutableSetOf<String>()
    var uploads = 0

    private fun check(token: String) {
        if (offline) throw IOException("offline")
        if (token in expiredTokens) throw DriveUnauthorizedException()
    }

    override suspend fun find(token: String, name: String): DriveFile? {
        check(token)
        return files.entries.firstOrNull { it.value.first == name }?.let { DriveFile(it.key, 0L) }
    }

    override suspend fun download(token: String, fileId: String): String {
        check(token)
        return files.getValue(fileId).second
    }

    override suspend fun upload(token: String, name: String, existingId: String?, content: String): DriveFile {
        check(token)
        val id = existingId ?: "file-${files.size + 1}"
        files[id] = name to content
        uploads++
        return DriveFile(id, 0L)
    }
}

/** Grants tokens "token-1", "token-2"... in turn. */
class FakeDriveAuthorizer : DriveAuthorizer {
    var issued = 0
    val invalidated = mutableListOf<String>()

    override suspend fun authorize(): DriveAccess = DriveAccess.Granted("token-${++issued}")

    override fun tokenFromConsent(data: Intent?): String? = null

    override suspend fun invalidate(token: String) {
        invalidated += token
    }
}
