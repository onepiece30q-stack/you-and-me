package com.youandme.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun CrashReportScreen(report: String, onCopy: () -> Unit, onContinue: () -> Unit) {
    Surface(modifier = Modifier.fillMaxSize(), color = androidx.compose.ui.graphics.Color(0xFF101321)) {
        Column(modifier = Modifier.padding(20.dp).padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("App pichhli baar crash hui 😔", style = MaterialTheme.typography.titleMedium, color = androidx.compose.ui.graphics.Color.White)
            Text("Copy dabao aur ye error Claude ko bhej do.", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onCopy) { Text("Copy error") }
                Button(onClick = onContinue) { Text("App kholo") }
            }
            Text(
                report.take(2500),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.verticalScroll(rememberScrollState())
            )
        }
    }
}
