package io.github.donoldak.weathercompare.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.donoldak.weathercompare.R
import java.time.Instant
import java.time.ZoneId

enum class Tab(val title: String, @DrawableRes val icon: Int) {
    NOW("Сейчас", R.drawable.ic_tab_now),
    ACCURACY("Точность", R.drawable.ic_tab_accuracy),
}

@Composable
fun App(model: MainViewModel) {
    val now by model.now.collectAsStateWithLifecycle()
    val accuracy by model.accuracy.collectAsStateWithLifecycle()
    val settings by model.settingsState.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.NOW) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var clock by remember { mutableLongStateOf(Instant.now().epochSecond) }
    val configured = settings.config.isComplete
    val zone = ZoneId.systemDefault()

    LifecycleResumeEffect(Unit) {
        clock = Instant.now().epochSecond
        model.onResume()
        onPauseOrDispose { }
    }
    LaunchedEffect(now.feed) { clock = Instant.now().epochSecond }
    LaunchedEffect(tab, configured, settings.config) { if (tab == Tab.ACCURACY && configured) model.openAccuracy() }
    BackHandler(settingsOpen && configured) { settingsOpen = false }

    if (settingsOpen || !configured) {
        Shell("Подключение", onBack = if (configured) ({ settingsOpen = false }) else null) {
            SettingsScreen(settings) { url, token, force ->
                model.saveSettings(url, token, force) { settingsOpen = false }
            }
        }
    } else {
        Shell(
            title = if (tab == Tab.NOW) "Погода сейчас" else "Точность прогноза",
            tab = tab,
            onTab = { tab = it },
            onSettings = { settingsOpen = true },
        ) {
            when (tab) {
                Tab.NOW -> NowScreen(now, clock, zone, model::refreshNow)
                Tab.ACCURACY -> AccuracyScreen(
                    accuracy, clock, zone, model::setDays, model::setLead, model::setMetric, model::loadHistory,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Shell(
    title: String,
    tab: Tab? = null,
    onTab: (Tab) -> Unit = {},
    onSettings: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    if (onBack != null) IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") }
                },
                actions = {
                    if (onSettings != null) IconButton(onSettings) { Icon(Icons.Filled.Settings, "Настройки подключения") }
                },
            )
        },
        bottomBar = {
            if (tab != null) {
                NavigationBar {
                    for (item in Tab.entries) {
                        NavigationBarItem(
                            selected = item == tab,
                            onClick = { onTab(item) },
                            icon = { Icon(painterResource(item.icon), null) },
                            label = { Text(item.title) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).consumeWindowInsets(padding).imePadding()) { content() }
    }
}
