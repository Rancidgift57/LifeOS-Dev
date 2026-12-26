package com.lifeos.dev.feature.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lifeos.dev.core.common.EmptyState
import com.lifeos.dev.core.common.ErrorState
import com.lifeos.dev.core.common.LoadingState
import java.text.DateFormat
import java.util.Date

@Composable
fun NotesScreen(
    onOpen: (String?) -> Unit,
    viewModel: NotesViewModel = viewModel(factory = NotesViewModel.Factory)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = viewModel.query,
            onValueChange = viewModel::onQueryChange,
            label = { Text("Search notes") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(onClick = { onOpen(null) }, modifier = Modifier.fillMaxWidth()) { Text("New note") }

        when (val current = state) {
            NotesUiState.Loading -> LoadingState()
            NotesUiState.Failed -> ErrorState("Could not load notes.", viewModel::retry)
            is NotesUiState.Loaded -> {
                TextButton(onClick = viewModel::toggleSort) { Text("Sort: ${current.sort.label}") }
                FilterChip(
                    selected = current.favoritesOnly,
                    onClick = viewModel::toggleFavoritesOnly,
                    label = { Text("Favorites only") }
                )
                viewModel.actionError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (current.categories.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(current.categories) { name ->
                            val selected = name == current.category
                            FilterChip(
                                selected = selected,
                                onClick = { viewModel.selectCategory(if (selected) null else name) },
                                label = { Text(name) }
                            )
                        }
                    }
                }
                if (current.notes.isEmpty()) {
                    val filtered = viewModel.query.isNotBlank() || current.category != null ||
                            current.favoritesOnly
                    EmptyState(if (filtered) "No matching notes." else "No notes yet.")
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(current.notes, key = { it.id }) { note ->
                            Card(onClick = { onOpen(note.id) }, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(note.title, style = MaterialTheme.typography.titleMedium)
                                    if (note.content.isNotBlank()) {
                                        Text(note.content, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                    val date = DateFormat.getDateInstance().format(Date(note.updatedAt))
                                    Text(
                                        listOf(note.category, date).filter { it.isNotBlank() }.joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                    Row {
                                        TextButton(onClick = { viewModel.togglePinned(note) }) {
                                            Text(if (note.pinned) "Unpin" else "Pin")
                                        }
                                        TextButton(onClick = { viewModel.toggleFavorite(note) }) {
                                            Text(if (note.favorite) "Remove favorite" else "Favorite")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
