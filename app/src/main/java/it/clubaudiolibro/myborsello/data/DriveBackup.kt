/*
 * Derivato da DriveBackup.kt di FilmShelf (clubaudiolibro/FilmShelf, GPL-3.0-or-later).
 * Copyright (C) 2026 clubaudiolibro
 */

package it.clubaudiolibro.myborsello.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import it.clubaudiolibro.myborsello.core.Backup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

// drive.file only reaches the files the app created itself
private val driveScope = Scope("https://www.googleapis.com/auth/drive.file")
private const val FOLDER_NAME = "MyBorsello backup"
private const val FOLDER_MIME = "application/vnd.google-apps.folder"
private const val KEPT_BACKUPS = 4
private const val DAY_MILLIS = 24L * 60 * 60 * 1000
private const val WEEK_MILLIS = 7 * DAY_MILLIS

sealed interface DriveAuthorization {
    data class Granted(val token: String) : DriveAuthorization
    data class NeedsConsent(val intent: PendingIntent) : DriveAuthorization
    data class Failed(val reason: String) : DriveAuthorization
}

/** Una copia presente su Drive. */
data class DriveCopy(val id: String, val name: String)

/**
 * Una volta a settimana, con il Wi-Fi, una copia di tutti i dati va nella
 * cartella "MyBorsello backup" di Google Drive; restano le ultime quattro.
 * Stesso metodo di FilmShelf (DriveBackup.kt). Il file non è cifrato.
 */
