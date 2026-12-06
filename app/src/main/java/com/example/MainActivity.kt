package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.auth.signOutUser
import com.example.data.model.GameMode
import com.example.data.model.OwnedCar
import com.example.data.model.UserProfile
import com.example.data.repository.GameRepository
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DriveScreen
import com.example.ui.screens.GarageScreen
import com.example.ui.screens.LoadingWorldScreen
import com.example.ui.screens.MainMenuScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.ApexDriveTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RacingOrange
import com.example.ui.viewmodel.GameViewModel
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

const val ROUTE_MENU = "menu"
const val ROUTE_GARAGE = "garage"
const val ROUTE_SETTINGS = "settings"
const val ROUTE_LOADING = "loading/{modeId}"
const val ROUTE_DRIVE = "drive/{modeId}"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ApexDriveTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = ObsidianBg) {
                    AppNavigation(onExitApp = { finish() })
                }
            }
        }
    }
}

@Composable
fun AppNavigation(
    auth: FirebaseAuth = Firebase.auth,
    onExitApp: () -> Unit
) {
    var currentUser by remember { mutableStateOf(auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = auth.currentUser })
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedGameHost(
                currentUserId = uid,
                displayName = user.displayName ?: user.email?.substringBefore('@') ?: "Apex Driver",
                onExitApp = onExitApp
            )
        }
    }
}

@Composable
private fun AuthenticatedGameHost(
    currentUserId: String,
    displayName: String,
    onExitApp: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val vm: GameViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dbId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                GameViewModel(GameRepository(db), currentUserId, displayName)
            }
        }
    )

    val profileState by vm.profileState.collectAsStateWithLifecycle()
    val garageState by vm.garageState.collectAsStateWithLifecycle()
    val missionsState by vm.missionsState.collectAsStateWithLifecycle()
    val statusBanner by vm.statusBanner.collectAsStateWithLifecycle()

    when {
        profileState is UiState.Error -> {
            val msg = (profileState as UiState.Error).message
            ErrorCenter(msg) {
                signOutUser(credentialManager, scope)
            }
        }
        profileState is UiState.Loading || garageState is UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = RacingOrange)
                    Text("Syncing Cloud Garage & Profile...", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        else -> {
            val profile = (profileState as? UiState.Success<UserProfile?>)?.data
            val garage = (garageState as? UiState.Success<List<OwnedCar>>)?.data.orEmpty()
            val missions = (missionsState as? UiState.Success)?.data.orEmpty()

            if (profile == null || garage.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = RacingOrange)
                }
                return
            }

            val activeCar = garage.firstOrNull { it.id == profile.selectedCarId } ?: garage.first()
            val navController = rememberNavController()

            NavHost(navController = navController, startDestination = ROUTE_MENU) {
                composable(ROUTE_MENU) {
                    MainMenuScreen(
                        profile = profile,
                        activeCar = activeCar,
                        ownedCount = garage.size,
                        missions = missions,
                        onStartMode = { mode ->
                            navController.navigate("loading/${mode.id}")
                        },
                        onOpenGarage = { navController.navigate(ROUTE_GARAGE) },
                        onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                        onExitApp = onExitApp
                    )
                }

                composable(ROUTE_GARAGE) {
                    GarageScreen(
                        profile = profile,
                        ownedCars = garage,
                        activeCar = activeCar,
                        statusBanner = statusBanner,
                        onClearBanner = { vm.clearBanner() },
                        onSelectCar = { vm.selectCar(it) },
                        onBuyCar = { vm.buyCar(it, profile) },
                        onSellCar = { vm.sellCar(it, garage, profile) },
                        onCustomizeCar = { car, color, rim, spoiler, kit, trim, tint, neon ->
                            vm.customizeCar(car, color, rim, spoiler, kit, trim, tint, neon)
                        },
                        onUpgradePart = { car, part -> vm.upgradePart(car, part, profile) },
                        onRepairAndRefuel = { car -> vm.repairAndRefuel(car, profile) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(ROUTE_SETTINGS) {
                    SettingsScreen(
                        profile = profile,
                        onSaveSettings = { q, m, mu, sfx, cm, tm, abs, tcs ->
                            vm.saveSettings(q, m, mu, sfx, cm, tm, abs, tcs)
                        },
                        onSignOut = { signOutUser(credentialManager, scope) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(ROUTE_LOADING) { backStackEntry ->
                    val modeId = backStackEntry.arguments?.getString("modeId") ?: GameMode.FREE_ROAM.id
                    val mode = GameMode.entries.firstOrNull { it.id == modeId } ?: GameMode.FREE_ROAM
                    LoadingWorldScreen(
                        mode = mode,
                        carName = activeCar.spec().name,
                        onLoaded = {
                            navController.navigate("drive/${mode.id}") {
                                popUpTo("loading/{modeId}") { inclusive = true }
                            }
                        }
                    )
                }

                composable(ROUTE_DRIVE) { backStackEntry ->
                    val modeId = backStackEntry.arguments?.getString("modeId") ?: GameMode.FREE_ROAM.id
                    val mode = GameMode.entries.firstOrNull { it.id == modeId } ?: GameMode.FREE_ROAM
                    DriveScreen(
                        profile = profile,
                        car = activeCar,
                        mode = mode,
                        onMissionComplete = { elapsed, stars, reward, dmg, fuel, odo ->
                            vm.recordMissionComplete(mode, elapsed, stars, reward, missions, profile, activeCar, dmg, fuel, odo)
                        },
                        onExitToMenu = { dmg, fuel, odo, driftBonus ->
                            vm.saveDriveEnd(activeCar, profile, dmg, fuel, odo, driftBonus)
                            navController.popBackStack(ROUTE_MENU, inclusive = false)
                        },
                        onOpenSettings = { navController.navigate(ROUTE_SETTINGS) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ErrorCenter(message: String, onSignOut: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Unable to sync garage data", style = MaterialTheme.typography.headlineMedium)
            Text(message, style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onSignOut) {
                Text("Sign Out & Retry")
            }
        }
    }
}
