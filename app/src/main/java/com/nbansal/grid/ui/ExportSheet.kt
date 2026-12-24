package com.nbansal.grid.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nbansal.grid.sheet.ExportState
import com.nbansal.grid.sheet.SheetViewModel
import com.nbansal.grid.ui.theme.GridTheme
import com.nbansal.grid.ui.theme.MonoLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExportSheet(vm: SheetViewModel) {
    val state by vm.export.collectAsStateWithLifecycle()
    if (state is ExportState.Idle) return
    val colors = GridTheme.colors
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val doneFile = (state as? ExportState.Done)?.file
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val f = doneFile
        if (uri != null && f != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)!!.use { out -> f.inputStream().use { it.copyTo(out) } }
                }.isSuccess
            }
            Toast.makeText(context, if (ok) "Saved" else "Could not save", Toast.LENGTH_SHORT).show()
        }
    }
    ModalBottomSheet(onDismissRequest = vm::dismissExport, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            when (val s = state) {
                is ExportState.Rendering -> {
                    Text("Exporting PDF", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(16.dp))
                    LinearProgressIndicator(
                        progress = { (s.page - 1f) / s.total },
                        Modifier.fillMaxWidth().height(2.dp),
                        color = MaterialTheme.colorScheme.primary, trackColor = colors.line,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("Rendering page ${s.page} / ${s.total}", style = MonoLabel, color = colors.muted)
                    Spacer(Modifier.height(16.dp))
                }
                is ExportState.Done -> {
                    Text(s.file.name, style = MonoLabel)
                    Text("${s.pages} ${if (s.pages == 1) "page" else "pages"} · A4", style = MonoLabel, color = colors.muted)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Print at 100% / Actual size — don’t ‘fit to page’.",
                        color = colors.muted, style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = { share(context, s.file) },
                        Modifier.fillMaxWidth().height(48.dp),
                        shape = MaterialTheme.shapes.large,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                    ) { Text("Share", fontWeight = FontWeight.Medium) }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { saver.launch(s.file.name) },
                        Modifier.fillMaxWidth().height(48.dp),
                        shape = MaterialTheme.shapes.large,
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.line),
                    ) { Text("Save to device", color = MaterialTheme.colorScheme.onSurface) }
                }
                is ExportState.Failed -> {
                    Text("Export failed", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(8.dp))
                    Text(s.message, color = colors.muted)
                    TextButton(onClick = vm::dismissExport) { Text("Close") }
                }
                ExportState.Idle -> {}
            }
        }
    }
}

private fun share(context: android.content.Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Share PDF"))
}
