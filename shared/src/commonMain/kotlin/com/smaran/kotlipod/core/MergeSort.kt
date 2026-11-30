package com.smaran.kotlipod.core

// Returns a sorted copy. Stable, O(n log n) comparisons, O(n) extra space.
fun <T> mergeSortedWith(items: List<T>, comparator: Comparator<in T>): List<T> {
    val result = items.toMutableList()
    mergeSort(result, items.toMutableList(), 0, result.size, comparator)
    return result
}

// Sorts [from, to) of target. Both lists must hold the same elements in that range on entry.
private fun <T> mergeSort(
    target: MutableList<T>,
    source: MutableList<T>,
    from: Int,
    to: Int,
    comparator: Comparator<in T>,
) {
    if (to - from < 2) return
    val middle = from + (to - from) / 2
    mergeSort(source, target, from, middle, comparator)
    mergeSort(source, target, middle, to, comparator)

    var left = from
    var right = middle
    for (out in from until to) {
        // Ties go to the left run, which keeps the sort stable.
        val takeLeft = right >= to || (left < middle && comparator.compare(source[left], source[right]) <= 0)
        target[out] = if (takeLeft) source[left++] else source[right++]
    }
}
