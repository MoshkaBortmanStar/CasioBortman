package com.example.casiobortman

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.example.casiobortman.ui.CasioBortmanScreen
import com.example.casiobortman.ui.CasioViewModel
import com.example.casiobortman.ui.theme.CasioBortmanTheme

class MainActivity : ComponentActivity() {
    private val viewModel: CasioViewModel by lazy {
        ViewModelProvider(this)[CasioViewModel::class.java]
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            CasioBortmanTheme {
                CasioBortmanScreen(viewModel = viewModel)
            }
        }
    }
}
