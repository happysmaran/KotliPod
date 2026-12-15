# Test and benchmark results

Run on 2026-12-15 with a clean rebuild (`--rerun-tasks`). One run each: benchmark figures carry run-to-run noise of roughly ±10–20%.

## System

| | |
|---|---|
| Machine | Apple A18 Pro, 6 cores, 8 GB |
| OS | macOS 27.2.1 |
| JVM | OpenJDK Temurin 27.0.1 (benchmarks run with `-Xms1g -Xmx1g`) |
| Build | Gradle, Kotlin 2.4.21 |

## Unit tests

`./gradlew :shared:jvmTest --rerun-tasks`

| Class | Tests | Failed | Skipped |
|---|---:|---:|---:|
| BrickGameTest | 7 | 0 | 0 |
| ExtrasTest | 13 | 0 | 0 |
| FolderScannerTest | 11 | 0 | 0 |
| JavaSoundAudioPlayerTest | 9 | 0 | 0 |
| LibraryRulesTest | 6 | 0 | 0 |
| MergeSortTest | 3 | 0 | 0 |
| NavigatorTest | 10 | 0 | 0 |
| PcmDecoderTest | 4 | 0 | 0 |
| PlayQueueTest | 7 | 0 | 0 |
| PodTest | 19 | 0 | 0 |
| RenderTest | 5 | 0 | 0 |
| SettingsTest | 12 | 0 | 0 |
| VCardTest | 3 | 0 | 0 |
| WheelGestureTest | 5 | 0 | 0 |
| WheelTrackerTest | 9 | 0 | 0 |
| **Total** | **123** | **0** | **0** |

`RenderTest` draws the real interface offscreen and checks pixels (backlight, contrast, slide transition, marquee) and renders every screen to `shared/build/render-check/`. Android tests were not run: no Android SDK is installed here. Android and iOS code is not covered by these tests.

## Benchmarks

`./gradlew :shared:jvmBenchmark --rerun-tasks`

### Method

