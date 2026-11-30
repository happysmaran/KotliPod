package com.smaran.kotlipod.core

// Ignores case, so "abba" sorts before "ZZ Top".
val NameOrder: Comparator<String> = Comparator { a, b -> a.compareTo(b, ignoreCase = true) }

// Title first, with artist and album separating songs that share one.
val TitleOrder: Comparator<Song> = Comparator<Song> { a, b -> NameOrder.compare(a.title, b.title) }
    .thenComparator { a, b -> NameOrder.compare(a.artist, b.artist) }
    .thenComparator { a, b -> NameOrder.compare(a.album, b.album) }

// Released order. Untagged tracks are numbered 0, so they come first, ordered by title.
val AlbumTrackOrder: Comparator<Song> = Comparator<Song> { a, b -> a.discNumber.compareTo(b.discNumber) }
    .thenComparator { a, b -> a.trackNumber.compareTo(b.trackNumber) }
    .thenComparator { a, b -> NameOrder.compare(a.title, b.title) }
