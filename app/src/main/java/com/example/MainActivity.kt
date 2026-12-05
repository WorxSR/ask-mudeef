package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.example.data.local.AuthSessionStore
import com.example.data.local.MudeefDatabase
import com.example.data.repository.AuthRepository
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
    private lateinit var mudeefViewModel: MudeefViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                Color.TRANSPARENT,
                Color.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.light(
                Color.TRANSPARENT,
                Color.TRANSPARENT,
            ),
        )

        val database = MudeefDatabase.getInstance(applicationContext)
        val repository = MudeefRepository(
            dao = database.mudeefDao(),
            scope = appScope,
        )
        val aiRepository = GeminiSmartChatRepository()
        val authRepository = AuthRepository(
            store = AuthSessionStore(applicationContext),
            scope = appScope,
        )

        mudeefViewModel = ViewModelProvider(
            this,
            MudeefViewModel.factory(repository, aiRepository, authRepository, applicationContext),
        )[MudeefViewModel::class.java]

        intent?.dataString?.let { mudeefViewModel.handleOAuthCallback(it) }

        setContent {
            MudeefTheme(darkTheme = false) {
                MudeefApp(viewModel = mudeefViewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.dataString?.let { mudeefViewModel.handleOAuthCallback(it) }
    }
}
