package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.AuthScreen
import com.example.auth.signOut
import com.example.data.GarageDataSource
import com.example.data.GarageRepository
import com.example.data.LocalGuestDataSource
import com.example.data.SettingsPreferences
import com.example.model.GameMode
import com.example.ui.screens.Lobby3DScreen
import com.example.ui.screens.RaceScreen
import com.example.ui.theme.ApexDriveTheme
import com.example.ui.viewmodel.ApexViewModel
import com.example.ui.viewmodel.GarageSnapshot
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ApexDriveTheme {
                ApexDriveRoot()
            }
        }
    }
}

@Composable
fun ApexDriveRoot(auth: FirebaseAuth = Firebase.auth) {
    var currentUser by remember { mutableStateOf(auth.currentUser) }
    var isGuestMode by remember { mutableStateOf(false) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
            if (firebaseAuth.currentUser != null) {
                isGuestMode = false
            }
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    when {
        user != null -> {
            key(user.uid) {
                AuthenticatedApexApp(
                    currentUserId = user.uid,
                    displayName = user.displayName,
                    isGuest = false,
                    onExitGuestToSignIn = {}
                )
            }
        }
        isGuestMode -> {
            key("guest_local") {
                AuthenticatedApexApp(
                    currentUserId = "guest_local",
                    displayName = "Guest Racer",
                    isGuest = true,
                    onExitGuestToSignIn = { isGuestMode = false }
                )
            }
        }
        else -> {
            AuthScreen(
                onAuthSuccess = {
                    isGuestMode = false
                    currentUser = auth.currentUser
                },
                onContinueAsGuest = {
                    isGuestMode = true
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedApexApp(
    currentUserId: String,
    displayName: String?,
    isGuest: Boolean,
    onExitGuestToSignIn: () -> Unit
) {
    val viewModel: ApexViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val dataSource: GarageDataSource = if (isGuest) {
                    LocalGuestDataSource(app.applicationContext)
                } else {
                    val databaseId = app.getString(R.string.firestore_database_id)
                    val db = FirebaseFirestore.getInstance(databaseId)
                    GarageRepository(db)
                }
                ApexViewModel(
                    repository = dataSource,
                    settingsPrefs = SettingsPreferences(app.applicationContext),
                    currentUserId = currentUserId,
                    displayName = displayName
                )
            }
        }
    )

    val garageState by viewModel.garageState.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    var activeRaceMode by remember { mutableStateOf<GameMode?>(null) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    when (val state = garageState) {
        is UiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "LOADING PIT GARAGE...",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.error, MaterialTheme.shapes.large)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("TELEMETRY SYNC ERROR", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.error)
                        Text(state.message, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        is UiState.Success<GarageSnapshot> -> {
            val snapshot = state.data
            val activeMode = activeRaceMode
            if (activeMode != null) {
                val activeVehId = snapshot.profile.selectedVehicleId
                RaceScreen(
                    mode = activeMode,
                    vehicleId = activeVehId,
                    garageVehicle = snapshot.ownedVehicles[activeVehId],
                    settings = settings,
                    onToggleLighting = { viewModel.updateLightingMode(it) },
                    onToggleCameraView = { viewModel.updateCameraViewMode(it) },
                    onToggleSteeringMode = { viewModel.updateSteeringMode(it) },
                    onSessionCompleted = { record, isWin, distanceKm ->
                        viewModel.submitRaceResult(record, isWin, distanceKm)
                        activeRaceMode = null
                    },
                    onExitWithoutSave = {
                        activeRaceMode = null
                    }
                )
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                    Lobby3DScreen(
                        snapshot = snapshot,
                        settings = settings,
                        isGuest = isGuest,
                        onAccountAction = {
                            if (isGuest) {
                                onExitGuestToSignIn()
                            } else {
                                signOut(credentialManager, scope)
                            }
                        },
                        onSelectVehicle = { viewModel.selectVehicle(it) },
                        onPurchaseVehicle = { viewModel.purchaseVehicle(it) },
                        onUpgradeVehicle = { id, type, lvl -> viewModel.upgradeVehicle(id, type, lvl) },
                        onCustomizeVehicle = { id, p, r, a, g -> viewModel.customizeVehicle(id, p, r, a, g) },
                        onLightingChange = { viewModel.updateLightingMode(it) },
                        onSteeringModeChange = { viewModel.updateSteeringMode(it) },
                        onSensitivityChange = { viewModel.updateSensitivity(it) },
                        onTractionAssistChange = { viewModel.updateTractionAssist(it) },
                        onCameraZoomChange = { viewModel.updateCameraZoom(it) },
                        onHapticsChange = { viewModel.updateHapticsEnabled(it) },
                        onLaunchMode = { activeRaceMode = it }
                    )

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(bottom = 12.dp)
                    )
                }
            }
        }
    }
}
