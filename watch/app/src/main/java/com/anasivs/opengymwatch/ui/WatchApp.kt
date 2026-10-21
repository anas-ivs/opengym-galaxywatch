package com.anasivs.opengymwatch.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.anasivs.opengymwatch.AppViewModel
import com.anasivs.opengymwatch.UiState

private const val ROUTE_HOME = "home"
private const val ROUTE_PAIR = "pair"

@Composable
fun WatchApp(vm: AppViewModel = viewModel()) {
    OpenGymTheme {
        val navController = rememberSwipeDismissableNavController()
        val state by vm.state.collectAsStateWithLifecycle()

        SwipeDismissableNavHost(navController = navController, startDestination = ROUTE_HOME) {
            composable(ROUTE_HOME) {
                when (val s = state) {
                    UiState.Loading -> LoadingScreen()
                    is UiState.Unpaired -> PairScreen(state = s, initialServer = s.lastServer, onPair = vm::pair)
                    is UiState.Paired -> TodayScreen(
                        state = s,
                        onRefresh = { vm.refresh(force = true) },
                        onServer = { navController.navigate(ROUTE_PAIR) },
                        onUnpair = vm::unpair
                    )
                }
            }
            composable(ROUTE_PAIR) {
                // Re-pairing from a paired watch: once the new pairing is through, back to Today.
                var sawUnpaired by remember { mutableStateOf(false) }
                val s = state
                LaunchedEffect(s) {
                    if (s is UiState.Unpaired) sawUnpaired = true
                    else if (s is UiState.Paired && sawUnpaired) navController.popBackStack(ROUTE_HOME, inclusive = false)
                }
                PairScreen(
                    state = s as? UiState.Unpaired,
                    initialServer = (s as? UiState.Paired)?.server ?: (s as? UiState.Unpaired)?.lastServer,
                    onPair = vm::pair
                )
            }
        }
    }
}

@Composable
private fun LoadingScreen() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}
