package io.github.donoldak.weathercompare.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(state: SettingsState, onSave: (url: String, token: String, force: Boolean) -> Unit) {
    var url by rememberSaveable { mutableStateOf(state.config.baseUrl) }
    // Токен намеренно не попадает в сохраняемое состояние экрана.
    var token by remember { mutableStateOf(state.config.token) }
    var visible by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Укажите адрес сервера Weather Compare и токен доступа к нему.")
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Адрес сервера") },
            placeholder = { Text("http://адрес-vps:8000") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
        )
        OutlinedTextField(
            value = token,
            onValueChange = { token = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Токен (JWT)") },
            singleLine = true,
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            trailingIcon = { TextButton({ visible = !visible }) { Text(if (visible) "Скрыть" else "Показать") } },
        )
        Secondary("Как получить токен, написано в README приложения. Токен хранится только на этом телефоне.")
        if (state.error != null) Notice(state.error)
        Button(
            onClick = { onSave(url, token, false) },
            enabled = !state.checking,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (state.checking) "Проверяю подключение" else "Проверить и сохранить") }
        if (state.error != null && !state.checking) {
            TextButton({ onSave(url, token, true) }, Modifier.fillMaxWidth()) { Text("Сохранить без проверки") }
        }
    }
}