class DriveBackup(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("drive", Context.MODE_PRIVATE)
    private val client by lazy { OkHttpClient() }
    private val json = Json { ignoreUnknownKeys = true }
    private val authorizationClient get() = Identity.getAuthorizationClient(app)

    val enabled: Boolean get() = prefs.getBoolean("enabled", false)
    val lastBackupMillis: Long get() = prefs.getLong("last", 0L)

    /**
     * What to tell the user when the weekly copy is not getting through, or null.
     * A missed day or two is normal, as the job tries again every day.
     */
    fun overdueNotice(): String? {
        if (!enabled) return null
        val problem = prefs.getString("problem", null)
        val last = lastBackupMillis
        val days = (System.currentTimeMillis() - last) / DAY_MILLIS
        return when {
            last == 0L -> problem?.let { "Il backup su Drive non è ancora riuscito. $it." }
            days < 9 -> null
            else -> "L'ultimo backup su Drive è di $days giorni fa." + (problem?.let { " $it." } ?: "")
        }
    }

    suspend fun authorize(): DriveAuthorization =
        try {
            val request = AuthorizationRequest.builder().setRequestedScopes(listOf(driveScope)).build()
            authorizationClient.authorize(request).await().toAuthorization()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DriveAuthorization.Failed(describe(e))
        }

    fun consentResult(data: Intent?): DriveAuthorization =
        try {
            authorizationClient.getAuthorizationResultFromIntent(data).toAuthorization()
        } catch (e: Exception) {
            DriveAuthorization.Failed(describe(e))
        }

    /** Turns the weekly backup on and makes the first copy straight away; null when it worked. */
    suspend fun connect(token: String): String? {
        prefs.edit().putBoolean("enabled", true).apply()
        schedule(app)
        return backUp(token)
    }

    fun disconnect() {
        prefs.edit().putBoolean("enabled", false).remove("folder").remove("problem").apply()
        WorkManager.getInstance(app).cancelUniqueWork("driveBackup")
    }

    /** null when the copy is on Drive, otherwise what went wrong. */
    suspend fun backUpNow(): String? =
        when (val a = authorize()) {
            is DriveAuthorization.Granted -> backUp(a.token)
            is DriveAuthorization.Failed -> a.reason
            is DriveAuthorization.NeedsConsent -> CONSENT_AGAIN
        }

    /** What the weekly job runs: nothing unless a week has passed and Wi-Fi is on. */
    suspend fun backUpIfDue() {
        if (!enabled || System.currentTimeMillis() - lastBackupMillis < WEEK_MILLIS || !onWifi()) return
        when (val a = authorize()) {
            is DriveAuthorization.Granted -> backUp(a.token)
            // the consent screen needs the user: the home screen says so
            is DriveAuthorization.NeedsConsent -> remember(CONSENT_AGAIN)
            is DriveAuthorization.Failed -> remember(a.reason)
        }
    }

    private fun remember(problem: String) {
        prefs.edit().putString("problem", problem.trimEnd('.')).apply()
    }

    private suspend fun backUp(token: String): String? = mutex.withLock {
        val problem = try {
            val data = Ledger.get(app).load()
            upload(token, Backup.encode(data, System.currentTimeMillis()).toByteArray())
        } catch (_: UnauthorizedException) {
            // un token che Google non accetta più: al prossimo tentativo se ne chiede uno nuovo
            clearToken(token)
            "Google ha rifiutato l'accesso: riprova"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "Connessione a Drive non riuscita (${e.javaClass.simpleName})"
        }
        if (problem == null) prefs.edit().putLong("last", System.currentTimeMillis()).remove("problem").apply()
        else remember(problem)
        problem
    }

    /** Le copie presenti su Drive, dalla più recente. */
    suspend fun copies(token: String): List<DriveCopy> {
        val folder = findFolder(token) ?: return emptyList()
        return list(token, folder).map { DriveCopy(it.id, it.name) }
    }

    suspend fun download(token: String, id: String): String =
        call(token, Request.Builder().url("$FILES_URL/$id?alt=media").build()) {
            if (!it.isSuccessful) throw IOException(driveError(it))
            it.body.string()
        }

    private suspend fun list(token: String, folder: String): List<DriveFile> {
        val url = FILES_URL.toHttpUrl().newBuilder()
            .addQueryParameter("q", "'$folder' in parents and trashed = false")
            .addQueryParameter("orderBy", "createdTime desc")
            .addQueryParameter("fields", "files(id,name)")
            .addQueryParameter("pageSize", "100")
            .build()
        return call(token, Request.Builder().url(url).build()) {
            if (!it.isSuccessful) throw IOException(driveError(it))
            json.decodeFromString(DriveFileList.serializer(), it.body.string()).files
        }
    }

    /** La cartella creata dall'app, anche dopo una reinstallazione. */
    private suspend fun findFolder(token: String): String? {
        val known = prefs.getString("folder", null)
        if (known != null && exists(token, known)) return known
        val url = FILES_URL.toHttpUrl().newBuilder()
            .addQueryParameter("q", "name = '$FOLDER_NAME' and mimeType = '$FOLDER_MIME' and trashed = false")
            .addQueryParameter("orderBy", "createdTime desc")
            .addQueryParameter("fields", "files(id)")
            .build()
        val found = call(token, Request.Builder().url(url).build()) {
            if (!it.isSuccessful) throw IOException(driveError(it))
            json.decodeFromString(DriveFileList.serializer(), it.body.string()).files.firstOrNull()?.id
        }
        if (found != null) prefs.edit().putString("folder", found).apply()
        return found
    }

    private suspend fun upload(token: String, bytes: ByteArray): String? {
        val folder = folderId(token) ?: return lastProblem ?: "Cartella su Drive non creata"
        val metadata = json.encodeToString(
            DriveFileMetadata.serializer(),
            DriveFileMetadata(
                name = "myborsello-backup-${LocalDate.now()}.json",
                mimeType = "application/json",
                parents = listOf(folder),
            ),
        )
        val body = MultipartBody.Builder()
            .setType("multipart/related".toMediaType())
            .addPart(metadata.toRequestBody(jsonType))
            .addPart(bytes.toRequestBody(jsonType))
            .build()
        val problem = call(
            token,
            Request.Builder().url("$UPLOAD_URL?uploadType=multipart").post(body).build(),
        ) { if (it.isSuccessful) null else driveError(it) }
        if (problem == null) deleteOldBackups(token, folder)
        return problem
    }

    private var lastProblem: String? = null

    /** Drive's own words for a refusal, e.g. an API not switched on in the project. */
    private fun driveError(response: Response): String {
        val text = runCatching { response.body.string() }.getOrDefault("")
        val message = Regex("\"message\"\\s*:\\s*\"([^\"]+)\"").find(text)?.groupValues?.get(1)
        return "Drive ha risposto ${response.code}" + (message?.let { ": $it" } ?: "")
    }

    private suspend fun folderId(token: String): String? {
        findFolder(token)?.let { return it }
        val created = call(
            token,
            Request.Builder()
                .url(FILES_URL)
                .post(
                    json.encodeToString(
                        DriveFileMetadata.serializer(),
                        DriveFileMetadata(name = FOLDER_NAME, mimeType = FOLDER_MIME),
                    ).toRequestBody(jsonType)
                )
                .build(),
        ) {
            if (it.isSuccessful) json.decodeFromString(DriveFile.serializer(), it.body.string()).id
            else { lastProblem = driveError(it); null }
        } ?: return null
        prefs.edit().putString("folder", created).apply()
        return created
    }

    // the user may have deleted the folder in Drive
    private suspend fun exists(token: String, id: String): Boolean =
        call(token, Request.Builder().url("$FILES_URL/$id?fields=id,trashed").build()) {
            it.isSuccessful && !json.decodeFromString(DriveFile.serializer(), it.body.string()).trashed
        }

    private suspend fun deleteOldBackups(token: String, folder: String) {
        list(token, folder).drop(KEPT_BACKUPS).forEach { file ->
            call(token, Request.Builder().url("$FILES_URL/${file.id}").delete().build()) {}
        }
    }

    private suspend fun <T> call(token: String, request: Request, block: (Response) -> T): T =
        withContext(Dispatchers.IO) {
            val authorized = request.newBuilder().header("Authorization", "Bearer $token").build()
            client.newCall(authorized).execute().use { response ->
                if (response.code == 401) throw UnauthorizedException()
                block(response)
            }
        }

    private suspend fun clearToken(token: String) {
        try {
            authorizationClient.clearToken(ClearTokenRequest.builder().setToken(token).build()).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    private fun onWifi(): Boolean {
        val connectivity = app.getSystemService(ConnectivityManager::class.java) ?: return false
        val capabilities = connectivity.getNetworkCapabilities(connectivity.activeNetwork) ?: return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private class UnauthorizedException : Exception()

    companion object {
        private const val FILES_URL = "https://www.googleapis.com/drive/v3/files"
        private const val UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
        private val jsonType = "application/json; charset=UTF-8".toMediaType()
        private val mutex = Mutex()
        private const val CONSENT_AGAIN =
            "Google chiede di nuovo il permesso: spegni e riaccendi l'interruttore"

        /** Checks once a day, on an unmetered network, whether the weekly copy is due. */
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "driveBackup",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<DriveBackupWorker>(1, TimeUnit.DAYS)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
                    .build(),
            )
        }
    }
}

class DriveBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        DriveBackup(applicationContext).backUpIfDue()
        return Result.success()
    }
}

