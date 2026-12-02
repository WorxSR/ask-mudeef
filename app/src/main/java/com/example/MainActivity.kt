package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.MudeefDatabase
import com.example.data.repository.GeminiSmartChatRepository
import com.example.data.repository.MudeefRepository
import com.example.ui.MudeefApp
import com.example.ui.MudeefViewModel
import com.example.ui.theme.MudeefTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class MainActivity : ComponentActivity() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val database = MudeefDatabase.getInstance(applicationContext)
        val repository = MudeefRepository(
            dao = database.mudeefDao(),
            scope = appScope,
        )
        val aiRepository = GeminiSmartChatRepository()

        setContent {
            MudeefTheme {
                val mudeefViewModel: MudeefViewModel = viewModel(
                    factory = MudeefViewModel.factory(repository, aiRepository),
                )
                MudeefApp(viewModel = mudeefViewModel)
            }
        }
    }
}
