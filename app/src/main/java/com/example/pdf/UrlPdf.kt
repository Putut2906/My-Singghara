package com.example.pdf

import android.content.Context
import android.net.Uri
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.util.Log
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Halaman web -> PDF memakai WebView + PrintDocumentAdapter (cetak-diam ke file).
 *
 * Batas nyata:
 *  - WAJIB ada koneksi internet di HP (memuat URL bukan operasi offline).
 *  - WebView dan cetak harus berjalan di utas utama; fungsi ini dipanggil dari utas
 *    latar (handler HTTP / coroutine IO) dan menunggu lewat CountDownLatch.
 *  - Pada sebagian perangkat WebView perlu ter-attach ke window agar isinya tercetak;
 *    bila konteksnya aplikasi (bukan Activity) proses bisa gagal -> dilempar sebagai
 *    pesan error, bukan crash.
 */
object UrlPdf {
    private const val TAG = "UrlPdf"

    fun render(context: Context, rawUrl: String, timeoutMs: Long = 50000L): File {
        val dir = File(context.cacheDir, "pdf_tools").apply { if (!exists()) mkdirs() }
        val out = File(dir, "web_${System.currentTimeMillis()}.pdf")
        var url = rawUrl.trim()
        if (url.isEmpty()) throw IllegalArgumentException("URL kosong.")
        if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://" + url
        Uri.parse(url) // validasi awal

        val latch = CountDownLatch(1)
        val err = arrayOfNulls<String>(1)
        val main = Handler(Looper.getMainLooper())

        main.post {
            var webView: WebView? = null
            try {
                webView = WebView(context)
                webView.settings.javaScriptEnabled = true
                webView.settings.loadWithOverviewMode = true
                webView.settings.useWideViewPort = true
                var started = false
                val client = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, u: String?) {
                        if (started) return
                        started = true
                        main.postDelayed({ doPrint(view ?: webView!!, out, latch, err) }, 1800)
                    }
                    override fun onReceivedError(
                        view: WebView?, errorCode: Int, description: String?, failingUrl: String?
                    ) {
                        if (!started) { started = true; err[0] = "Gagal memuat: $description"; latch.countDown() }
                    }
                }
                webView.webViewClient = client
                webView.loadUrl(url)
            } catch (e: Throwable) {
                err[0] = e.message ?: "WebView error"
                latch.countDown()
            }
        }

        val finished = latch.await(timeoutMs, TimeUnit.MILLISECONDS)
        if (!finished) throw IllegalStateException("Waktu muat halaman habis (butuh internet).")
        err[0]?.let { throw IllegalStateException(it) }
        if (!out.exists() || out.length() == 0L) throw IllegalStateException("Gagal membuat PDF dari halaman web.")
        return out
    }

    private fun doPrint(webView: WebView, out: File, latch: CountDownLatch, err: Array<String?>) {
        try {
            val attrs = PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .setResolution(PrintAttributes.Resolution("pdf", "pdf", 300, 300))
                .build()
            val adapter: PrintDocumentAdapter = webView.createPrintDocumentAdapter("halaman")
            val fd = ParcelFileDescriptor.open(out, ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_WRITE_ONLY)
            adapter.onLayout(null, attrs, CancellationSignal(), object : PrintDocumentAdapter.LayoutResultCallback() {
                override fun onLayoutFinished(info: PrintDocumentInfo?, changed: Boolean) {
                    val pages = (info?.numberOfPages ?: 1).coerceAtLeast(1)
                    try {
                        adapter.onWrite(arrayOf(PageRange(0, pages - 1)), fd, object : PrintDocumentAdapter.WriteResultCallback() {
                            override fun onWriteFinished(result: Array<out PageRange>?) {
                                runCatching { fd.close() }
                                latch.countDown()
                            }
                            override fun onWriteFailed(error: CharSequence?) {
                                runCatching { fd.close() }
                                err[0] = "Cetak gagal: $error"; latch.countDown()
                            }
                            override fun onWriteCancelled() {
                                runCatching { fd.close() }
                                err[0] = "Cetak dibatalkan"; latch.countDown()
                            }
                        })
                    } catch (e: Throwable) {
                        runCatching { fd.close() }
                        err[0] = e.message; latch.countDown()
                    }
                }
                override fun onLayoutFailed(error: CharSequence?) {
                    runCatching { fd.close() }
                    err[0] = "Layout gagal: $error"; latch.countDown()
                }
                override fun onLayoutCancelled() {
                    runCatching { fd.close() }
                    err[0] = "Layout dibatalkan"; latch.countDown()
                }
            })
        } catch (e: Throwable) {
            err[0] = e.message ?: "Print error"
            Log.w(TAG, "doPrint gagal", e)
            latch.countDown()
        }
    }
}
