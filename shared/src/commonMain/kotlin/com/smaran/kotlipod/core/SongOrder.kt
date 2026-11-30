package com.smaran.kotlipod.core

// Names are compared without regard to case, so "abba" should not sort after "ZZ Top" for example.
val NameOrder: Comparator<String> = Comparator { a, b -> a.compareTo(b, ignoreCase = true) }

// Title first, with artist and album separating songs that share one.
val TitleOrder: Comparator<Song> = Comparator<Song> { a, b -> NameOrder.compare(a.title, b.title) }
    .thenComparator { a, b -> NameOrder.compare(a.artist, b.artist) }
    .thenComparator { a, b -> NameOrder.compare(a.album, b.album) }

// The order the album was released in. Untagged tracks would have number 0 and fall back to title.
val AlbumTrackOrder: Comparator<Song> = Comparator<Song> { a, b -> a.discNumber.compareTo(b.discNumber) }
    .thenComparator { a, b -> a.trackNumber.compareTo(b.trackNumber) }
    .thenComparator { a, b -> NameOrder.compare(a.title, b.title) }