private fun AuthorizationResult.toAuthorization(): DriveAuthorization {
    val consent = pendingIntent
    val token = accessToken
    return when {
        hasResolution() && consent != null -> DriveAuthorization.NeedsConsent(consent)
        token != null -> DriveAuthorization.Granted(token)
        else -> DriveAuthorization.Failed("Google non ha dato il permesso")
    }
}

/** Google's error codes in words; 10 means the app is not registered as Google expects. */
private fun describe(e: Exception): String {
    val api = e as? com.google.android.gms.common.api.ApiException
    return when (api?.statusCode) {
        10 -> "Google non riconosce l'app (errore 10): controlla nome pacchetto e SHA-1 nel client OAuth Android"
        16 -> "Collegamento annullato"
        7 -> "Nessuna connessione a internet"
        null -> "Errore: ${e.javaClass.simpleName}${e.message?.let { " – $it" } ?: ""}"
        else -> "Errore Google ${api?.statusCode}${api?.message?.let { " – $it" } ?: ""}"
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { continuation.resume(it) }
    addOnFailureListener { continuation.resumeWithException(it) }
    addOnCanceledListener { continuation.cancel() }
}

@Serializable
private data class DriveFileMetadata(
    val name: String,
    val mimeType: String,
    val parents: List<String>? = null,
)

@Serializable private data class DriveFile(val id: String = "", val name: String = "", val trashed: Boolean = false)
@Serializable private data class DriveFileList(val files: List<DriveFile> = emptyList())
