package com.lifeos.dev.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lifeos.dev.app.navigation.Destination
import com.lifeos.dev.core.networking.ConnectivityObserver
import com.lifeos.dev.core.networking.ConnectivityState

@Composable
fun DashboardScreen(
    onOpen: (Destination) -> Unit,
    viewModel: DashboardViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val connectivity = remember { ConnectivityObserver(context).observe() }
    val network by connectivity.collectAsStateWithLifecycle(ConnectivityState.CHECKING)
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose { }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Column(Modifier.padding(bottom = 8.dp)) {
                Text(state.greeting, style = MaterialTheme.typography.headlineMedium)
                Text(state.date, style = MaterialTheme.typography.bodyLarge)
                Text(network.label, style = MaterialTheme.typography.bodyMedium)
            }
        }
        items(Destination.entries.filter { it != Destination.DASHBOARD }) { destination ->
            Card(onClick = { onOpen(destination) }, modifier = Modifier.fillMaxWidth()) {
                Text(destination.title, Modifier.padding(16.dp))
            }
        }
    }
}
