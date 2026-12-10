package com.smaran.kotlipod.bench

import com.smaran.kotlipod.core.AlbumTrackOrder
import com.smaran.kotlipod.core.Song
import com.smaran.kotlipod.core.TitleOrder
import com.smaran.kotlipod.core.fisherYatesShuffled
import com.smaran.kotlipod.core.mergeSortedWith
import java.io.File
import kotlin.random.Random

// Run with ./gradlew :shared:jvmBenchmark.

// Times are medians of repeated runs after initial wait in microseconds
// results are written to shared/build/benchmarks/.

private val SIZES = listOf(100, 1_000, 10_000, 100_000)

@Volatile
private var sink = 0

private class Row(val group: String, val case: String, val size: Int, val medianUs: Double)

fun main() {
    warmUp()
    val rows = sortBenchmarks() + shuffleBenchmarks()
    printTable(rows)
    val distribution = shuffleDistribution()
    printDistribution(distribution)
    writeCsv(rows, distribution)
}

private fun warmUp() {
    val library = generateLibrary(1_000, Random(0))
    val items = List(1_000) { it }
    val random = Random(0)
    repeat(300) {
        sink += mergeSortedWith(library, TitleOrder).size + library.sortedWith(TitleOrder).size
        sink += mergeSortedWith(library, AlbumTrackOrder).size + library.sortedWith(AlbumTrackOrder).size
        sink += fisherYatesShuffled(items, random).size + items.shuffled(random).size
        sink += shuffleBySort(items, random).size
    }
}

private fun sortBenchmarks(): List<Row> = SIZES.flatMap { size ->
    val library = generateLibrary(size, Random(size))
    val byTitle = library.sortedWith(TitleOrder)
    val inputs = listOf(
        "shuffled, by title" to (library to TitleOrder),
        "already sorted, by title" to (byTitle to TitleOrder),
        "shuffled, album tracks" to (library to AlbumTrackOrder),
    )
    inputs.flatMap { (label, input) ->
        val (songs, order) = input
        listOf(
            Row("sort", "mergeSortedWith, $label", size, time { mergeSortedWith(songs, order).size }),
            Row("sort", "sortedWith, $label", size, time { songs.sortedWith(order).size }),
        )
    }
}

private fun shuffleBenchmarks(): List<Row> = SIZES.flatMap { size ->
    val items = List(size) { it }
    val random = Random(1)
    listOf(
        Row("shuffle", "fisherYatesShuffled", size, time { fisherYatesShuffled(items, random).size }),
        Row("shuffle", "stdlib shuffled", size, time { items.shuffled(random).size }),
        Row("shuffle", "shuffle by sort (random keys)", size, time { shuffleBySort(items, random).size }),
    )
}

// Tags every item with a random key and sorts by it: O(n log n), and the usual alternative to Fisher-Yates.
private fun <T> shuffleBySort(items: List<T>, random: Random): List<T> =
    mergeSortedWith(items.map { random.nextDouble() to it }, compareBy { it.first }).map { it.second }

// Swaps each position with any position. O(n) but biased: n^n outcomes cannot split evenly over n! orders.
private fun <T> naiveShuffle(items: List<T>, random: Random): List<T> {
    val result = items.toMutableList()
    for (i in result.indices) {
        val j = random.nextInt(result.size)
        result[i] = result[j].also { result[j] = result[i] }
    }
    return result
}

private class Distribution(val method: String, val counts: Map<List<Int>, Int>, val trials: Int) {
    private val expected get() = trials.toDouble() / 24

    // Pearson's chi-squared over the 24 orders of 4 items; about 23 is fair, above ~41.6 is biased at p < 0.01.
    val chiSquared: Double get() = ORDERS_OF_FOUR.sumOf { order ->
        val observed = counts[order] ?: 0
        (observed - expected) * (observed - expected) / expected
    }
    val minShare: Double get() = ORDERS_OF_FOUR.minOf { counts[it] ?: 0 } / expected
    val maxShare: Double get() = ORDERS_OF_FOUR.maxOf { counts[it] ?: 0 } / expected
}

private val ORDERS_OF_FOUR: List<List<Int>> = permutations(listOf(0, 1, 2, 3))

