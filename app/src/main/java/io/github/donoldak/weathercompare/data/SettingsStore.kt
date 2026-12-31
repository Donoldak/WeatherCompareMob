package io.github.donoldak.weathercompare.data

import android.content.Context

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("server", Context.MODE_PRIVATE)

    @Volatile
    var config: ServerConfig = ServerConfig(
        prefs.getString("url", "").orEmpty(),
        prefs.getString("token", "").orEmpty(),
    )
        private set

    fun save(value: ServerConfig) {
        prefs.edit().putString("url", value.baseUrl).putString("token", value.token).apply()
        config = value
    }
}
