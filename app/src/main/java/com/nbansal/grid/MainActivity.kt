package com.nbansal.grid

import android.os.Bundle
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.nbansal.grid.sheet.SheetViewModel
import com.nbansal.grid.ui.EditCardScreen
import com.nbansal.grid.ui.HomeScreen
import com.nbansal.grid.ui.PrintScreen
import com.nbansal.grid.ui.SheetScreen
import com.nbansal.grid.ui.rememberPhotoPicker
import com.nbansal.grid.ui.theme.GridTheme
import com.nbansal.grid.update.UpdateSheet
import com.nbansal.grid.update.UpdateState
import com.nbansal.grid.update.UpdateViewModel

class MainActivity : ComponentActivity() {
    private val updateVm: UpdateViewModel by viewModels()
    private val sheetVm: SheetViewModel by viewModels()

    override fun onStop() {
        super.onStop()
        sheetVm.flush()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) updateVm.check(silent = true)
        setContent {
            GridTheme {
                val state by updateVm.state.collectAsStateWithLifecycle()
                val snackbar = remember { SnackbarHostState() }
                LaunchedEffect(Unit) {
                    updateVm.messages.collect { snackbar.showSnackbar(it) }
                }
                Scaffold(
                    containerColor = Color.Transparent,
                    // Each screen handles its own insets.
                    contentWindowInsets = WindowInsets(0),
                    snackbarHost = { SnackbarHost(snackbar, Modifier.navigationBarsPadding()) },
                ) {
                    val nav = rememberNavController()
                    // Outlives the editor, so its message survives closing it.
                    val appScope = rememberCoroutineScope()
                    NavHost(nav, startDestination = "home", modifier = Modifier.padding(it)) {
                        composable("home") {
                            val scope = rememberCoroutineScope()
                            val pick = rememberPhotoPicker { uris ->
                                sheetVm.startNewSheet(uris)
                                nav.navigate("sheet")
                            }
                            HomeScreen(
                                vm = sheetVm,
                                onOpenDraft = { id -> scope.launch { if (sheetVm.openDraft(id)) nav.navigate("sheet") } },
                                checking = state is UpdateState.Checking,
                                onNewSheet = pick,
                                onCheckForUpdates = { updateVm.check(silent = false) },
                            )
                        }
                        composable("sheet") {
                            SheetScreen(
                                vm = sheetVm,
                                onBack = { nav.popBackStack() },
                                onEdit = { nav.navigate("edit/$it") },
                                onPrint = { nav.navigate("print") { launchSingleTop = true } },
                            )
                        }
                        composable("print") { PrintScreen(sheetVm, onBack = { nav.popBackStack() }) }
                        composable(
                            "edit/{index}",
                            arguments = listOf(navArgument("index") { type = NavType.IntType }),
                            enterTransition = { fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.9f) },
                            popExitTransition = { fadeOut(tween(180)) + scaleOut(tween(180), targetScale = 0.9f) },
                        ) {
                            EditCardScreen(
                                sheetVm,
                                it.arguments?.getInt("index") ?: 0,
                                onLastRemoved = {
                                    appScope.launch {
                                        val result = snackbar.showSnackbar("Card removed", "Undo", duration = SnackbarDuration.Short)
                                        if (result == SnackbarResult.ActionPerformed) sheetVm.undo()
                                    }
                                },
                            ) { nav.popBackStack() }
                        }
                    }
                }
                UpdateSheet(
                    state = state,
                    onInstall = updateVm::downloadAndInstall,
                    onRetryInstall = updateVm::install,
                    onDismiss = updateVm::dismiss,
                )
            }
        }
    }
}
