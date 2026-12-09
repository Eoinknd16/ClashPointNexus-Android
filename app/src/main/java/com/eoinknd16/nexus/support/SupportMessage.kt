package com.eoinknd16.nexus.support

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A message Eoin sent to this TV, big and simple, dismissed with OK. */
@Composable
fun SupportMessage() {
    val text by Support.message.collectAsState()
    val msg = text ?: return
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = { Support.message.value = null },
        title = { Text("Message from Eoin", style = MaterialTheme.typography.headlineSmall) },
        text = { Text(msg, fontSize = 24.sp, lineHeight = 32.sp, modifier = Modifier.padding(top = 8.dp)) },
        confirmButton = {
            TextButton(onClick = { Support.message.value = null }, modifier = Modifier.focusRequester(focus)) { Text("OK", fontSize = 22.sp) }
        },
    )
    LaunchedEffect(msg) { runCatching { focus.requestFocus() } }
}