- **Data:** song records generated from fixed seeds, with titles, artists and albums drawn from small word pools so that ties and shared prefixes occur as in a real library. Sizes are 100, 1,000, 10,000 and 100,000 songs.
- **Timing:** every case is warmed up, then timed in batches long enough to measure reliably; the table reports the median of 11 batches, in microseconds per call. The whole run is preceded by a warm-up pass so the first rows are not timed while the JIT compiler is still working.
- **Sorting:** `mergeSortedWith` (the project's own stable merge sort) against `sortedWith` (standard library), on shuffled input and on input that is already sorted, using `TitleOrder` (title, artist, album) and `AlbumTrackOrder` (disc, track, title).
- **Shuffling:** `fisherYatesShuffled`, the standard library's `shuffled`, and shuffle by sort (give each item a random key, then sort by key with the same merge sort).
- **Fairness:** 240,000 shuffles of 4 items; the 24 possible orders are counted and compared with an even split using Pearson's χ² (23 degrees of freedom, so a fair shuffle averages 23 and a value above about 41.6 is evidence of bias at p < 0.01). A naive "swap each position with any position" shuffle is included to show what bias looks like.
- Raw data is also written to `shared/build/benchmarks/` as CSV.

### Sorting

| Input | n | mergeSortedWith (µs) | sortedWith (µs) | Ratio |
|---|---:|---:|---:|---:|
| shuffled, by title | 100 | 6.9 | 4.4 | 1.57× |
| shuffled, by title | 1,000 | 105.6 | 83.7 | 1.26× |
| shuffled, by title | 10,000 | 3,063.9 | 2,555.7 | 1.20× |
| shuffled, by title | 100,000 | 43,387.9 | 42,028.3 | 1.03× |
| already sorted, by title | 100 | 4.5 | 1.6 | 2.81× |
| already sorted, by title | 1,000 | 72.6 | 14.0 | 5.19× |
| already sorted, by title | 10,000 | 1,034.0 | 146.1 | 7.08× |
| already sorted, by title | 100,000 | 17,890.5 | 3,855.4 | 4.64× |
| shuffled, album tracks | 100 | 5.1 | 3.8 | 1.34× |
| shuffled, album tracks | 1,000 | 80.1 | 58.1 | 1.38× |
| shuffled, album tracks | 10,000 | 1,887.5 | 1,754.3 | 1.08× |
| shuffled, album tracks | 100,000 | 30,650.5 | 30,236.9 | 1.01× |

Ratio is mergeSortedWith ÷ sortedWith; above 1 means the standard library is faster.

**What the numbers show**

- **Shuffled input: the two are close, and the gap closes as the list grows.** The ratio is 1.03–1.57× by title and 1.01–1.38× by album track, and at 100,000 songs it is 1.03× and 1.01×. Both sorts do O(n log n) comparisons, and with an expensive comparator (several string comparisons per pair) the comparisons dominate, so the implementation overhead matters less as n grows.
- **Already-sorted input: the standard library is 2.8–7.1× faster.** `sortedWith` uses TimSort, which finds runs that are already in order and finishes in O(n) comparisons for a fully sorted list. The merge sort has no such shortcut and always does O(n log n) work. The ratio does not grow steadily with n (it is 7.1× at 10,000 and 4.6× at 100,000), which I attribute to memory effects at the largest size but did not investigate.
- **In the app this is small.** A menu sorts its songs when it opens. At 106 µs for 1,000 shuffled songs (about the capacity of the original 4 GB nano) and 3.1 ms for 10,000, the sort is far below anything noticeable. Only the 100,000-song case (43 ms) is longer than one 16 ms frame, and that is about 100 times the capacity of the device being emulated.
- **Stability is what the project needs, not speed.** Ties are common (many songs share an album, many albums share a title), and a stable sort leaves tied songs in the order the earlier sort gave them. `MergeSortTest` checks the result against the standard library's stable sort on 200 sizes with many duplicate keys.

### Shuffling

| n | fisherYatesShuffled (µs) | stdlib `shuffled` (µs) | Shuffle by sort (µs) | By sort ÷ Fisher–Yates |
|---:|---:|---:|---:|---:|
| 100 | 0.6 | 0.5 | 9.1 | 15× |
| 1,000 | 5.3 | 5.3 | 132.3 | 25× |
| 10,000 | 50.6 | 48.6 | 1,743.6 | 34× |
| 100,000 | 461.7 | 453.0 | 21,726.9 | 47× |

**What the numbers show**

- **Fisher–Yates costs the same as the standard library's `shuffled`** (ratio 1.00–1.20×, within noise). That is expected: the standard library uses the same algorithm.
- **Shuffle by sort is 15–47× slower, and the gap widens with n.** Fisher–Yates is O(n) and the sort is O(n log n); on top of that, sorting needs a key and an object per item. The gap grows from 15× at 100 items to 47× at 100,000.
- **In the app both are negligible at realistic sizes:** a 1,000-song shuffle is 5 µs against 132 µs. Shuffle by sort only becomes visibly slow at 100,000 songs (22 ms against 0.5 ms). The reason to prefer Fisher–Yates is that it is simpler and linear, not that it is needed at these sizes.

### Shuffle fairness

| Method | χ² | Rarest order ÷ expected | Commonest order ÷ expected |
|---|---:|---:|---:|
| fisherYatesShuffled | 28.5 | 0.98 | 1.022 |
| shuffle by sort (random keys) | 22.9 | 0.982 | 1.02 |
| naive swap-with-any | 6855.9 | 0.756 | 1.409 |

**What the numbers show**

- **Fisher–Yates (28.5) and shuffle by sort (22.9) are both consistent with a fair shuffle.** Both are below the 41.6 threshold and close to the fair average of 23 (the standard deviation of χ² here is about 6.8, so 28.5 is under one standard deviation above it). Every order appeared within 2.2% of the expected count. This shows no evidence of bias; it cannot prove there is none.
- **The naive shuffle is clearly biased (χ² = 6,856).** Some orders appeared 41% more often than they should and others 24% less often. This is not noise: swapping each of 4 positions with any of 4 gives 4⁴ = 256 equally likely swap sequences, and 256 cannot be divided evenly among 24 orders, so the result must be uneven. The fix is Fisher–Yates' rule that position *i* only chooses among positions 0..*i*.
- Shuffle by sort is fair only while the random keys are distinct; with random doubles a tie is vanishingly unlikely.

### Conclusions

- Where the standard version needed adjusting: the proposal asks for the project's own **stable, multi-key** merge sort. It matches the standard library on shuffled input but gives up TimSort's speed on already-sorted data. A cheap run check before sorting (return a copy if already sorted) would close most of that gap; it is not implemented.
- Fisher–Yates matches the standard library and is the right default. Shuffle by sort is a correct but slower alternative, and naive swapping is wrong.
- At the library sizes this device could hold, none of these choices is user-visible.

### Limitations

- One run on one machine; expect ±10–20% variation between runs, and larger relative noise on the smallest sizes (under 10 µs).
- Desktop JVM only. Android (ART) and iOS (Kotlin/Native) will differ, and the absolute numbers say nothing about them.
- Generated data. Real titles can share longer prefixes, which makes string comparison, and so sorting, slower.
- The proposal also planned to compare shuffling against a real iPod and against ClassicTunes. Neither is covered here; the fairness test measures the algorithms, not those products.
