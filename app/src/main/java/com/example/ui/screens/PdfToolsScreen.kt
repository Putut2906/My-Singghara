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

    // Hasil.
    var busy by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var resultFile by remember { mutableStateOf<File?>(null) }
    var resultFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var pendingSave by remember { mutableStateOf<File?>(null) }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val src = pendingSave
        if (uri != null && src != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            src.inputStream().use { it.copyTo(out) }
                        }
                    }
                    statusMsg = "Tersimpan."
                }.onFailure { statusMsg = "Gagal menyimpan: ${it.message}" }
                pendingSave = null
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
            Spacer(Modifier.height(16.dp))
            ResultCard(
                name = rf.name,
                onSave = { pendingSave = rf; saveLauncher.launch(suggestName(tool, rf)) },
                onShare = { shareFile(context, rf) },
                onDismiss = { resultFile = null }
            )
        }

        // Hasil banyak (Pisahkan).
        if (resultFiles.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text("Hasil pemisahan (${resultFiles.size})", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(Modifier.height(8.dp))
            resultFiles.forEachIndexed { idx, f ->
                ResultCard(
                    name = "Bagian ${idx + 1} • ${f.name}",
                    onSave = { pendingSave = f; saveLauncher.launch("bagian_${idx + 1}.pdf") },
                    onShare = { shareFile(context, f) },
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

private fun shareFile(context: android.content.Context, file: File) {
    try {
        val authority = "${context.packageName}.fileprovider"
        val uri = androidx.core.content.FileProvider.getUriForFile(context, authority, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Bagikan PDF"))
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

private fun suggestName(tool: String, file: File): String {
    val base = when (tool) {
        "pdf_merge" -> "gabungan.pdf"
        "pdf_split" -> "bagian.pdf"
        "pdf_reorder" -> "diatur_ulang.pdf"
        "pdf_delete" -> "dihapus.pdf"
        "pdf_extract" -> "ekstrak.pdf"
        "pdf_rotate" -> "diputar.pdf"
        else -> file.name
    }
    return base
}

private fun pdfToolTitle(tool: String): String = when (tool) {
    "pdf_merge" -> "Gabungkan PDF"
    "pdf_split" -> "Pisahkan PDF"
    "pdf_reorder" -> "Atur Ulang Halaman PDF"
    "pdf_delete" -> "Hapus Halaman PDF"
    "pdf_extract" -> "Ekstrak Halaman PDF"
    "pdf_rotate" -> "Putar Halaman PDF"
    else -> "PDF Tools"
}

private fun pdfToolDesc(tool: String): String = when (tool) {
    "pdf_merge" -> "Satukan beberapa PDF jadi satu dokumen sesuai urutan."
    "pdf_split" -> "Pecah satu PDF jadi beberapa berkas per rentang atau per halaman."
    "pdf_reorder" -> "Ubah urutan halaman dengan seret & lepas."
    "pdf_delete" -> "Buang halaman yang tidak diperlukan."
    "pdf_extract" -> "Ambil halaman tertentu jadi PDF baru."
    "pdf_rotate" -> "Putar halaman 90°/180° untuk memperbaiki orientasi."
    else -> "Kelola berkas PDF sepenuhnya offline."
}

private fun pdfToolIcon(tool: String): ImageVector = when (tool) {
    "pdf_merge" -> Icons.Default.CallMerge
    "pdf_split" -> Icons.Default.CallSplit
    "pdf_reorder" -> Icons.Default.SwapVert
    "pdf_delete" -> Icons.Default.Delete
    "pdf_extract" -> Icons.Default.FileDownload
    "pdf_rotate" -> Icons.Default.RotateRight
    else -> Icons.Default.PictureAsPdf
}
