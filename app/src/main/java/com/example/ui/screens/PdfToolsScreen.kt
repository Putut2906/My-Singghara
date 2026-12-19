package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.example.pdf.PdfAnnot
import com.example.pdf.PdfDiff
import com.example.pdf.UrlPdf
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import com.example.pdf.PdfToolsEngine
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Satu layar untuk keenam PDF Tools. [tool] menentukan panel kontrol yang tampil.
 * Tidak punya top bar sendiri — memakai global top bar MainActivity (toggle drawer +
 * notifikasi), sama seperti TransferFileScreen hasil redesain.
 */
@Composable
fun PdfToolsScreen(tool: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val title = remember(tool) { pdfToolTitle(tool) }
    val desc = remember(tool) { pdfToolDesc(tool) }
    val icon = remember(tool) { pdfToolIcon(tool) }

    // Dokumen yang sedang dibuka (single-file tools).
    var doc by remember(tool) { mutableStateOf<PdfDocState?>(null) }
    // Daftar dokumen untuk Gabungkan.
    val mergeDocs = remember(tool) { mutableStateListOf<PdfDocState>() }

    // Pilihan per-alat.
    val selected = remember(tool) { mutableStateListOf<Int>() }        // hapus / ekstrak
    val rotations = remember(tool) { mutableStateMapOf<Int, Int>() }   // putar
    var order by remember(tool) { mutableStateOf<List<Int>>(emptyList()) } // atur ulang
    var rangesText by remember(tool) { mutableStateOf("") }            // pisahkan
    var splitPerPage by remember(tool) { mutableStateOf(false) }

    // Item anotasi untuk Sunting / Watermark / Redaksi (diisi lewat editor drag).
    val editItems = remember(tool) { mutableStateListOf<AnnotItem>() }
    val wmItems = remember(tool) { mutableStateListOf<AnnotItem>() }
    val redactItems = remember(tool) { mutableStateListOf<AnnotItem>() }

    // Hasil.
    var busy by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var resultFile by remember { mutableStateOf<File?>(null) }
    var resultFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    // Nama berkas sumber untuk alat non-PDF (Gambar/Office/Web) yang tidak memakai doc.
    var resultBase by remember { mutableStateOf<String?>(null) }

    // Simpan otomatis ke My Singghara/Document/<TIPE>/ (folder dibuat bila belum ada).
    fun saveAs(file: File, name: String) {
        busy = true; statusMsg = "Menyimpan…"
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                com.example.util.SinggharaFolderManager.saveFileToDocuments(context, file, name)
            }
            busy = false
            statusMsg = if (saved != null) {
                "Tersimpan: My Singghara/Document/${saved.parentFile?.name}/${saved.name}"
            } else {
                "Gagal menyimpan."
            }
        }
    }

    val pickSingle = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            busy = true; statusMsg = "Membaca PDF…"
            scope.launch {
                val loaded = loadDoc(context, uri)
                doc = loaded
                selected.clear()
                rotations.clear()
                editItems.clear(); wmItems.clear(); redactItems.clear()
                order = (0 until (loaded?.pageCount ?: 0)).toList()
                busy = false
                statusMsg = if (loaded == null) "Gagal membuka PDF." else "${loaded.name} • ${loaded.pageCount} halaman"
            }
        }
    }

    val pickMulti = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (!uris.isNullOrEmpty()) {
            busy = true; statusMsg = "Membaca PDF…"
            scope.launch {
                val loaded = uris.mapNotNull { loadDoc(context, it) }
                mergeDocs.clear(); mergeDocs.addAll(loaded)
                busy = false
                statusMsg = "${mergeDocs.size} berkas dimuat (${mergeDocs.sumOf { it.pageCount }} halaman)"
            }
        }
    }

    // State untuk Overlay (dua berkas) + konsumen hasil pilih gambar.
    var overlayBase by remember(tool) { mutableStateOf<PdfDocState?>(null) }
    var overlayOvl by remember(tool) { mutableStateOf<PdfDocState?>(null) }
    var pendingImage by remember { mutableStateOf<((ByteArray) -> Unit)?>(null) }

    val pickImage = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        val consumer = pendingImage
        pendingImage = null
        if (uri != null && consumer != null) {
            busy = true; statusMsg = "Membaca gambar…"
            scope.launch {
                val bytes = runCatching {
                    withContext(Dispatchers.IO) { readUriBytes(context, uri) }
                }.getOrNull()
                busy = false
                if (bytes == null || bytes.isEmpty()) statusMsg = "Gagal membaca gambar."
                else { statusMsg = "Gambar siap (${bytes.size / 1024} KB)"; consumer(bytes) }
            }
        }
    }

    val pickBase = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            busy = true; statusMsg = "Membaca PDF dasar…"
            scope.launch { overlayBase = loadDoc(context, uri); busy = false; statusMsg = if (overlayBase != null) "PDF dasar dimuat." else "Gagal membuka PDF." }
        }
    }
    val pickOverlay = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            busy = true; statusMsg = "Membaca PDF overlay…"
            scope.launch { overlayOvl = loadDoc(context, uri); busy = false; statusMsg = if (overlayOvl != null) "PDF overlay dimuat." else "Gagal membuka PDF." }
        }
    }

    // Pemilih gambar multipel (Gambar->PDF) dan berkas Office (Konverter).
    var pendingImages by remember { mutableStateOf<((List<ByteArray>) -> Unit)?>(null) }
    var pendingOffice by remember { mutableStateOf<((File, String) -> Unit)?>(null) }
    val pickImagesMulti = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val consumer = pendingImages; pendingImages = null
        if (!uris.isNullOrEmpty() && consumer != null) {
            busy = true; statusMsg = "Membaca gambar…"
            scope.launch {
                val firstName = runCatching { PdfToolsEngine.displayName(context, uris[0]) }.getOrNull()
                val list = withContext(Dispatchers.IO) {
                    uris.mapNotNull { u -> runCatching { readUriBytes(context, u) }.getOrNull() }.filter { it.isNotEmpty() }
                }
                busy = false
                if (list.isEmpty()) statusMsg = "Gagal membaca gambar." else { resultBase = firstName; statusMsg = "${list.size} gambar siap"; consumer(list) }
            }
        }
    }
    val pickOffice = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val consumer = pendingOffice; pendingOffice = null
        if (uri != null && consumer != null) {
            busy = true; statusMsg = "Membaca berkas…"
            scope.launch {
                val name = PdfToolsEngine.displayName(context, uri)
                val ext = name.substringAfterLast('.', "").lowercase()
                val f = runCatching { withContext(Dispatchers.IO) { PdfToolsEngine.importUriToCacheExt(context, uri, ext) } }.getOrNull()
                busy = false
                if (f == null) statusMsg = "Gagal membuka berkas." else { resultBase = name; consumer(f, ext) }
            }
        }
    }

    // Jalankan operasi engine di latar + kelola busy/status/hasil untuk panel baru.
    val runTask: (String, suspend () -> File) -> Unit = { label, block ->
        busy = true; statusMsg = label
        scope.launch {
            runTool({ statusMsg = it }, { busy = it }) { block() }?.let { resultFile = it }
        }
    }

    // State untuk Bandingkan (dua berkas) + hasil diff.
    var cmpA by remember(tool) { mutableStateOf<Pair<File, String>?>(null) }
    var cmpB by remember(tool) { mutableStateOf<Pair<File, String>?>(null) }
    var resultDiff by remember { mutableStateOf<PdfDiff?>(null) }
    val pickCmpA = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { busy = true; statusMsg = "Memuat PDF A…"; scope.launch {
            val f = runCatching { withContext(Dispatchers.IO) { PdfToolsEngine.importUriToCache(context, uri) } }.getOrNull()
            busy = false
            if (f != null) { cmpA = f to PdfToolsEngine.displayName(context, uri); statusMsg = "PDF A dimuat." } else statusMsg = "Gagal membuka PDF A."
        } }
    }
    val pickCmpB = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { busy = true; statusMsg = "Memuat PDF B…"; scope.launch {
            val f = runCatching { withContext(Dispatchers.IO) { PdfToolsEngine.importUriToCache(context, uri) } }.getOrNull()
            busy = false
            if (f != null) { cmpB = f to PdfToolsEngine.displayName(context, uri); statusMsg = "PDF B dimuat." } else statusMsg = "Gagal membuka PDF B."
        } }
    }
    val runCompare: () -> Unit = {
        val a = cmpA; val b = cmpB
        if (a == null || b == null) { statusMsg = "Pilih kedua PDF."; } else {
            busy = true; statusMsg = "Membandingkan…"
            scope.launch {
                val d = runCatching { withContext(Dispatchers.IO) { PdfToolsEngine.comparePdf(context, a.first, b.first) } }.getOrNull()
                busy = false
                if (d == null) statusMsg = "Gagal membandingkan."
                else { resultDiff = d; statusMsg = "${d.changedCount} dari ${d.pages.size} halaman berbeda." }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Text(desc, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(16.dp))

        when (tool) {
            "pdf_merge" -> MergePanel(
                docs = mergeDocs,
                busy = busy,
                onPick = { pickMulti.launch(arrayOf("application/pdf")) },
                onRemoveAt = { i -> if (i in mergeDocs.indices) mergeDocs.removeAt(i) },
                onRun = {
                    busy = true; statusMsg = "Menggabungkan…"
                    scope.launch {
                        runTool(statusSetter = { statusMsg = it }, busySetter = { busy = it }) {
                            PdfToolsEngine.merge(context, mergeDocs.map { it.file })
                        }?.let { resultFile = it }
                    }
                }
            )
            "pdf_split" -> SplitPanel(
                doc = doc, busy = busy,
                rangesText = rangesText, onRangesChange = { rangesText = it },
                splitPerPage = splitPerPage, onSplitPerPageChange = { splitPerPage = it },
                onPick = { pickSingle.launch(arrayOf("application/pdf")) },
                onRun = {
                    val d = doc ?: return@SplitPanel
                    val ranges = parseRanges(rangesText, d.pageCount)
                    if (!splitPerPage && ranges.isEmpty()) { statusMsg = "Rentang tidak valid. Contoh: 1-3,5,8-10"; return@SplitPanel }
                    busy = true; statusMsg = "Memisahkan…"
                    scope.launch {
                        val outs = runCatching {
                            withContext(Dispatchers.IO) {
                                if (splitPerPage) PdfToolsEngine.splitEveryPage(context, d.file)
                                else PdfToolsEngine.splitByRanges(context, d.file, ranges)
                            }
                        }.getOrNull()
                        busy = false
                        if (outs.isNullOrEmpty()) statusMsg = "Gagal memisahkan PDF."
                        else { resultFiles = outs; statusMsg = "Jadi ${outs.size} berkas." }
                    }
                }
            )
            "pdf_reorder" -> ReorderPanel(
                doc = doc, order = order, busy = busy,
                onPick = { pickSingle.launch(arrayOf("application/pdf")) },
                onMove = { from, to ->
                    if (from in order.indices && to in order.indices) {
                        val mut = order.toMutableList(); mut.add(to, mut.removeAt(from)); order = mut
                    }
                },
                onRun = {
                    val d = doc ?: return@ReorderPanel
                    busy = true; statusMsg = "Menyusun ulang…"
                    scope.launch {
                        runTool({ statusMsg = it }, { busy = it }) {
                            PdfToolsEngine.reorder(context, d.file, order)
                        }?.let { resultFile = it }
                    }
                }
            )
            "pdf_delete" -> SelectPanel(
                doc = doc, selected = selected, busy = busy, mode = "delete",
                onPick = { pickSingle.launch(arrayOf("application/pdf")) },
                onToggle = { i -> if (selected.contains(i)) selected.remove(i) else selected.add(i) },
                onRun = {
                    val d = doc ?: return@SelectPanel
                    if (selected.isEmpty()) { statusMsg = "Pilih halaman yang mau dihapus."; return@SelectPanel }
                    busy = true; statusMsg = "Menghapus…"
                    scope.launch {
                        runTool({ statusMsg = it }, { busy = it }) {
                            PdfToolsEngine.deletePages(context, d.file, selected.toSet())
                        }?.let { resultFile = it }
                    }
                }
            )
            "pdf_extract" -> SelectPanel(
                doc = doc, selected = selected, busy = busy, mode = "extract",
                onPick = { pickSingle.launch(arrayOf("application/pdf")) },
                onToggle = { i -> if (selected.contains(i)) selected.remove(i) else selected.add(i) },
                onRun = {
                    val d = doc ?: return@SelectPanel
                    if (selected.isEmpty()) { statusMsg = "Pilih halaman yang mau diekstrak."; return@SelectPanel }
                    busy = true; statusMsg = "Mengekstrak…"
                    scope.launch {
                        runTool({ statusMsg = it }, { busy = it }) {
                            PdfToolsEngine.extractPages(context, d.file, selected.sorted())
                        }?.let { resultFile = it }
                    }
                }
            )
            "pdf_rotate" -> RotatePanel(
                doc = doc, rotations = rotations, busy = busy,
                onPick = { pickSingle.launch(arrayOf("application/pdf")) },
                onCycle = { i ->
                    val cur = rotations[i] ?: 0
                    val next = (cur + 90) % 360
                    if (next == 0) rotations.remove(i) else rotations[i] = next
                },
                onRotateAll = {
                    val d = doc ?: return@RotatePanel
                    for (i in 0 until d.pageCount) rotations[i] = ((rotations[i] ?: 0) + 90) % 360
                },
                onRun = {
                    val d = doc ?: return@RotatePanel
                    if (rotations.isEmpty()) { statusMsg = "Ketuk halaman untuk menentukan putaran."; return@RotatePanel }
                    busy = true; statusMsg = "Memutar…"
                    scope.launch {
                        runTool({ statusMsg = it }, { busy = it }) {
                            PdfToolsEngine.rotate(context, d.file, rotations.toMap())
                        }?.let { resultFile = it }
                    }
                }
            )
            "pdf_edit" -> EditPanel(
                doc = doc, items = editItems, busy = busy,
                onPick = { pickSingle.launch(arrayOf("application/pdf")) },
                onPickImage = { consumer -> pendingImage = consumer; pickImage.launch("image/*") },
                runTask = runTask
            )
            "pdf_sign" -> SignPanel(
                doc = doc, busy = busy,
                onPick = { pickSingle.launch(arrayOf("application/pdf")) },
                onPickImage = { consumer -> pendingImage = consumer; pickImage.launch("image/*") },
                runTask = runTask
            )
            "pdf_watermark" -> WatermarkPanel(
                doc = doc, items = wmItems, busy = busy,
                onPick = { pickSingle.launch(arrayOf("application/pdf")) },
                onPickImage = { consumer -> pendingImage = consumer; pickImage.launch("image/*") },
                runTask = runTask
            )
            "pdf_pagenum" -> PageNumPanel(
                doc = doc, busy = busy,
                onPick = { pickSingle.launch(arrayOf("application/pdf")) },
                runTask = runTask
            )
            "pdf_redact" -> RedactPanel(
                doc = doc, items = redactItems, busy = busy,
                onPick = { pickSingle.launch(arrayOf("application/pdf")) },
                onApply = { f -> scope.launch { doc = loadDocFromFile(context, f); redactItems.clear() } },
                runTask = runTask
            )
            "pdf_overlay" -> OverlayPanel(
                base = overlayBase, ovl = overlayOvl, busy = busy,
                onPickBase = { pickBase.launch(arrayOf("application/pdf")) },
                onPickOverlay = { pickOverlay.launch(arrayOf("application/pdf")) },
                runTask = runTask
            )
            "pdf_img2pdf" -> Img2PdfPanel(
                busy = busy,
                onPickImages = { consumer -> pendingImages = consumer; pickImagesMulti.launch(arrayOf("image/jpeg", "image/png", "image/webp", "image/gif", "image/bmp")) },
                runTask = runTask
            )
            "pdf_pdf2img" -> Pdf2ImgPanel(
                doc = doc, busy = busy,
                onPick = { pickSingle.launch(arrayOf("application/pdf")) },
                runTask = runTask
            )
            "pdf_extractimg" -> ExtractImgPanel(
                doc = doc, busy = busy,
                onPick = { pickSingle.launch(arrayOf("application/pdf")) },
                runTask = runTask
            )
            "pdf_office" -> OfficePanel(
                busy = busy,
                onPickOffice = { consumer -> pendingOffice = consumer; pickOffice.launch(arrayOf(
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                    "*/*"
                )) },
                onPickPdf = { pickSingle.launch(arrayOf("application/pdf")) },
                doc = doc, runTask = runTask
            )
            "pdf_web2pdf" -> Web2PdfPanel(
                context = context, busy = busy,
                setBase = { resultBase = it },
                runTask = runTask
            )
            "pdf_create" -> CreatePdfPanel(
                busy = busy,
                runTask = runTask
            )
            "pdf_compress" -> CompressPanel(
                doc = doc, busy = busy,
                onPick = { pickSingle.launch(arrayOf("application/pdf")) },
                runTask = runTask
            )
            "pdf_optimize" -> OptimizeWebPanel(
                doc = doc, busy = busy,
                onPick = { pickSingle.launch(arrayOf("application/pdf")) },
                runTask = runTask
            )
            "pdf_protect" -> ProtectPanel(
                doc = doc, busy = busy,
                onPick = { pickSingle.launch(arrayOf("application/pdf")) },
                runTask = runTask
            )
            "pdf_unlock" -> UnlockPanel(
                doc = doc, busy = busy,
                onPick = { pickSingle.launch(arrayOf("application/pdf", "*/*")) },
                runTask = runTask
            )
            "pdf_ocr" -> OcrPanel(
                doc = doc, busy = busy,
                onPick = { pickSingle.launch(arrayOf("application/pdf")) },
                runTask = runTask
            )
            "pdf_compare" -> ComparePanel(
                a = cmpA, b = cmpB, busy = busy,
                onPickA = { pickCmpA.launch(arrayOf("application/pdf")) },
                onPickB = { pickCmpB.launch(arrayOf("application/pdf")) },
                onCompare = runCompare
            )
        }

        // Status / busy.
        if (busy) {
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Text(statusMsg ?: "Memproses…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else if (!statusMsg.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(statusMsg!!, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
        }

        // Hasil tunggal.
        resultFile?.let { rf ->
            val srcName = doc?.name ?: mergeDocs.firstOrNull()?.name ?: resultBase
            Spacer(Modifier.height(16.dp))
            ResultCard(
                name = suggestName(tool, srcName, rf),
                onSave = { saveAs(rf, suggestName(tool, srcName, rf)) },
                onShare = { shareFile(context, rf, suggestName(tool, srcName, rf)) },
                onDismiss = { resultFile = null }
            )
        }

        // Hasil bandingkan (diff teks per halaman).
        resultDiff?.let { d ->
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Hasil perbandingan", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("${d.changedCount} halaman berbeda", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { resultDiff = null }) { Text("Tutup") }
            }
            Spacer(Modifier.height(4.dp))
            Text("A: ${cmpA?.second ?: "?"}   •   B: ${cmpB?.second ?: "?"}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            d.pages.forEach { pg ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (pg.changed) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text("Halaman ${pg.page + 1}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        if (pg.lines.isEmpty()) {
                            Text("(kosong)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else pg.lines.forEach { ln ->
                            val (label, colr) = when (ln.type) {
                                1 -> "− " to MaterialTheme.colorScheme.error
                                2 -> "+ " to MaterialTheme.colorScheme.primary
                                else -> "  " to MaterialTheme.colorScheme.onSurface
                            }
                            Text(label + ln.text, fontSize = 12.sp, color = colr,
                                modifier = Modifier.fillMaxWidth().background(
                                    if (ln.type == 1) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f)
                                    else if (ln.type == 2) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                                    else androidx.compose.ui.graphics.Color.Transparent
                                ))
                        }
                    }
                }
            }
        }

        // Hasil banyak (Pisahkan).
        if (resultFiles.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text("Hasil pemisahan (${resultFiles.size})", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(Modifier.height(8.dp))
            resultFiles.forEachIndexed { idx, f ->
                val splitName = "${pdfBaseName(doc?.name)}_bagian_${idx + 1}.pdf"
                ResultCard(
                    name = "Bagian ${idx + 1}  •  $splitName",
                    onSave = { saveAs(f, splitName) },
                    onShare = { shareFile(context, f, splitName) },
                    onDismiss = null
                )
                Spacer(Modifier.height(8.dp))
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}

// ---------------------------------------------------------------------------
// Panel per-alat
// ---------------------------------------------------------------------------

@Composable
private fun MergePanel(
    docs: List<PdfDocState>,
    busy: Boolean,
    onPick: () -> Unit,
    onRemoveAt: (Int) -> Unit,
    onRun: () -> Unit
) {
    OutlinedButton(onClick = onPick, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.FolderOpen, null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Pilih beberapa PDF")
    }
    Spacer(Modifier.height(12.dp))
    if (docs.isEmpty()) {
        EmptyHint("Belum ada berkas. Urutan di daftar ini = urutan hasil gabungan.")
    } else {
        docs.forEachIndexed { i, d ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(28.dp).background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center
                ) { Text("${i + 1}", fontWeight = FontWeight.Bold) }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(d.name, maxLines = 1, fontSize = 14.sp)
                    Text("${d.pageCount} halaman", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { onRemoveAt(i) }, enabled = !busy) {
                    Icon(Icons.Default.Delete, "Hapus dari daftar", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = onRun, enabled = !busy && docs.size >= 2, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.CallMerge, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Gabungkan ${docs.size} PDF")
        }
    }
}

@Composable
private fun SplitPanel(
    doc: PdfDocState?,
    busy: Boolean,
    rangesText: String,
    onRangesChange: (String) -> Unit,
    splitPerPage: Boolean,
    onSplitPerPageChange: (Boolean) -> Unit,
    onPick: () -> Unit,
    onRun: () -> Unit
) {
    PickRow(label = "Pilih PDF yang mau dipisah", picked = doc?.name, busy = busy, onPick = onPick)
    if (doc == null) { EmptyHint("Pilih satu berkas PDF untuk memulai."); return }
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = splitPerPage, onCheckedChange = { onSplitPerPageChange(it) })
        Spacer(Modifier.width(8.dp))
        Text("Pisah tiap halaman jadi file sendiri", fontSize = 14.sp)
    }
    if (!splitPerPage) {
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = rangesText,
            onValueChange = onRangesChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Rentang halaman") },
            placeholder = { Text("mis. 1-3,4,8-10") },
            singleLine = true
        )
        Text("Tiap rentang jadi satu berkas baru. Total ${doc.pageCount} halaman.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(Modifier.height(12.dp))
    Button(onClick = onRun, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.CallSplit, null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Pisahkan PDF")
    }
}

@Composable
private fun ReorderPanel(
    doc: PdfDocState?,
    order: List<Int>,
    busy: Boolean,
    onPick: () -> Unit,
    onMove: (Int, Int) -> Unit,
    onRun: () -> Unit
) {
    PickRow(label = "Pilih PDF yang mau diatur ulang", picked = doc?.name, busy = busy, onPick = onPick)
    if (doc == null) { EmptyHint("Pilih satu berkas PDF untuk memulai."); return }
    Spacer(Modifier.height(8.dp))
    Text("Seret (tahan lama) thumbnail untuk mengubah urutan, atau pakai tombol ◀ ▶.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(8.dp))
    ReorderGrid(doc = doc, order = order, onMove = onMove)
    Spacer(Modifier.height(12.dp))
    Button(onClick = onRun, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.SwapVert, null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Simpan urutan baru")
    }
}

@Composable
private fun SelectPanel(
    doc: PdfDocState?,
    selected: List<Int>,
    busy: Boolean,
    mode: String,
    onPick: () -> Unit,
    onToggle: (Int) -> Unit,
    onRun: () -> Unit
) {
    val isDelete = mode == "delete"
    PickRow(
        label = if (isDelete) "Pilih PDF (lalu tandai halaman yang dibuang)" else "Pilih PDF (lalu tandai halaman yang diambil)",
        picked = doc?.name, busy = busy, onPick = onPick
    )
    if (doc == null) { EmptyHint("Pilih satu berkas PDF untuk memulai."); return }
    Spacer(Modifier.height(8.dp))
    Text(
        if (isDelete) "Ketuk halaman yang ingin DIHAPUS." else "Ketuk halaman yang ingin DIEKSTRAK.",
        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(8.dp))
    ThumbGrid(
        doc = doc,
        tileKey = { it },
        isSelected = { idx -> selected.contains(idx) },
        onClick = { idx -> onToggle(idx) }
    )
    Spacer(Modifier.height(12.dp))
    Button(onClick = onRun, enabled = !busy && selected.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
        Icon(if (isDelete) Icons.Default.Delete else Icons.Default.FileDownload, null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(if (isDelete) "Hapus ${selected.size} halaman" else "Ekstrak ${selected.size} halaman")
    }
}

@Composable
private fun RotatePanel(
    doc: PdfDocState?,
    rotations: Map<Int, Int>,
    busy: Boolean,
    onPick: () -> Unit,
    onCycle: (Int) -> Unit,
    onRotateAll: () -> Unit,
    onRun: () -> Unit
) {
    PickRow(label = "Pilih PDF yang mau diputar", picked = doc?.name, busy = busy, onPick = onPick)
    if (doc == null) { EmptyHint("Pilih satu berkas PDF untuk memulai."); return }
    Spacer(Modifier.height(8.dp))
    Text("Ketuk halaman untuk memutar 90° tiap ketukan (0→90→180→270).", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = onRotateAll, enabled = !busy) { Text("Putar semua 90°") }
    }
    Spacer(Modifier.height(8.dp))
    ThumbGrid(
        doc = doc,
        tileKey = { it },
        isSelected = { idx -> (rotations[idx] ?: 0) != 0 },
        onClick = { idx -> onCycle(idx) },
        badge = { idx -> val r = rotations[idx] ?: 0; if (r != 0) "+${r}°" else null }
    )
    Spacer(Modifier.height(12.dp))
    Button(onClick = onRun, enabled = !busy && rotations.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.RotateRight, null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Terapkan putaran (${rotations.size} halaman)")
    }
}

// ---------------------------------------------------------------------------
// Komponen thumbnail + grid + drag reorder
// ---------------------------------------------------------------------------

private data class PdfDocState(val file: File, val name: String, val pageCount: Int, val thumbs: List<Bitmap?>)

@Composable
private fun PickRow(label: String, picked: String?, busy: Boolean, onPick: () -> Unit) {
    OutlinedButton(onClick = onPick, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.FolderOpen, null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(if (picked.isNullOrBlank()) label else picked, maxLines = 1)
    }
}

@Composable
private fun EmptyHint(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.PictureAsPdf, null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(40.dp))
            Spacer(Modifier.height(8.dp))
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
    }
}

@Composable
private fun ThumbGrid(
    doc: PdfDocState,
    tileKey: (Int) -> Int,
    isSelected: (Int) -> Boolean,
    onClick: (Int) -> Unit,
    badge: ((Int) -> String?)? = null
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 96.dp),
        modifier = Modifier.fillMaxWidth().height(360.dp),
        contentPadding = PaddingValues(4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(doc.thumbs, key = { i, _ -> tileKey(i) }) { i, bmp ->
            ThumbTile(
                page = i,
                bmp = bmp,
                selected = isSelected(i),
                badge = badge?.invoke(i),
                onClick = { onClick(i) }
            )
        }
    }
}

@Composable
private fun ThumbTile(
    page: Int,
    bmp: Bitmap?,
    selected: Boolean,
    badge: String? = null,
    onClick: () -> Unit
) {
    val tileBorder = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f) else Color.White,
                RoundedCornerShape(8.dp)
            )
            .border(if (selected) 2.dp else 1.dp, tileBorder, RoundedCornerShape(8.dp))
            .padding(4.dp)
            .clickable { onClick() }
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .background(Color.White, RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Halaman ${page + 1}",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Icon(Icons.Default.PictureAsPdf, null, tint = MaterialTheme.colorScheme.outline)
                }
                if (!badge.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(3.dp)
                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(6.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) { Text(badge, color = Color.White, fontSize = 10.sp) }
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selected) Icon(Icons.Default.Check, null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                Text("Hlm ${page + 1}", fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun ReorderGrid(doc: PdfDocState, order: List<Int>, onMove: (Int, Int) -> Unit) {
    val gridRoot = remember { mutableStateOf(Offset.Zero) }
    val tileBounds = remember { mutableStateMapOf<Int, Rect>() }
    var dragged by remember { mutableStateOf(-1) }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 96.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(360.dp)
            .onGloballyPositioned { gridRoot.value = it.positionInRoot() }
            .pointerInput(order.size, doc.file) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { pos -> dragged = indexAt(tileBounds, gridRoot.value + pos) },
                    onDrag = { change, _ ->
                        val rootPos = gridRoot.value + change.position
                        val target = indexAt(tileBounds, rootPos)
                        if (target != -1 && dragged != -1 && target != dragged) {
                            onMove(dragged, target); dragged = target
                        }
                        change.consume()
                    },
                    onDragEnd = { dragged = -1 },
                    onDragCancel = { dragged = -1 }
                )
            },
        contentPadding = PaddingValues(4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(order, key = { pos, page -> page }) { pos, page ->
            val bmp = doc.thumbs.getOrNull(page)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { tileBounds[pos] = it.boundsInRoot() }
                    .alpha(if (dragged == pos) 0.5f else 1f)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth().height(120.dp)
                            .background(Color.White, RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (bmp != null) Image(bmp.asImageBitmap(), "Halaman ${page + 1}", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        else Icon(Icons.Default.PictureAsPdf, null, tint = MaterialTheme.colorScheme.outline)
                    }
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(onClick = { if (pos > 0) onMove(pos, pos - 1) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.KeyboardArrowLeft, "Geser kiri", modifier = Modifier.size(18.dp))
                        }
                        Text("${pos + 1}·h${page + 1}", fontSize = 10.sp)
                        IconButton(onClick = { if (pos < order.lastIndex) onMove(pos, pos + 1) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.KeyboardArrowRight, "Geser kanan", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun indexAt(bounds: Map<Int, Rect>, rootPos: Offset): Int {
    for ((idx, rect) in bounds) {
        if (rootPos.x >= rect.left && rootPos.x <= rect.right && rootPos.y >= rect.top && rootPos.y <= rect.bottom) return idx
    }
    return -1
}

// ---------------------------------------------------------------------------
// Hasil, helper
// ---------------------------------------------------------------------------

@Composable
private fun ResultCard(name: String, onSave: () -> Unit, onShare: () -> Unit, onDismiss: (() -> Unit)?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.PictureAsPdf, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Selesai: $name", fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onSave) { Text("Simpan") }
                OutlinedButton(onClick = onShare) {
                    Icon(Icons.Default.Share, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Bagikan")
                }
                if (onDismiss != null) OutlinedButton(onClick = onDismiss) { Text("Tutup") }
            }
        }
    }
}

private suspend fun runTool(
    statusSetter: (String) -> Unit,
    busySetter: (Boolean) -> Unit,
    block: suspend () -> File
): File? {
    val res = runCatching { withContext(Dispatchers.IO) { block() } }
    busySetter(false)
    return res.fold(
        onSuccess = { statusSetter("Berhasil diproses."); it },
        onFailure = { statusSetter("Gagal: ${it.message}"); null }
    )
}

private fun shareFile(context: android.content.Context, file: File, name: String) {
    try {
        // Simpan otomatis ke My Singghara/Document/<TIPE>/ lalu bagikan salinan tersimpan itu.
        val saved = com.example.util.SinggharaFolderManager.saveFileToDocuments(context, file, name) ?: file
        val authority = "${context.packageName}.fileprovider"
        val uri = androidx.core.content.FileProvider.getUriForFile(context, authority, saved)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeFor(saved.name)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Bagikan berkas"))
    } catch (e: Exception) {
        Toast.makeText(context, "Gagal membagikan: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}

private suspend fun loadDoc(context: android.content.Context, uri: Uri): PdfDocState? = withContext(Dispatchers.IO) {
    runCatching {
        val f = PdfToolsEngine.importUriToCache(context, uri)
        val count = PdfToolsEngine.pageCount(f)
        val thumbs = PdfToolsEngine.renderThumbnails(f, 260)
        PdfDocState(f, PdfToolsEngine.displayName(context, uri), count, thumbs)
    }.onFailure { LogW("loadDoc gagal: ${it.message}") }.getOrNull()
}

private fun LogW(msg: String) = Log.w("PdfToolsScreen", msg)

private suspend fun loadDocFromFile(context: android.content.Context, file: File): PdfDocState? = withContext(Dispatchers.IO) {
    runCatching {
        val count = PdfToolsEngine.pageCount(file)
        val thumbs = PdfToolsEngine.renderThumbnails(file, 260)
        PdfDocState(file, file.name, count, thumbs)
    }.onFailure { LogW("loadDocFromFile gagal: ${it.message}") }.getOrNull()
}

private fun readUriBytes(context: android.content.Context, uri: Uri): ByteArray {
    return context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
}

private fun parseRanges(text: String, total: Int): List<IntRange> {
    val out = ArrayList<IntRange>()
    for (token in text.split(',', ';', ' ')) {
        val t = token.trim()
        if (t.isEmpty()) continue
        val parts = t.split('-')
        val a = parts[0].trim().toIntOrNull() ?: continue
        if (parts.size == 1) {
            if (a in 1..total) out.add((a - 1)..(a - 1))
        } else {
            val b = parts[1].trim().toIntOrNull() ?: continue
            val lo = minOf(a, b).coerceIn(1, total)
            val hi = maxOf(a, b).coerceIn(1, total)
            if (lo <= hi) out.add((lo - 1)..(hi - 1))
        }
    }
    return out
}

private fun toolSuffix(tool: String): String = when (tool) {
    "pdf_merge" -> "gabung"
    "pdf_split" -> "bagian"
    "pdf_reorder" -> "urut"
    "pdf_delete" -> "hapus"
    "pdf_extract" -> "ekstrak"
    "pdf_rotate" -> "putar"
    "pdf_edit" -> "sunting"
    "pdf_sign" -> "ttd"
    "pdf_watermark" -> "watermark"
    "pdf_pagenum" -> "nomor"
    "pdf_redact" -> "hitam"
    "pdf_overlay" -> "overlay"
    "pdf_img2pdf" -> "ke_pdf"
    "pdf_pdf2img" -> "ke_gambar"
    "pdf_extractimg" -> "gambar"
    "pdf_office" -> "konversi"
    "pdf_web2pdf" -> "web"
    "pdf_create" -> "baru"
    "pdf_compress" -> "kompres"
    "pdf_optimize" -> "optimasi"
    "pdf_protect" -> "kunci"
    "pdf_unlock" -> "buka"
    "pdf_ocr" -> "ocr"
    "pdf_compare" -> "banding"
    else -> "hasil"
}

// Nama dasar dari berkas sumber: buang ekstensi, sisakan karakter aman untuk nama file.
private fun pdfBaseName(original: String?): String {
    val cleaned = (original ?: "")
        .substringBeforeLast('.')
        .replace(Regex("[^A-Za-z0-9_\\-]+"), "_")
        .trim('_')
    return if (cleaned.isEmpty()) "dokumen" else cleaned
}

// Nama dasar dari URL: ambil segmen path terakhir, jika kosong pakai host.
private fun pdfBaseFromUrl(url: String): String {
    var s = url.trim().replace(Regex("^[A-Za-z]+://"), "")
    s = s.substringBefore('#').substringBefore('?').trimEnd('/')
    val seg = s.substringAfterLast('/', "")
    val pick = if (seg.isNotEmpty()) seg else s.substringBefore('/')
    return pdfBaseName(pick)
}

// Nama hasil = (nama_asli)_(alat).(ekstensi) - mis. laporan_kompres.pdf
private fun suggestName(tool: String, originalName: String?, file: File): String {
    val ext = file.name.substringAfterLast('.', "pdf")
    return "${pdfBaseName(originalName)}_${toolSuffix(tool)}.$ext"
}

private fun pdfToolTitle(tool: String): String = when (tool) {
    "pdf_merge" -> "Gabungkan PDF"
    "pdf_split" -> "Pisahkan PDF"
    "pdf_reorder" -> "Atur Ulang Halaman PDF"
    "pdf_delete" -> "Hapus Halaman PDF"
    "pdf_extract" -> "Ekstrak Halaman PDF"
    "pdf_rotate" -> "Putar Halaman PDF"
    "pdf_edit" -> "Sunting PDF"
    "pdf_sign" -> "Tanda Tangani PDF"
    "pdf_watermark" -> "Tanda Air PDF"
    "pdf_pagenum" -> "Nomor Halaman PDF"
    "pdf_redact" -> "Hitamkan PDF"
    "pdf_overlay" -> "Overlay PDF"
    "pdf_img2pdf" -> "Gambar ke PDF"
    "pdf_pdf2img" -> "PDF ke Gambar"
    "pdf_extractimg" -> "Ekstrak Gambar PDF"
    "pdf_office" -> "Konverter PDF"
    "pdf_web2pdf" -> "Halaman Web ke PDF"
    "pdf_create" -> "Buat PDF"
    "pdf_compress" -> "Kompres PDF"
    "pdf_optimize" -> "Optimasi PDF untuk Web"
    "pdf_protect" -> "Lindungi PDF"
    "pdf_unlock" -> "Buka Kunci PDF"
    "pdf_ocr" -> "PDF OCR"
    "pdf_compare" -> "Bandingkan File PDF"
    else -> "PDF Tools"
}

private fun pdfToolDesc(tool: String): String = when (tool) {
    "pdf_merge" -> "Satukan beberapa PDF jadi satu dokumen sesuai urutan."
    "pdf_split" -> "Pecah satu PDF jadi beberapa berkas per rentang atau per halaman."
    "pdf_reorder" -> "Ubah urutan halaman dengan seret & lepas."
    "pdf_delete" -> "Buang halaman yang tidak diperlukan."
    "pdf_extract" -> "Ambil halaman tertentu jadi PDF baru."
    "pdf_rotate" -> "Putar halaman 90°/180° untuk memperbaiki orientasi."
    "pdf_edit" -> "Tambah teks, gambar, coretan, dan bentuk langsung di halaman."
    "pdf_sign" -> "Bubuhkan tanda tangan gambar/tulisan tangan ke dokumen."
    "pdf_watermark" -> "Tempel teks/gambar transparan sebagai penanda dokumen."
    "pdf_pagenum" -> "Beri nomor halaman otomatis di header atau footer."
    "pdf_redact" -> "Hitamkan area sensitif sampai tidak bisa dibaca/disalin."
    "pdf_overlay" -> "Tumpuk dua PDF jadi satu lapisan halaman per halaman."
    "pdf_img2pdf" -> "Ubah satu/beberapa foto (JPG, PNG, dll.) jadi satu PDF."
    "pdf_pdf2img" -> "Ubah tiap halaman PDF jadi berkas gambar PNG/JPG (dikemas ZIP)."
    "pdf_extractimg" -> "Ambil semua gambar asli yang tertanam dalam PDF (dikemas ZIP)."
    "pdf_office" -> "Konversi Word/Excel/PowerPoint bolak-balik dengan PDF."
    "pdf_web2pdf" -> "Simpan tampilan halaman web (URL) menjadi PDF (butuh internet)."
    "pdf_create" -> "Buat dokumen PDF baru dari teks/templat sederhana."
    "pdf_compress" -> "Perkecil ukuran berkas PDF agar ringan dikirim, jaga kualitas visual."
    "pdf_optimize" -> "Optimalkan struktur & gambar agar lebih ringan dimuat di peramban."
    "pdf_protect" -> "Kunci PDF dengan kata sandi dan batasi cetak/salin/ubah."
    "pdf_unlock" -> "Hapus kata sandi & batasan dari PDF (harus tahu sandi aslinya)."
    "pdf_ocr" -> "Kenali huruf hasil scan/foto agar teks bisa diseleksi, disalin, dicari."
    "pdf_compare" -> "Deteksi & sorot perbedaan teks antar dua versi PDF."
    else -> "Kelola berkas PDF sepenuhnya offline."
}

private fun pdfToolIcon(tool: String): ImageVector = when (tool) {
    "pdf_merge" -> Icons.Default.CallMerge
    "pdf_split" -> Icons.Default.CallSplit
    "pdf_reorder" -> Icons.Default.SwapVert
    "pdf_delete" -> Icons.Default.Delete
    "pdf_extract" -> Icons.Default.FileDownload
    "pdf_rotate" -> Icons.Default.RotateRight
    "pdf_edit" -> Icons.Default.Edit
    "pdf_sign" -> Icons.Default.Draw
    "pdf_watermark" -> Icons.Default.WaterDrop
    "pdf_pagenum" -> Icons.Default.FormatListNumbered
    "pdf_redact" -> Icons.Default.VisibilityOff
    "pdf_overlay" -> Icons.Default.Layers
    "pdf_img2pdf" -> Icons.Default.Image
    "pdf_pdf2img" -> Icons.Default.PhotoLibrary
    "pdf_extractimg" -> Icons.Default.PictureAsPdf
    "pdf_office" -> Icons.Default.SyncAlt
    "pdf_web2pdf" -> Icons.Default.Language
    "pdf_create" -> Icons.Default.NoteAdd
    "pdf_compress" -> Icons.Default.Compress
    "pdf_optimize" -> Icons.Default.Speed
    "pdf_protect" -> Icons.Default.Lock
    "pdf_unlock" -> Icons.Default.LockOpen
    "pdf_ocr" -> Icons.Default.DocumentScanner
    "pdf_compare" -> Icons.Default.CompareArrows
    else -> Icons.Default.PictureAsPdf
}

private fun mimeFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
    "pdf" -> "application/pdf"
    "zip" -> "application/zip"
    "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    "csv" -> "text/csv"
    "txt" -> "text/plain"
    else -> "application/pdf"
}

// ---------------------------------------------------------------------------
// 6 ALAT BARU: Sunting, Tanda tangan, Watermark, Nomor halaman, Redaksi, Overlay
// ---------------------------------------------------------------------------

/** Item anotasi pada editor. kind: 0=teks,1=gambar,2=persegi,3=garis. mode utk kind=2: 0 isi,1 garis,2 stabilo,3 coretan,4 garis-bawah. */
private data class AnnotItem(
    val kind: Int, val page: Int,
    val fx: Float, val fy: Float, val fw: Float, val fh: Float,
    val text: String = "", val fontSize: Float = 14f,
    val color: Int = 0xFF111111.toInt(),
    val bold: Boolean = false, val italic: Boolean = false,
    val alpha: Float = 1f, val mode: Int = 0, val bytes: ByteArray? = null
)

private fun AnnotItem.toAnnot(): PdfAnnot = PdfAnnot(
    kind = kind, page = page, x = fx, y = fy, w = fw, h = fh,
    text = text, fontSize = fontSize, bold = bold, italic = italic,
    rotate = 0, alpha = alpha,
    r = (color shr 16) and 0xFF, g = (color shr 8) and 0xFF, b = color and 0xFF,
    lineWidth = 2f, mode = mode, imageBytes = bytes
)

private fun labelKind(it: AnnotItem): String = when (it.kind) {
    0 -> "Teks"
    1 -> "Gambar"
    3 -> "Garis"
    else -> when (it.mode) { 2 -> "Stabilo"; 3 -> "Coretan"; 4 -> "Garis bawah"; 1 -> "Kotak"; else -> "Blok" }
}

@Composable
private fun SmallBtn(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick, enabled = enabled,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
    ) { Text(text, fontSize = 12.sp, maxLines = 1) }
}

@Composable
private fun PageNav(total: Int, page: Int, onSet: (Int) -> Unit) {
    val p = page.coerceIn(0, (total - 1).coerceAtLeast(0))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        IconButton(onClick = { if (p > 0) onSet(p - 1) }, enabled = p > 0, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Default.KeyboardArrowLeft, "Sebelumnya")
        }
        Text("Halaman ${p + 1} / $total", fontSize = 13.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
        IconButton(onClick = { if (p < total - 1) onSet(p + 1) }, enabled = p < total - 1, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Default.KeyboardArrowRight, "Berikutnya")
        }
    }
}

@Composable
private fun SegRow(options: List<String>, selected: String, onPick: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
        options.forEach { o ->
            val on = o == selected
            OutlinedButton(
                onClick = { onPick(o) }, modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                ),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
            ) { Text(o, fontSize = 11.sp, maxLines = 1, textAlign = TextAlign.Center) }
        }
    }
}

@Composable
private fun PageAnnotator(
    bmp: Bitmap?,
    allItems: List<AnnotItem>,
    page: Int,
    selGlobal: Int,
    onSelect: (Int) -> Unit,
    onDrag: (Int, Float, Float) -> Unit,
    onResize: (Int, Float, Float) -> Unit
) {
    val density = LocalDensity.current
    var box by remember { mutableStateOf(IntSize.Zero) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White, RoundedCornerShape(8.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
            .onSizeChanged { box = it }
    ) {
        if (bmp != null) {
            Image(bmp.asImageBitmap(), null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
        } else {
            Box(Modifier.fillMaxWidth().height(360.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
        }
        if (box.width > 0 && box.height > 0) {
            val shown = allItems.withIndex().filter { it.value.page == page }
            shown.forEach { (gi, it) ->
                val wPx = (it.fw * box.width).coerceAtLeast(10f)
                val hPx = (it.fh * box.height).coerceAtLeast(10f)
                val wDp = with(density) { wPx.toDp() }
                val hDp = with(density) { hPx.toDp() }
                val c = Color(it.color)
                Box(
                    modifier = Modifier
                        .offset { IntOffset((it.fx * box.width).toInt(), (it.fy * box.height).toInt()) }
                        .size(width = wDp, height = hDp)
                        .pointerInput(gi, allItems.size) {
                            detectDragGestures(
                                onDragStart = { onSelect(gi) },
                                onDrag = { change, drag ->
                                    onDrag(gi, drag.x / box.width, drag.y / box.height); change.consume()
                                }
                            )
                        }
                        .border(
                            if (gi == selGlobal) 2.dp else 1.dp,
                            if (gi == selGlobal) MaterialTheme.colorScheme.primary else Color.Gray,
                            RoundedCornerShape(2.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    when (it.kind) {
                        0 -> Text(it.text, fontSize = it.fontSize.sp, color = c, fontWeight = if (it.bold) FontWeight.Bold else FontWeight.Normal, maxLines = 1, textAlign = TextAlign.Center)
                        1 -> {
                            val ib = remember(gi, it) { it.bytes?.let { b -> BitmapFactory.decodeByteArray(b, 0, b.size) } }
                            if (ib != null) Image(ib.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        }
                        2 -> {
                            val fillMod = if (it.mode == 0 || it.mode == 2)
                                Modifier.background(c.copy(alpha = if (it.mode == 2) 0.45f else it.alpha), RoundedCornerShape(2.dp))
                            else Modifier
                            Box(Modifier.fillMaxSize().then(fillMod))
                        }
                        3 -> Canvas(Modifier.fillMaxSize()) { drawLine(c, Offset(0f, 0f), Offset(size.width, size.height), strokeWidth = 3f) }
                    }
                }
                if (gi == selGlobal) {
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(((it.fx + it.fw) * box.width).toInt() - 12, ((it.fy + it.fh) * box.height).toInt() - 12) }
                            .size(24.dp)
                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                            .pointerInput(gi, allItems.size) {
                                detectDragGestures(onDrag = { change, drag ->
                                    onResize(gi, drag.x / box.width, drag.y / box.height); change.consume()
                                })
                            },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Default.SwapVert, null, tint = Color.White, modifier = Modifier.size(14.dp)) }
                }
            }
        }
    }
}

@Composable
private fun EditPanel(
    doc: PdfDocState?, items: MutableList<AnnotItem>, busy: Boolean,
    onPick: () -> Unit, onPickImage: (((ByteArray) -> Unit)) -> Unit,
    runTask: (String, suspend () -> File) -> Unit
) {
    val context = LocalContext.current
    PickRow("Pilih PDF yang mau disunting", doc?.name, busy, onPick)
    if (doc == null) { EmptyHint("Pilih satu berkas PDF untuk memulai."); return }
    var page by remember { mutableStateOf(0) }
    var sel by remember { mutableStateOf(-1) }
    var showText by remember { mutableStateOf(false) }
    var txt by remember { mutableStateOf("") }
    var txtSize by remember { mutableStateOf(18f) }
    var txtBold by remember { mutableStateOf(false) }

    Spacer(Modifier.height(8.dp))
    PageNav(doc.pageCount, page, { page = it })
    Spacer(Modifier.height(6.dp))
    PageAnnotator(
        bmp = doc.thumbs.getOrNull(page), allItems = items, page = page, selGlobal = sel,
        onSelect = { sel = it },
        onDrag = { gi, dx, dy -> val cur = items[gi]; items[gi] = cur.copy(fx = (cur.fx + dx).coerceIn(0f, 1f - cur.fw), fy = (cur.fy + dy).coerceIn(0f, 1f - cur.fh)) },
        onResize = { gi, dw, dh -> val cur = items[gi]; items[gi] = cur.copy(fw = (cur.fw + dw).coerceIn(0.02f, 1f - cur.fx), fh = (cur.fh + dh).coerceIn(0.02f, 1f - cur.fy)) }
    )
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        SmallBtn("Teks", enabled = !busy) { showText = true }
        SmallBtn("Gambar", enabled = !busy) { onPickImage { b -> items.add(AnnotItem(1, page, 0.1f, 0.1f, 0.30f, 0.20f, bytes = b)); sel = items.lastIndex } }
        SmallBtn("Stabilo", enabled = !busy) { items.add(AnnotItem(2, page, 0.1f, 0.1f, 0.5f, 0.06f, color = 0xFFFFEB3B.toInt(), alpha = 0.5f, mode = 2)); sel = items.lastIndex }
        SmallBtn("Coret", enabled = !busy) { items.add(AnnotItem(2, page, 0.1f, 0.1f, 0.5f, 0.06f, color = 0xFFE53935.toInt(), mode = 3)); sel = items.lastIndex }
        SmallBtn("Kotak", enabled = !busy) { items.add(AnnotItem(2, page, 0.1f, 0.1f, 0.4f, 0.2f, color = 0xFF111111.toInt(), mode = 1)); sel = items.lastIndex }
    }
    if (sel in items.indices && items[sel].page == page) {
        val cur = items[sel]
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text("Dipilih: ${labelKind(cur)}", fontSize = 12.sp, modifier = Modifier.weight(1f))
            SmallBtn("−") { items[sel] = cur.copy(fw = (cur.fw * 0.9f).coerceAtLeast(0.02f), fh = (cur.fh * 0.9f).coerceAtLeast(0.02f)) }
            SmallBtn("+") { items[sel] = cur.copy(fw = (cur.fw * 1.1f).coerceAtMost(1f - cur.fx), fh = (cur.fh * 1.1f).coerceAtMost(1f - cur.fy)) }
            SmallBtn("Hapus") { items.removeAt(sel); sel = -1 }
        }
    }
    Spacer(Modifier.height(12.dp))
    Button(onClick = {
        runTask("Menyimpan suntingan…") { PdfToolsEngine.applyAnnotations(context, doc.file, items.map { it.toAnnot() }) }
    }, enabled = !busy && items.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.Edit, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Simpan Hasil Suntingan")
    }

    if (showText) AlertDialog(
        onDismissRequest = { showText = false },
        title = { Text("Tambah Teks") },
        text = {
            Column {
                OutlinedTextField(value = txt, onValueChange = { txt = it }, label = { Text("Teks") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text("Ukuran: ${txtSize.toInt()} pt", fontSize = 12.sp)
                Slider(value = txtSize, onValueChange = { txtSize = it }, valueRange = 8f..72f)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = txtBold, onCheckedChange = { txtBold = it })
                    Spacer(Modifier.width(8.dp)); Text("Tebal")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (txt.isNotBlank()) {
                    val hFrac = (txtSize / 72f).coerceIn(0.03f, 0.4f)
                    items.add(AnnotItem(0, page, 0.1f, 0.1f, (txt.length * 0.045f).coerceIn(0.1f, 0.9f), hFrac, text = txt, fontSize = txtSize, bold = txtBold))
                    sel = items.lastIndex
                }
                showText = false
            }) { Text("Tambah") }
        },
        dismissButton = { TextButton(onClick = { showText = false }) { Text("Batal") } }
    )
}

@Composable
private fun SignPanel(
    doc: PdfDocState?, busy: Boolean,
    onPick: () -> Unit, onPickImage: (((ByteArray) -> Unit)) -> Unit,
    runTask: (String, suspend () -> File) -> Unit
) {
    val context = LocalContext.current
    PickRow("Pilih PDF yang mau ditandatangani", doc?.name, busy, onPick)
    if (doc == null) { EmptyHint("Pilih satu berkas PDF untuk memulai."); return }
    var page by remember { mutableStateOf((doc.pageCount - 1).coerceAtLeast(0)) }
    var pos by remember { mutableStateOf("bottom-right") }
    var widthFrac by remember { mutableStateOf(0.35f) }
    var sigBytes by remember { mutableStateOf<ByteArray?>(null) }
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var padSize by remember { mutableStateOf(IntSize.Zero) }

    Spacer(Modifier.height(8.dp))
    PageNav(doc.pageCount, page, { page = it })
    Spacer(Modifier.height(8.dp))
    Text("Gambar tanda tangan:", fontSize = 13.sp, fontWeight = FontWeight.Medium)
    SignaturePad(strokes, { padSize = it })
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
        SmallBtn("Bersihkan") { strokes.clear() }
        SmallBtn("Unggah gambar", enabled = !busy) { onPickImage { b -> sigBytes = b; strokes.clear() } }
    }
    Spacer(Modifier.height(10.dp))
    Text("Posisi:", fontSize = 13.sp)
    SegRow(listOf("b-kanan", "b-kiri", "tengah", "a-kanan", "a-kiri"), pos) {
        pos = when (it) {
            "b-kanan" -> "bottom-right"; "b-kiri" -> "bottom-left"; "a-kanan" -> "top-right"
            "a-kiri" -> "top-left"; else -> "center"
        }
    }
    Spacer(Modifier.height(6.dp))
    Text("Lebar: ${(widthFrac * 100).toInt()}%", fontSize = 12.sp)
    Slider(value = widthFrac, onValueChange = { widthFrac = it }, valueRange = 0.1f..0.8f)
    Spacer(Modifier.height(10.dp))
    val hasSig = sigBytes != null || strokes.isNotEmpty()
    Button(onClick = {
        val bytes = sigBytes ?: strokesToPng(strokes.toList(), padSize.width, padSize.height)
        if (bytes != null && bytes.isNotEmpty()) {
            runTask("Menempel tanda tangan…") { PdfToolsEngine.addSignature(context, doc.file, bytes, page, pos, widthFrac, 28f) }
        }
    }, enabled = !busy && hasSig, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.Draw, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Terapkan Tanda Tangan")
    }
}

@Composable
private fun SignaturePad(strokes: MutableList<List<Offset>>, onPadSize: (IntSize) -> Unit) {
    var box by remember { mutableStateOf(IntSize.Zero) }
    val cur = remember { mutableStateListOf<Offset>() }
    Box(
        modifier = Modifier
            .fillMaxWidth().height(200.dp)
            .background(Color(0xFFF7F7F7), RoundedCornerShape(8.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
            .onSizeChanged { box = it; onPadSize(it) }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { p -> cur.clear(); cur.add(p) },
                    onDrag = { ch, _ -> cur.add(ch.position); ch.consume() },
                    onDragEnd = { if (cur.isNotEmpty()) strokes.add(cur.toList()) }
                )
            }
    ) {
        if (strokes.isEmpty() && cur.isEmpty()) {
            Text("Gambar di sini", color = Color.Gray, modifier = Modifier.align(Alignment.Center))
        }
        Canvas(Modifier.fillMaxSize()) {
            val all = if (cur.isNotEmpty()) strokes + listOf(cur.toList()) else strokes
            all.forEach { s ->
                if (s.size >= 2) {
                    val path = Path(); path.moveTo(s[0].x, s[0].y)
                    for (k in 1 until s.size) path.lineTo(s[k].x, s[k].y)
                    drawPath(path, Color.Black, style = Stroke(width = 3f))
                }
            }
        }
    }
}

private fun strokesToPng(strokes: List<List<Offset>>, w: Int, h: Int): ByteArray? {
    if (w <= 0 || h <= 0 || strokes.isEmpty()) return null
    val scale = 3f
    val bmp = Bitmap.createBitmap((w * scale).toInt(), (h * scale).toInt(), Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    canvas.drawColor(android.graphics.Color.TRANSPARENT)
    val paint = android.graphics.Paint().apply {
        color = android.graphics.Color.BLACK
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = 3f * scale
        isAntiAlias = true
        strokeCap = android.graphics.Paint.Cap.ROUND
        strokeJoin = android.graphics.Paint.Join.ROUND
    }
    for (s in strokes) {
        if (s.size < 2) continue
        val p = android.graphics.Path()
        p.moveTo(s[0].x * scale, s[0].y * scale)
        for (k in 1 until s.size) p.lineTo(s[k].x * scale, s[k].y * scale)
        canvas.drawPath(p, paint)
    }
    val baos = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
    bmp.recycle()
    return baos.toByteArray()
}

@Composable
private fun WatermarkPanel(
    doc: PdfDocState?, items: MutableList<AnnotItem>, busy: Boolean,
    onPick: () -> Unit, onPickImage: (((ByteArray) -> Unit)) -> Unit,
    runTask: (String, suspend () -> File) -> Unit
) {
    val context = LocalContext.current
    PickRow("Pilih PDF untuk diberi tanda air", doc?.name, busy, onPick)
    if (doc == null) { EmptyHint("Pilih satu berkas PDF untuk memulai."); return }
    var wmText by remember { mutableStateOf("") }
    var allPages by remember { mutableStateOf(true) }
    var page by remember { mutableStateOf(0) }
    var pos by remember { mutableStateOf("center") }
    var rotate by remember { mutableStateOf(45) }
    var alpha by remember { mutableStateOf(0.25f) }
    var size by remember { mutableStateOf(48f) }
    var imgBytes by remember { mutableStateOf<ByteArray?>(null) }

    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Switch(checked = allPages, onCheckedChange = { allPages = it })
        Spacer(Modifier.width(8.dp)); Text("Semua halaman")
    }
    if (!allPages) PageNav(doc.pageCount, page, { page = it })
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(value = wmText, onValueChange = { wmText = it }, label = { Text("Teks tanda air") }, placeholder = { Text("mis. RAHASIA / SALINAN") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    Spacer(Modifier.height(6.dp))
    SmallBtn(if (imgBytes == null) "Pakai gambar juga" else "Gambar dipilih (ketuk untuk ganti)", enabled = !busy) { onPickImage { b -> imgBytes = b } }
    Spacer(Modifier.height(8.dp))
    Text("Ukuran: ${size.toInt()} pt", fontSize = 12.sp)
    Slider(value = size, onValueChange = { size = it }, valueRange = 12f..96f)
    Text("Transparansi: ${(alpha * 100).toInt()}%", fontSize = 12.sp)
    Slider(value = alpha, onValueChange = { alpha = it }, valueRange = 0.05f..1f)
    Text("Posisi:", fontSize = 13.sp)
    SegRow(listOf("tengah", "atas", "bawah", "kanan"), pos) {
        pos = when (it) { "atas" -> "top-left"; "bawah" -> "bottom-left"; "kanan" -> "bottom-right"; else -> "center" }
    }
    Spacer(Modifier.height(6.dp))
    Text("Kemiringan:", fontSize = 13.sp)
    SegRow(listOf("0°", "45°", "90°"), "${rotate}°") { rotate = it.replace("°", "").toInt() }
    Spacer(Modifier.height(12.dp))
    Button(onClick = {
        val pages = if (allPages) null else setOf(page)
        runTask("Menempel tanda air…") { PdfToolsEngine.addWatermark(context, doc.file, wmText, imgBytes, size, alpha, rotate, pos, 120, 120, 120, pages) }
    }, enabled = !busy && (wmText.isNotBlank() || imgBytes != null), modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.WaterDrop, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Terapkan Tanda Air")
    }
}

@Composable
private fun PageNumPanel(
    doc: PdfDocState?, busy: Boolean, onPick: () -> Unit,
    runTask: (String, suspend () -> File) -> Unit
) {
    val context = LocalContext.current
    PickRow("Pilih PDF yang mau diberi nomor", doc?.name, busy, onPick)
    if (doc == null) { EmptyHint("Pilih satu berkas PDF untuk memulai."); return }
    var pos by remember { mutableStateOf("bottom") }
    var align by remember { mutableStateOf("center") }
    var format by remember { mutableStateOf("N") }
    var startText by remember { mutableStateOf("1") }
    var size by remember { mutableStateOf(12f) }
    var margin by remember { mutableStateOf(24f) }

    Spacer(Modifier.height(8.dp))
    Text("Letak:", fontSize = 13.sp); SegRow(listOf("Atas", "Bawah"), if (pos == "top") "Atas" else "Bawah") { pos = if (it == "Atas") "top" else "bottom" }
    Spacer(Modifier.height(6.dp))
    Text("Perataan:", fontSize = 13.sp); SegRow(listOf("Kiri", "Tengah", "Kanan"), align) {
        align = when (it) { "Kiri" -> "left"; "Kanan" -> "right"; else -> "center" }
    }
    Spacer(Modifier.height(6.dp))
    Text("Format:", fontSize = 13.sp); SegRow(listOf("N", "N/M", "Halaman N", "H N dari M"), format) {
        format = when (it) { "N/M" -> "N/M"; "Halaman N" -> "Halaman N"; "H N dari M" -> "Halaman N dari M"; else -> "N" }
    }
    Spacer(Modifier.height(6.dp))
    OutlinedTextField(value = startText, onValueChange = { startText = it.filter { ch -> ch.isDigit() }.take(4) }, label = { Text("Nomor awal") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(6.dp))
    Text("Ukuran: ${size.toInt()} pt", fontSize = 12.sp); Slider(value = size, onValueChange = { size = it }, valueRange = 8f..36f)
    Text("Margin: ${margin.toInt()} pt", fontSize = 12.sp); Slider(value = margin, onValueChange = { margin = it }, valueRange = 8f..72f)
    Spacer(Modifier.height(12.dp))
    Button(onClick = {
        val start = startText.toIntOrNull() ?: 1
        runTask("Menambahkan nomor halaman…") { PdfToolsEngine.addPageNumbers(context, doc.file, pos, align, format, start, size, margin, null) }
    }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.FormatListNumbered, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Beri Nomor Halaman")
    }
}

@Composable
private fun RedactPanel(
    doc: PdfDocState?, items: MutableList<AnnotItem>, busy: Boolean,
    onPick: () -> Unit, onApply: (File) -> Unit,
    runTask: (String, suspend () -> File) -> Unit
) {
    val context = LocalContext.current
    PickRow("Pilih PDF, lalu tandai area yang dihitamkan", doc?.name, busy, onPick)
    if (doc == null) { EmptyHint("Pilih satu berkas PDF untuk memulai."); return }
    var page by remember { mutableStateOf(0) }
    var sel by remember { mutableStateOf(-1) }

    Spacer(Modifier.height(8.dp))
    Text("Area yang dihitamkan akan menjadi gambar — teks aslinya hilang permanen.", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
    Spacer(Modifier.height(6.dp))
    PageNav(doc.pageCount, page, { page = it; sel = -1 })
    Spacer(Modifier.height(6.dp))
    PageAnnotator(
        bmp = doc.thumbs.getOrNull(page), allItems = items, page = page, selGlobal = sel,
        onSelect = { sel = it },
        onDrag = { gi, dx, dy -> val cur = items[gi]; items[gi] = cur.copy(fx = (cur.fx + dx).coerceIn(0f, 1f - cur.fw), fy = (cur.fy + dy).coerceIn(0f, 1f - cur.fh)) },
        onResize = { gi, dw, dh -> val cur = items[gi]; items[gi] = cur.copy(fw = (cur.fw + dw).coerceIn(0.02f, 1f - cur.fx), fh = (cur.fh + dh).coerceIn(0.02f, 1f - cur.fy)) }
    )
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        SmallBtn("Tambah Kotak", enabled = !busy) { items.add(AnnotItem(2, page, 0.1f, 0.15f, 0.4f, 0.06f, color = 0xFF000000.toInt(), mode = 0)); sel = items.lastIndex }
        if (sel in items.indices && items[sel].page == page) SmallBtn("Hapus") { items.removeAt(sel); sel = -1 }
    }
    Spacer(Modifier.height(12.dp))
    Button(onClick = {
        val regions = items.groupBy { it.page }.mapValues { e -> e.value.map { floatArrayOf(it.fx, it.fy, it.fw, it.fh) } }
        runTask("Menghitamkan…") {
            val f = PdfToolsEngine.redact(context, doc.file, regions)
            onApply(f); f
        }
    }, enabled = !busy && items.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.VisibilityOff, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Hitamkan ${items.size} Area")
    }
}

@Composable
private fun OverlayPanel(
    base: PdfDocState?, ovl: PdfDocState?, busy: Boolean,
    onPickBase: () -> Unit, onPickOverlay: () -> Unit,
    runTask: (String, suspend () -> File) -> Unit
) {
    val context = LocalContext.current
    PickRow("1. Pilih PDF dasar (mis. isi dokumen)", base?.name, busy, onPickBase)
    Spacer(Modifier.height(8.dp))
    PickRow("2. Pilih PDF overlay (mis. kop surat)", ovl?.name, busy, onPickOverlay)
    if (base == null || ovl == null) {
        EmptyHint("Pilih kedua berkas. Overlay ditumpuk di atas halaman dasar, halaman-per-halaman.")
        return
    }
    Spacer(Modifier.height(12.dp))
    Button(onClick = {
        runTask("Menumpuk overlay…") { PdfToolsEngine.overlay(context, base.file, ovl.file) }
    }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.Layers, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Buat Overlay")
    }
}

@Composable
private fun Img2PdfPanel(
    busy: Boolean,
    onPickImages: (((List<ByteArray>) -> Unit)) -> Unit,
    runTask: (String, suspend () -> File) -> Unit
) {
    val context = LocalContext.current
    var imgs by remember { mutableStateOf<List<ByteArray>>(emptyList()) }
    OutlinedButton(onClick = { onPickImages { imgs = it } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.Image, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
        Text(if (imgs.isEmpty()) "Pilih beberapa gambar" else "${imgs.size} gambar dipilih")
    }
    Spacer(Modifier.height(8.dp))
    Text("Tiap gambar jadi satu halaman, urutan sesuai pemilihan.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(12.dp))
    Button(onClick = { runTask("Mengonversi gambar ke PDF…") { PdfToolsEngine.imagesToPdf(context, imgs) } },
        enabled = !busy && imgs.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.PictureAsPdf, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Ubah ke PDF")
    }
}

@Composable
private fun Pdf2ImgPanel(
    doc: PdfDocState?, busy: Boolean, onPick: () -> Unit,
    runTask: (String, suspend () -> File) -> Unit
) {
    val context = LocalContext.current
    PickRow("Pilih PDF yang mau diubah ke gambar", doc?.name, busy, onPick)
    if (doc == null) { EmptyHint("Pilih satu berkas PDF untuk memulai."); return }
    var format by remember { mutableStateOf("png") }
    var dpi by remember { mutableStateOf("150") }
    Spacer(Modifier.height(8.dp))
    Text("Format:", fontSize = 13.sp)
    SegRow(listOf("PNG", "JPG"), if (format == "jpg") "JPG" else "PNG") { format = if (it == "JPG") "jpg" else "png" }
    Spacer(Modifier.height(6.dp))
    Text("Resolusi (DPI):", fontSize = 13.sp)
    SegRow(listOf("150", "300"), dpi) { dpi = it }
    Spacer(Modifier.height(12.dp))
    Button(onClick = { runTask("Merender ${doc.pageCount} halaman…") { PdfToolsEngine.pdfToImages(context, doc.file, format, dpi.toInt()) } },
        enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.PhotoLibrary, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Ekspor ${doc.pageCount} gambar (ZIP)")
    }
}

@Composable
private fun ExtractImgPanel(
    doc: PdfDocState?, busy: Boolean, onPick: () -> Unit,
    runTask: (String, suspend () -> File) -> Unit
) {
    val context = LocalContext.current
    PickRow("Pilih PDF untuk diambil gambarnya", doc?.name, busy, onPick)
    if (doc == null) { EmptyHint("Pilih satu berkas PDF untuk memulai."); return }
    Spacer(Modifier.height(8.dp))
    Text("Mengambil semua gambar asli yang tertanam di dalam PDF (dikemas ZIP).", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(12.dp))
    Button(onClick = { runTask("Mengekstrak gambar…") { PdfToolsEngine.extractImages(context, doc.file) } },
        enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.PictureAsPdf, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Ekstrak Gambar (ZIP)")
    }
}

@Composable
private fun OfficePanel(
    busy: Boolean,
    onPickOffice: (((File, String) -> Unit)) -> Unit,
    onPickPdf: () -> Unit,
    doc: PdfDocState?,
    runTask: (String, suspend () -> File) -> Unit
) {
    val context = LocalContext.current
    var dir by remember { mutableStateOf("o2p") }
    var officeFile by remember { mutableStateOf<File?>(null) }
    var officeKind by remember { mutableStateOf("") }
    SegRow(listOf("Office ke PDF", "PDF ke Office"), if (dir == "o2p") "Office ke PDF" else "PDF ke Office") {
        dir = if (it == "Office ke PDF") "o2p" else "p2o"
    }
    Spacer(Modifier.height(10.dp))
    if (dir == "o2p") {
        OutlinedButton(onClick = { onPickOffice { f, ext -> officeFile = f; officeKind = ext } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.FolderOpen, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
            Text(if (officeFile == null) "Pilih Word/Excel/PowerPoint" else officeFile!!.name)
        }
        Spacer(Modifier.height(6.dp))
        Text("Berbasis isi OOXML (.docx/.xlsx/.pptx). Format lama .doc/.xls/.ppt tidak didukung. Hasil mempertahankan teks, paragraf, heading, dan tabel — bukan tata letak piksel penuh.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        Button(onClick = {
            val f = officeFile ?: return@Button
            runTask("Mengonversi ke PDF…") { PdfToolsEngine.officeToPdf(context, f, officeKind) }
        }, enabled = !busy && officeFile != null, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.SyncAlt, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Buat PDF")
        }
    } else {
        PickRow("Pilih PDF untuk diubah ke Word/CSV/TXT", doc?.name, busy, onPickPdf)
        if (doc == null) { EmptyHint("Pilih satu berkas PDF untuk memulai."); return }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = { runTask("Membuat DOCX…") { PdfToolsEngine.pdfToDocx(context, doc.file) } }, enabled = !busy) { Text("DOCX") }
            OutlinedButton(onClick = { runTask("Membuat CSV…") { PdfToolsEngine.pdfToCsv(context, doc.file) } }, enabled = !busy) { Text("CSV") }
            OutlinedButton(onClick = { runTask("Membuat TXT…") { PdfToolsEngine.pdfToText(context, doc.file) } }, enabled = !busy) { Text("TXT") }
        }
    }
}

@Composable
private fun Web2PdfPanel(
    context: android.content.Context, busy: Boolean,
    setBase: (String?) -> Unit,
    runTask: (String, suspend () -> File) -> Unit
) {
    var url by remember { mutableStateOf("") }
    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Alamat web (URL)") }, placeholder = { Text("mis. https://contoh.com") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(6.dp))
    Text("HP akan memuat halaman ini lalu menyimpannya jadi PDF. Butuh koneksi internet.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(12.dp))
    Button(onClick = {
        runTask("Memuat halaman & membuat PDF…") {
            val f = UrlPdf.render(context, url)
            val t = UrlPdf.lastTitle
            setBase(if (t.isNotEmpty()) t else pdfBaseFromUrl(url))
            f
        }
    },
        enabled = !busy && url.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.Language, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Simpan Halaman ke PDF")
    }
}

@Composable
private fun CreatePdfPanel(
    busy: Boolean,
    runTask: (String, suspend () -> File) -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var template by remember { mutableStateOf("kosong") }
    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Judul") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(8.dp))
    Text("Templat:", fontSize = 13.sp)
    SegRow(listOf("Kosong", "Kerangka", "Surat"), template.replaceFirstChar { it.uppercase() }) { template = it.lowercase() }
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Isi dokumen") }, minLines = 6, modifier = Modifier.fillMaxWidth())
    if (template == "outline") Text("Baris diawali # menjadi judul bagian.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(12.dp))
    Button(onClick = { runTask("Membuat PDF…") { PdfToolsEngine.createPdf(context, title, body, template) } },
        enabled = !busy && (title.isNotBlank() || body.isNotBlank()), modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.NoteAdd, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Buat PDF")
    }
}

// ---------------------------------------------------------------------------
// BATCH KONVERSI-2: Kompres, Optimasi-web, Lindungi, Buka kunci, OCR, Bandingkan
// ---------------------------------------------------------------------------

@Composable
private fun CompressPanel(
    doc: PdfDocState?, busy: Boolean, onPick: () -> Unit,
    runTask: (String, suspend () -> File) -> Unit
) {
    val context = LocalContext.current
    PickRow("Pilih PDF yang mau dikompres", doc?.name, busy, onPick)
    if (doc == null) { EmptyHint("Pilih satu berkas PDF untuk memulai."); return }
    var quality by remember { mutableStateOf(60f) }
    val kb = doc.file.length() / 1024
    Spacer(Modifier.height(8.dp))
    Text(if (kb > 1024) "Ukuran awal: ${"%.1f".format(kb / 1024.0)} MB" else "Ukuran awal: $kb KB", fontSize = 13.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(6.dp))
    Text("Kualitas gambar: ${quality.toInt()}%", fontSize = 12.sp)
    Slider(value = quality, onValueChange = { quality = it }, valueRange = 30f..90f)
    Text("Semakin rendah kualitas, semakin kecil ukuran. Teks tetap tajam — hanya gambar yang dipadatkan.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(12.dp))
    Button(onClick = { runTask("Mengompres…") { PdfToolsEngine.compressPdf(context, doc.file, quality.toInt()) } },
        enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.Compress, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Kompres PDF")
    }
}

@Composable
private fun OptimizeWebPanel(
    doc: PdfDocState?, busy: Boolean, onPick: () -> Unit,
    runTask: (String, suspend () -> File) -> Unit
) {
    val context = LocalContext.current
    PickRow("Pilih PDF untuk dioptimasi", doc?.name, busy, onPick)
    if (doc == null) { EmptyHint("Pilih satu berkas PDF untuk memulai."); return }
    Spacer(Modifier.height(8.dp))
    Text("Menyusun ulang berkas & memadatkan gambar agar lebih ringan dimuat lewat peramban.", fontSize = 12.sp)
    Spacer(Modifier.height(4.dp))
    Text("Catatan: engine offline tidak membuat berkas \"linearized\" (Fast Web View) sungguhan — ini optimasi ukuran & struktur.", fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
    Spacer(Modifier.height(12.dp))
    Button(onClick = { runTask("Mengoptimasi…") { PdfToolsEngine.optimizeForWeb(context, doc.file) } },
        enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.Speed, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Optimasi untuk Web")
    }
}

@Composable
private fun ProtectPanel(
    doc: PdfDocState?, busy: Boolean, onPick: () -> Unit,
    runTask: (String, suspend () -> File) -> Unit
) {
    val context = LocalContext.current
    PickRow("Pilih PDF yang mau dikunci", doc?.name, busy, onPick)
    if (doc == null) { EmptyHint("Pilih satu berkas PDF untuk memulai."); return }
    var userPw by remember { mutableStateOf("") }
    var ownerPw by remember { mutableStateOf("") }
    var allowPrint by remember { mutableStateOf(true) }
    var allowCopy by remember { mutableStateOf(false) }
    var allowModify by remember { mutableStateOf(false) }
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(value = userPw, onValueChange = { userPw = it }, label = { Text("Kata sandi pembuka") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(6.dp))
    OutlinedTextField(value = ownerPw, onValueChange = { ownerPw = it }, label = { Text("Kata sandi pemilik (opsional)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(10.dp))
    Text("Izinkan:", fontSize = 13.sp, fontWeight = FontWeight.Medium)
    Row(verticalAlignment = Alignment.CenterVertically) { Switch(checked = allowPrint, onCheckedChange = { allowPrint = it }); Spacer(Modifier.width(8.dp)); Text("Mencetak") }
    Row(verticalAlignment = Alignment.CenterVertically) { Switch(checked = allowCopy, onCheckedChange = { allowCopy = it }); Spacer(Modifier.width(8.dp)); Text("Menyalin teks") }
    Row(verticalAlignment = Alignment.CenterVertically) { Switch(checked = allowModify, onCheckedChange = { allowModify = it }); Spacer(Modifier.width(8.dp)); Text("Mengubah / anotasi") }
    Spacer(Modifier.height(6.dp))
    Text("Enkripsi 128-bit. Pembuka wajib untuk membaca; batasan di atas mengatur apa yang boleh dilakukan setelah terbuka.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(12.dp))
    Button(onClick = {
        runTask("Mengunci PDF…") { PdfToolsEngine.protectPdf(context, doc.file, userPw, ownerPw, allowPrint, allowCopy, allowModify) }
    }, enabled = !busy && (userPw.isNotEmpty() || ownerPw.isNotEmpty()), modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.Lock, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Lindungi PDF")
    }
}

@Composable
private fun UnlockPanel(
    doc: PdfDocState?, busy: Boolean, onPick: () -> Unit,
    runTask: (String, suspend () -> File) -> Unit
) {
    val context = LocalContext.current
    PickRow("Pilih PDF terkunci", doc?.name, busy, onPick)
    if (doc == null) { EmptyHint("Pilih satu berkas PDF untuk memulai."); return }
    var pw by remember { mutableStateOf("") }
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(value = pw, onValueChange = { pw = it }, label = { Text("Kata sandi") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(6.dp))
    Text("Menghapus kata sandi & batasan. Jika PDF hanya dibatasi hak aksesnya (tanpa sandi buka), coba kosongkan lalu jalankan.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(12.dp))
    Button(onClick = { runTask("Membuka kunci…") { PdfToolsEngine.unlockPdf(context, doc.file, pw) } },
        enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.LockOpen, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Buka Kunci PDF")
    }
}

@Composable
private fun OcrPanel(
    doc: PdfDocState?, busy: Boolean, onPick: () -> Unit,
    runTask: (String, suspend () -> File) -> Unit
) {
    val context = LocalContext.current
    PickRow("Pilih PDF hasil scan/foto", doc?.name, busy, onPick)
    if (doc == null) { EmptyHint("Pilih satu berkas PDF untuk memulai."); return }
    var dpi by remember { mutableStateOf("200") }
    Spacer(Modifier.height(8.dp))
    Text("Resolusi baca (DPI):", fontSize = 13.sp)
    SegRow(listOf("150", "200", "300"), dpi) { dpi = it }
    Spacer(Modifier.height(6.dp))
    Text("Pengenalan teks berjalan on-device (offline). Teks hasil baca ditambahkan sebagai lapisan tak terlihat supaya bisa diseleksi, disalin, dan dicari.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(12.dp))
    Button(onClick = { runTask("Membaca teks ${doc.pageCount} halaman…") { PdfToolsEngine.ocrPdf(context, doc.file, dpi.toInt()) } },
        enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.DocumentScanner, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Jalankan OCR")
    }
}

@Composable
private fun ComparePanel(
    a: Pair<File, String>?, b: Pair<File, String>?, busy: Boolean,
    onPickA: () -> Unit, onPickB: () -> Unit, onCompare: () -> Unit
) {
    PickRow("1. PDF versi awal (A)", a?.second, busy, onPickA)
    Spacer(Modifier.height(8.dp))
    PickRow("2. PDF versi banding (B)", b?.second, busy, onPickB)
    if (a == null || b == null) { EmptyHint("Pilih kedua PDF. Perbandingan berbasis teks per halaman."); return }
    Spacer(Modifier.height(12.dp))
    Button(onClick = onCompare, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.CompareArrows, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Bandingkan")
    }
}
