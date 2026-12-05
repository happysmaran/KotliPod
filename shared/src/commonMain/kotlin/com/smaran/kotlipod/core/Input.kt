package com.smaran.kotlipod.core

// The only vocabulary the pod accepts, whether it comes from the wheel or the keyboard.

sealed interface Input {
    // Positive moves down the list (clockwise).
    data class Scroll(val detents: Int) : Input
    data object Select : Input
    data object Back : Input
    data object PlayPause : Input
    data object Next : Input
    data object Previous : Input

    // The full contents of the text field, which only a note being edited accepts.
    data class Replace(val text: String) : Input
}