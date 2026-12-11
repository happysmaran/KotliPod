# Test and benchmark results

Run on 2026-12-10 with a clean rebuild (`--rerun-tasks`).
Each thing was run once per, so the benchmark figures have run-to-run noise of 10–20%.

## System

| | |
|-|-|
| CPU | Apple A18 Pro, 6 cores, 8 GB |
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
| VCardTest | 3 | 0 | 0 |
| WheelGestureTest | 5 | 0 | 0 |
| WheelTrackerTest | 9 | 0 | 0 |
| **Total** | **106** | **0** | **0** |

Android and iOS tests were not run, they are quite broken at the moment. Drawing code (`ui/`) has no automated tests.

## Benchmarks

`./gradlew :shared:jvmBenchmark --rerun-tasks`. Medians in microseconds after warm-up and raw data is written to `shared/build/benchmarks/`.

### Sorting: own merge sort against `sortedWith`

Generated song records, sorted by `TitleOrder` (title, artist, album) or `AlbumTrackOrder` (disc, track, title).

| Input | n | mergeSortedWith (µs) | sortedWith (µs) | Ratio |
|---|---:|---:|---:|---:|
| shuffled, by title | 100 | 6.1 | 4.6 | 1.33× |
| shuffled, by title | 1,000 | 98.2 | 86.2 | 1.14× |
| shuffled, by title | 10,000 | 2,772.7 | 2,251.0 | 1.23× |
| shuffled, by title | 100,000 | 41,504.8 | 39,574.3 | 1.05× |
| already sorted, by title | 100 | 4.0 | 1.5 | 2.67× |
| already sorted, by title | 1,000 | 67.5 | 13.5 | 5.00× |
| already sorted, by title | 10,000 | 1,018.9 | 151.5 | 6.73× |
| already sorted, by title | 100,000 | 17,622.5 | 4,012.8 | 4.39× |
| shuffled, album tracks | 100 | 5.0 | 3.8 | 1.32× |
| shuffled, album tracks | 1,000 | 73.8 | 55.1 | 1.34× |
| shuffled, album tracks | 10,000 | 1,835.1 | 1,652.9 | 1.11× |
| shuffled, album tracks | 100,000 | 31,981.3 | 30,945.8 | 1.03× |

Ratio is mergeSortedWith ÷ sortedWith, so above 1 means the standard library is faster.

### Shuffling

| n | fisherYatesShuffled (µs) | stdlib `shuffled` (µs) | Shuffle by sort (µs) | By sort ÷ Fisher–Yates |
|---:|---:|---:|---:|---:|
| 100 | 0.6 | 0.4 | 8.4 | 14× |
| 1,000 | 5.0 | 3.9 | 123.8 | 25× |
| 10,000 | 34.3 | 34.0 | 1,581.7 | 46× |
| 100,000 | 346.6 | 353.1 | 21,714.9 | 63× |

### Shuffle fairness

240,000 shuffles of 4 items counting how often each of the 24 orders appers. With a fair shuffle, X squared averages 23 (23 degrees of freedom); above about 41.6 is biased at p < 0.01.

| Method | X squared | Rarest order ÷ expected | Commonest order ÷ expected |
|---|---:|---:|---:|
| fisherYatesShuffled | 28.5 | 0.980 | 1.022 |
| shuffle by sort (random keys) | 22.9 | 0.982 | 1.020 |
| naive swap-with-any | 6855.9 | 0.756 | 1.409 |
