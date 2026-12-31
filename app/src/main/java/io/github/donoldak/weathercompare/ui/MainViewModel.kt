package io.github.donoldak.weathercompare.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.donoldak.weathercompare.data.CachedFeed
import io.github.donoldak.weathercompare.data.ServerConfig
import io.github.donoldak.weathercompare.data.SettingsStore
import io.github.donoldak.weathercompare.data.WeatherApi
import io.github.donoldak.weathercompare.data.WeatherException
import io.github.donoldak.weathercompare.data.WeatherRepository
import io.github.donoldak.weathercompare.domain.Metric
import io.github.donoldak.weathercompare.domain.Slot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant

data class NowState(val loading: Boolean = false, val feed: CachedFeed? = null, val error: String? = null)

data class AccuracyState(
    val days: Int = 7,
    val lead: Int = 24,
    val metric: Metric = Metric.TEMPERATURE,
    val loading: Boolean = false,
    val progress: Float = 0f,
    val slots: List<Slot>? = null,
    val error: String? = null,
)

data class SettingsState(val config: ServerConfig, val checking: Boolean = false, val error: String? = null)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val settings = SettingsStore(app)
    private val repository = WeatherRepository(WeatherApi { settings.config }, File(app.filesDir, "weather"))

    private val _now = MutableStateFlow(NowState())
    val now = _now.asStateFlow()
    private val _accuracy = MutableStateFlow(AccuracyState())
    val accuracy = _accuracy.asStateFlow()
    private val _settings = MutableStateFlow(SettingsState(settings.config))
    val settingsState = _settings.asStateFlow()

    private var nowJob: Job? = null
    private var historyJob: Job? = null

    /** Вызывается при каждом возврате в приложение. */
    fun onResume() {
        if (!settings.config.isComplete) return
        val fetchedAt = _now.value.feed?.fetchedAt ?: 0
        if (Instant.now().epochSecond - fetchedAt > REFRESH_SECONDS) refreshNow()
    }

    fun refreshNow() {
        if (nowJob?.isActive == true) return
        nowJob = viewModelScope.launch {
            _now.update { it.copy(loading = true, error = null) }
            if (_now.value.feed == null) {
                val cached = repository.cachedFeed()
                _now.update { it.copy(feed = cached) }
            }
            val error = attempt { val feed = repository.loadFeed(); _now.update { it.copy(feed = feed) } }
            _now.update { it.copy(loading = false, error = error) }
        }
    }

    fun openAccuracy() {
        if (_accuracy.value.slots == null && historyJob?.isActive != true) loadHistory()
    }

    fun setDays(days: Int) {
        if (days == _accuracy.value.days) return
        _accuracy.update { it.copy(days = days) }
        loadHistory()
    }

    fun setLead(lead: Int) = _accuracy.update { it.copy(lead = lead) }
    fun setMetric(metric: Metric) = _accuracy.update { it.copy(metric = metric) }

    fun loadHistory() {
        if (!settings.config.isComplete) return
        historyJob?.cancel()
        val days = _accuracy.value.days
        historyJob = viewModelScope.launch {
            // Данные за другой период не показываем под новым заголовком.
            _accuracy.update { it.copy(loading = true, progress = 0f, error = null, slots = null) }
            val error = attempt {
                val job = coroutineContext[Job]
                val slots = repository.loadHistory(days) { part ->
                    if (job?.isActive != false) _accuracy.update { it.copy(progress = part) }
                }
                _accuracy.update { it.copy(slots = slots) }
            }
            _accuracy.update { it.copy(loading = false, error = error) }
        }
    }

    /** Проверяет подключение; при успехе (или [force]) сохраняет и вызывает [onSaved]. */
    fun saveSettings(url: String, token: String, force: Boolean, onSaved: () -> Unit) {
        val config = ServerConfig.of(url, token)
        if (config == null || !config.isComplete) {
            _settings.update { it.copy(error = if (config == null) "Проверьте адрес сервера." else "Укажите токен доступа.") }
            return
        }
        viewModelScope.launch {
            if (!force) {
                _settings.update { it.copy(checking = true, error = null) }
                val error = attempt {
                    withContext(Dispatchers.IO) {
                        val moment = Instant.now()
                        WeatherApi { config }.fetch(moment, moment.plusSeconds(60))
                    }
                }
                _settings.update { it.copy(checking = false, error = error) }
                if (error != null) return@launch
            }
            nowJob?.cancelAndJoin()
            historyJob?.cancelAndJoin()
            if (config.baseUrl != settings.config.baseUrl) repository.clear()
            settings.save(config)
            _settings.value = SettingsState(config)
            _now.value = NowState()
            _accuracy.update { AccuracyState(it.days, it.lead, it.metric) }
            refreshNow()
            onSaved()
        }
    }

    /** Возвращает текст ошибки или null при успехе. */
    private suspend fun attempt(block: suspend () -> Unit): String? = try {
        block()
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: WeatherException) {
        e.message
    } catch (e: java.io.IOException) {
        "Не удалось сохранить данные на телефоне."
    }

    private companion object {
        const val REFRESH_SECONDS = 10 * 60L
    }
}
