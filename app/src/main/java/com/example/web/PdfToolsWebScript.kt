package com.example.web

/**
 * Halaman "PDF Tools" untuk Web Connect / PC. Enam sub-alat (gabungkan, pisahkan, atur
 * ulang, hapus, ekstrak, putar) dengan thumbnail halaman nyata.
 *
 * Arsitektur: browser PC hanya antarmuka. Berkas PDF diunggah (base64) ke HP, lalu HP
 * memproses memakai PdfToolsEngine (pdfbox-android) yang SAMA dengan mobile lewat rute
 * /api/pdf, dan mengembalikan thumbnail PNG + berkas hasil untuk diunduh. Karena itu
 * hasilnya identik dengan mobile tanpa pustaka PDF di browser.
 *
 * PENTING: raw string di bawah tidak boleh memuat karakter dollar ($) dan tidak boleh
 * memuat urutan pembuka komentar blok, karena keduanya merusak template Kotlin. Semua JS
 * memakai konkatenasi string (bukan template literal) dan komentar // (bukan /* ... */).
 */
object PdfToolsWebScript {
    fun getScript(dol: String): String {
        return """
        // =========================================================================
        // --- PDF TOOLS (diproses di HP lewat /api/pdf, mesin pdfbox yang sama) ---
        // =========================================================================
        const PDF_ACCENT = '#D32F2F';
        const PDF_ACCENT_SOFT = 'rgba(211, 47, 47, 0.10)';
        const PDF_ACCENT_BORDER = 'rgba(211, 47, 47, 0.35)';

        if (!window.pdf) {
            window.pdf = {
                sub: 'merge', docs: [], order: [], selected: {}, rotations: {},
                ranges: '', perPage: false, results: [], busy: false, status: '', drag: -1
            };
        }

        const PDF_META = {
            merge:   { title: 'Gabungkan PDF',      icon: 'bi-union',            desc: 'Satukan beberapa PDF jadi satu dokumen sesuai urutan.' },
            split:   { title: 'Pisahkan PDF',       icon: 'bi-scissors',         desc: 'Pecah satu PDF jadi beberapa berkas per rentang atau per halaman.' },
            reorder: { title: 'Atur Ulang Halaman', icon: 'bi-arrow-left-right', desc: 'Seret thumbnail untuk mengubah urutan halaman.' },
            delete:  { title: 'Hapus Halaman',      icon: 'bi-trash',            desc: 'Buang halaman yang tidak diperlukan.' },
            extract: { title: 'Ekstrak Halaman',    icon: 'bi-download',         desc: 'Ambil halaman tertentu jadi PDF baru.' },
            rotate:  { title: 'Putar Halaman',      icon: 'bi-arrow-clockwise',  desc: 'Putar halaman 90/180 derajat untuk memperbaiki orientasi.' }
        };

        function pdfStateReset(newSub) {
            const s = window.pdf;
            s.sub = newSub;
            s.docs = []; s.order = []; s.selected = {}; s.rotations = {};
            s.ranges = ''; s.perPage = false; s.results = []; s.busy = false; s.status = '';
        }

        window.loadPdf = function (sub) {
            if (!sub) sub = 'merge';
            if (window.pdf.sub !== sub) pdfStateReset(sub);
            pdfRender();
        };

        function pdfEnsureStyle() {
            if (document.getElementById('pdfStyles')) return;
            const st = document.createElement('style');
            st.id = 'pdfStyles';
            st.textContent =
                '.pdf-page{max-width:900px;margin:0 auto;padding:4px 2px 20px;}'
                + '.pdf-head{display:flex;align-items:center;gap:10px;padding-bottom:12px;}'
                + '.pdf-avatar{width:40px;height:40px;border-radius:12px;background:' + PDF_ACCENT_SOFT + ';display:flex;align-items:center;justify-content:center;flex-shrink:0;color:' + PDF_ACCENT + ';font-size:22px;}'
                + '.pdf-title{font-size:18px;font-weight:700;color:var(--text-main,#1e293b);line-height:1.2;}'
                + '.pdf-desc{font-size:12px;color:var(--text-secondary,#64748B);margin-top:2px;}'
                + '.pdf-btn{border:none;border-radius:12px;padding:11px 16px;font-size:14px;font-weight:700;cursor:pointer;display:inline-flex;align-items:center;gap:8px;transition:.15s;}'
                + '.pdf-btn-primary{background:' + PDF_ACCENT + ';color:#fff;}'
                + '.pdf-btn-primary:hover{background:#b02525;}'
                + '.pdf-btn-ghost{background:var(--bg-hover,rgba(148,163,184,.12));color:var(--text-main,#1e293b);border:1px solid var(--border-color,rgba(100,116,139,.25));}'
                + '.pdf-btn:disabled{opacity:.55;cursor:default;}'
                + '.pdf-status{margin-top:10px;font-size:12px;color:' + PDF_ACCENT + ';}'
                + '.pdf-section{font-size:11px;font-weight:700;letter-spacing:1px;text-transform:uppercase;color:var(--text-secondary,#64748B);margin:16px 0 6px;}'
                + '.pdf-grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(120px,1fr));gap:12px;}'
                + '.pdf-tile{position:relative;border:2px solid var(--border-color,rgba(100,116,139,.30));border-radius:10px;background:var(--bg-hover,rgba(148,163,184,.06));padding:6px;cursor:pointer;text-align:center;transition:.12s;}'
                + '.pdf-tile:hover{border-color:' + PDF_ACCENT + ';}'
                + '.pdf-tile.sel{border-color:' + PDF_ACCENT + ';background:' + PDF_ACCENT_SOFT + ';}'
                + '.pdf-tile.dragging{opacity:.5;}'
                + '.pdf-thumb{width:100%;height:150px;object-fit:contain;background:#fff;border-radius:6px;}'
                + '.pdf-cap{font-size:11px;margin-top:4px;color:var(--text-secondary,#64748B);}'
                + '.pdf-badge{position:absolute;top:8px;right:8px;background:' + PDF_ACCENT + ';color:#fff;font-size:11px;font-weight:700;border-radius:8px;padding:2px 6px;}'
                + '.pdf-order{position:absolute;top:8px;left:8px;background:#1e293b;color:#fff;font-size:11px;font-weight:700;border-radius:8px;padding:2px 6px;}'
                + '.pdf-file{display:flex;align-items:center;gap:10px;padding:8px 10px;border-radius:12px;background:var(--bg-hover,rgba(148,163,184,.08));border:1px solid var(--border-color,rgba(100,116,139,.25));margin-bottom:6px;}'
                + '.pdf-file-name{flex:1;font-size:13px;font-weight:600;color:var(--text-main,#1e293b);overflow:hidden;text-overflow:ellipsis;white-space:nowrap;}'
                + '.pdf-file-meta{font-size:11px;color:var(--text-secondary,#64748B);}'
                + '.pdf-input{width:100%;padding:9px 12px;border-radius:10px;border:1px solid var(--border-color,rgba(100,116,139,.35));background:transparent;color:var(--text-main,#1e293b);font-size:14px;}'
                + '.pdf-result{display:flex;align-items:center;gap:8px;margin-top:8px;padding:10px 12px;border-radius:12px;background:' + PDF_ACCENT_SOFT + ';border:1px solid ' + PDF_ACCENT_BORDER + ';}';
            document.head.appendChild(st);
        }

        function pdfThumbUrl(id, page) {
            return '/api/pdf/thumb?id=' + encodeURIComponent(id) + '&page=' + page;
        }

        function pdfFileToB64(file) {
            return new Promise(function (resolve, reject) {
                const fr = new FileReader();
                fr.onload = function () {
                    const s = String(fr.result);
                    const comma = s.indexOf(',');
                    resolve(comma >= 0 ? s.substring(comma + 1) : s);
                };
                fr.onerror = function () { reject(fr.error); };
                fr.readAsDataURL(file);
            });
        }

        async function pdfOpenFile(file) {
            const b64 = await pdfFileToB64(file);
            const res = await fetch('/api/pdf/open', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ name: file.name, b64: b64 })
            });
            const data = await res.json();
            if (!data || !data.success) throw new Error((data && data.message) || 'gagal');
            return { id: data.id, pageCount: data.pageCount, name: file.name };
        }

        window.pdfPick = function () { document.getElementById('pdfFileInput').click(); };

        window.pdfFilesChosen = async function (input) {
            const files = Array.prototype.slice.call(input.files || []);
            if (!files.length) return;
            const s = window.pdf;
            s.busy = true; s.status = 'Mengunggah ' + files.length + ' berkas ke perangkat...';
            pdfRender();
            try {
                if (s.sub === 'merge') {
                    for (let i = 0; i < files.length; i++) {
                        const d = await pdfOpenFile(files[i]);
                        s.docs.push(d);
                    }
                    s.status = s.docs.length + ' berkas dimuat. Urutan daftar = urutan hasil.';
                } else {
                    const d = await pdfOpenFile(files[0]);
                    s.docs = [d];
                    s.order = []; for (let i = 0; i < d.pageCount; i++) s.order.push(i);
                    s.selected = {}; s.rotations = {};
                    s.status = d.name + ' - ' + d.pageCount + ' halaman';
                }
            } catch (e) {
                s.status = 'Gagal: ' + e.message;
            }
            s.busy = false;
            input.value = '';
            pdfRender();
        };

        window.pdfRemoveDoc = function (idx) {
            const s = window.pdf;
            if (s.sub === 'merge') { s.docs.splice(idx, 1); pdfRender(); }
        };

        window.pdfToggleSel = function (page) {
            const s = window.pdf;
            if (s.selected[page]) delete s.selected[page]; else s.selected[page] = true;
            pdfRender();
        };

        window.pdfCycleRot = function (page) {
            const s = window.pdf;
            const cur = s.rotations[page] || 0;
            const next = (cur + 90) % 360;
            if (next === 0) delete s.rotations[page]; else s.rotations[page] = next;
            pdfRender();
        };

        window.pdfRotateAll = function () {
            const s = window.pdf;
            if (!s.docs[0]) return;
            for (let i = 0; i < s.docs[0].pageCount; i++) {
                const cur = s.rotations[i] || 0;
                s.rotations[i] = (cur + 90) % 360;
            }
            pdfRender();
        };

        window.pdfRangesChange = function (v) { window.pdf.ranges = v; };
        window.pdfPerPageChange = function (v) { window.pdf.perPage = v; };

        // --- drag & drop reorder (HTML5) ---
        window.pdfDragStart = function (pos) { window.pdf.drag = pos; };
        window.pdfDragOver = function (ev) { ev.preventDefault(); };
        window.pdfDrop = function (to) {
            const s = window.pdf;
            const from = s.drag;
            if (from < 0 || from === to) return;
            const moved = s.order.splice(from, 1)[0];
            s.order.splice(to, 0, moved);
            s.drag = -1;
            pdfRender();
        };
        window.pdfMove = function (from, to) {
            const s = window.pdf;
            if (to < 0 || to >= s.order.length) return;
            const moved = s.order.splice(from, 1)[0];
            s.order.splice(to, 0, moved);
            pdfRender();
        };

        window.pdfRun = async function () {
            const s = window.pdf;
            let payload = {};
            if (s.sub === 'merge') {
                if (s.docs.length < 2) { s.status = 'Pilih minimal 2 PDF.'; pdfRender(); return; }
                payload = { tool: 'merge', ids: s.docs.map(function (d) { return d.id; }) };
            } else {
                if (!s.docs[0]) { s.status = 'Pilih PDF dulu.'; pdfRender(); return; }
                const id = s.docs[0].id;
                if (s.sub === 'reorder') payload = { tool: 'reorder', id: id, order: s.order };
                else if (s.sub === 'delete') {
                    const pages = Object.keys(s.selected).map(Number);
                    if (!pages.length) { s.status = 'Pilih halaman yang mau dihapus.'; pdfRender(); return; }
                    payload = { tool: 'delete', id: id, pages: pages };
                } else if (s.sub === 'extract') {
                    const pages = Object.keys(s.selected).map(Number);
                    if (!pages.length) { s.status = 'Pilih halaman yang mau diekstrak.'; pdfRender(); return; }
                    payload = { tool: 'extract', id: id, pages: pages };
                } else if (s.sub === 'rotate') {
                    if (!Object.keys(s.rotations).length) { s.status = 'Ketuk halaman untuk menentukan putaran.'; pdfRender(); return; }
                    payload = { tool: 'rotate', id: id, rotations: s.rotations };
                } else if (s.sub === 'split') {
                    if (s.perPage) { payload = { tool: 'split', id: id, perPage: true }; }
                    else {
                        const ranges = pdfParseRanges(s.ranges, s.docs[0].pageCount);
                        if (!ranges.length) { s.status = 'Rentang tidak valid. Contoh: 1-3,4,8-10'; pdfRender(); return; }
                        payload = { tool: 'split', id: id, ranges: ranges };
                    }
                }
            }
            s.busy = true; s.status = 'Memproses di perangkat...'; s.results = [];
            pdfRender();
            try {
                const res = await fetch('/api/pdf/op', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify(payload)
                });
                const data = await res.json();
                if (data && data.success) {
                    s.results = data.outIds || [];
                    s.status = 'Selesai. ' + s.results.length + ' berkas siap diunduh.';
                } else {
                    s.status = 'Gagal: ' + ((data && data.message) || 'tidak diketahui');
                }
            } catch (e) {
                s.status = 'Gagal: ' + e.message;
            }
            s.busy = false;
            pdfRender();
        };

        window.pdfDownload = async function (outId, name) {
            try {
                const res = await fetch('/api/pdf/download?id=' + encodeURIComponent(outId));
                const blob = await res.blob();
                const url = URL.createObjectURL(blob);
                const a = document.createElement('a');
                a.href = url; a.download = name || 'hasil.pdf';
                document.body.appendChild(a); a.click(); a.remove();
                setTimeout(function () { URL.revokeObjectURL(url); }, 4000);
            } catch (e) { window.pdf.status = 'Gagal mengunduh: ' + e.message; pdfRender(); }
        };

        function pdfParseRanges(text, total) {
            const out = [];
            const toks = String(text).split(/[,; ]/);
            for (let i = 0; i < toks.length; i++) {
                const t = toks[i];
                if (!t) continue;
                const parts = t.split('-');
                const a = parseInt(parts[0], 10);
                if (isNaN(a)) continue;
                if (parts.length === 1) {
                    if (a >= 1 && a <= total) out.push([a - 1, a - 1]);
                } else {
                    const b = parseInt(parts[1], 10);
                    if (isNaN(b)) continue;
                    let lo = Math.min(a, b), hi = Math.max(a, b);
                    lo = Math.max(1, lo); hi = Math.min(total, hi);
                    if (lo <= hi) out.push([lo - 1, hi - 1]);
                }
            }
            return out;
        }

        function pdfRender() {
            pdfEnsureStyle();
            const host = document.getElementById('tab-content');
            if (!host) return;
            const s = window.pdf;
            const meta = PDF_META[s.sub] || PDF_META.merge;
            const doc = s.docs[0];

            let html = '<div class="pdf-page">';
            html += '<div class="pdf-head"><div class="pdf-avatar"><i class="bi ' + meta.icon + '"></i></div>'
                + '<div><div class="pdf-title">' + meta.title + '</div>'
                + '<div class="pdf-desc">' + meta.desc + '</div></div></div>';

            // Tombol pilih berkas
            const multiple = (s.sub === 'merge') ? ' multiple' : '';
            html += '<button class="pdf-btn pdf-btn-ghost" onclick="pdfPick()" ' + (s.busy ? 'disabled' : '') + '>'
                + '<i class="bi bi-folder2-open"></i><span>' + (s.sub === 'merge' ? 'Pilih beberapa PDF' : 'Pilih PDF') + '</span></button>';
            html += '<input type="file" id="pdfFileInput" accept=".pdf,application/pdf"' + multiple
                + ' style="display:none;" onchange="pdfFilesChosen(this)">';

            if (s.sub === 'merge') {
                html += '<div class="pdf-section">Daftar (urutan = hasil)</div>';
                if (!s.docs.length) {
                    html += '<div class="pdf-desc">Belum ada berkas dipilih.</div>';
                } else {
                    s.docs.forEach(function (d, i) {
                        html += '<div class="pdf-file"><span class="pdf-file-meta">' + (i + 1) + '.</span>'
                            + '<span class="pdf-file-name">' + escapeHtml(d.name) + '</span>'
                            + '<span class="pdf-file-meta">' + d.pageCount + ' hal</span>'
                            + '<button class="pdf-btn pdf-btn-ghost" style="padding:4px 8px;" onclick="pdfRemoveDoc(' + i + ')"><i class="bi bi-x-lg"></i></button></div>';
                    });
                }
            } else if (doc) {
                // Grid thumbnail per-alat
                if (s.sub === 'reorder') {
                    html += '<div class="pdf-section">' + doc.name + ' - seret untuk urut ulang</div>';
                    html += '<div class="pdf-grid">';
                    s.order.forEach(function (page, pos) {
                        html += '<div class="pdf-tile" draggable="true" ondragstart="pdfDragStart(' + pos + ')" ondragover="pdfDragOver(event)" ondrop="pdfDrop(' + pos + ')">'
                            + '<div class="pdf-order">' + (pos + 1) + '</div>'
                            + '<img class="pdf-thumb" src="' + pdfThumbUrl(doc.id, page) + '">'
                            + '<div class="pdf-cap">hlm ' + (page + 1) + '</div>'
                            + '<div style="display:flex;justify-content:space-between;margin-top:2px;">'
                            + '<button class="pdf-btn pdf-btn-ghost" style="padding:2px 8px;" onclick="pdfMove(' + pos + ',' + (pos - 1) + ')"><i class="bi bi-chevron-left"></i></button>'
                            + '<button class="pdf-btn pdf-btn-ghost" style="padding:2px 8px;" onclick="pdfMove(' + pos + ',' + (pos + 1) + ')"><i class="bi bi-chevron-right"></i></button>'
                            + '</div></div>';
                    });
                    html += '</div>';
                } else {
                    html += '<div class="pdf-section">' + doc.name + ' - ' + doc.pageCount + ' halaman</div>';
                    html += '<div class="pdf-grid">';
                    for (let page = 0; page < doc.pageCount; page++) {
                        let sel = false, badge = '';
                        if (s.sub === 'delete' || s.sub === 'extract') sel = !!s.selected[page];
                        if (s.sub === 'rotate') { const r = s.rotations[page] || 0; if (r) { sel = true; badge = '+' + r + 'deg'; } }
                        const onclick = (s.sub === 'rotate') ? 'pdfCycleRot(' + page + ')' : 'pdfToggleSel(' + page + ')';
                        html += '<div class="pdf-tile' + (sel ? ' sel' : '') + '" onclick="' + onclick + '">'
                            + (badge ? '<div class="pdf-badge">' + badge + '</div>' : '')
                            + '<img class="pdf-thumb" src="' + pdfThumbUrl(doc.id, page) + '">'
                            + '<div class="pdf-cap">hlm ' + (page + 1) + '</div></div>';
                    }
                    html += '</div>';
                }
            } else {
                html += '<div class="pdf-section">Belum ada PDF</div><div class="pdf-desc">Pilih satu berkas PDF untuk memulai.</div>';
            }

            // Kontrol khusus split
            if (s.sub === 'split' && doc) {
                html += '<div class="pdf-section">Mode pemisahan</div>';
                html += '<label style="display:flex;align-items:center;gap:8px;font-size:14px;margin-bottom:8px;">'
                    + '<input type="checkbox" ' + (s.perPage ? 'checked' : '') + ' onchange="pdfPerPageChange(this.checked)"> Pisah tiap halaman jadi file sendiri</label>';
                if (!s.perPage) {
                    html += '<input class="pdf-input" placeholder="mis. 1-3,4,8-10" value="' + escapeHtml(s.ranges) + '" oninput="pdfRangesChange(this.value)">';
                }
            }
            // Kontrol khusus rotate
            if (s.sub === 'rotate' && doc) {
                html += '<div style="margin-top:10px;"><button class="pdf-btn pdf-btn-ghost" onclick="pdfRotateAll()" ' + (s.busy ? 'disabled' : '') + '><i class="bi bi-arrow-clockwise"></i><span>Putar semua 90</span></button></div>';
            }

            // Tombol jalankan
            const runLabel = s.sub === 'merge' ? 'Gabungkan' : (s.sub === 'split' ? 'Pisahkan' : (s.sub === 'reorder' ? 'Simpan urutan' : (s.sub === 'delete' ? 'Hapus halaman' : (s.sub === 'extract' ? 'Ekstrak halaman' : 'Terapkan putaran'))));
            const canRun = (s.sub === 'merge') ? (s.docs.length >= 2) : !!doc;
            html += '<div style="margin-top:14px;"><button class="pdf-btn pdf-btn-primary" onclick="pdfRun()" ' + ((s.busy || !canRun) ? 'disabled' : '') + '><i class="bi bi-check-lg"></i><span>' + runLabel + '</span></button></div>';

            if (s.busy) html += '<div class="pdf-status"><i class="bi bi-hourglass-split"></i> ' + escapeHtml(s.status || 'Memproses...') + '</div>';
            else if (s.status) html += '<div class="pdf-status">' + escapeHtml(s.status) + '</div>';

            // Hasil
            if (s.results.length) {
                html += '<div class="pdf-section">Hasil</div>';
                s.results.forEach(function (oid, i) {
                    const nm = s.sub === 'split' ? ('bagian_' + (i + 1) + '.pdf') : (meta.title.replace(/[^A-Za-z]+/g, '_').toLowerCase() + '.pdf');
                    html += '<div class="pdf-result"><i class="bi bi-file-earmark-pdf" style="color:' + PDF_ACCENT + ';"></i>'
                        + '<span class="pdf-file-name">' + escapeHtml(nm) + '</span>'
                        + '<button class="pdf-btn pdf-btn-primary" style="padding:6px 12px;" onclick="pdfDownload(\'' + oid + '\',\'' + nm + '\')"><i class="bi bi-download"></i><span>Unduh</span></button></div>';
                });
            }

            html += '</div>';
            host.innerHTML = html;
        }
        """
    }
}
