package com.example.ui.screens

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Template HTML cetak Laporan Keuangan untuk mobile, direplikasi dari
 * printKeuanganReport() di KeuanganWebScript.kt (Web Connect) agar hasil cetak
 * mobile SAMA secara visual dengan web: band header teal #2C5E6A, tabel dengan
 * th teal, footer "Dicetak otomatis...". CSS di-inline mandiri karena WebView
 * cetak mobile tidak memuat Bootstrap.
 *
 * tableHtml = blok <table>...</table> yang sudah dibangun tiap layar laporan.
 */
fun laporanPrintHtml(title: String, subtitle: String?, tableHtml: String): String {
    val locale = Locale("id", "ID")
    val dateStr = SimpleDateFormat("dd MMMM yyyy", locale).format(Date())
    val nowStr = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", locale).format(Date())
    val sub = if (subtitle.isNullOrBlank()) "Aplikasi Pembukuan Usaha - My Singghara" else subtitle
    return "<!DOCTYPE html>\n" +
        "<html>\n<head>\n<meta charset=\"utf-8\">\n<title>" + title + " - My Singghara</title>\n" +
        "<style>\n" +
        "* { box-sizing: border-box; }\n" +
        "@page { size: A4; margin: 12mm; }\n" +
        "body { font-family: 'Segoe UI', Tahoma, Geneva, Verdana, sans-serif; padding: 25px; color: #222; background: #fff; }\n" +
        ".report-header { text-align: center; border-bottom: 2px solid #2C5E6A; padding-bottom: 12px; margin-bottom: 20px; }\n" +
        ".report-title { font-size: 20px; font-weight: bold; color: #2C5E6A; margin: 0; text-transform: uppercase; }\n" +
        ".report-sub { font-size: 13px; color: #666; margin: 4px 0 0 0; }\n" +
        "table { width: 100%; border-collapse: collapse; margin-top: 8px; color: #212529; }\n" +
        "table, th, td { border: 0; }\n" +
        "th, td { padding: 8px 10px; text-align: left; font-size: 12px; vertical-align: top; border-top: 1px solid #dee2e6; }\n" +
        "thead th { vertical-align: bottom; border-top: 0; border-bottom: 2px solid #dee2e6; font-weight: 700; color: #222; background: transparent; }\n" +
        ".text-end, .text-right { text-align: right; }\n" +
        ".text-center { text-align: center; }\n" +
        ".indent { padding-left: 20px; font-style: italic; color: #444; }\n" +
        ".keterangan { font-size: 9px; color: #666; font-style: italic; margin-top: 2px; display: block; }\n" +
        ".fw-bold, .total-row, .table-active { font-weight: bold; }\n" +
        ".total-row, .table-active { background-color: transparent; }\n" +
        ".border-top-double { border-top: 3px double #2C5E6A; }\n" +
        ".report-footer { margin-top: 24px; text-align: right; font-size: 11px; color: #777; }\n" +
        "@media print { .no-print { display: none !important; } body { padding: 12px; } }\n" +
        "</style>\n</head>\n<body>\n" +
        "<div class=\"report-header\">\n<h4 class=\"report-title\">" + title + "</h4>\n" +
        "<p class=\"report-sub\">" + sub + " | Periode: " + dateStr + "</p>\n</div>\n" +
        tableHtml + "\n" +
        "<div class=\"report-footer\">Dicetak secara otomatis dari My Singghara pada " + nowStr + "</div>\n" +
        "</body>\n</html>"
}

/** Ambil blok <table>...</table> dari HTML lengkap (buang <style>/<header> versi lama). */
fun extractTableHtml(fullHtml: String): String {
    val s = fullHtml.indexOf("<table")
    val e = fullHtml.lastIndexOf("</table>")
    return if (s != -1 && e != -1 && e > s) fullHtml.substring(s, e + "</table>".length) else fullHtml
}
