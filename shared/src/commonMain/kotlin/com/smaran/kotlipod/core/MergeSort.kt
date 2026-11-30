package com.smaran.kotlipod.core

// Top-down merge sort comparisons in every case and stable, so songs that compare
// equal keep the order they arrived in. One scratch buffer is shared by all the merges.
fun <T> mergeSortedWith(items: List<T>, comparator: Comparator<in T>): List<T> {
    val result = items.toMutableList()
    mergeSort(result, items.toMutableList(), 0, result.size, comparator)
    return result
}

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
        val takeLeft = right >= to || (left < middle && comparator.compare(source[left], source[right]) <= 0)
        target[out] = if (takeLeft) source[left++] else source[right++]
    }
}
