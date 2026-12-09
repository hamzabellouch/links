package com.tkno.links.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.tkno.links.R
import com.tkno.links.util.FileUtil.getFileProvider
import java.io.File
import java.io.IOException
import java.util.regex.Pattern
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Request
import okhttp3.ResponseBody

object UpdateUtil {

    private const val OWNER = "hamzabellouch"
    private const val REPO = "links"
    private const val APP_PREFIX = "Links-"
    private const val ARM64 = "arm64-v8a"
    private const val ARM32 = "armeabi-v7a"
    private const val X86 = "x86"
    private const val X64 = "x86_64"
    private const val TAG = "UpdateUtil"

    private val client = HttpClient.client
    private val updateScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val requestForLatestRelease =
        Request.Builder()
            .url("https://api.github.com/repos/$OWNER/$REPO/releases/latest")
            .header("User-Agent", "Mozilla/5.0 Links")
            .build()

    private val requestForReleases =
        Request.Builder()
            .url("https://api.github.com/repos/$OWNER/$REPO/releases")
            .header("User-Agent", "Mozilla/5.0 Links")
            .build()

    private val jsonFormat = Json { ignoreUnknownKeys = true }

    private fun getLatestRelease(context: Context): Release {
        val stable = PreferenceUtil.getUpdateChannel(context) == STABLE
        if (stable) {
            try {
                client.newCall(requestForLatestRelease).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Unexpected HTTP ${response.code}")
                    }
                    val bodyStr = response.body?.string() ?: throw IOException("Empty body")
                    val rel = jsonFormat.decodeFromString<Release>(bodyStr)
                    if (rel.draft != true && rel.preRelease != true) {
                        return rel
                    }
                }
            } catch (e: Exception) {
                Log.e(
                    TAG,
                    "Failed to get latest release using /latest, falling back to all releases",
                    e,
                )
            }
        }
        return client.newCall(requestForReleases).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Failed to fetch releases: HTTP ${response.code}")
            }
            val bodyStr = response.body?.string() ?: throw IOException("Empty response body")
            val releaseList = jsonFormat.decodeFromString<List<Release>>(bodyStr)
            releaseList
                .filter { rel ->
                    rel.draft != true &&
                        (!stable || (rel.preRelease != true && (rel.tagName ?: rel.name).toVersion() is Version.Stable))
                }
                .maxByOrNull { (it.tagName ?: it.name).toVersion() }
                ?: throw Exception("null response")
        }
    }

    fun checkForUpdate(context: Context): Release? {
        val currentVersion = context.getCurrentVersion()
        val latestRelease = getLatestRelease(context)
        val latestVersion = (latestRelease.tagName ?: latestRelease.name).toVersion()
        return if (currentVersion < latestVersion) latestRelease else null
    }

    private fun Context.getCurrentVersion(): Version =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager
                .getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
                .versionName
                .toVersion()
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0).versionName.toVersion()
        }

    private fun Context.getInstalledArchitecture(): String {
        val versionCode =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager
                    .getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
                    .longVersionCode
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0).versionCode.toLong()
            }
        return when ((versionCode % 10).toInt()) {
            1 -> ARM32
            2 -> ARM64
            3 -> X86
            4 -> X64
            else -> "universal"
        }
    }

    fun getEffectiveUpdateDirectory(context: Context): File {
        val configured = PreferenceUtil.getAppUpdateDirectory(context)
        if (configured.isNotBlank()) {
            val dir = File(configured)
            if (dir.exists() || dir.mkdirs()) {
                return dir
            }
        }
        val defaultDownloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (!defaultDownloads.exists()) {
            defaultDownloads.mkdirs()
        }
        return defaultDownloads
    }

    private fun selectTargetAsset(context: Context, release: Release): AssetsItem? {
        val apks = release.assets?.filter { it.name?.endsWith(".apk", ignoreCase = true) == true }.orEmpty()
        if (apks.isEmpty()) return null

        val installedArch = context.getInstalledArchitecture()
        var targetAsset = apks.find { it.name?.contains(installedArch, ignoreCase = true) == true }

        if (targetAsset == null && installedArch != "universal") {
            targetAsset = apks.find { it.name?.contains("universal", ignoreCase = true) == true }
        }

        if (targetAsset == null) {
            val preferredArch = Build.SUPPORTED_ABIS.firstOrNull()
            if (preferredArch != null) {
                targetAsset = apks.find { it.name?.contains(preferredArch, ignoreCase = true) == true }
            }
        }

        return targetAsset ?: apks.firstOrNull()
    }

    fun getApkSaveFile(release: Release, context: Context): File {
        val dir = getEffectiveUpdateDirectory(context)
        val targetAssetName = selectTargetAsset(context, release)?.name
        val safeFileName =
            if (!targetAssetName.isNullOrBlank()) {
                val sanitized = targetAssetName.replace(Regex("""[\\/:*?"<>|\r\n\t]"""), "_").trim()
                if (sanitized.endsWith(".apk", ignoreCase = true)) sanitized else "$sanitized.apk"
            } else {
                val rawName = release.tagName ?: release.name ?: "update"
                val safeName = rawName.replace(Regex("""[\\/:*?"<>|\r\n\t]"""), "_").ifBlank { "update" }
                val arch = context.getInstalledArchitecture()
                "$APP_PREFIX$safeName-$arch.apk"
            }
        return File(dir, safeFileName)
    }

    private fun Context.getLatestApk() = File(getExternalFilesDir("apk"), "latest.apk")

    fun findLatestDownloadedApk(context: Context): File? {
        val currentVersion = context.getCurrentVersion()
        val dirs = listOfNotNull(
            runCatching { getEffectiveUpdateDirectory(context) }.getOrNull(),
            context.getExternalFilesDir("apk"),
        )
        val candidates = dirs
            .flatMap { dir ->
                dir.listFiles { file ->
                    file.isFile &&
                        file.name.startsWith(APP_PREFIX, ignoreCase = true) &&
                        file.name.endsWith(".apk", ignoreCase = true)
                }?.toList().orEmpty()
            }
            .distinctBy { it.absolutePath }

        val validCandidate =
            candidates
                .mapNotNull { file ->
                    val ver = runCatching {
                        context.packageManager
                            .getPackageArchiveInfo(file.absolutePath, 0)
                            ?.versionName
                            .toVersion()
                    }.getOrNull()
                    if (ver != null && ver > currentVersion) file to ver else null
                }
                .maxWithOrNull(compareBy<Pair<File, Version>> { it.second }.thenBy { it.first.lastModified() })
                ?.first

        if (validCandidate != null) return validCandidate
        val legacyApk = context.getLatestApk()
        return if (legacyApk.exists()) legacyApk else null
    }

    private fun showToast(context: Context, resId: Int) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context.applicationContext, context.getString(resId), Toast.LENGTH_SHORT).show()
        }
    }

    fun installLatestApk(
        context: Context,
        file: File = findLatestDownloadedApk(context) ?: context.getLatestApk(),
    ) =
        context.run {
            runCatching {
                val contentUri = FileProvider.getUriForFile(this, getFileProvider(), file)
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    setDataAndType(contentUri, "application/vnd.android.package-archive")
                }
                startActivity(intent)
            }.onFailure { throwable ->
                throwable.printStackTrace()
                showToast(this, R.string.app_update_failed)
            }
        }

    fun installApkFile(
        context: Context,
        file: File = findLatestDownloadedApk(context) ?: context.getLatestApk(),
    ) =
        context.run {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (!packageManager.canRequestPackageInstalls()) {
                    runCatching {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:$packageName"),
                        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                        startActivity(intent)
                    }
                    return@run Result.failure(
                        SecurityException("Permission to install unknown apps required")
                    )
                }
            }
            installLatestApk(context = this, file = file)
        }

    suspend fun deleteOutdatedApk(context: Context) = context.runCatching {
        val currentVersion = context.getCurrentVersion()
        val filesToCheck = buildList {
            add(getLatestApk())
            getEffectiveUpdateDirectory(context)
                .listFiles { file ->
                    file.isFile &&
                        file.name.startsWith(APP_PREFIX, ignoreCase = true) &&
                        file.name.endsWith(".apk", ignoreCase = true)
                }
                ?.let { addAll(it) }
            getExternalFilesDir("apk")
                ?.listFiles { file ->
                    file.isFile && file.name.endsWith(".apk", ignoreCase = true)
                }
                ?.let { addAll(it) }
        }
        filesToCheck.distinctBy { it.absolutePath }.forEach { apkFile ->
            if (apkFile.exists()) {
                val apkVersion = packageManager
                    .getPackageArchiveInfo(apkFile.absolutePath, 0)
                    ?.versionName
                    ?.toVersion()
                if (apkVersion != null && apkVersion <= currentVersion) {
                    apkFile.delete()
                }
            }
        }
    }

    private fun resolveWritableSaveFile(context: Context, desiredFile: File): File {
        val canWriteDesired = runCatching {
            desiredFile.parentFile?.mkdirs()
            val probe = desiredFile.parentFile?.let { File(it, ".write_probe_${System.currentTimeMillis()}") }
            if (probe != null && probe.createNewFile()) {
                probe.delete()
                true
            } else {
                desiredFile.parentFile?.canWrite() == true
            }
        }.getOrDefault(false)

        if (canWriteDesired) return desiredFile
        val fallbackDir = context.getExternalFilesDir("apk") ?: context.filesDir
        fallbackDir.mkdirs()
        return File(fallbackDir, desiredFile.name)
    }

    private fun mirrorApkToCustomSafIfNeeded(context: Context, savedFile: File) {
        val customUriString = PreferenceUtil.getAppUpdateDirectoryUri(context)
        if (customUriString.isBlank()) return
        val expectedDir = PreferenceUtil.getAppUpdateDirectory(context)
        if (savedFile.parentFile?.absolutePath == expectedDir) return
        runCatching {
            val treeUri = Uri.parse(customUriString)
            val docDir = DocumentFile.fromTreeUri(context, treeUri)
            if (docDir != null && docDir.canWrite()) {
                docDir.findFile(savedFile.name)?.delete()
                val targetFile = docDir.createFile("application/vnd.android.package-archive", savedFile.name)
                if (targetFile != null) {
                    context.contentResolver.openOutputStream(targetFile.uri)?.use { outStream ->
                        savedFile.inputStream().use { inStream -> inStream.copyTo(outStream) }
                    }
                }
            }
        }.onFailure { Log.w(TAG, "SAF mirror failed: ${it.message}") }
    }

    suspend fun downloadApk(
        context: Context,
        release: Release,
        saveFile: File = getApkSaveFile(release, context),
    ): Flow<DownloadStatus> =
        withContext(Dispatchers.IO) {
            val actualSaveFile = resolveWritableSaveFile(context, saveFile)
            val releaseVersion = (release.tagName ?: release.name).toVersion()
            if (actualSaveFile.exists() && releaseVersion != EMPTY_VERSION) {
                val apkVersion = context.packageManager
                    .getPackageArchiveInfo(actualSaveFile.absolutePath, 0)
                    ?.versionName
                    .toVersion()
                if (apkVersion != EMPTY_VERSION && apkVersion >= releaseVersion) {
                    return@withContext flow<DownloadStatus> { emit(DownloadStatus.Finished(actualSaveFile)) }
                }
            }

            val targetAsset = selectTargetAsset(context, release)
            val targetUrl = targetAsset?.browserDownloadUrl ?: return@withContext flow {
                throw IOException(
                    "No compatible APK asset found for ${context.getInstalledArchitecture()}"
                )
            }
            val request = Request.Builder()
                .url(targetUrl)
                .header("User-Agent", "Mozilla/5.0 Links")
                .build()

            flow {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Download failed with HTTP ${response.code}")
                    }
                    val body = response.body ?: throw IOException("Empty response body")
                    body.use {
                        emitAll(
                            it.downloadFileWithProgress(actualSaveFile) { finishedFile ->
                                mirrorApkToCustomSafIfNeeded(context, finishedFile)
                            }
                        )
                    }
                }
            }.flowOn(Dispatchers.IO)
        }

    private fun ResponseBody.downloadFileWithProgress(
        saveFile: File,
        onSaved: (File) -> Unit = {},
    ): Flow<DownloadStatus> = flow {
        emit(DownloadStatus.Progress(0))
        var deleteFile = true

        try {
            saveFile.parentFile?.mkdirs()
            byteStream().use { inputStream ->
                saveFile.outputStream().use { outputStream ->
                    val totalBytes = contentLength()
                    val data = ByteArray(8_192)
                    var progressBytes = 0L

                    while (true) {
                        val bytes = inputStream.read(data)
                        if (bytes == -1) break
                        outputStream.write(data, 0, bytes)
                        progressBytes += bytes
                        val percent = if (totalBytes > 0) {
                            ((progressBytes * 100) / totalBytes).toInt()
                        } else {
                            50
                        }
                        emit(DownloadStatus.Progress(percent = percent))
                    }

                    when {
                        totalBytes > 0 && progressBytes < totalBytes -> throw Exception("missing bytes")
                        totalBytes > 0 && progressBytes > totalBytes -> throw Exception("too many bytes")
                        else -> {
                            deleteFile = false
                            onSaved(saveFile)
                        }
                    }
                }
            }
            emit(DownloadStatus.Finished(saveFile))
        } finally {
            if (deleteFile) {
                saveFile.delete()
            }
        }
    }
        .flowOn(Dispatchers.IO)
        .distinctUntilChanged()

    @Serializable
    data class Release(
        @SerialName("html_url") val htmlUrl: String? = null,
        @SerialName("tag_name") val tagName: String? = null,
        val name: String? = null,
        val draft: Boolean? = null,
        @SerialName("prerelease") val preRelease: Boolean? = null,
        @SerialName("created_at") val createdAt: String? = null,
        @SerialName("published_at") val publishedAt: String? = null,
        val assets: List<AssetsItem>? = null,
        val body: String? = null,
    )

    @Serializable
    data class AssetsItem(
        val name: String? = null,
        @SerialName("content_type") val contentType: String? = null,
        val size: Long? = null,
        @SerialName("download_count") val downloadCount: Int? = null,
        @SerialName("created_at") val createdAt: String? = null,
        @SerialName("updated_at") val updatedAt: String? = null,
        @SerialName("browser_download_url") val browserDownloadUrl: String? = null,
    )

    sealed class DownloadStatus {
        object NotYet : DownloadStatus()
        data class Progress(val percent: Int) : DownloadStatus()
        data class Finished(val file: File) : DownloadStatus()
    }

    data class ActiveUpdateState(
        val releaseKey: String? = null,
        val status: DownloadStatus = DownloadStatus.NotYet,
    )

    private val _activeUpdateState = MutableStateFlow(ActiveUpdateState())
    val activeUpdateState: StateFlow<ActiveUpdateState> = _activeUpdateState.asStateFlow()

    private val updateDownloadLock = Any()
    private var activeDownloadJob: Job? = null

    fun getReleaseKey(release: Release): String = release.tagName ?: release.name ?: ""

    fun refreshUpdateState(release: Release) {
        val key = getReleaseKey(release)
        val current = _activeUpdateState.value
        if (
            current.releaseKey == key &&
                current.status is DownloadStatus.Finished &&
                !current.status.file.exists()
        ) {
            _activeUpdateState.value = ActiveUpdateState()
        }
    }

    fun startUpdateDownload(
        context: Context,
        release: Release,
        saveFile: File = getApkSaveFile(release, context),
    ) {
        val appContext = context.applicationContext
        val releaseKey = getReleaseKey(release)
        val releaseTitle = release.name ?: "Links Update"

        synchronized(updateDownloadLock) {
            val current = _activeUpdateState.value
            if (activeDownloadJob?.isActive == true && current.releaseKey == releaseKey) {
                return
            }
            activeDownloadJob?.cancel()
            _activeUpdateState.value = ActiveUpdateState(releaseKey, DownloadStatus.Progress(0))

            val job = updateScope.launch(start = CoroutineStart.LAZY) {
                val self = coroutineContext[Job]
                try {
                    downloadApk(
                        context = appContext,
                        release = release,
                        saveFile = saveFile,
                    ).collect { downloadStatus ->
                        _activeUpdateState.value = ActiveUpdateState(releaseKey, downloadStatus)
                        when (downloadStatus) {
                            is DownloadStatus.Progress -> {
                                UpdateNotificationHelper.notifyProgress(
                                    context = appContext,
                                    title = releaseTitle,
                                    notificationId = UpdateNotificationHelper.UPDATE_NOTIFICATION_ID,
                                    progress = downloadStatus.percent,
                                    text = "${downloadStatus.percent}% downloaded",
                                )
                            }
                            is DownloadStatus.Finished -> {
                                UpdateNotificationHelper.cancelNotification(
                                    appContext,
                                    UpdateNotificationHelper.UPDATE_NOTIFICATION_ID,
                                )
                                UpdateNotificationHelper.showUpdateReadyNotification(
                                    context = appContext,
                                    releaseName = releaseTitle,
                                    apkPath = downloadStatus.file.absolutePath,
                                )
                            }
                            else -> {}
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    t.printStackTrace()
                    val isCurrent = synchronized(updateDownloadLock) { activeDownloadJob === self }
                    if (isCurrent) {
                        _activeUpdateState.value = ActiveUpdateState(releaseKey, DownloadStatus.NotYet)
                        UpdateNotificationHelper.finishNotification(
                            context = appContext,
                            notificationId = UpdateNotificationHelper.UPDATE_NOTIFICATION_ID,
                            title = releaseTitle,
                            text = "Download failed",
                        )
                        showToast(appContext, R.string.app_update_failed)
                    }
                }
            }
            activeDownloadJob = job
            job.start()
        }
    }

    private val pattern = Pattern.compile("""v?(\d+)\.(\d+)\.(\d+)(-([a-zA-Z]+)(?:\.?(\d+))?)?""")
    private val EMPTY_VERSION = Version.Stable()

    fun String?.toVersion(): Version =
        this?.run {
            val matcher = pattern.matcher(this.trim())
            if (matcher.find()) {
                val major = matcher.group(1)?.toIntOrNull() ?: 0
                val minor = matcher.group(2)?.toIntOrNull() ?: 0
                val patch = matcher.group(3)?.toIntOrNull() ?: 0
                val buildNumber = matcher.group(6)?.toIntOrNull() ?: 0
                when (matcher.group(5)?.lowercase()) {
                    "alpha" -> Version.Alpha(major, minor, patch, buildNumber)
                    "beta" -> Version.Beta(major, minor, patch, buildNumber)
                    "rc" -> Version.ReleaseCandidate(major, minor, patch, buildNumber)
                    else -> Version.Stable(major, minor, patch)
                }
            } else EMPTY_VERSION
        } ?: EMPTY_VERSION

    sealed class Version(val major: Int, val minor: Int, val patch: Int, val build: Int = 0) :
        Comparable<Version> {
        companion object {
            private const val BUILD = 10L
            private const val VARIANT = 100L
            private const val PATCH = 10_000L
            private const val MINOR = 1_000_000L
            private const val MAJOR = 100_000_000L

            private const val STABLE = VARIANT * 4
            private const val ALPHA = VARIANT * 1
            private const val BETA = VARIANT * 2
            private const val RELEASE_CANDIDATE = VARIANT * 3
        }

        abstract fun toNumber(): Long

        class Alpha(
            versionMajor: Int = 0,
            versionMinor: Int = 0,
            versionPatch: Int = 0,
            versionBuild: Int = 0,
        ) : Version(versionMajor, versionMinor, versionPatch, versionBuild) {
            override fun toNumber(): Long =
                major * MAJOR + minor * MINOR + patch * PATCH + build * BUILD + ALPHA
        }

        class Beta(
            versionMajor: Int = 0,
            versionMinor: Int = 0,
            versionPatch: Int = 0,
            versionBuild: Int = 0,
        ) : Version(versionMajor, versionMinor, versionPatch, versionBuild) {
            override fun toNumber(): Long =
                major * MAJOR + minor * MINOR + patch * PATCH + build * BUILD + BETA
        }

        class ReleaseCandidate(
            versionMajor: Int = 0,
            versionMinor: Int = 0,
            versionPatch: Int = 0,
            versionBuild: Int = 0,
        ) : Version(versionMajor, versionMinor, versionPatch, versionBuild) {
            override fun toNumber(): Long =
                major * MAJOR + minor * MINOR + patch * PATCH + build * BUILD + RELEASE_CANDIDATE
        }

        class Stable(
            versionMajor: Int = 0,
            versionMinor: Int = 0,
            versionPatch: Int = 0,
        ) : Version(versionMajor, versionMinor, versionPatch) {
            override fun toNumber(): Long =
                major * MAJOR + minor * MINOR + patch * PATCH + build * BUILD + STABLE
        }

        override operator fun compareTo(other: Version): Int =
            this.toNumber().compareTo(other.toNumber())
    }
}
