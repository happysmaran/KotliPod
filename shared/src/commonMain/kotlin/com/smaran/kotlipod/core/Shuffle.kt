package com.smaran.kotlipod.core

import kotlin.random.Random

// Returns a shuffled copy in O(n); every ordering is equally likely.
fun <T> fisherYatesShuffled(items: List<T>, random: Random = Random.Default): List<T> {
    val result = items.toMutableList()
    for (last in result.lastIndex downTo 1) {
        val pick = random.nextInt(last + 1)
        val held = result[last]
        result[last] = result[pick]
        result[pick] = held
    }
    return result
}
