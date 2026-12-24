package com.nbansal.grid.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nbansal.grid.layout.SheetPage
import com.nbansal.grid.sheet.ExportState
import com.nbansal.grid.sheet.SheetViewModel
import com.nbansal.grid.sheet.expandCopies
import com.nbansal.grid.sheet.freeSpots
import com.nbansal.grid.sheet.packCards
import com.nbansal.grid.ui.theme.GridTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** What the print shop is told unless the user words it differently. */
internal fun defaultPrintMessage(pages: Int): String =
    "Hi, please print $pages ${if (pages == 1) "page" else "pages"} on A4 photo paper at 100% " +
        "(actual size, not fit to page). Thank you!"

/** The pages as they will print, what to tell the shop, and the PDF: it is made as soon as the screen opens. */
@Composable
fun PrintScreen(vm: SheetViewModel, onBack: () -> Unit) {
    val colors = GridTheme.colors
    val cards by vm.cards.collectAsStateWithLifecycle()
    val style by vm.style.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val name by vm.name.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val openId by vm.openId.collectAsStateWithLifecycle()
    val state by vm.export.collectAsStateWithLifecycle()
    val edited by vm.printMessage.collectAsStateWithLifecycle()

    LaunchedEffect(cards, style, filter) { vm.startExport() }
    // Leaving stops an unfinished PDF; a finished one is kept for next time.
    DisposableEffect(Unit) { onDispose { if (vm.export.value !is ExportState.Done) vm.dismissExport() } }

    if (loading || openId == null) {
        if (!loading) LaunchedEffect(Unit) { onBack() }
        LoadingBox()
        return
    }
    val pages = remember(cards) { packCards(cards) }
    val printed = remember(cards) { expandCopies(cards).size }
    val free = remember(cards) { freeSpots(cards) }
    val message = edited ?: defaultPrintMessage(pages.size)

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp).heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(GridIcons.Back, "Back") }
            Column(Modifier.weight(1f).padding(4.dp)) {
                Text("Print", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                Text(name, style = MaterialTheme.typography.bodySmall, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            Thumbs(vm, pages)
            Text(
                "${pages.size} ${if (pages.size == 1) "page" else "pages"}, $printed ${if (printed == 1) "card" else "cards"}",
                Modifier.fillMaxWidth().padding(top = 16.dp, start = 16.dp, end = 16.dp),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
            )
            Text(
                "A4, " + when (free) { 0 -> "no free spots"; 1 -> "1 free spot"; else -> "$free free spots" },
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                style = MaterialTheme.typography.bodyMedium, color = colors.muted, textAlign = TextAlign.Center,
            )
            ActualSize()
            MessageBox(message, vm::setPrintMessage)
            Spacer(Modifier.height(16.dp))
        }
        Actions(vm, state, name, message)
    }
}

@Composable
private fun Thumbs(vm: SheetViewModel, pages: List<SheetPage>) {
    if (pages.size <= 2) {
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
        ) { pages.forEachIndexed { i, page -> Thumb(vm, page, i) } }
    } else {
        LazyRow(
            Modifier.fillMaxWidth().semantics { contentDescription = "Pages" },
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) { itemsIndexed(pages) { i, page -> Thumb(vm, page, i) } }
    }
}

@Composable
private fun Thumb(vm: SheetViewModel, page: SheetPage, index: Int) {
    val cards by vm.cards.collectAsStateWithLifecycle()
    val style by vm.style.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val image by produceState<ImageBitmap?>(null, page, cards, style, filter) {
        // The page can be a frame behind the cards.
        if (page.items.all { it.index in cards.indices }) value = vm.renderPreview(page, cards, style, filter, 2.6f).asImageBitmap()
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(155.dp, 219.dp).shadow(6.dp).background(Color.White)) {
            image?.let { Image(it, "Page ${index + 1} preview", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
        }
        Text("Page ${index + 1}", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = GridTheme.colors.muted)
    }
}

/** The one thing the shop must not get wrong. */
@Composable
private fun ActualSize() {
    val paper = MaterialTheme.colorScheme.background
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp)
            .background(MaterialTheme.colorScheme.onBackground, RoundedCornerShape(20.dp)).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("100%", color = paper, fontSize = 34.sp, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.displaySmall)
        Text(
            "Ask the shop to print at actual size, not “fit to page”.", Modifier.weight(1f),
            color = paper, style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun MessageBox(message: String, onChange: (String) -> Unit) {
    val colors = GridTheme.colors
    val ink = MaterialTheme.colorScheme.onSurface
    val shape = RoundedCornerShape(20.dp)
    BasicTextField(
        message, onChange,
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp)
            .semantics { contentDescription = "Message sent with the PDF" },
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = ink),
        cursorBrush = SolidColor(ink),
        decorationBox = { field ->
            Column(Modifier.background(MaterialTheme.colorScheme.surface, shape).border(1.dp, colors.line, shape).padding(16.dp)) {
                Text("Message sent with the PDF", style = MaterialTheme.typography.bodySmall, color = colors.muted)
                Spacer(Modifier.height(4.dp))
                field()
            }
        },
    )
}

@Composable
private fun Actions(vm: SheetViewModel, state: ExportState, name: String, message: String) {
    val colors = GridTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val file = (state as? ExportState.Done)?.file
    // The file picker can outlive this screen's state, so remember which PDF it was opened for.
    var saving by rememberSaveable { mutableStateOf<String?>(null) }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val path = saving
        if (uri != null && path != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)!!.use { out -> File(path).inputStream().use { it.copyTo(out) } }
                }.isSuccess
            }
            Toast.makeText(context, if (ok) "PDF saved" else "Couldn’t save the PDF. Try another folder.", Toast.LENGTH_SHORT).show()
        }
    }
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)) {
        val failed = state is ExportState.Failed
        if (failed) Text(
            "Couldn’t make the PDF. Check that your phone has some free space, then try again.",
            Modifier.fillMaxWidth().padding(bottom = 10.dp),
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
        )
        Button(
            onClick = { if (failed) vm.startExport() else file?.let { share(context, it, name, message) } },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            enabled = failed || file != null,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accent, contentColor = colors.onAccent,
                disabledContainerColor = colors.line, disabledContentColor = MaterialTheme.colorScheme.onBackground,
            ),
        ) {
            when {
                failed -> Text("Try again", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                file == null -> {
                    CircularProgressIndicator(Modifier.size(18.dp), color = MaterialTheme.colorScheme.onBackground, strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    val s = state as? ExportState.Rendering
                    Text(
                        if (s != null && s.total > 1) "Making the PDF, page ${s.page} of ${s.total}" else "Making the PDF…",
                        fontSize = 16.sp, textAlign = TextAlign.Center,
                    )
                }
                else -> {
                    Icon(GridIcons.Share, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Send to the print shop", fontSize = 16.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                }
            }
        }
        TextButton(
            onClick = { file?.let { saving = it.path; saver.launch(it.name) } },
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 52.dp),
            enabled = file != null,
        ) {
            Icon(GridIcons.Download, null, Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text("Save the PDF", fontSize = 16.sp, fontWeight = FontWeight.Medium)
        }
    }
}

private fun share(context: Context, file: File, name: String, message: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, message)
        putExtra(Intent.EXTRA_SUBJECT, "Photos to print: $name")
        clipData = ClipData.newRawUri("", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(Intent.createChooser(send, "Send to the print shop"))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "No app here can send a PDF. Save it instead.", Toast.LENGTH_LONG).show()
    }
}
