package com.tkno.links.ui.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.tkno.links.util.PreferenceUtil
import com.tkno.links.util.UpdateNotificationHelper
import com.tkno.links.util.UpdateUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun AppUpdater() {
    val context = LocalContext.current
    var showUpdateDialog by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var release by remember { mutableStateOf(UpdateUtil.Release()) }
    val activeUpdateState by UpdateUtil.activeUpdateState.collectAsState()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                scope.launch(Dispatchers.IO) {
                    runCatching { UpdateUtil.deleteOutdatedApk(context) }
                }
                if (
                    !PreferenceUtil.isNetworkAvailableForDownload(context) ||
                        (!PreferenceUtil.isAutoUpdateEnabled(context) &&
                            !PreferenceUtil.isUpdateBellEnabled(context))
                ) {
                    return@LifecycleEventObserver
                }

                if (!PreferenceUtil.isAppUpdateCheckDue(context)) {
                    return@LifecycleEventObserver
                }

                scope.launch(Dispatchers.IO) {
                    runCatching {
                        val updateResult = UpdateUtil.checkForUpdate(context)
                        PreferenceUtil.recordAppUpdateCheckTime(context)
                        updateResult?.let {
                            release = it
                            if (PreferenceUtil.isAutoUpdateEnabled(context)) {
                                UpdateUtil.downloadApk(context = context, release = it)
                                    .collect { downloadStatus ->
                                        when (downloadStatus) {
                                            is UpdateUtil.DownloadStatus.Progress -> {
                                                UpdateNotificationHelper
                                                    .showUpdateDownloadProgressNotification(
                                                        context = context,
                                                        progress = downloadStatus.percent,
                                                        releaseName = (it.name ?: it.tagName).toString(),
                                                    )
                                            }
                                            is UpdateUtil.DownloadStatus.Finished -> {
                                                UpdateNotificationHelper.showUpdateReadyNotification(
                                                    context = context,
                                                    releaseName = (it.name ?: it.tagName).toString(),
                                                    apkPath = downloadStatus.file.absolutePath,
                                                )
                                            }
                                            else -> {}
                                        }
                                    }
                            } else if (PreferenceUtil.isUpdateBellEnabled(context)) {
                                UpdateNotificationHelper.showUpdateNotification(
                                    context = context,
                                    releaseName = (it.name ?: it.tagName).toString(),
                                )
                            } else {
                                showUpdateDialog = true
                            }
                        }
                    }.onFailure { it.printStackTrace() }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (showUpdateDialog) {
        val releaseKey = remember(release) { UpdateUtil.getReleaseKey(release) }
        LaunchedEffect(release) { UpdateUtil.refreshUpdateState(release) }
        val dialogDownloadStatus =
            if (activeUpdateState.releaseKey == releaseKey) activeUpdateState.status
            else UpdateUtil.DownloadStatus.NotYet

        UpdateDialogImpl(
            onDismissRequest = { showUpdateDialog = false },
            title = (release.name ?: release.tagName).toString(),
            onConfirmUpdate = {
                UpdateUtil.startUpdateDownload(context = context, release = release)
            },
            releaseNote = release.body ?: "",
            downloadStatus = dialogDownloadStatus,
            releaseUrl =
                release.htmlUrl
                    ?: "https://github.com/hamzabellouch/links/releases/tag/${release.tagName ?: release.name}",
            customDir = UpdateUtil.getEffectiveUpdateDirectory(context).absolutePath,
        )
    }
}
