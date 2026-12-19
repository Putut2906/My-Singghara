package com.example.pdf

import android.content.Context
import android.net.Uri
import android.util.Log
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

/**
 * Halaman web -> PDF.
 *
 * BATAS PLATFORM (dibuktikan CI): Android TIDAK mengizinkan cetak-diam WebView ke PDF,
 * karena konstruktor PrintDocumentAdapter.LayoutResultCallback / WriteResultCallback
 * bersifat package-private (tidak bisa dibuat dari kode aplikasi). Satu-satunya cara
 * WebView->PDF setia adalah lewat dialog cetak sistem (interaktif), yang tidak cocok
 * untuk Web Connect tanpa pengguna di HP.
 *
 * Karena itu fungsi ini memakai padanan headless yang andal di mobile & Web Connect:
 * ambil HTML, buang tag, render teks/struktur dasar ke PDF. WAJIB internet.
 * Bila butuh tampilan piksel-setia, gunakan tombol "Cetak via sistem" di layar (interaktif)
 * atau print-to-PDF browser PC.
 */
object UrlPdf {
    private const val TAG = "UrlPdf"
    private const val MAX_BYTES = 3_000_000

    // Judul <title> dari HTML hasil fetch terakhir; dipakai untuk menamai berkas hasil.
    @Volatile
    var lastTitle: String = ""
        private set

    fun render(context: Context, rawUrl: String, timeoutMs: Int = 20000): File {
        var url = rawUrl.trim()
        if (url.isEmpty()) throw IllegalArgumentException("URL kosong.")
        if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://" + url
        Uri.parse(url)

        val html = fetch(url, timeoutMs)
        val title = Regex("(?is)<title[^>]*>(.*?)</title>").find(html)?.groupValues?.get(1)?.trim() ?: ""
        lastTitle = if (title.isNotEmpty()) title else urlFallbackName(url)
        val text = htmlToText(html)
        val out = File(context.cacheDir, "pdf_tools").let { if (!it.exists()) it.mkdirs(); File(it, "web_${System.currentTimeMillis()}.pdf") }

        val doc = PDDocument()
        try {
            val pw = PDRectangle.A4.width; val ph = PDRectangle.A4.height; val margin = 48f
            var page = PDPage(PDRectangle.A4); doc.addPage(page)
            var cs = PDPageContentStream(doc, page); var y = ph - margin
            val heading = if (title.isNotEmpty()) title else url
            cs.beginText(); cs.setFont(PDType1Font.HELVETICA_BOLD, 16f); cs.setNonStrokingColor(0, 0, 0)
            cs.setTextMatrix(1.0, 0.0, 0.0, 1.0, margin.toDouble(), y.toDouble()); cs.drawString(ascii(heading)); cs.endText(); y -= 24f
            cs.beginText(); cs.setFont(PDType1Font.HELVETICA_OBLIQUE, 9f); cs.setNonStrokingColor(120, 120, 120)
            cs.setTextMatrix(1.0, 0.0, 0.0, 1.0, margin.toDouble(), y.toDouble()); cs.drawString(ascii(url)); cs.endText(); y -= 20f
            for (para in text.split("\n")) {
                if (para.isBlank()) { y -= 8f; continue }
                for (line in wrap(para, PDType1Font.HELVETICA, 11f, pw - 2 * margin)) {
                    if (y < margin) { cs.close(); page = PDPage(PDRectangle.A4); doc.addPage(page); cs = PDPageContentStream(doc, page); y = ph - margin }
                    cs.beginText(); cs.setFont(PDType1Font.HELVETICA, 11f); cs.setNonStrokingColor(0, 0, 0)
                    cs.setTextMatrix(1.0, 0.0, 0.0, 1.0, margin.toDouble(), y.toDouble()); cs.drawString(ascii(line)); cs.endText()
                    y -= 15f
                }
            }
            cs.close(); doc.save(out)
        } finally { doc.close() }
        Log.i(TAG, "URL->PDF: ${out.name}, ${out.length()} byte")
        return out
    }

