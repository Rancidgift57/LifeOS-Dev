package com.lifeos.dev.feature.devops

import androidx.compose.foundation.layout.*
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun DevOpsScreen() {
    var jenkins by rememberSaveable { mutableStateOf(false) }
    Column {
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !jenkins, onClick = { jenkins = false }, label = { Text("GitHub") })
            FilterChip(selected = jenkins, onClick = { jenkins = true }, label = { Text("Jenkins") })
        }
        if (jenkins) JenkinsSection() else GitHubSection()
    }
}
