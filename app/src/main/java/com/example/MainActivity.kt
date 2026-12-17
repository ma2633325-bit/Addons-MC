package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ai.configureAppCheck
import com.example.data.installer.BedrockPackageEngine
import com.example.data.installer.MinecraftInstallerLauncher
import com.example.data.local.BedrockDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.CommunityAddonRepository
import com.example.data.repository.AddonRepository
import com.example.ui.BedrockHubApp
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.authStateFlow
import com.example.ui.theme.BedrockHubTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.BedrockAiViewModel
import com.example.ui.viewmodel.BedrockViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure Firebase App Check with launch intent before any UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            BedrockRootNavigation()
        }
    }
}

@Composable
private fun BedrockRootNavigation() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        BedrockHubTheme(themeMode = ThemeMode.DARK) {
            AuthScreen(onAuthSuccess = {})
        }
    } else {
        key(user.uid) {
            AuthenticatedBedrockSession(user = user)
        }
    }
}

@Composable
private fun AuthenticatedBedrockSession(user: FirebaseUser) {
    val uid = user.uid
    val displayName = user.displayName?.takeIf { it.isNotBlank() }
        ?: user.email?.substringBefore('@')?.takeIf { it.isNotBlank() }
        ?: "Jugador Bedrock"
    val email = user.email

    val viewModel: BedrockViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val firestore = FirebaseFirestore.getInstance(databaseId)

                val db = BedrockDatabase.getInstance(app)
                val engine = BedrockPackageEngine(app)
                val launcher = MinecraftInstallerLauncher(app)
                val prefs = UserPreferencesRepository(app)

                val localRepository = AddonRepository(db.addonDao(), engine, launcher, prefs)
                val communityRepository = CommunityAddonRepository(firestore)

                BedrockViewModel(
                    repository = localRepository,
                    communityRepository = communityRepository,
                    currentUserId = uid,
                    currentUserDisplayName = displayName,
                    currentUserEmail = email
                )
            }
        }
    )

    val aiViewModel: BedrockAiViewModel = viewModel(
        key = "ai_$uid",
        factory = viewModelFactory {
            initializer { BedrockAiViewModel() }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDeviceStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    BedrockHubTheme(themeMode = uiState.preferences.themeMode) {
        BedrockHubApp(viewModel = viewModel, aiViewModel = aiViewModel)
    }
}
