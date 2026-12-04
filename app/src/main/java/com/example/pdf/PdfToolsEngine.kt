package com.example.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import com.tom_roush.pdfbox.multipdf.Overlay
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.HashMap
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import android.util.Xml
import org.xmlpull.v1.XmlPullParser

// ---------------------------------------------------------------------------
// Tipe data anotasi untuk alat Sunting / Watermark / Nomor halaman / Redaksi.
// Koordinat memakai FRAKSI (0f..1f) terhadap halaman SEBAGAIMANA DITAMPILKAN
// (x dari kiri, y dari ATAS) — sama dengan ruang gambar pratinjau, sehingga
// pemanggil tidak perlu tahu soal rotasi halaman.
// ---------------------------------------------------------------------------

/** Satu anotasi. kind: 0=teks, 1=gambar, 2=persegi/garis, 3=coretan-garis. */
data class PdfAnnot(
    val kind: Int,
    val page: Int,
    val x: Float,
    val y: Float,
    val w: Float = 0f,
    val h: Float = 0f,
    val text: String = "",
    val fontSize: Float = 14f,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val rotate: Int = 0,
    val alpha: Float = 1f,
    val r: Int = 0,
    val g: Int = 0,
    val b: Int = 0,
    val lineWidth: Float = 2f,
    val mode: Int = 0,          // kind=2: 0=isi,1=garis,2=highlight,3=coretan(strike),4=garis-bawah
    val imageBytes: ByteArray? = null
)

/** Satu kotak redaksi: [fxTopLeft, fyTopLeft, fWidth, fHeight] (fraksi, y dari atas). */
typealias RedactBox = FloatArray

/** Satu baris hasil bandingkan: type 0 = sama, 1 = hanya di A (dihapus), 2 = hanya di B (ditambah). */
data class DiffLine(val type: Int, val text: String)

/** Perbandingan satu halaman. */
data class DiffPage(val page: Int, val changed: Boolean, val lines: List<DiffLine>)

/** Hasil bandingkan dua PDF. */
data class PdfDiff(val pages: List<DiffPage>, val changedCount: Int, val pagesA: Int, val pagesB: Int)

/**
 * Mesin PDF Tools 100% offline.
 *
 * Dipakai oleh DUA sisi sekaligus:
 *  - layar mobile (com.example.ui.screens.PdfToolsScreen), dan
 *  - Web Connect (endpoint /api/pdf di LocalHttpServer) — karena server HTTP-nya
 *    berjalan DI HP, browser PC cukup memanggil fungsi di sini lewat HTTP.
 *
 * Pembagian tanggung jawab:
 *  - android.graphics.pdf.PdfRenderer (bawaan Android, API 21+) dipakai HANYA untuk
 *    membaca jumlah halaman + me-render thumbnail jadi Bitmap. Tidak bisa mengedit.
 *  - com.tom_roush.pdfbox (pdfbox-android) dipakai untuk SEMUA operasi tulis/edit
 *    (gabungkan, pisah, atur ulang, hapus, ekstrak, putar).
 *
 * Semua operasi bekerja pada file nyata di cacheDir: input dari content:// disalin
 * dulu ke cache (PdfRenderer & pdfbox keduanya butuh file yang bisa di-seek), hasil
 * ditulis ke file cache baru lalu dikembalikan. Pemanggil yang memutuskan menyimpan
 * (SAF) atau membagikan (FileProvider).
 */
object PdfToolsEngine {

    private const val TAG = "PdfToolsEngine"

    /** Direktori kerja cache untuk PDF Tools. */
    private fun workDir(context: Context): File {
        val dir = File(context.cacheDir, "pdf_tools")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /**
     * Salin berkas dari content:// (hasil picker) ke file cache agar bisa dibaca
     * PdfRenderer & pdfbox. Mengembalikan file cache yang baru dibuat.
     */
    fun importUriToCache(context: Context, uri: Uri): File {
        val out = File(workDir(context), "in_" + System.currentTimeMillis() + "_" + (uri.lastPathSegment?.hashCode()?.and(0x7fffffff) ?: 0) + ".pdf")
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Gagal membuka URI: $uri" }
            FileOutputStream(out).use { output -> input.copyTo(output) }
        }
        return out
    }

