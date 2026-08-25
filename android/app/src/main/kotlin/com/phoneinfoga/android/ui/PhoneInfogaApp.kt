package com.phoneinfoga.android.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.phoneinfoga.android.core.PhoneInfogaEngine
import com.phoneinfoga.android.data.SettingsRepository
import com.phoneinfoga.android.ui.about.AboutScreen
import com.phoneinfoga.android.ui.scan.ScanScreen
import com.phoneinfoga.android.ui.scan.ScanViewModel
import com.phoneinfoga.android.ui.settings.SettingsScreen
import com.phoneinfoga.android.ui.settings.SettingsViewModel

private object Routes {
    const val SCAN = "scan"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
}

@Composable
fun PhoneInfogaApp(
    engine: PhoneInfogaEngine,
    settings: SettingsRepository,
    initialNumber: String?,
    onOpenLink: (String) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
) {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = Routes.SCAN) {
        composable(Routes.SCAN) {
            val viewModel: ScanViewModel = viewModel(
                factory = ScanViewModel.factory(engine, settings),
            )
            // Prefill from a shared intent the first time the screen appears.
            LaunchedEffect(initialNumber) {
                if (!initialNumber.isNullOrBlank()) {
                    viewModel.onInputChanged(initialNumber)
                }
            }

            ScanScreen(
                viewModel = viewModel,
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenLink = onOpenLink,
                onCopy = onCopy,
                onShare = onShare,
            )
        }

        composable(Routes.SETTINGS) {
            val viewModel: SettingsViewModel = viewModel(
                factory = SettingsViewModel.factory(settings, engine),
            )
            SettingsScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onOpenAbout = { navController.navigate(Routes.ABOUT) },
            )
        }

        composable(Routes.ABOUT) {
            AboutScreen(
                engineVersion = engine.version(),
                onBack = { navController.popBackStack() },
            )
        }
    }
}
