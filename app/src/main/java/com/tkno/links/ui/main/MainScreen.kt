package com.tkno.links.ui.main

import android.content.Context
import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.tkno.links.*
import com.tkno.links.ui.component.ClassicBottomBar
import com.tkno.links.ui.component.FloatingBottomBar
import com.tkno.links.ui.component.loadNavOrder
import com.tkno.links.ui.menu.MenuScreen
import com.tkno.links.ui.page.AppUpdater

enum class Tab {
    ShortUrl, Security, QrCode, Menu
}

@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    navigateToUpdate: Boolean = false,
    triggerUpdate: Boolean = false,
    onNavigateToUpdateConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("links_prefs", Context.MODE_PRIVATE) }
    var isAutoUpdateEnabled by remember { mutableStateOf(prefs.getBoolean("auto_update_enabled", false)) }
    var hideLabels by remember { mutableStateOf(prefs.getBoolean("hide_navigation_labels", false)) }
    var useClassicTaskbar by remember { mutableStateOf(prefs.getBoolean("use_classic_taskbar", false)) }
    var animateIndicator by remember { mutableStateOf(prefs.getBoolean("animate_taskbar_indicator", true)) }

    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
            when (key) {
                "auto_update_enabled" -> isAutoUpdateEnabled = p.getBoolean("auto_update_enabled", false)
                "hide_navigation_labels" -> hideLabels = p.getBoolean("hide_navigation_labels", false)
                "use_classic_taskbar" -> useClassicTaskbar = p.getBoolean("use_classic_taskbar", false)
                "animate_taskbar_indicator" -> animateIndicator = p.getBoolean("animate_taskbar_indicator", true)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    // Launch background update check on app startup
    AppUpdater()

    val reorderableTabs = remember { mutableStateListOf(*loadNavOrder(prefs).toTypedArray()) }
    val defaultTab by remember { derivedStateOf { reorderableTabs.firstOrNull() ?: Tab.ShortUrl } }
    var currentTab by rememberSaveable { mutableStateOf(loadNavOrder(prefs).firstOrNull() ?: Tab.ShortUrl) }
    var pendingSecurityUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var isQrInputExpanded by rememberSaveable { mutableStateOf(false) }
    var isQrBarsHiddenByScroll by rememberSaveable { mutableStateOf(false) }
    var qrMode by rememberSaveable { mutableStateOf(QrMode.Scan) }
    var selectedCustomQrType by rememberSaveable { mutableStateOf<QrCreateType?>(null) }
    val saveableStateHolder = rememberSaveableStateHolder()

    LaunchedEffect(currentTab) {
        if (currentTab != Tab.QrCode) {
            isQrBarsHiddenByScroll = false
            if (qrMode == QrMode.Costume && selectedCustomQrType == null) {
                qrMode = QrMode.Scan
            }
        }
    }

    LaunchedEffect(navigateToUpdate) {
        if (navigateToUpdate) {
            currentTab = Tab.Menu
        }
    }

    BackHandler(enabled = currentTab != defaultTab) {
        currentTab = defaultTab
    }

    val appBackground = MaterialTheme.colorScheme.background

    val hideBottomBar = currentTab == Tab.QrCode && (isQrInputExpanded || selectedCustomQrType != null)

    Scaffold(
        bottomBar = {
            if (useClassicTaskbar && !hideBottomBar) {
                ClassicBottomBar(
                    selectedTab = currentTab,
                    onTabSelect = { currentTab = it },
                    reorderableTabs = reorderableTabs,
                    hideLabels = hideLabels
                )
            }
        },
        containerColor = appBackground,
        modifier = modifier
    ) { paddingValues ->
        val appliedPadding = PaddingValues(
            top = paddingValues.calculateTopPadding(),
            bottom = if (useClassicTaskbar && !hideBottomBar) paddingValues.calculateBottomPadding() else 0.dp
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(appBackground)
                .padding(appliedPadding)
                .consumeWindowInsets(appliedPadding)
        ) {
            saveableStateHolder.SaveableStateProvider(currentTab) {
                when (currentTab) {
                    Tab.ShortUrl -> ShortUrlScreen()
                    Tab.Security -> SecurityScreen(
                        initialUrl = pendingSecurityUrl,
                        onInitialUrlConsumed = { pendingSecurityUrl = null }
                    )
                    Tab.QrCode -> QrCodeScreen(
                        onNavigateToSecurity = { url ->
                            pendingSecurityUrl = url
                            currentTab = Tab.Security
                        },
                        currentMode = qrMode,
                        onModeChange = { qrMode = it },
                        selectedCustomType = selectedCustomQrType,
                        onSelectedCustomTypeChange = { selectedCustomQrType = it },
                        isExpandedInput = isQrInputExpanded,
                        onExpandedInputChange = { isQrInputExpanded = it },
                        onCustomScrollBarsHiddenChange = { isQrBarsHiddenByScroll = it },
                        useClassicTaskbar = useClassicTaskbar
                    )
                    Tab.Menu -> MenuScreen(
                        navigateToUpdate = navigateToUpdate,
                        triggerUpdate = triggerUpdate,
                        onNavigateToUpdateConsumed = onNavigateToUpdateConsumed
                    )
                }
            }

            if (!useClassicTaskbar) {
                AnimatedVisibility(
                    visible = !hideBottomBar && !(currentTab == Tab.QrCode && isQrBarsHiddenByScroll),
                    enter = slideInVertically(
                        animationSpec = spring(
                            dampingRatio = 0.85f,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        initialOffsetY = { it }
                    ) + fadeIn(),
                    exit = slideOutVertically(
                        animationSpec = spring(
                            dampingRatio = 0.85f,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        targetOffsetY = { it }
                    ) + fadeOut(),
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    FloatingBottomBar(
                        selectedTab = currentTab,
                        onTabSelect = { currentTab = it },
                        reorderableTabs = reorderableTabs,
                        hideLabels = hideLabels,
                        animateIndicator = animateIndicator,
                    )
                }
            }
        }
    }
}
