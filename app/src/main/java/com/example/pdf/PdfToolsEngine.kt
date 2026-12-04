package com.example.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File
import java.io.FileOutputStream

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

    private fun newOutputFile(context: Context, label: String): File {
        val safe = label.replace(Regex("[^A-Za-z0-9_]+"), "_")
        return File(workDir(context), "out_${safe}_${System.currentTimeMillis()}.pdf")
    }
}