    /** Salin URI ke cache dengan ekstensi tertentu (untuk berkas Office). */
    fun importUriToCacheExt(context: Context, uri: Uri, ext: String): File {
        val out = File(workDir(context), "in_" + System.currentTimeMillis() + "." + ext)
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Gagal membuka URI: $uri" }
            FileOutputStream(out).use { output -> input.copyTo(output) }
        }
        return out
    }

    /** Ambil nama berkas tampil (untuk label) dari URI, fallback ke nama cache. */
    fun displayName(context: Context, uri: Uri): String {
        var name: String? = null
        try {
            val cursor = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val idx = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) name = it.getString(idx)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "displayName gagal: ${e.message}")
        }
        return name ?: (uri.lastPathSegment ?: "berkas.pdf")
    }

    /** Jumlah halaman sebuah PDF (via PdfRenderer, read-only). */
    fun pageCount(file: File): Int {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { return it.pageCount }
        }
    }

    /**
     * Render SEMUA halaman jadi thumbnail setinggi-lebar maksimum [maxW] px.
     * Daftar seukuran jumlah halaman; entri null bila satu halaman gagal dirender.
     * Bukan thread-safe: panggil dari satu utas latar pada satu waktu.
     */
    fun renderThumbnails(file: File, maxW: Int = 320): List<Bitmap?> {
        val result = ArrayList<Bitmap?>()
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                for (i in 0 until renderer.pageCount) {
                    var page: PdfRenderer.Page? = null
                    try {
                        page = renderer.openPage(i)
                        val ratio = maxW.toFloat() / page.width.toFloat()
                        val w = maxW
                        val h = (page.height.toFloat() * ratio).toInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        result.add(bmp)
                    } catch (e: Throwable) {
                        Log.w(TAG, "thumbnail halaman $i gagal: ${e.message}")
                        result.add(null)
                    } finally {
                        page?.close()
                    }
                }
            }
        }
        return result
    }

    // ---------------------------------------------------------------------
    // Operasi tulis (pdfbox-android). Setiap fungsi mengembalikan File hasil
    // di cacheDir; pemanggil menyimpan/membagikannya.
    // ---------------------------------------------------------------------

    /** 1) GABUNGKAN: satukan beberapa PDF jadi satu, sesuai urutan [inputs]. */
    fun merge(context: Context, inputs: List<File>): File {
        require(inputs.isNotEmpty()) { "Minimal satu berkas PDF." }
        val out = newOutputFile(context, "gabungan")
        val loaded = ArrayList<PDDocument>()
        val dest = PDDocument()
        try {
            for (f in inputs) {
                val src = PDDocument.load(f)
                loaded.add(src)
                for (i in 0 until src.numberOfPages) dest.importPage(src.getPage(i))
            }
            dest.save(out)
        } finally {
            dest.close()
            loaded.forEach { runCatching { it.close() } }
        }
        return out
    }

    /**
     * 2) PISAHKAN per rentang: kembalikan SATU file untuk tiap rentang di [ranges].
     * [ranges] adalah daftar IntRange inklusif berbasis indeks 0.
     */
    fun splitByRanges(context: Context, input: File, ranges: List<IntRange>): List<File> {
        require(ranges.isNotEmpty()) { "Tentukan minimal satu rentang halaman." }
        val total = pageCount(input)
        val outFiles = ArrayList<File>()
        val src = PDDocument.load(input)
        try {
            for ((idx, range) in ranges.withIndex()) {
                val start = range.first.coerceIn(0, total - 1)
                val end = range.last.coerceIn(0, total - 1)
                if (start > end) continue
                val part = PDDocument()
                try {
                    for (p in start..end) part.importPage(src.getPage(p))
                    val out = newOutputFile(context, "bagian_${idx + 1}")
                    part.save(out)
                    outFiles.add(out)
                } finally {
                    part.close()
                }
            }
        } finally {
            src.close()
        }
        return outFiles
    }

    /** 2b) PISAHKAN per halaman: tiap halaman jadi file sendiri. */
    fun splitEveryPage(context: Context, input: File): List<File> {
        val total = pageCount(input)
        val outFiles = ArrayList<File>()
        val src = PDDocument.load(input)
        try {
            for (p in 0 until total) {
                val part = PDDocument()
                try {
                    part.importPage(src.getPage(p))
                    val out = newOutputFile(context, "hal_${p + 1}")
                    part.save(out)
                    outFiles.add(out)
                } finally {
                    part.close()
                }
            }
        } finally {
            src.close()
        }
        return outFiles
    }

    /**
     * 3) ATUR ULANG: susun halaman sesuai [order] (daftar indeks 0-based hasil drag).
     * Panjang [order] harus sama dengan jumlah halaman.
     */
    fun reorder(context: Context, input: File, order: List<Int>): File {
        val out = newOutputFile(context, "diatur_ulang")
        val src = PDDocument.load(input)
        val dest = PDDocument()
        try {
            val total = src.numberOfPages
            for (i in order) {
                if (i in 0 until total) dest.importPage(src.getPage(i))
            }
            dest.save(out)
        } finally {
            dest.close(); src.close()
        }
        return out
    }

    /** 4) HAPUS: buang halaman yang indeksnya ada di [toDelete] (0-based). */
    fun deletePages(context: Context, input: File, toDelete: Set<Int>): File {
        val out = newOutputFile(context, "dihapus")
        val doc = PDDocument.load(input)
        try {
            val total = doc.numberOfPages
            // Hapus dari indeks terbesar agar indeks lain tidak bergeser.
            for (i in toDelete.filter { it in 0 until total }.sortedDescending()) {
                doc.removePage(i)
            }
            require(doc.numberOfPages > 0) { "Tidak boleh menghapus semua halaman." }
            doc.save(out)
        } finally {
            doc.close()
        }
        return out
    }

    /** 5) EKSTRAK: simpan hanya halaman pada [keep] (0-based, urut) jadi PDF baru. */
    fun extractPages(context: Context, input: File, keep: List<Int>): File {
        require(keep.isNotEmpty()) { "Pilih minimal satu halaman untuk diekstrak." }
        val out = newOutputFile(context, "ekstrak")
        val src = PDDocument.load(input)
        val dest = PDDocument()
        try {
            val total = src.numberOfPages
            for (i in keep) if (i in 0 until total) dest.importPage(src.getPage(i))
            dest.save(out)
        } finally {
            dest.close(); src.close()
        }
        return out
    }

    /**
     * 6) PUTAR: [rotations] memetakan indeks halaman (0-based) ke delta derajat
     * (90/180/270). Halaman tanpa entri tidak berubah.
     */
    fun rotate(context: Context, input: File, rotations: Map<Int, Int>): File {
        val out = newOutputFile(context, "diputar")
        val doc = PDDocument.load(input)
        try {
            val total = doc.numberOfPages
            for ((i, delta) in rotations) {
                if (i !in 0 until total) continue
                val page = doc.getPage(i)
                val norm = ((delta % 360) + 360) % 360
                page.rotation = (((page.rotation + norm) % 360) + 360) % 360
            }
            doc.save(out)
        } finally {
            doc.close()
        }
        return out
    }

    /** Putar SEMUA halaman dengan delta yang sama (jalan pintas UI). */
    fun rotateAll(context: Context, input: File, delta: Int): File {
        val total = pageCount(input)
        return rotate(context, input, (0 until total).associateWith { delta })
    }

    // -------------------------------------------------------------------
    // 7) SUNTING: tempel anotasi (teks / gambar / persegi / garis) di atas
    //    halaman. Posisi memakai fraksi tampil (x kiri, y ATAS) -> aman untuk
    //    halaman yang dirotasi karena dikonversi via toUser().
    // -------------------------------------------------------------------
    fun applyAnnotations(context: Context, input: File, annots: List<PdfAnnot>): File {
        require(annots.isNotEmpty()) { "Tidak ada anotasi untuk diterapkan." }
        val out = newOutputFile(context, "sunting")
        val doc = PDDocument.load(input)
        try {
            val total = doc.numberOfPages
            val byPage = HashMap<Int, MutableList<PdfAnnot>>()
            for (a in annots) {
                if (a.page !in 0 until total) continue
                byPage.getOrPut(a.page) { ArrayList() }.add(a)
            }
            for ((pi, list) in byPage) {
                val page = doc.getPage(pi)
                val cs = PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true)
                try {
                    for (a in list) drawAnnot(doc, cs, a, page)
                } finally {
                    cs.close()
                }
            }
            doc.save(out)
        } finally {
            doc.close()
        }
        return out
    }

    private fun drawAnnot(doc: PDDocument, cs: PDPageContentStream, a: PdfAnnot, page: PDPage) {
        val (dw, dh) = displayedDims(page)
        val rot = ((page.rotation % 360) + 360) % 360
        cs.saveGraphicsState()
        try {
            when (a.kind) {
                0 -> { // teks
                    if (a.text.isEmpty()) return
                    val (x, y) = toUser(a.x, a.y + a.fontSize / dh, dw, dh, rot)
                    cs.beginText()
                    cs.setFont(fontFor(a.bold, a.italic), a.fontSize)
                    cs.setNonStrokingColor(a.r, a.g, a.b)
                    if (a.alpha < 1f) cs.setGraphicsStateParameters(alphaState(a.alpha))
                    if (a.rotate != 0) {
                        val m = Matrix()
                        m.translate(x, y)
                        m.rotate(Math.toRadians(a.rotate.toDouble()))
                        cs.setTextMatrix(m)
                    } else {
                        cs.setTextMatrix(1.0, 0.0, 0.0, 1.0, x.toDouble(), y.toDouble())
                    }
                    cs.drawString(a.text)
                    cs.endText()
                }
                1 -> { // gambar (mis. tanda tangan dari PNG)
                    val bytes = a.imageBytes ?: return
                    val img = PDImageXObject.createFromByteArray(doc, bytes, "annot")
                    val (x, y) = toUser(a.x, a.y + a.h, dw, dh, rot)
                    if (a.alpha < 1f) cs.setGraphicsStateParameters(alphaState(a.alpha))
                    cs.drawImage(img, x, y, a.w * dw, a.h * dh)
                }
                2 -> { // persegi / highlight / coretan
                    val (x, y) = toUser(a.x, a.y + a.h, dw, dh, rot)
                    val w = a.w * dw
                    val h = a.h * dh
                    cs.setNonStrokingColor(a.r, a.g, a.b)
                    cs.setStrokingColor(a.r, a.g, a.b)
                    if (a.alpha < 1f) cs.setGraphicsStateParameters(alphaState(a.alpha))
                    when (a.mode) {
                        1 -> { cs.setLineWidth(a.lineWidth); cs.addRect(x, y, w, h); cs.stroke() }
                        3 -> { cs.setLineWidth(a.lineWidth); cs.addLine(x, y + h / 2f, x + w, y + h / 2f); cs.stroke() }
                        4 -> { cs.setLineWidth(a.lineWidth); cs.addLine(x, y, x + w, y); cs.stroke() }
                        else -> { cs.addRect(x, y, w, h); cs.fill() } // 0 isi, 2 highlight
                    }
                }
                3 -> { // garis bebas (dua titik)
                    val (x1, y1) = toUser(a.x, a.y, dw, dh, rot)
                    val (x2, y2) = toUser(a.x + a.w, a.y + a.h, dw, dh, rot)
                    cs.setStrokingColor(a.r, a.g, a.b)
                    cs.setLineWidth(a.lineWidth)
                    if (a.alpha < 1f) cs.setGraphicsStateParameters(alphaState(a.alpha))
                    cs.addLine(x1, y1, x2, y2)
                    cs.stroke()
                }
            }
        } finally {
            cs.restoreGraphicsState()
        }
    }

    // -------------------------------------------------------------------
    // 8) HITAMKAN (redaksi): halaman yang diberi kotak dirender jadi gambar,
    //    kotak hitam digambar, lalu halaman diganti -> teks asli hilang permanen.
    // -------------------------------------------------------------------
    fun redact(context: Context, input: File, regionsByPage: Map<Int, List<RedactBox>>): File {
        val targets = regionsByPage.filter { it.value.isNotEmpty() }
        require(targets.isNotEmpty()) { "Tandai minimal satu area untuk dihitamkan." }
        val out = newOutputFile(context, "dihitamkan")
        val src = PDDocument.load(input)
        val dest = PDDocument()
        try {
            val total = src.numberOfPages
            ParcelFileDescriptor.open(input, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    for (i in 0 until total) {
                        val boxes = targets[i]
                        if (boxes == null) {
                            dest.importPage(src.getPage(i))
                        } else {
                            val bmp = renderPageBitmap(renderer, i, 1600)
                            val cw = bmp.width.toFloat()
                            val ch = bmp.height.toFloat()
                            val canvas = android.graphics.Canvas(bmp)
                            val paint = android.graphics.Paint()
                            paint.color = Color.BLACK
                            for (bx in boxes) {
                                val l = bx[0].coerceIn(0f, 1f) * cw
                                val t = bx[1].coerceIn(0f, 1f) * ch
                                val r = (bx[0] + bx[2]).coerceIn(0f, 1f) * cw
                                val bt = (bx[1] + bx[3]).coerceIn(0f, 1f) * ch
                                canvas.drawRect(l, t, r, bt, paint)
                            }
                            val img = JPEGFactory.createFromImage(dest, bmp, 0.9f)
                            val (dw, dh) = displayedDims(src.getPage(i))
                            val newPage = PDPage(PDRectangle(dw, dh))
                            dest.addPage(newPage)
                            val cs = PDPageContentStream(dest, newPage)
                            try {
                                cs.drawImage(img, 0f, 0f, dw, dh)
                            } finally {
                                cs.close()
                            }
                            bmp.recycle()
                        }
                    }
                }
            }
            require(dest.numberOfPages > 0) { "Dokumen kosong." }
            dest.save(out)
        } finally {
            dest.close(); src.close()
        }
        return out
    }

    private fun renderPageBitmap(renderer: PdfRenderer, index: Int, maxDim: Int): Bitmap {
        var page: PdfRenderer.Page? = null
        try {
            page = renderer.openPage(index)
            val ratio = minOf(1f, maxDim.toFloat() / maxOf(page.width, page.height).toFloat())
            val w = (page.width * ratio).toInt().coerceAtLeast(1)
            val h = (page.height * ratio).toInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            return bmp
        } finally {
            page?.close()
        }
    }

    // -------------------------------------------------------------------
    // 9) OVERLAY: tumpuk base + overlay halaman-per-halaman (vektor asli).
    // -------------------------------------------------------------------
    fun overlay(context: Context, base: File, overlayFile: File): File {
        val out = newOutputFile(context, "overlay")
        val baseDoc = PDDocument.load(base)
        val ovlDoc = PDDocument.load(overlayFile)
        val ovl = Overlay()
        try {
            ovl.setInputPDF(baseDoc)
            ovl.setDefaultOverlayPDF(ovlDoc)
            val result = ovl.overlay(HashMap<Int, String>())
            try {
                result.save(out)
            } finally {
                if (result !== baseDoc) runCatching { result.close() }
            }
        } finally {
            runCatching { ovl.close() }
            runCatching { baseDoc.close() }
            runCatching { ovlDoc.close() }
        }
        return out
    }

    // -------------------------------------------------------------------
    // 10) NOMOR HALAMAN (header/footer).
    // -------------------------------------------------------------------
    fun addPageNumbers(
        context: Context, input: File, position: String, align: String,
        format: String, start: Int, fontSize: Float, margin: Float,
        pages: Set<Int>?
    ): File {
        val out = newOutputFile(context, "nomor_halaman")
        val doc = PDDocument.load(input)
        try {
            val total = doc.numberOfPages
            val font = PDType1Font.HELVETICA
            for (i in 0 until total) {
                if (pages != null && i !in pages) continue
                val page = doc.getPage(i)
                val (dw, dh) = displayedDims(page)
                val rot = ((page.rotation % 360) + 360) % 360
                val n = start + i
                val label = ascii(when (format) {
                    "N/M" -> "$n/$total"
                    "Halaman N" -> "Halaman $n"
                    "Halaman N dari M" -> "Halaman $n dari $total"
                    else -> "$n"
                })
                val textW = font.getStringWidth(label) / 1000f * fontSize
                val fx = when (align) {
                    "left" -> margin / dw
                    "right" -> (dw - margin - textW) / dw
                    else -> (dw - textW) / 2f / dw
                }
                val fy = if (position == "top") margin / dh else (dh - margin - fontSize) / dh
                val cs = PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true)
                try {
                    val (x, y) = toUser(fx, fy, dw, dh, rot)
                    cs.beginText()
                    cs.setFont(font, fontSize)
                    cs.setNonStrokingColor(0, 0, 0)
                    cs.setTextMatrix(1.0, 0.0, 0.0, 1.0, x.toDouble(), y.toDouble())
                    cs.drawString(label)
                    cs.endText()
                } finally {
                    cs.close()
                }
            }
            doc.save(out)
        } finally {
            doc.close()
        }
        return out
    }

    // -------------------------------------------------------------------
    // 11) WATERMARK: teks (transparan, miring) dan/atau gambar, per halaman
    //    atau semua halaman.
    // -------------------------------------------------------------------
    fun addWatermark(
        context: Context, input: File, text: String, imageBytes: ByteArray?,
        fontSize: Float, alpha: Float, rotate: Int, position: String,
        r: Int, g: Int, b: Int, pages: Set<Int>?
    ): File {
        val out = newOutputFile(context, "watermark")
        val doc = PDDocument.load(input)
        try {
            val total = doc.numberOfPages
            val font = PDType1Font.HELVETICA_BOLD
            val safeAlpha = alpha.coerceIn(0.05f, 1f)
            val img = if (imageBytes != null && imageBytes.isNotEmpty())
                PDImageXObject.createFromByteArray(doc, imageBytes, "watermark") else null
            for (i in 0 until total) {
                if (pages != null && i !in pages) continue
                val page = doc.getPage(i)
                val (dw, dh) = displayedDims(page)
                val rot = ((page.rotation % 360) + 360) % 360
                val cs = PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true)
                try {
                    cs.saveGraphicsState()
                    cs.setGraphicsStateParameters(alphaState(safeAlpha))
                    if (img != null) {
                        val iw = dw * 0.5f
                        val ih = iw * (img.height.toFloat() / img.width.toFloat())
                        val (ax, ay) = anchorPoint(position, dw, dh, iw, ih)
                        val (cx, cy) = dispBLToUser(ax, ay, dw, dh, rot)
                        cs.drawImage(img, cx, cy, iw, ih)
                    }
                    if (text.isNotEmpty()) {
                        val t = ascii(text)
                        val tw = font.getStringWidth(t) / 1000f * fontSize
                        val (ax, ay) = anchorPoint(position, dw, dh, tw, fontSize)
                        val (cx, cy) = dispBLToUser(ax, ay, dw, dh, rot)
                        cs.beginText()
                        cs.setFont(font, fontSize)
                        cs.setNonStrokingColor(r, g, b)
                        val m = Matrix()
                        m.translate(cx, cy)
                        m.rotate(Math.toRadians(rotate.toDouble()))
                        cs.setTextMatrix(m)
                        cs.drawString(t)
                        cs.endText()
                    }
                    cs.restoreGraphicsState()
                } finally {
                    cs.close()
                }
            }
            doc.save(out)
        } finally {
            doc.close()
        }
        return out
    }

    // -------------------------------------------------------------------
    // 12) TANDA TANGAN: tempel gambar tanda tangan ke halaman pada anchor.
    // -------------------------------------------------------------------
    fun addSignature(
        context: Context, input: File, imageBytes: ByteArray, page: Int,
        position: String, widthFrac: Float, margin: Float
    ): File {
        require(imageBytes.isNotEmpty()) { "Gambar tanda tangan kosong." }
        val out = newOutputFile(context, "ditandatangani")
        val doc = PDDocument.load(input)
        try {
            val total = doc.numberOfPages
            val p = page.coerceIn(0, total - 1)
            val pdPage = doc.getPage(p)
            val (dw, dh) = displayedDims(pdPage)
            val rot = ((pdPage.rotation % 360) + 360) % 360
            val img = PDImageXObject.createFromByteArray(doc, imageBytes, "signature")
            val w = widthFrac.coerceIn(0.05f, 1f) * dw
            val h = w * (img.height.toFloat() / img.width.toFloat())
            val (ux, uy) = anchorUser(position, dw, dh, w, h, margin)
            val (x, y) = dispBLToUser(ux, uy, dw, dh, rot)
            val cs = PDPageContentStream(doc, pdPage, PDPageContentStream.AppendMode.APPEND, true, true)
            try {
                cs.drawImage(img, x, y, w, h)
            } finally {
                cs.close()
            }
            doc.save(out)
        } finally {
            doc.close()
        }
        return out
    }

    // -------------------------------------------------------------------
    // Helper koordinat & font.
    // -------------------------------------------------------------------

    // anchorPoint: posisi (kiri-bawah) dalam ruang TAMPIL dari fraksi.
    private fun anchorPoint(position: String, dw: Float, dh: Float, w: Float, h: Float): Pair<Float, Float> {
        val (fx, fyTop) = when (position) {
            "top-left" -> Pair(0.05f, 0.05f)
            "top-right" -> Pair(0.95f - w / dw, 0.05f)
            "bottom-left" -> Pair(0.05f, 0.95f - h / dh)
            "bottom-right" -> Pair(0.95f - w / dw, 0.95f - h / dh)
            else -> Pair((dw - w) / 2f / dw, (dh - h) / 2f / dh) // center
        }
        return Pair(fx * dw, (1f - fyTop) * dh - h)
    }

    // anchorUser: posisi (kiri-bawah) LANGSUNG dalam user space untuk halaman R=0.
    private fun anchorUser(position: String, dw: Float, dh: Float, w: Float, h: Float, margin: Float): Pair<Float, Float> {
        val x = when (position) {
            "bottom-left", "top-left" -> margin
            "bottom-right", "top-right" -> dw - margin - w
            else -> (dw - w) / 2f
        }
        val y = when (position) {
            "top-left", "top-right" -> dh - margin - h
            else -> margin
        }
        return Pair(x, y)
    }

    /** Titik KIRI-BAWAH dalam ruang tampil -> koordinat PDF user space (rotasi aman). */
    private fun dispBLToUser(dx: Float, dyBottom: Float, dw: Float, dh: Float, rot: Int): Pair<Float, Float> {
        return toUser(dx / dw, 1f - dyBottom / dh, dw, dh, rot)
    }

    private fun fontFor(bold: Boolean, italic: Boolean): PDType1Font = when {
        bold && italic -> PDType1Font.HELVETICA_BOLD_OBLIQUE
        bold -> PDType1Font.HELVETICA_BOLD
        italic -> PDType1Font.HELVETICA_OBLIQUE
        else -> PDType1Font.HELVETICA
    }

    private fun alphaState(alpha: Float): PDExtendedGraphicsState {
        val gs = PDExtendedGraphicsState()
        val a = alpha.coerceIn(0f, 1f)
        gs.setNonStrokingAlphaConstant(a)
        gs.setStrokingAlphaConstant(a)
        return gs
    }

    /** Ukuran halaman SEBAGAIMANA DITAMPILKAN (memperhitungkan /Rotate). */
    private fun displayedDims(page: PDPage): Pair<Float, Float> {
        val box = page.mediaBox
        val w = box.width
        val h = box.height
        val rot = ((page.rotation % 360) + 360) % 360
        return if (rot == 90 || rot == 270) Pair(h, w) else Pair(w, h)
    }

    /** Fraksi tampil (x kiri, y ATAS) -> koordinat PDF user space (origin kiri-bawah). */
    private fun toUser(fx: Float, fy: Float, dw: Float, dh: Float, rot: Int): Pair<Float, Float> {
        val dx = fx.coerceIn(0f, 1f) * dw
        val dyTop = fy.coerceIn(0f, 1f) * dh
        val dy = dh - dyTop
        return when (rot) {
            90 -> Pair(dw - dy, dx)
            180 -> Pair(dw - dx, dy)
            270 -> Pair(dy, dh - dx)
            else -> Pair(dx, dy)
        }
    }

    /** Buang karakter non-ASCII agar getStringWidth/drawString Type1 tidak error. */
    private fun ascii(s: String): String = buildString {
        for (c in s) append(if (c.code in 32..126) c else '?')
    }

    // ===================================================================
    // KELOMPOK KONVERTER (13-18)
    // ===================================================================

    /** 13) GAMBAR -> PDF: satu halaman per gambar, ukuran mengikuti gambar. */
    fun imagesToPdf(context: Context, images: List<ByteArray>): File {
        require(images.isNotEmpty()) { "Pilih minimal satu gambar." }
        val out = newOutputFile(context, "dari_gambar")
        val doc = PDDocument()
        try {
            for (bytes in images) {
                if (bytes.isEmpty()) continue
                val img = PDImageXObject.createFromByteArray(doc, bytes, "img")
                val wPt = img.width * 72f / 96f
                val hPt = img.height * 72f / 96f
                val page = PDPage(PDRectangle(wPt, hPt))
                doc.addPage(page)
                val cs = PDPageContentStream(doc, page)
                try { cs.drawImage(img, 0f, 0f, wPt, hPt) } finally { cs.close() }
            }
            require(doc.numberOfPages > 0) { "Tidak ada gambar valid." }
            doc.save(out)
        } finally { doc.close() }
        return out
    }

    /** 14) PDF -> GAMBAR: tiap halaman jadi PNG/JPG, dikemas dalam satu ZIP. */
    fun pdfToImages(context: Context, input: File, format: String, dpi: Int): File {
        val ext = if (format == "jpg" || format == "jpeg") "jpg" else "png"
        val out = File(workDir(context), "halaman_gambar_${System.currentTimeMillis()}.zip")
        ParcelFileDescriptor.open(input, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { r ->
                ZipOutputStream(FileOutputStream(out).buffered()).use { z ->
                    for (i in 0 until r.pageCount) {
                        val page = r.openPage(i)
                        val scale = (dpi.coerceIn(72, 300)) / 72f
                        val w = (page.width * scale).toInt().coerceAtLeast(1)
                        val h = (page.height * scale).toInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        page.close()
                        val baos = ByteArrayOutputStream()
                        if (ext == "jpg") bmp.compress(Bitmap.CompressFormat.JPEG, 90, baos)
                        else bmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
                        bmp.recycle()
                        z.putNextEntry(ZipEntry("halaman_" + pad3(i + 1) + "." + ext))
                        z.write(baos.toByteArray()); z.closeEntry()
                    }
                }
            }
        }
        return out
    }

    /** 15) EKSTRAK GAMBAR: semua gambar tertanam dalam PDF -> ZIP PNG. */
    fun extractImages(context: Context, input: File): File {
        val out = File(workDir(context), "gambar_tertanam_${System.currentTimeMillis()}.zip")
        val doc = PDDocument.load(input)
        var count = 0
        try {
            ZipOutputStream(FileOutputStream(out).buffered()).use { z ->
                val seen = HashSet<Int>()
                for (page in doc.pages) {
                    val res = page.resources ?: continue
                    for (name in res.xObjectNames) {
                        if (!res.isImageXObject(name)) continue
                        val img = try { res.getXObject(name) as? PDImageXObject } catch (e: Exception) { null } ?: continue
                        if (!seen.add(img.cosObject.hashCode())) continue
                        val bmp = try { img.image } catch (e: Exception) { null } ?: continue
                        val baos = ByteArrayOutputStream()
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
                        bmp.recycle()
                        count++
                        z.putNextEntry(ZipEntry("gambar_" + pad3(count) + ".png"))
                        z.write(baos.toByteArray()); z.closeEntry()
                    }
                }
            }
        } finally { doc.close() }
        require(count > 0) { "Tidak ada gambar tertanam di PDF ini." }
        return out
    }

    /** 16) BUAT PDF dari teks + template ("kosong" | "outline" | "surat"). */
    fun createPdf(context: Context, title: String, body: String, template: String): File {
        val out = newOutputFile(context, "dibuat")
        val doc = PDDocument()
        try {
            val pw = PDRectangle.A4.width; val ph = PDRectangle.A4.height; val margin = 56f
            var page = PDPage(PDRectangle.A4); doc.addPage(page)
            var cs = PDPageContentStream(doc, page); var y = ph - margin
            if (template == "surat" && title.isBlank()) {
                cs.beginText(); cs.setFont(PDType1Font.HELVETICA, 11f); cs.setNonStrokingColor(0, 0, 0)
                cs.setTextMatrix(1.0, 0.0, 0.0, 1.0, (pw - margin - 90f).toDouble(), y.toDouble()); cs.drawString(java.text.SimpleDateFormat("dd/MM/yyyy").format(java.util.Date())); cs.endText(); y -= 24f
            }
            if (title.isNotBlank()) {
                cs.beginText(); cs.setFont(PDType1Font.HELVETICA_BOLD, 20f); cs.setNonStrokingColor(0, 0, 0)
                cs.setTextMatrix(1.0, 0.0, 0.0, 1.0, margin.toDouble(), y.toDouble()); cs.drawString(ascii(title)); cs.endText(); y -= 32f
            }
            for (raw in body.split("\n")) {
                if (raw.isBlank()) { y -= 12f; continue }
                val isHeading = template == "outline" && raw.trimStart().startsWith("#")
                val text = if (isHeading) raw.trimStart().trimStart('#').trim() else raw
                val font = if (isHeading) PDType1Font.HELVETICA_BOLD else PDType1Font.HELVETICA
                val size = if (isHeading) 15f else 12f
                for (line in wrap(text, font, size, pw - 2 * margin)) {
                    if (y < margin) { cs.close(); page = PDPage(PDRectangle.A4); doc.addPage(page); cs = PDPageContentStream(doc, page); y = ph - margin }
                    cs.beginText(); cs.setFont(font, size); cs.setNonStrokingColor(0, 0, 0)
                    cs.setTextMatrix(1.0, 0.0, 0.0, 1.0, margin.toDouble(), y.toDouble()); cs.drawString(ascii(line)); cs.endText()
                    y -= size + 5f
                }
                if (isHeading) y -= 4f
            }
            cs.close(); doc.save(out)
        } finally { doc.close() }
        return out
    }

    /** 17) KONVERSI OFFICE bolak-balik. kind: "docx"|"xlsx"|"pptx". */
    fun officeToPdf(context: Context, file: File, kind: String): File {
        val lines = when (kind) {
            "docx" -> parseDocx(file)
            "xlsx" -> parseXlsx(file)
            "pptx" -> parsePptx(file)
            else -> emptyList()
        }
        require(lines.isNotEmpty()) { "Tidak ada teks yang bisa dibaca (mungkin format lama .doc/.xls/.ppt atau rusak)." }
        val out = newOutputFile(context, "dari_office")
        val doc = PDDocument()
        try {
            val pw = PDRectangle.A4.width; val ph = PDRectangle.A4.height; val margin = 56f
            var page = PDPage(PDRectangle.A4); doc.addPage(page)
            var cs = PDPageContentStream(doc, page); var y = ph - margin
            for (ln in lines) {
                val font = if (ln.heading) PDType1Font.HELVETICA_BOLD else PDType1Font.HELVETICA
                val size = if (ln.heading) 14f else 11f
                for (line in wrap(ln.text, font, size, pw - 2 * margin)) {
                    if (y < margin) { cs.close(); page = PDPage(PDRectangle.A4); doc.addPage(page); cs = PDPageContentStream(doc, page); y = ph - margin }
                    cs.beginText(); cs.setFont(font, size); cs.setNonStrokingColor(0, 0, 0)
                    cs.setTextMatrix(1.0, 0.0, 0.0, 1.0, margin.toDouble(), y.toDouble()); cs.drawString(ascii(line)); cs.endText()
                    y -= size + 5f
                }
                if (!ln.heading) y -= 2f
            }
            cs.close(); doc.save(out)
        } finally { doc.close() }
        return out
    }

    /** 18) PDF -> teks / Word / CSV. */
    fun pdfToText(context: Context, input: File): File {
        val out = File(workDir(context), "teks_${System.currentTimeMillis()}.txt")
        FileOutputStream(out).use { it.write(pdfText(input).toByteArray()) }
        return out
    }

    fun pdfToDocx(context: Context, input: File): File {
        return writeDocx(context, pdfText(input))
    }

    fun pdfToCsv(context: Context, input: File): File {
        val out = File(workDir(context), "tabel_${System.currentTimeMillis()}.csv")
        val text = pdfText(input)
        val sb = StringBuilder()
        for (line in text.split("\n")) {
            val cells = line.split(Regex("\\s{2,}"))
            sb.append(cells.joinToString(",") { "\"" + it.trim().replace("\"", "\"\"") + "\"" }).append("\n")
        }
        FileOutputStream(out).use { it.write(sb.toString().toByteArray()) }
        return out
    }

    // ---- helper konverter ----
    private fun pdfText(input: File): String {
        val doc = PDDocument.load(input)
        return try { val ts = PDFTextStripper(); ts.sortByPosition = true; ts.getText(doc) } finally { doc.close() }
    }

    private fun pad3(n: Int): String = if (n < 10) "00$n" else if (n < 100) "0$n" else "$n"

    private fun wrap(text: String, font: PDType1Font, size: Float, maxW: Float): List<String> {
        val words = text.split(' ')
        val lines = ArrayList<String>(); val sb = StringBuilder()
        for (w in words) {
            val cand = if (sb.isEmpty()) w else sb.toString() + " " + w
            if (sb.isNotEmpty() && font.getStringWidth(ascii(cand)) / 1000f * size > maxW) {
                lines.add(sb.toString()); sb.setLength(0); sb.append(w)
            } else {
                if (sb.isNotEmpty()) sb.append(' '); sb.append(w)
            }
        }
        if (sb.isNotEmpty()) lines.add(sb.toString())
        return if (lines.isEmpty()) listOf("") else lines
    }

    private fun xmlEscape(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun readZipEntry(file: File, name: String): ByteArray? {
        ZipInputStream(FileInputStream(file).buffered()).use { zin ->
            var e = zin.nextEntry
            while (e != null) { if (e.name == name) return zin.readBytes(); e = zin.nextEntry }
        }
        return null
    }

    private fun listZipEntries(file: File): List<String> {
        val names = ArrayList<String>()
        ZipInputStream(FileInputStream(file).buffered()).use { zin ->
            var e = zin.nextEntry
            while (e != null) { names.add(e.name); e = zin.nextEntry }
        }
        return names
    }

    private fun newParser(bytes: ByteArray): XmlPullParser {
        val p = Xml.newPullParser(); p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        p.setInput(ByteArrayInputStream(bytes), null); return p
    }

    private fun parseDocx(file: File): List<OfficeLine> {
        val xml = readZipEntry(file, "word/document.xml") ?: return emptyList()
        val out = ArrayList<OfficeLine>()
        val p = newParser(xml)
        var sb = StringBuilder(); var inT = false; var bold = false; var style = ""
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> when (p.name) {
                    "p" -> { sb = StringBuilder(); bold = false; style = "" }
                    "t" -> inT = true
                    "b" -> bold = true
                    "pStyle" -> style = p.getAttributeValue(null, "val") ?: ""
                }
                XmlPullParser.TEXT -> if (inT) sb.append(p.text)
                XmlPullParser.END_TAG -> when (p.name) {
                    "t" -> inT = false
                    "p" -> { val t = sb.toString().trim(); if (t.isNotEmpty()) out.add(OfficeLine(t, style.startsWith("Heading") || bold)) }
                }
            }
            ev = p.next()
        }
        return out
    }

    private fun parseXlsx(file: File): List<OfficeLine> {
        val out = ArrayList<OfficeLine>()
        val shared = ArrayList<String>()
        readZipEntry(file, "xl/sharedStrings.xml")?.let { ss ->
            val p = newParser(ss); var inT = false; var cur = StringBuilder(); var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                when (ev) {
                    XmlPullParser.START_TAG -> { if (p.name == "si") cur = StringBuilder(); if (p.name == "t") inT = true }
                    XmlPullParser.TEXT -> if (inT) cur.append(p.text)
                    XmlPullParser.END_TAG -> when (p.name) { "t" -> inT = false; "si" -> shared.add(cur.toString()) }
                }
                ev = p.next()
            }
        }
        val sheets = listZipEntries(file).filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }.sorted()
        for (sn in sheets) {
            val xml = readZipEntry(file, sn) ?: continue
            out.add(OfficeLine("Lembar " + sn.substringAfterLast('/').removeSuffix(".xml"), true))
            val p = newParser(xml)
            var row = StringBuilder(); var cellType = ""; var inV = false; var inT = false; var valSb = StringBuilder(); var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                when (ev) {
                    XmlPullParser.START_TAG -> when (p.name) {
                        "row" -> row = StringBuilder()
                        "c" -> { cellType = p.getAttributeValue(null, "t") ?: ""; valSb = StringBuilder() }
                        "v" -> inV = true
                        "t" -> inT = true
                    }
                    XmlPullParser.TEXT -> { if (inV) valSb.append(p.text); if (inT) valSb.append(p.text) }
                    XmlPullParser.END_TAG -> when (p.name) {
                        "v" -> inV = false
                        "t" -> inT = false
                        "c" -> {
                            var v = valSb.toString()
                            if (cellType == "s") v = shared.getOrNull(v.toIntOrNull() ?: -1) ?: v
                            if (row.isNotEmpty()) row.append(" | "); row.append(v)
                        }
                        "row" -> { val r = row.toString().trim(); if (r.isNotEmpty()) out.add(OfficeLine(r, false)) }
                    }
                }
                ev = p.next()
            }
        }
        return out
    }

    private fun parsePptx(file: File): List<OfficeLine> {
        val out = ArrayList<OfficeLine>()
        val slides = listZipEntries(file).filter { Regex("ppt/slides/slide\\d+\\.xml$").matches(it) }
            .sortedBy { Regex("\\d+").find(it)?.value?.toIntOrNull() ?: 0 }
        for (sn in slides) {
            val xml = readZipEntry(file, sn) ?: continue
            out.add(OfficeLine("Slide " + (Regex("\\d+").find(sn)?.value ?: "?"), true))
            val p = newParser(xml); var inT = false; var cur = StringBuilder(); var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                when (ev) {
                    XmlPullParser.START_TAG -> if (p.name == "t") { inT = true; cur = StringBuilder() }
                    XmlPullParser.TEXT -> if (inT) cur.append(p.text)
                    XmlPullParser.END_TAG -> if (p.name == "t") { inT = false; val t = cur.toString().trim(); if (t.isNotEmpty()) out.add(OfficeLine(t, false)) }
                }
                ev = p.next()
            }
        }
        return out
    }

    private fun writeDocx(context: Context, text: String): File {
        val out = File(workDir(context), "hasil_${System.currentTimeMillis()}.docx")
        val body = StringBuilder()
        for (para in text.split("\n")) {
            val esc = xmlEscape(para.trim())
            body.append("<w:p><w:r><w:t xml:space=\"preserve\">").append(esc).append("</w:t></w:r></w:p>")
        }
        val document = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>" +
            body + "<w:sectPr/></w:body></w:document>"
        val contentTypes = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
            "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
            "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
            "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>"
        val rels = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>"
        ZipOutputStream(FileOutputStream(out).buffered()).use { z ->
            z.putNextEntry(ZipEntry("[Content_Types].xml")); z.write(contentTypes.toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("_rels/.rels")); z.write(rels.toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("word/document.xml")); z.write(document.toByteArray()); z.closeEntry()
        }
        return out
    }

    private data class OfficeLine(val text: String, val heading: Boolean)

    // =====================================================================
    // BATCH KONVERSI-2: Kompres, Optimasi-web, Lindungi, Buka kunci, OCR, Bandingkan
    // =====================================================================

    /** Rekompresi semua gambar tertanam jadi JPEG (turunkan resolusi > maxDim) untuk hemat ukuran. */
    private fun recompressImages(doc: PDDocument, maxDim: Int, quality: Int): Int {
        var n = 0
        for (page in doc.pages) {
            val res = page.resources ?: continue
            for (name in res.xObjectNames.toList()) {
                if (!res.isImageXObject(name)) continue
                val img = try { res.getXObject(name) as? PDImageXObject } catch (e: Exception) { null } ?: continue
                val bmp = try { img.image } catch (e: Exception) { null } ?: continue
                val long = maxOf(bmp.width, bmp.height)
                val target = if (long > maxDim) {
                    val r = maxDim.toFloat() / long
                    Bitmap.createScaledBitmap(bmp, (bmp.width * r).toInt().coerceAtLeast(1), (bmp.height * r).toInt().coerceAtLeast(1), true)
                } else bmp
                val ni = JPEGFactory.createFromImage(doc, target, quality.coerceIn(20, 95) / 100f)
                res.put(name, ni)
                if (target !== bmp) target.recycle()
                n++
            }
        }
        return n
    }

    /** 19) KOMPRES PDF: perkecil ukuran (rekompresi gambar + Flate), jaga kualitas visual. */
    fun compressPdf(context: Context, input: File, quality: Int): File {
        val out = newOutputFile(context, "kompres")
        val doc = PDDocument.load(input)
        try { recompressImages(doc, 1600, quality); doc.save(out) } finally { doc.close() }
        return out
    }

    /**
     * 20) OPTIMASI UNTUK WEB.
     * CATATAN JUJUR: pdfbox-android TIDAK mendukung linearisasi (Fast Web View) sungguhan,
     * jadi ini optimasi nyata (rekompresi gambar + kompresi Flate + buang objek mati lewat
     * muat-ulang), bukan byte-level linearized.
     */
    fun optimizeForWeb(context: Context, input: File): File {
        val out = newOutputFile(context, "web")
        val doc = PDDocument.load(input)
        try { recompressImages(doc, 1400, 72); doc.save(out) } finally { doc.close() }
        return out
    }

    /** 21) LINDUNGI PDF: kata sandi + batasan hak akses (cetak / salin / ubah). */
    fun protectPdf(context: Context, input: File, userPw: String, ownerPw: String, allowPrint: Boolean, allowCopy: Boolean, allowModify: Boolean): File {
        require(userPw.isNotEmpty() || ownerPw.isNotEmpty()) { "Isi minimal kata sandi pembuka." }
        val out = newOutputFile(context, "terkunci")
        val doc = PDDocument.load(input)
        try {
            val ap = AccessPermission()
            ap.setCanPrint(allowPrint); ap.setCanPrintFaithful(allowPrint)
            ap.setCanExtractContent(allowCopy); ap.setCanExtractForAccessibility(allowCopy)
            ap.setCanModify(allowModify); ap.setCanModifyAnnotations(allowModify)
            ap.setCanAssembleDocument(allowModify); ap.setCanFillInForm(allowModify)
            val owner = if (ownerPw.isNotEmpty()) ownerPw else (userPw + "_owner")
            val policy = StandardProtectionPolicy(owner, userPw, ap)
            policy.encryptionKeyLength = 128
            doc.protect(policy)
            doc.save(out)
        } finally { doc.close() }
        return out
    }

    /** 22) BUKA KUNCI PDF: buang enkripsi & batasan (harus tahu kata sandi aslinya). */
    fun unlockPdf(context: Context, input: File, password: String): File {
        val out = newOutputFile(context, "terbuka")
        val doc = try {
            PDDocument.load(input, password)
        } catch (e: Exception) {
            throw IllegalArgumentException("Kata sandi salah atau berkas tidak bisa dibuka: ${e.message}")
        }
        try { doc.setAllSecurityToBeRemoved(true); doc.save(out) } finally { doc.close() }
        return out
    }

    /**
     * 23) OCR PDF: render tiap halaman -> ML Kit text-recognition (bundled, offline) ->
     * tulis teks hasil baca sebagai layer TAK TERLIHAT (RenderingMode.NEITHER) agar bisa
     * diseleksi/disalin/dicari. Fungsi suspend (ML Kit Task -> coroutine).
     */
    suspend fun ocrPdf(context: Context, input: File, dpi: Int = 200): File {
        val out = newOutputFile(context, "ocr")
        val bitmaps = ArrayList<Bitmap?>()
        ParcelFileDescriptor.open(input, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { r ->
                for (i in 0 until r.pageCount) {
                    var page: PdfRenderer.Page? = null
                    try {
                        page = r.openPage(i)
                        val scale = dpi.coerceIn(100, 300) / 72f
                        val w = (page.width * scale).toInt().coerceAtLeast(1)
                        val h = (page.height * scale).toInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmaps.add(bmp)
                    } catch (e: Throwable) {
                        Log.w(TAG, "render OCR halaman $i gagal: ${e.message}"); bitmaps.add(null)
                    } finally { page?.close() }
                }
            }
        }
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val doc = PDDocument.load(input)
        var okPages = 0
        try {
            for (i in 0 until doc.numberOfPages) {
                val bmp = bitmaps.getOrNull(i) ?: continue
                val page = doc.getPage(i)
                val pw = page.mediaBox.width; val ph = page.mediaBox.height
                val sx = pw / bmp.width; val sy = ph / bmp.height
                val recognized = ArrayList<Pair<String, android.graphics.Rect>>()
                try {
                    val text = recognizer.process(InputImage.fromBitmap(bmp, 0)).await()
                    for (block in text.textBlocks) for (line in block.textLines) {
                        val t = line.text; val box = line.boundingBox ?: continue
                        if (t.isNotBlank()) recognized.add(t to box)
                    }
                } catch (e: Throwable) {
                    Log.w(TAG, "OCR halaman $i gagal: ${e.message}")
                }
                if (recognized.isNotEmpty()) {
                    val cs = PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true)
                    try {
                        cs.setRenderingMode(RenderingMode.NEITHER)
                        for ((t, box) in recognized) {
                            val size = (box.height() * sy).coerceIn(4f, 72f)
                            val x = box.left * sx
                            val yPdf = (ph - box.top * sy - size).coerceAtLeast(0f)
                            cs.beginText(); cs.setFont(PDType1Font.HELVETICA, size)
                            cs.setTextMatrix(1.0, 0.0, 0.0, 1.0, x.toDouble(), yPdf.toDouble())
                            cs.drawString(ascii(t)); cs.endText()
                        }
                    } finally { cs.close() }
                    okPages++
                }
                bmp.recycle()
            }
            require(okPages > 0) { "Tidak ada teks yang terbaca (PDF mungkin sudah berteks, atau resolusi terlalu rendah)." }
            doc.save(out)
        } finally { doc.close(); runCatching { recognizer.close() } }
        return out
    }

    /** Pembungkus non-suspend untuk rute Web Connect (server berjalan di utas latar). */
    fun ocrPdfBlocking(context: Context, input: File, dpi: Int = 200): File =
        kotlinx.coroutines.runBlocking { ocrPdf(context, input, dpi) }

    /** 24) BANDINGKAN PDF: diff teks per halaman (LCS baris) antara A dan B. */
    fun comparePdf(context: Context, a: File, b: File): PdfDiff {
        val da = PDDocument.load(a); val db = PDDocument.load(b)
        try {
            val pa = da.numberOfPages; val pb = db.numberOfPages
            val total = maxOf(pa, pb)
            val sa = PDFTextStripper(); sa.sortByPosition = true
            val sb = PDFTextStripper(); sb.sortByPosition = true
            val outPages = ArrayList<DiffPage>()
            var changed = 0
            for (i in 0 until total) {
                val la = if (i < pa) pageText(sa, da, i) else emptyList()
                val lb = if (i < pb) pageText(sb, db, i) else emptyList()
                val diff = lineDiff(la, lb)
                val isChanged = diff.any { it.type != 0 }
                if (isChanged) changed++
                outPages.add(DiffPage(i, isChanged, diff))
            }
            return PdfDiff(outPages, changed, pa, pb)
        } finally { da.close(); db.close() }
    }

    /** Teks satu halaman sebagai daftar baris non-kosong. */
    private fun pageText(stripper: PDFTextStripper, doc: PDDocument, idx: Int): List<String> {
        stripper.startPage = idx + 1; stripper.endPage = idx + 1
        return stripper.getText(doc).split("\n").map { it.trimEnd() }.filter { it.isNotEmpty() }
    }

    /** Diff baris LCS: 0 sama, 1 hanya-A (hapus), 2 hanya-B (tambah). */
    private fun lineDiff(a: List<String>, b: List<String>): List<DiffLine> {
        val n = a.size; val m = b.size
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) for (j in m - 1 downTo 0)
            dp[i][j] = if (a[i] == b[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
        val out = ArrayList<DiffLine>()
        var i = 0; var j = 0
        while (i < n && j < m) {
            if (a[i] == b[j]) { out.add(DiffLine(0, a[i])); i++; j++ }
            else if (dp[i + 1][j] >= dp[i][j + 1]) { out.add(DiffLine(1, a[i])); i++ }
            else { out.add(DiffLine(2, b[j])); j++ }
        }
        while (i < n) { out.add(DiffLine(1, a[i])); i++ }
        while (j < m) { out.add(DiffLine(2, b[j])); j++ }
        return out
    }

    private fun newOutputFile(context: Context, label: String): File {
        val safe = label.replace(Regex("[^A-Za-z0-9_]+"), "_")
        return File(workDir(context), "out_${safe}_${System.currentTimeMillis()}.pdf")
    }
}
