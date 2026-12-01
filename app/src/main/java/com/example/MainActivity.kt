package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.studio.DreamsStudioScreen
import com.example.ui.studio.DreamsStudioViewModel
import com.example.ui.theme.DreamMotionTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            val viewModel: DreamsStudioViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            DreamMotionTheme(lightInterface = uiState.prefs.lightInterface) {
                DreamsStudioScreen(viewModel = viewModel)
            }
        }
    }
}
