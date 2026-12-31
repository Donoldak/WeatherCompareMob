package io.github.donoldak.weathercompare

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import io.github.donoldak.weathercompare.ui.App
import io.github.donoldak.weathercompare.ui.AppTheme
import io.github.donoldak.weathercompare.ui.MainViewModel

class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppTheme { App(model) } }
    }
}