private fun permutations(items: List<Int>): List<List<Int>> =
    if (items.size <= 1) listOf(items) else items.flatMap { first -> permutations(items - first).map { listOf(first) + it } }

private fun shuffleDistribution(trials: Int = 240_000): List<Distribution> {
    val items = listOf(0, 1, 2, 3)
    val methods = listOf<Pair<String, (Random) -> List<Int>>>(
        "fisherYatesShuffled" to { r -> fisherYatesShuffled(items, r) },
        "shuffle by sort (random keys)" to { r -> shuffleBySort(items, r) },
        "naive swap-with-any" to { r -> naiveShuffle(items, r) },
    )
    return methods.map { (name, shuffle) ->
        val random = Random(42)
        val counts = HashMap<List<Int>, Int>()
        repeat(trials) { counts.merge(shuffle(random), 1, Int::plus) }
        Distribution(name, counts, trials)
    }
}

// Titles, artists and albums are drawn from pools so that ties and shared prefixes occur as in a real library.
private fun generateLibrary(size: Int, random: Random): List<Song> {
    val words = listOf(
        "love", "night", "the", "blue", "heart", "fire", "summer", "rain", "dream", "road",
        "light", "home", "gold", "wild", "river", "city", "echo", "stone", "dance", "moon",
    )
    fun phrase(count: Int) = List(count) { words[random.nextInt(words.size)] }.joinToString(" ")
        .replaceFirstChar { it.uppercase() }
    val artists = List(maxOf(1, size / 12)) { phrase(2) }
    val albums = List(maxOf(1, size / 10)) { artists[random.nextInt(artists.size)] to phrase(2) }
    return List(size) { index ->
        val (artist, album) = albums[random.nextInt(albums.size)]
        Song(
            title = phrase(1 + random.nextInt(3)),
            artist = artist,
            album = album,
            genre = words[random.nextInt(5)],
            durationSeconds = 120 + random.nextInt(300),
            path = "/music/$index.mp3",
            trackNumber = 1 + random.nextInt(14),
            discNumber = if (random.nextInt(10) == 0) 2 else 1,
        )
    }
}

// Repeats until a run is long enough to time reliably, warms up, then takes the median of several runs.
private fun time(work: () -> Int): Double {
    var repetitions = 1
    while (measureNs(repetitions, work) < 5_000_000L) repetitions *= 2
    repeat(5) { measureNs(repetitions, work) }
    val samples = List(11) { measureNs(repetitions, work).toDouble() / repetitions / 1000.0 }
    return samples.sorted()[samples.size / 2]
}

private fun measureNs(repetitions: Int, work: () -> Int): Long {
    val start = System.nanoTime()
    var total = 0
    repeat(repetitions) { total += work() }
    sink += total
    return System.nanoTime() - start
}

private fun printTable(rows: List<Row>) {
    println("%-42s %9s %14s".format("case", "n", "median µs"))
    for (group in rows.groupBy { it.group }) {
        println("\n[${group.key}]")
        group.value.forEach { println("%-42s %9d %14.1f".format(it.case, it.size, it.medianUs)) }
    }
}

private fun printDistribution(results: List<Distribution>) {
    println("\n[shuffle fairness, 4 items, ${results.first().trials} trials]")
    println("%-32s %12s %10s %10s".format("method", "chi-squared", "min/exp", "max/exp"))
    results.forEach { println("%-32s %12.1f %10.3f %10.3f".format(it.method, it.chiSquared, it.minShare, it.maxShare)) }
}

private fun writeCsv(rows: List<Row>, distribution: List<Distribution>) {
    val directory = File("build/benchmarks").apply { mkdirs() }
    File(directory, "timings.csv").writeText(
        "group,case,n,median_us\n" + rows.joinToString("\n") { "${it.group},\"${it.case}\",${it.size},${it.medianUs}" } + "\n",
    )
    File(directory, "shuffle-fairness.csv").writeText(
        "method,chi_squared,min_over_expected,max_over_expected\n" +
            distribution.joinToString("\n") { "\"${it.method}\",${it.chiSquared},${it.minShare},${it.maxShare}" } + "\n",
    )
    println("\nWrote ${directory.absolutePath}/timings.csv and shuffle-fairness.csv")
}