    private fun fetch(url: String, timeoutMs: Int): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = timeoutMs
        conn.readTimeout = timeoutMs
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) MySingghara")
        conn.setRequestProperty("Accept-Encoding", "gzip")
        try {
            val code = conn.responseCode
            if (code >= 400) throw IllegalStateException("HTTP $code")
            val enc = conn.contentEncoding
            val raw = conn.inputStream
            val ins = if (enc != null && enc.contains("gzip")) GZIPInputStream(raw) else raw
            BufferedReader(InputStreamReader(ins, charsetOf(conn.contentType)), 8192).use { br ->
                val sb = StringBuilder()
                val buf = CharArray(8192)
                var n = br.read(buf)
                while (n != -1) {
                    sb.appendRange(buf, 0, n)
                    if (sb.length > MAX_BYTES) break
                    n = br.read(buf)
                }
                return sb.toString()
            }
        } finally { conn.disconnect() }
    }

    private fun charsetOf(ct: String?): String {
        val m = ct?.let { Regex("(?i)charset=([\\w-]+)").find(it)?.groupValues?.get(1) }
        return m ?: "UTF-8"
    }

    // Fallback nama bila halaman tidak punya <title>: pakai segmen path terakhir, jika kosong host.
    private fun urlFallbackName(url: String): String {
        var s = url.replace(Regex("^[A-Za-z]+://"), "")
        s = s.substringBefore('#').substringBefore('?').trimEnd('/')
        val seg = s.substringAfterLast('/', "")
        val pick = if (seg.isNotEmpty()) seg else s.substringBefore('/')
        val cleaned = pick.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9_\\-]+"), "_").trim('_')
        return cleaned
    }

    private fun htmlToText(html: String): String {
        var s = html
        s = s.replace(Regex("(?is)<(script|style|noscript|svg|head)[^>]*>.*?</\\1>"), " ")
        s = s.replace(Regex("(?is)<br\\s*/?>"), "\n")
        s = s.replace(Regex("(?is)</(p|div|li|tr|h[1-6]|section|article|header|footer|table)>"), "\n")
        s = s.replace(Regex("(?is)<li[^>]*>"), "\n- ")
        s = s.replace(Regex("(?is)</td>"), "  ")
        s = s.replace(Regex("(?is)<[^>]+>"), " ")
        s = decodeEntities(s)
        s = s.replace(Regex("[ \\t\\x0B\\f\\r]+"), " ")
        s = s.replace(Regex("(?m)^ +"), "")
        s = s.replace(Regex("\n{3,}"), "\n\n")
        return s.trim()
    }

    private fun decodeEntities(s: String): String {
        var r = s
        val named = mapOf("&nbsp;" to " ", "&amp;" to "&", "&lt;" to "<", "&gt;" to ">", "&quot;" to "\"", "&#39;" to "'", "&apos;" to "'", "&mdash;" to "-", "&ndash;" to "-", "&hellip;" to "...", "&rsquo;" to "'", "&lsquo;" to "'", "&rdquo;" to "\"", "&ldquo;" to "\"")
        for ((k, v) in named) r = r.replace(k, v)
        r = Regex("&#(\\d+);").replace(r) { m -> val c = m.groupValues[1].toIntOrNull(); if (c != null && c in 32..126) c.toChar().toString() else " " }
        r = Regex("&#x([0-9a-fA-F]+);").replace(r) { m -> val c = m.groupValues[1].toIntOrNull(16); if (c != null && c in 32..126) c.toChar().toString() else " " }
        return r
    }

    private fun ascii(s: String): String = buildString { for (c in s) append(if (c.code in 32..126) c else ' ') }

    private fun wrap(text: String, font: PDType1Font, size: Float, maxW: Float): List<String> {
        val words = text.split(' ').filter { it.isNotEmpty() }
        val lines = ArrayList<String>(); val sb = StringBuilder()
        for (w in words) {
            val cand = if (sb.isEmpty()) w else sb.toString() + " " + w
            if (sb.isNotEmpty() && font.getStringWidth(ascii(cand)) / 1000f * size > maxW) {
                lines.add(sb.toString()); sb.setLength(0); sb.append(w)
            } else { if (sb.isNotEmpty()) sb.append(' '); sb.append(w) }
        }
        if (sb.isNotEmpty()) lines.add(sb.toString())
        return lines
    }
}
