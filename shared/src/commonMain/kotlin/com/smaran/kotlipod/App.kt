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
import com.smaran.kotlipod.core.NowPlayingScreen
import com.smaran.kotlipod.core.PlatformServices
import com.smaran.kotlipod.core.Pod
import com.smaran.kotlipod.core.Screen
import com.smaran.kotlipod.core.StopwatchScreen
import com.smaran.kotlipod.ui.PodView
import kotlinx.coroutines.delay

@Composable
@Preview
fun App(services: PlatformServices = PlatformServices.Unavailable) {
    val pod = remember(services) { Pod(services) }
    var screen by remember(pod) { mutableStateOf(pod.screen) }
    remember(pod) { pod.onChanged = { screen = pod.screen } }

    // Time-driven screens change without any input, so they are polled.
    val interval = refreshIntervalMs(screen)
    LaunchedEffect(pod, interval) {
        while (interval != null) {
            delay(interval)
            screen = pod.screen
        }
    }

    PodView(screen = screen, onInput = { input -> pod.handle(input) })
}

private fun refreshIntervalMs(screen: Screen): Long? = when {
    screen is StopwatchScreen && screen.running -> 50L
    screen is BrickScreen && screen.state == BrickState.Playing -> 16L
    screen is NowPlayingScreen || screen is ClockScreen -> 250L
    else -> null
}
