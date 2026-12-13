package com.smaran.kotlipod

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.tooling.preview.Preview
import com.smaran.kotlipod.core.BrickScreen
import com.smaran.kotlipod.core.BrickState
import com.smaran.kotlipod.core.ClockScreen
import com.smaran.kotlipod.core.Display
import com.smaran.kotlipod.core.NowPlayingScreen
import com.smaran.kotlipod.core.PlatformServices
import com.smaran.kotlipod.core.Pod
import com.smaran.kotlipod.core.Screen
import com.smaran.kotlipod.core.StopwatchScreen
import com.smaran.kotlipod.ui.PodView
import kotlinx.coroutines.delay

private class UiState(val screen: Screen, val depth: Int, val display: Display)

@Composable
@Preview
fun App(services: PlatformServices = PlatformServices.Unavailable) {
    val pod = remember(services) { Pod(services) }
    var state by remember(pod) { mutableStateOf(pod.snapshot()) }
    remember(pod) { pod.onChanged = { state = pod.snapshot() } }

    // Time-driven screens and the backlight timer change without any input, so they are polled.
    val interval = refreshIntervalMs(state.screen, state.display)
    LaunchedEffect(pod, interval) {
        while (interval != null) {
            delay(interval)
            state = pod.snapshot()
        }
    }

    PodView(
        screen = state.screen,
        depth = state.depth,
        display = state.display,
        onInput = { input -> pod.handle(input) },
    )
}

private fun Pod.snapshot() = UiState(screen, depth, display)

private fun refreshIntervalMs(screen: Screen, display: Display): Long? {
    val forScreen = when {
        screen is StopwatchScreen && screen.running -> 50L
        screen is BrickScreen && screen.state == BrickState.Playing -> 16L
        screen is NowPlayingScreen || screen is ClockScreen -> 250L
        else -> null
    }
    val forBacklight = 250L.takeIf { display.timed }
    return listOfNotNull(forScreen, forBacklight).minOrNull()
}
