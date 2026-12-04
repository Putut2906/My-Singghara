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
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import java.io.FileOutputStream
import java.io.ByteArrayInputStream
import java.util.HashMap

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

    private fun newOutputFile(context: Context, label: String): File {
        val safe = label.replace(Regex("[^A-Za-z0-9_]+"), "_")
        return File(workDir(context), "out_${safe}_${System.currentTimeMillis()}.pdf")
    }
}
