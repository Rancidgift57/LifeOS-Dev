package com.lifeos.dev.feature.notes

import com.lifeos.dev.domain.model.Note

enum class NoteSort(val label: String) { NEWEST("Newest first"), TITLE("Title A–Z") }

fun categoriesOf(notes: List<Note>): List<String> =
    notes.map { it.category }.filter { it.isNotBlank() }.distinct().sortedBy { it.lowercase() }

fun arrange(
    notes: List<Note>,
    category: String?,
    sort: NoteSort,
    favoritesOnly: Boolean = false
): List<Note> {
    val filtered = notes.filter {
        (category == null || it.category == category) && (!favoritesOnly || it.favorite)
    }
    val sorted = when (sort) {
        NoteSort.NEWEST -> filtered.sortedByDescending { it.updatedAt }
        NoteSort.TITLE -> filtered.sortedBy { it.title.lowercase() }
    }
    // Stable sort: pinned notes move up and keep the chosen order among themselves
    return sorted.sortedByDescending { it.pinned }
}
