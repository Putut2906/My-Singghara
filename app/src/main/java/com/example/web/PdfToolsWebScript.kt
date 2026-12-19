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
                ranges: '', perPage: false, results: [], busy: false, status: '', drag: -1,
                page: 0, annots: [], selAnnot: -1, ovlDoc: null,
                signStrokes: [], signImg: '',
                wmText: '', wmSize: 48, wmAlpha: 0.25, wmRotate: 45, wmPos: 'center', wmAll: true, wmImg: '',
                pnPos: 'bottom', pnAlign: 'center', pnFormat: 'N', pnStart: 1, pnSize: 12, pnMargin: 24,
                imgs: [], imgName: '', officeId: '', officeName: '', officeExt: '', officeDir: 'o2p',
                url: '', webTitle: '', cTitle: '', cBody: '', cTpl: 'kosong', convFormat: 'png', convDpi: 150
            };
        }

        const PDF_META = {
            merge:   { title: 'Gabungkan PDF',      icon: 'bi-union',            desc: 'Satukan beberapa PDF jadi satu dokumen sesuai urutan.' },
            split:   { title: 'Pisahkan PDF',       icon: 'bi-scissors',         desc: 'Pecah satu PDF jadi beberapa berkas per rentang atau per halaman.' },
            reorder: { title: 'Atur Ulang Halaman', icon: 'bi-arrow-left-right', desc: 'Seret thumbnail untuk mengubah urutan halaman.' },
            delete:  { title: 'Hapus Halaman',      icon: 'bi-trash',            desc: 'Buang halaman yang tidak diperlukan.' },
            extract: { title: 'Ekstrak Halaman',    icon: 'bi-download',         desc: 'Ambil halaman tertentu jadi PDF baru.' },
            rotate:  { title: 'Putar Halaman',      icon: 'bi-arrow-clockwise',  desc: 'Putar halaman 90/180 derajat untuk memperbaiki orientasi.' },
            edit:    { title: 'Sunting PDF',        icon: 'bi-pencil-square',    desc: 'Tambah teks, gambar, stabilo, coretan, dan kotak langsung di halaman.' },
            sign:    { title: 'Tanda Tangani PDF',  icon: 'bi-vector-pen',       desc: 'Gambar/unggah tanda tangan lalu tempel ke halaman.' },
            watermark:{ title: 'Tambah Tanda Air',  icon: 'bi-water',            desc: 'Tempel teks/gambar transparan sebagai penanda dokumen.' },
            pagenum: { title: 'Tambah Nomor Halaman', icon: 'bi-list-ol',        desc: 'Beri nomor halaman otomatis di header atau footer.' },
            redact:  { title: 'Hitamkan PDF',       icon: 'bi-eye-slash',        desc: 'Tandai area sensitif; jadi gambar permanen (tidak bisa disalin).' },
            overlay: { title: 'Overlay PDF',        icon: 'bi-layers',           desc: 'Tumpuk PDF overlay di atas halaman dasar, halaman-per-halaman.' },
            img2pdf: { title: 'Gambar ke PDF',      icon: 'bi-image',            desc: 'Ubah satu/beberapa gambar (JPG, PNG, dll.) jadi satu PDF.' },
            pdf2img: { title: 'PDF ke Gambar',      icon: 'bi-images',           desc: 'Tiap halaman PDF jadi gambar PNG/JPG, dikemas ZIP.' },
            extractimg:{ title: 'Ekstrak Gambar PDF', icon: 'bi-file-earmark-image', desc: 'Ambil semua gambar tertanam dalam PDF (dikemas ZIP).' },
            office:  { title: 'Konverter PDF',      icon: 'bi-arrow-repeat',     desc: 'Word/Excel/PowerPoint bolak-balik dengan PDF (berbasis isi OOXML).' },
            web2pdf: { title: 'Halaman Web ke PDF', icon: 'bi-globe2',           desc: 'Simpan tampilan URL jadi PDF. Butuh internet di perangkat.' },
            create:  { title: 'Buat PDF',           icon: 'bi-file-earmark-plus',desc: 'Buat PDF baru dari teks/templat sederhana.' },
            compress:{ title: 'Kompres PDF',        icon: 'bi-file-zip',         desc: 'Perkecil ukuran berkas PDF, jaga kualitas visual (gambar dipadatkan).' },
            optimize:{ title: 'Optimasi PDF untuk Web', icon: 'bi-speedometer2', desc: 'Susun ulang &amp; padatkan agar lebih ringan dimuat browser (bukan linearisasi Fast Web View).' },
            protect: { title: 'Lindungi PDF',       icon: 'bi-shield-lock',      desc: 'Kunci dengan kata sandi &amp; batasi cetak/salin/ubah (128-bit).' },
            unlock:  { title: 'Buka Kunci PDF',     icon: 'bi-unlock',           desc: 'Hapus kata sandi &amp; batasan (harus tahu sandi aslinya).' },
            ocr:     { title: 'PDF OCR',            icon: 'bi-upc-scan',         desc: 'Kenali huruf hasil scan/foto (on-device) agar teks bisa diseleksi/disalin/dicari.' },
            compare: { title: 'Bandingkan File PDF', icon: 'bi-arrow-left-right', desc: 'Deteksi &amp; sorot perbedaan teks antar dua versi PDF.' }
        };

        const PDF_NEW = { edit: 1, sign: 1, watermark: 1, pagenum: 1, redact: 1, overlay: 1, img2pdf: 1, pdf2img: 1, extractimg: 1, office: 1, web2pdf: 1, create: 1, compress: 1, optimize: 1, protect: 1, unlock: 1, ocr: 1, compare: 1 };

        function pdfStateReset(newSub) {
            const s = window.pdf;
            s.sub = newSub;
            s.docs = []; s.order = []; s.selected = {}; s.rotations = {};
            s.ranges = ''; s.perPage = false; s.results = []; s.busy = false; s.status = '';
            s.page = 0; s.annots = []; s.selAnnot = -1; s.ovlDoc = null;
            s.signStrokes = []; s.signImg = '';
            s.wmImg = '';
            s.imgs = []; s.imgName = ''; s.officeId = ''; s.officeName = ''; s.officeExt = ''; s.url = ''; s.webTitle = ''; s.cTitle = ''; s.cBody = '';
            s.compQuality = 60; s.pUserPw = ''; s.pOwnerPw = ''; s.pPrint = true; s.pCopy = false; s.pModify = false;
            s.uPw = ''; s.ocrDpi = 200; s.cmpB = null; s.diff = null;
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

        // ---- helper umum alat baru ----
        function pdfStripB64(u) { if (!u) return ''; const i = String(u).indexOf(','); return i >= 0 ? u.substring(i + 1) : u; }
        function pdfHexToRgb(hex) {
            hex = String(hex).replace('#', '');
            if (hex.length === 3) hex = hex[0] + hex[0] + hex[1] + hex[1] + hex[2] + hex[2];
            const n = parseInt(hex, 16) || 0; return [(n >> 16) & 255, (n >> 8) & 255, n & 255];
        }
        window.pdfSet = function (k, v) { window.pdf[k] = v; };
        window.pdfSetNum = function (k, v) { window.pdf[k] = Number(v); };
        window.pdfSetBool = function (k, v) { window.pdf[k] = v; };

        window.pdfSetPage = function (p) {
            const s = window.pdf; const d = s.docs[0]; if (!d) return;
            s.page = Math.max(0, Math.min(d.pageCount - 1, p)); s.selAnnot = -1; pdfRender();
        };

        // ---- editor anotasi (Sunting / Redaksi) ----
        window.pdfAddText = function () {
            const s = window.pdf; const inp = document.getElementById('pdfTextInput'); const col = document.getElementById('pdfTextColor');
            const t = inp ? inp.value.trim() : ''; if (!t) { s.status = 'Isi teks dulu.'; pdfRender(); return; }
            const css = col ? col.value : '#111111'; const rgb = pdfHexToRgb(css);
            s.annots.push({ page: s.page, kind: 0, fx: 0.08, fy: 0.1, fw: 0.5, fh: 0.06, text: t, fontSize: 24, bold: false, css: css, r: rgb[0], g: rgb[1], b: rgb[2], alpha: 1 });
            s.selAnnot = s.annots.length - 1; pdfRender();
        };
        window.pdfAddImg = async function (input) {
            const f = input.files[0]; if (!f) return; const b64 = await pdfFileToB64(f);
            const s = window.pdf; s.annots.push({ page: s.page, kind: 1, fx: 0.1, fy: 0.1, fw: 0.3, fh: 0.2, img: b64, alpha: 1 });
            s.selAnnot = s.annots.length - 1; input.value = ''; pdfRender();
        };
        window.pdfAddBox = function (mode) {
            const s = window.pdf;
            const css = mode === 2 ? '#FFEB3B' : (mode === 3 ? '#E53935' : (mode === 1 ? '#111111' : '#000000'));
            const rgb = pdfHexToRgb(css);
            s.annots.push({ page: s.page, kind: 2, mode: mode, fx: 0.1, fy: 0.15, fw: 0.4, fh: 0.08, css: css, r: rgb[0], g: rgb[1], b: rgb[2], alpha: mode === 2 ? 0.45 : 1 });
            s.selAnnot = s.annots.length - 1; pdfRender();
        };
        window.pdfRemoveAnnot = function () {
            const s = window.pdf; if (s.selAnnot >= 0) { s.annots.splice(s.selAnnot, 1); s.selAnnot = -1; pdfRender(); }
        };
        window.pdfAnnotDown = function (ev, idx, mode) {
            ev.preventDefault(); ev.stopPropagation();
            const s = window.pdf; s.selAnnot = idx;
            const stage = document.getElementById('pdfStage'); if (!stage) return;
            s._drag = { idx: idx, mode: mode, rect: stage.getBoundingClientRect(), startX: ev.clientX, startY: ev.clientY,
                origFx: s.annots[idx].fx, origFy: s.annots[idx].fy, origFw: s.annots[idx].fw, origFh: s.annots[idx].fh };
            document.addEventListener('mousemove', pdfAnnotMove);
            document.addEventListener('mouseup', pdfAnnotUp);
        };
        window.pdfAnnotMove = function (ev) {
            const s = window.pdf; const d = s._drag; if (!d) return;
            const a = s.annots[d.idx]; if (!a) return;
            const dx = (ev.clientX - d.startX) / d.rect.width;
            const dy = (ev.clientY - d.startY) / d.rect.height;
            if (d.mode === 'resize') {
                a.fw = Math.max(0.02, Math.min(1 - a.fx, d.origFw + dx));
                a.fh = Math.max(0.02, Math.min(1 - a.fy, d.origFh + dy));
            } else {
                a.fx = Math.max(0, Math.min(1 - a.fw, d.origFx + dx));
                a.fy = Math.max(0, Math.min(1 - a.fh, d.origFy + dy));
            }
            const el = document.getElementById('pdfAnnot_' + d.idx);
            if (el) { el.style.left = (a.fx * 100) + '%'; el.style.top = (a.fy * 100) + '%'; el.style.width = (a.fw * 100) + '%'; el.style.height = (a.fh * 100) + '%'; }
        };
        window.pdfAnnotUp = function () {
            window.pdf._drag = null;
            document.removeEventListener('mousemove', pdfAnnotMove);
            document.removeEventListener('mouseup', pdfAnnotUp);
            pdfRender();
        };

        // ---- kanvas tanda tangan ----
        window.pdfSignDown = function (ev) {
            const c = document.getElementById('pdfSignCanvas'); if (!c) return;
            const r = c.getBoundingClientRect();
            const x = (ev.clientX - r.left) * (c.width / r.width);
            const y = (ev.clientY - r.top) * (c.height / r.height);
            const s = window.pdf; s._signCur = [{ x: x, y: y }]; s._signDrawing = true;
            const ctx = c.getContext('2d'); ctx.strokeStyle = '#000'; ctx.lineWidth = 3; ctx.lineCap = 'round'; ctx.lineJoin = 'round';
            ctx.beginPath(); ctx.moveTo(x, y); ev.preventDefault();
        };
        window.pdfSignMove = function (ev) {
            const s = window.pdf; if (!s._signDrawing) return;
            const c = document.getElementById('pdfSignCanvas'); const r = c.getBoundingClientRect();
            const x = (ev.clientX - r.left) * (c.width / r.width);
            const y = (ev.clientY - r.top) * (c.height / r.height);
            const ctx = c.getContext('2d'); ctx.lineTo(x, y); ctx.stroke(); s._signCur.push({ x: x, y: y }); ev.preventDefault();
        };
        window.pdfSignUp = function () {
            const s = window.pdf; if (!s._signDrawing) return; s._signDrawing = false;
            if (s._signCur && s._signCur.length > 1) { s.signStrokes.push(s._signCur); s.signImg = ''; }
        };
        window.pdfSignClear = function () {
            const s = window.pdf; s.signStrokes = []; s.signImg = '';
            const c = document.getElementById('pdfSignCanvas'); if (c) c.getContext('2d').clearRect(0, 0, c.width, c.height);
            pdfRender();
        };
        window.pdfSignUpload = async function (input) {
            const f = input.files[0]; if (!f) return; const b64 = await pdfFileToB64(f);
            const s = window.pdf; s.signImg = 'data:image/png;base64,' + b64; s.signStrokes = []; input.value = ''; pdfRender();
        };
        function pdfSignDataUrl() {
            const s = window.pdf; if (s.signImg) return s.signImg;
            if (!s.signStrokes.length) return '';
            const c = document.createElement('canvas'); c.width = 480; c.height = 200;
            const ctx = c.getContext('2d'); ctx.strokeStyle = '#000'; ctx.lineWidth = 3; ctx.lineCap = 'round'; ctx.lineJoin = 'round';
            s.signStrokes.forEach(function (st) { if (st.length < 2) return; ctx.beginPath(); ctx.moveTo(st[0].x, st[0].y); for (let k = 1; k < st.length; k++) ctx.lineTo(st[k].x, st[k].y); ctx.stroke(); });
            return c.toDataURL('image/png');
        }

        // ---- unggah gambar watermark / pdf overlay ----
        window.pdfWmUpload = async function (input) {
            const f = input.files[0]; if (!f) return; const b64 = await pdfFileToB64(f);
            window.pdf.wmImg = b64; input.value = ''; pdfRender();
        };
        window.pdfPickOverlay = async function (input) {
            const f = input.files[0]; if (!f) return;
            const s = window.pdf; s.busy = true; s.status = 'Mengunggah PDF overlay...'; pdfRender();
            try { s.ovlDoc = await pdfOpenFile(f); s.status = 'Overlay: ' + s.ovlDoc.name + ' (' + s.ovlDoc.pageCount + ' hal)'; }
            catch (e) { s.status = 'Gagal: ' + e.message; }
            s.busy = false; input.value = ''; pdfRender();
        };

        window.pdfChooseImages = async function (input) {
            const files = Array.prototype.slice.call(input.files || []); if (!files.length) return;
            const s = window.pdf; s.busy = true; s.status = 'Mengunggah ' + files.length + ' gambar...'; pdfRender();
            try { s.imgName = files[0].name || ''; for (let i = 0; i < files.length; i++) { s.imgs.push(await pdfFileToB64(files[i])); } s.status = s.imgs.length + ' gambar siap.'; }
            catch (e) { s.status = 'Gagal: ' + e.message; }
            s.busy = false; input.value = ''; pdfRender();
        };
        window.pdfChooseOffice = async function (input) {
            const f = input.files[0]; if (!f) return;
            const s = window.pdf; s.busy = true; s.status = 'Mengunggah berkas...'; pdfRender();
            try {
                const b64 = await pdfFileToB64(f);
                const res = await fetch('/api/pdf/open_any', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ name: f.name, b64: b64 }) });
                const d = await res.json();
                if (d && d.success) { s.officeId = d.id; s.officeName = d.name; s.officeExt = d.ext; s.status = 'Berkas: ' + d.name; }
                else s.status = 'Gagal: ' + ((d && d.message) || '');
            } catch (e) { s.status = 'Gagal: ' + e.message; }
            s.busy = false; input.value = ''; pdfRender();
        };

        window.pdfChooseCompareB = async function (input) {
            const f = input.files[0]; if (!f) return;
            const s = window.pdf; s.busy = true; s.status = 'Mengunggah PDF B...'; pdfRender();
            try { s.cmpB = await pdfOpenFile(f); s.status = 'PDF B dimuat: ' + s.cmpB.name; }
            catch (e) { s.status = 'Gagal: ' + e.message; }
            s.busy = false; input.value = ''; pdfRender();
        };

        function pdfAnnotToPayload(a) {
            return { kind: a.kind, page: a.page, x: a.fx, y: a.fy, w: a.fw, h: a.fh, text: a.text || '',
                fontSize: a.fontSize || 14, bold: !!a.bold, italic: false, rotate: 0,
                alpha: (a.alpha != null ? a.alpha : 1), r: a.r || 0, g: a.g || 0, b: a.b || 0,
                lineWidth: 2, mode: a.mode || 0, img: a.img || '' };
        }

        window.pdfRun = async function () {
            const s = window.pdf;
            let payload = {};
            if (s.sub === 'img2pdf') {
                if (!s.imgs.length) { s.status = 'Pilih gambar dulu.'; pdfRender(); return; }
                payload = { tool: 'img2pdf', imgs: s.imgs };
            } else if (s.sub === 'web2pdf') {
                if (!String(s.url).trim()) { s.status = 'Isi URL dulu.'; pdfRender(); return; }
                payload = { tool: 'web2pdf', url: s.url };
            } else if (s.sub === 'create') {
                if (!String(s.cTitle).trim() && !String(s.cBody).trim()) { s.status = 'Isi judul atau isi dokumen.'; pdfRender(); return; }
                payload = { tool: 'create', title: s.cTitle, body: s.cBody, template: s.cTpl };
            } else if (s.sub === 'office') {
                if (s.officeDir === 'o2p') {
                    if (!s.officeId) { s.status = 'Pilih berkas Office dulu.'; pdfRender(); return; }
                    payload = { tool: 'office2pdf', id: s.officeId };
                } else {
                    if (!s.docs[0]) { s.status = 'Pilih PDF dulu.'; pdfRender(); return; }
                    payload = { tool: 'pdf2office', id: s.docs[0].id, target: (s.officeTarget || 'docx') };
                }
            } else if (s.sub === 'merge') {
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
                } else if (s.sub === 'edit') {
                    if (!s.annots.length) { s.status = 'Tambahkan minimal satu elemen.'; pdfRender(); return; }
                    payload = { tool: 'edit', id: id, annots: s.annots.map(pdfAnnotToPayload) };
                } else if (s.sub === 'redact') {
                    if (!s.annots.length) { s.status = 'Tambahkan minimal satu kotak.'; pdfRender(); return; }
                    payload = { tool: 'redact', id: id, boxes: s.annots.map(function (a) { return { page: a.page, x: a.fx, y: a.fy, w: a.fw, h: a.fh }; }) };
                } else if (s.sub === 'sign') {
                    const du = pdfSignDataUrl(); if (!du) { s.status = 'Gambar/unggah tanda tangan dulu.'; pdfRender(); return; }
                    payload = { tool: 'sign', id: id, img: pdfStripB64(du), page: s.page, position: (s.signPos || 'bottom-right'), width: (s.signWidth || 0.35), margin: 28 };
                } else if (s.sub === 'watermark') {
                    if (!String(s.wmText).trim() && !s.wmImg) { s.status = 'Isi teks atau pilih gambar tanda air.'; pdfRender(); return; }
                    payload = { tool: 'watermark', id: id, text: s.wmText, img: s.wmImg, size: s.wmSize, alpha: s.wmAlpha, rotate: s.wmRotate, position: s.wmPos, r: 120, g: 120, b: 120, pages: s.wmAll ? null : [s.page] };
                } else if (s.sub === 'pagenum') {
                    payload = { tool: 'pagenum', id: id, position: s.pnPos, align: s.pnAlign, format: s.pnFormat, start: s.pnStart, size: s.pnSize, margin: s.pnMargin };
                } else if (s.sub === 'overlay') {
                    if (!s.ovlDoc) { s.status = 'Pilih PDF overlay juga.'; pdfRender(); return; }
                    payload = { tool: 'overlay', id: id, ovlId: s.ovlDoc.id };
                } else if (s.sub === 'pdf2img') {
                    payload = { tool: 'pdf2img', id: id, format: s.convFormat, dpi: s.convDpi };
                } else if (s.sub === 'extractimg') {
                    payload = { tool: 'extractimg', id: id };
                } else if (s.sub === 'compress') {
                    payload = { tool: 'compress', id: id, quality: Math.round(s.compQuality) };
                } else if (s.sub === 'optimize') {
                    payload = { tool: 'optimize', id: id };
                } else if (s.sub === 'protect') {
                    if (!String(s.pUserPw) && !String(s.pOwnerPw)) { s.status = 'Isi kata sandi pembuka dulu.'; pdfRender(); return; }
                    payload = { tool: 'protect', id: id, userPw: s.pUserPw, ownerPw: s.pOwnerPw, allowPrint: !!s.pPrint, allowCopy: !!s.pCopy, allowModify: !!s.pModify };
                } else if (s.sub === 'unlock') {
                    payload = { tool: 'unlock', id: id, password: s.uPw };
                } else if (s.sub === 'ocr') {
                    payload = { tool: 'ocr', id: id, dpi: s.ocrDpi };
                } else if (s.sub === 'compare') {
                    if (!s.cmpB) { s.status = 'Pilih PDF B juga.'; pdfRender(); return; }
                    payload = { tool: 'compare', id: id, bId: s.cmpB.id };
                }
            }
            s.busy = true; s.status = 'Memproses di perangkat...'; s.results = []; if (s.sub !== 'compare') s.diff = null;
            pdfRender();
            try {
                const res = await fetch('/api/pdf/op', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify(payload)
                });
                const data = await res.json();
                if (data && data.pages) {
                    s.diff = data;
                    s.status = (data.changedCount || 0) + ' dari ' + (data.pages.length) + ' halaman berbeda.';
                } else if (data && data.success) {
                    s.results = data.outIds || []; s.webTitle = data.title || '';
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

        // Nama dasar berkas sumber (buang ekstensi, sisakan karakter aman).
        function pdfBaseName(str) {
            var s = String(str || '');
            var d = s.lastIndexOf('.');
            if (d > 0) s = s.substring(0, d);
            var out = '';
            for (var i = 0; i < s.length; i++) {
                var ch = s.charAt(i);
                var ok = (ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9') || ch === '_' || ch === '-';
                var add = ok ? ch : '_';
                if (add === '_' && out.length > 0 && out.charAt(out.length - 1) === '_') continue;
                out += add;
            }
            while (out.charAt(0) === '_') out = out.substring(1);
            while (out.length > 0 && out.charAt(out.length - 1) === '_') out = out.substring(0, out.length - 1);
            return out || 'dokumen';
        }
        // Suffix alat per sub-menu (selaras dengan mobile).
        function pdfSuffix(sub) {
            var m = { merge: 'gabung', split: 'bagian', reorder: 'urut', delete: 'hapus', extract: 'ekstrak', rotate: 'putar',
                edit: 'sunting', sign: 'ttd', watermark: 'watermark', pagenum: 'nomor', redact: 'hitam', overlay: 'overlay',
                img2pdf: 'ke_pdf', pdf2img: 'ke_gambar', extractimg: 'gambar', web2pdf: 'web', create: 'baru',
                compress: 'kompres', optimize: 'optimasi', protect: 'kunci', unlock: 'buka', ocr: 'ocr', compare: 'banding' };
            return m[sub] || 'hasil';
        }
        // Nama dasar dari URL: buang scheme, ambil segmen path terakhir, jika kosong pakai host.
        function pdfBaseFromUrl(url) {
            var s = String(url || '').replace(/^[A-Za-z]+:/, '').replace(/^\/\//, '');
            var hi = s.indexOf('#'); if (hi >= 0) s = s.substring(0, hi);
            var qm = s.indexOf('?'); if (qm >= 0) s = s.substring(0, qm);
            while (s.length > 0 && s.charAt(s.length - 1) === '/') s = s.substring(0, s.length - 1);
            var sl = s.lastIndexOf('/');
            var pick = sl >= 0 ? s.substring(sl + 1) : s;
            if (!pick) { var fs = s.indexOf('/'); pick = fs >= 0 ? s.substring(0, fs) : s; }
            return pdfBaseName(pick);
        }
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

        function pdfPageStepper(doc) {
            const s = window.pdf;
            return '<div style="display:flex;align-items:center;gap:8px;margin:8px 0;">'
                + '<button class="pdf-btn pdf-btn-ghost" style="padding:4px 10px;" onclick="pdfSetPage(' + (s.page - 1) + ')" ' + (s.page <= 0 ? 'disabled' : '') + '><i class="bi bi-chevron-left"></i></button>'
                + '<span style="font-size:13px;min-width:96px;text-align:center;">Halaman ' + (s.page + 1) + ' / ' + doc.pageCount + '</span>'
                + '<button class="pdf-btn pdf-btn-ghost" style="padding:4px 10px;" onclick="pdfSetPage(' + (s.page + 1) + ')" ' + (s.page >= doc.pageCount - 1 ? 'disabled' : '') + '><i class="bi bi-chevron-right"></i></button>'
                + '</div>';
        }

        function pdfAnnotStage(doc) {
            const s = window.pdf;
            let h = '<div id="pdfStage" style="position:relative;display:inline-block;max-width:100%;border:1px solid rgba(100,116,139,.3);background:#fff;">'
                + '<img src="' + pdfThumbUrl(doc.id, s.page) + '" style="display:block;max-width:100%;width:520px;" ondragstart="return false;">';
            s.annots.forEach(function (a, idx) {
                if (a.page !== s.page) return;
                let inner = '', bg = 'transparent';
                if (a.kind === 0) inner = '<span style="color:' + a.css + ';font-size:' + a.fontSize + 'px;font-weight:' + (a.bold ? '700' : '400') + ';white-space:nowrap;">' + escapeHtml(a.text) + '</span>';
                else if (a.kind === 1 && a.img) inner = '<img src="data:image/png;base64,' + a.img + '" style="width:100%;height:100%;object-fit:contain;" ondragstart="return false;">';
                else if (a.kind === 2) { if (a.mode === 2) bg = 'rgba(255,235,59,.45)'; else if (a.mode === 3) inner = '<div style="position:absolute;top:50%;left:0;right:0;height:2px;background:' + a.css + ';"></div>'; else if (a.mode === 0) bg = a.css; }
                const outline = (idx === s.selAnnot) ? ('2px solid ' + PDF_ACCENT) : '1px solid #999';
                h += '<div id="pdfAnnot_' + idx + '" class="pdf-annot" onmousedown="pdfAnnotDown(event,' + idx + ',\'move\')" style="position:absolute;left:' + (a.fx * 100) + '%;top:' + (a.fy * 100) + '%;width:' + (a.fw * 100) + '%;height:' + (a.fh * 100) + '%;outline:' + outline + ';background:' + bg + ';cursor:move;box-sizing:border-box;display:flex;align-items:center;justify-content:center;overflow:hidden;">' + inner;
                if (idx === s.selAnnot) h += '<div onmousedown="pdfAnnotDown(event,' + idx + ',\'resize\')" style="position:absolute;right:-7px;bottom:-7px;width:14px;height:14px;background:' + PDF_ACCENT + ';border-radius:50%;cursor:nwse-resize;"></div>';
                h += '</div>';
            });
            h += '</div>';
            return h;
        }

        function pdfSegRow(labels, selected, key, map, isNum) {
            let h = '<div style="display:flex;gap:6px;flex-wrap:wrap;margin:6px 0;">';
            labels.forEach(function (lab) {
                const val = map ? map[lab] : lab;
                const on = String(selected) === String(lab);
                const arg = isNum ? String(val) : ('\'' + val + '\'');
                h += '<button class="pdf-btn ' + (on ? 'pdf-btn-primary' : 'pdf-btn-ghost') + '" style="padding:4px 10px;" onclick="pdfSet' + (isNum ? 'Num' : '') + '(\'' + key + '\',' + arg + ')">' + lab + '</button>';
            });
            return h + '</div>';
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

            // Tombol pilih berkas (tidak perlu untuk img2pdf/web2pdf/create)
            const noDoc = (s.sub === 'img2pdf' || s.sub === 'web2pdf' || s.sub === 'create');
            const multiple = (s.sub === 'merge') ? ' multiple' : '';
            if (!noDoc) {
                const pickLabel = s.sub === 'merge' ? 'Pilih beberapa PDF' : (s.sub === 'overlay' ? 'Pilih PDF dasar' : 'Pilih PDF');
                html += '<button class="pdf-btn pdf-btn-ghost" onclick="pdfPick()" ' + (s.busy ? 'disabled' : '') + '>'
                    + '<i class="bi bi-folder2-open"></i><span>' + pickLabel + '</span></button>';
                html += '<input type="file" id="pdfFileInput" accept=".pdf,application/pdf"' + multiple
                    + ' style="display:none;" onchange="pdfFilesChosen(this)">';
            }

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
            } else if (doc && !PDF_NEW[s.sub]) {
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

            // UI alat baru
            if (PDF_NEW[s.sub]) {
                if (s.sub === 'overlay') {
                    if (s.ovlDoc) html += '<div class="pdf-file" style="margin-top:8px;"><i class="bi bi-layers"></i><span class="pdf-file-name">' + escapeHtml(s.ovlDoc.name) + '</span><span class="pdf-file-meta">' + s.ovlDoc.pageCount + ' hal</span></div>';
                    html += '<div style="margin-top:8px;"><button class="pdf-btn pdf-btn-ghost" onclick="document.getElementById(\'pdfOvlInput\').click()" ' + (s.busy ? 'disabled' : '') + '><i class="bi bi-folder2-open"></i><span>Pilih PDF overlay</span></button>';
                    html += '<input type="file" id="pdfOvlInput" accept=".pdf,application/pdf" style="display:none;" onchange="pdfPickOverlay(this)"></div>';
                } else if (doc && (s.sub === 'edit' || s.sub === 'redact')) {
                    html += pdfPageStepper(doc);
                    html += pdfAnnotStage(doc);
                    html += '<div style="display:flex;flex-wrap:wrap;gap:6px;margin-top:8px;align-items:center;">';
                    if (s.sub === 'edit') {
                        html += '<input id="pdfTextInput" class="pdf-input" style="width:160px;" placeholder="teks baru">';
                        html += '<input id="pdfTextColor" type="color" value="#111111" style="width:34px;height:34px;border:none;background:none;">';
                        html += '<button class="pdf-btn pdf-btn-ghost" onclick="pdfAddText()">+ Teks</button>';
                        html += '<button class="pdf-btn pdf-btn-ghost" onclick="document.getElementById(\'pdfImgInput\').click()">+ Gambar</button>';
                        html += '<input type="file" id="pdfImgInput" accept="image/png,image/jpeg,image/webp" style="display:none;" onchange="pdfAddImg(this)">';
                        html += '<button class="pdf-btn pdf-btn-ghost" onclick="pdfAddBox(2)">Stabilo</button>';
                        html += '<button class="pdf-btn pdf-btn-ghost" onclick="pdfAddBox(3)">Coret</button>';
                        html += '<button class="pdf-btn pdf-btn-ghost" onclick="pdfAddBox(1)">Kotak</button>';
                    } else {
                        html += '<button class="pdf-btn pdf-btn-ghost" onclick="pdfAddBox(0)">+ Kotak Hitam</button>';
                    }
                    html += '<button class="pdf-btn pdf-btn-ghost" onclick="pdfRemoveAnnot()" ' + (s.selAnnot < 0 ? 'disabled' : '') + '><i class="bi bi-trash"></i> Hapus</button>';
                    html += '</div>';
                } else if (doc && s.sub === 'sign') {
                    html += pdfPageStepper(doc);
                    html += '<div class="pdf-section">Gambar tanda tangan</div>';
                    html += '<canvas id="pdfSignCanvas" width="480" height="200" style="width:100%;max-width:480px;height:200px;border:1px solid rgba(100,116,139,.3);border-radius:10px;background:#f7f7f7;touch-action:none;" onpointerdown="pdfSignDown(event)" onpointermove="pdfSignMove(event)" onpointerup="pdfSignUp()" onpointerleave="pdfSignUp()"></canvas>';
                    html += '<div style="display:flex;gap:6px;margin-top:8px;flex-wrap:wrap;">';
                    html += '<button class="pdf-btn pdf-btn-ghost" onclick="pdfSignClear()">Bersihkan</button>';
                    html += '<button class="pdf-btn pdf-btn-ghost" onclick="document.getElementById(\'pdfSignImg\').click()">Unggah gambar</button>';
                    html += '<input type="file" id="pdfSignImg" accept="image/png,image/jpeg,image/webp" style="display:none;" onchange="pdfSignUpload(this)">';
                    if (s.signImg) html += '<span class="pdf-file-meta">gambar dipilih</span>';
                    html += '</div>';
                    html += '<div class="pdf-section">Posisi &amp; ukuran</div>';
                    html += pdfSegRow(['bawah-kanan','bawah-kiri','tengah','atas-kanan','atas-kiri'], ({'bottom-right':'bawah-kanan','bottom-left':'bawah-kiri','center':'tengah','top-right':'atas-kanan','top-left':'atas-kiri'})[s.signPos||'bottom-right']||'bawah-kanan', 'signPos', {'bawah-kanan':'bottom-right','bawah-kiri':'bottom-left','tengah':'center','atas-kanan':'top-right','atas-kiri':'top-left'});
                    html += '<input type="range" min="0.1" max="0.8" step="0.05" value="' + (s.signWidth||0.35) + '" oninput="pdfSetNum(\'signWidth\',this.value)" style="width:100%;">';
                } else if (doc && s.sub === 'watermark') {
                    html += '<label style="display:flex;align-items:center;gap:8px;font-size:14px;margin:8px 0;"><input type="checkbox" ' + (s.wmAll ? 'checked' : '') + ' onchange="pdfSetBool(\'wmAll\',this.checked)"> Semua halaman</label>';
                    if (!s.wmAll) html += pdfPageStepper(doc);
                    html += '<input class="pdf-input" placeholder="mis. RAHASIA / SALINAN" value="' + escapeHtml(s.wmText) + '" oninput="pdfSet(\'wmText\',this.value)" style="margin-bottom:8px;">';
                    html += '<div style="display:flex;gap:6px;flex-wrap:wrap;align-items:center;margin-bottom:8px;"><button class="pdf-btn pdf-btn-ghost" onclick="document.getElementById(\'pdfWmImg\').click()">' + (s.wmImg ? 'Ganti gambar' : 'Pakai gambar juga') + '</button><input type="file" id="pdfWmImg" accept="image/png,image/jpeg,image/webp" style="display:none;" onchange="pdfWmUpload(this)"></div>';
                    html += '<div class="pdf-desc">Ukuran ' + Math.round(s.wmSize) + ' pt</div><input type="range" min="12" max="96" value="' + s.wmSize + '" oninput="pdfSetNum(\'wmSize\',this.value)" style="width:100%;">';
                    html += '<div class="pdf-desc">Transparansi ' + Math.round(s.wmAlpha * 100) + '%</div><input type="range" min="0.05" max="1" step="0.05" value="' + s.wmAlpha + '" oninput="pdfSetNum(\'wmAlpha\',this.value)" style="width:100%;">';
                    html += pdfSegRow(['tengah','atas','bawah','kanan'], ({'center':'tengah','top-left':'atas','bottom-left':'bawah','bottom-right':'kanan'})[s.wmPos]||'tengah', 'wmPos', {'tengah':'center','atas':'top-left','bawah':'bottom-left','kanan':'bottom-right'});
                    html += pdfSegRow(['0','45','90'], String(s.wmRotate), 'wmRotate', null, true);
                } else if (doc && s.sub === 'pagenum') {
                    html += pdfSegRow(['Atas','Bawah'], s.pnPos === 'top' ? 'Atas' : 'Bawah', 'pnPos', { 'Atas':'top','Bawah':'bottom' });
                    html += pdfSegRow(['Kiri','Tengah','Kanan'], ({left:'Kiri',center:'Tengah',right:'Kanan'})[s.pnAlign]||'Tengah', 'pnAlign', { 'Kiri':'left','Tengah':'center','Kanan':'right' });
                    html += pdfSegRow(['N','N/M','Halaman N','H N dari M'], ({'N':'N','N/M':'N/M','Halaman N':'Halaman N','Halaman N dari M':'H N dari M'})[s.pnFormat]||'N', 'pnFormat', { 'N':'N','N/M':'N/M','Halaman N':'Halaman N','H N dari M':'Halaman N dari M' });
                    html += '<div class="pdf-desc">Nomor awal</div><input class="pdf-input" type="number" value="' + s.pnStart + '" oninput="pdfSetNum(\'pnStart\',this.value)" style="margin-bottom:8px;">';
                    html += '<div class="pdf-desc">Ukuran ' + Math.round(s.pnSize) + ' pt</div><input type="range" min="8" max="36" value="' + s.pnSize + '" oninput="pdfSetNum(\'pnSize\',this.value)" style="width:100%;">';
                    html += '<div class="pdf-desc">Margin ' + Math.round(s.pnMargin) + ' pt</div><input type="range" min="8" max="72" value="' + s.pnMargin + '" oninput="pdfSetNum(\'pnMargin\',this.value)" style="width:100%;">';
                } else if (s.sub === 'img2pdf') {
                    html += '<div style="margin-top:8px;"><button class="pdf-btn pdf-btn-ghost" onclick="document.getElementById(\'pdfImgMulti\').click()" ' + (s.busy ? 'disabled' : '') + '><i class="bi bi-image"></i><span>Pilih gambar</span></button>';
                    html += '<input type="file" id="pdfImgMulti" accept="image/png,image/jpeg,image/webp,image/gif" multiple style="display:none;" onchange="pdfChooseImages(this)"></div>';
                    if (s.imgs.length) html += '<div class="pdf-desc" style="margin-top:6px;">' + s.imgs.length + ' gambar siap.</div>';
                } else if (doc && s.sub === 'pdf2img') {
                    html += '<div class="pdf-section">' + escapeHtml(doc.name) + ' - ' + doc.pageCount + ' halaman</div>';
                    html += pdfSegRow(['PNG', 'JPG'], (s.convFormat === 'jpg' ? 'JPG' : 'PNG'), 'convFormat', { 'PNG': 'png', 'JPG': 'jpg' });
                    html += pdfSegRow(['150', '300'], String(s.convDpi), 'convDpi', null, true);
                } else if (doc && s.sub === 'extractimg') {
                    html += '<div class="pdf-section">' + escapeHtml(doc.name) + '</div><div class="pdf-desc">Semua gambar tertanam akan diekstrak ke ZIP.</div>';
                } else if (s.sub === 'office') {
                    html += pdfSegRow(['Office ke PDF', 'PDF ke Office'], s.officeDir === 'o2p' ? 'Office ke PDF' : 'PDF ke Office', 'officeDir', { 'Office ke PDF': 'o2p', 'PDF ke Office': 'p2o' });
                    if (s.officeDir === 'o2p') {
                        html += '<div style="margin-top:8px;"><button class="pdf-btn pdf-btn-ghost" onclick="document.getElementById(\'pdfOfficeInput\').click()" ' + (s.busy ? 'disabled' : '') + '><i class="bi bi-folder2-open"></i><span>' + (s.officeName ? escapeHtml(s.officeName) : 'Pilih Word/Excel/PowerPoint') + '</span></button>';
                        html += '<input type="file" id="pdfOfficeInput" accept=".docx,.xlsx,.pptx" style="display:none;" onchange="pdfChooseOffice(this)"></div>';
                        html += '<div class="pdf-desc" style="margin-top:6px;">Berbasis isi OOXML (.docx/.xlsx/.pptx). Format lama .doc/.xls/.ppt tidak didukung.</div>';
                    } else {
                        html += pdfSegRow(['DOCX', 'CSV', 'TXT'], ({ docx: 'DOCX', csv: 'CSV', txt: 'TXT' })[s.officeTarget || 'docx'] || 'DOCX', 'officeTarget', { 'DOCX': 'docx', 'CSV': 'csv', 'TXT': 'txt' });
                    }
                } else if (s.sub === 'web2pdf') {
                    html += '<input class="pdf-input" placeholder="https://contoh.com" value="' + escapeHtml(s.url) + '" oninput="pdfSet(\'url\',this.value)" style="margin-top:8px;">';
                    html += '<div class="pdf-desc" style="margin-top:6px;">Perangkat memuat halaman ini (butuh internet) lalu menyimpannya jadi PDF.</div>';
                } else if (s.sub === 'create') {
                    html += '<input class="pdf-input" placeholder="Judul" value="' + escapeHtml(s.cTitle) + '" oninput="pdfSet(\'cTitle\',this.value)" style="margin-top:8px;">';
                    html += pdfSegRow(['Kosong', 'Kerangka', 'Surat'], (String(s.cTpl).charAt(0).toUpperCase() + String(s.cTpl).slice(1)), 'cTpl', { 'Kosong': 'kosong', 'Kerangka': 'outline', 'Surat': 'surat' });
                    html += '<textarea class="pdf-input" rows="8" placeholder="Isi dokumen..." oninput="pdfSet(\'cBody\',this.value)" style="margin-top:6px;">' + escapeHtml(s.cBody) + '</textarea>';
                    html += '<div class="pdf-desc" style="margin-top:4px;">Pada templat Kerangka, baris diawali # menjadi judul.</div>';
                } else if (doc && s.sub === 'compress') {
                    html += '<div class="pdf-section">' + escapeHtml(doc.name) + '</div>';
                    html += '<div class="pdf-desc">Kualitas gambar: ' + Math.round(s.compQuality) + '% (lebih rendah = lebih kecil)</div>';
                    html += '<input type="range" min="30" max="90" value="' + s.compQuality + '" oninput="pdfSetNum(\'compQuality\',this.value)" style="width:100%;">';
                    html += '<div class="pdf-desc" style="margin-top:6px;">Teks tetap tajam; hanya gambar yang dipadatkan.</div>';
                } else if (doc && s.sub === 'optimize') {
                    html += '<div class="pdf-section">' + escapeHtml(doc.name) + '</div>';
                    html += '<div class="pdf-desc">Menyusun ulang &amp; memadatkan berkas agar lebih ringan dimuat browser.</div>';
                    html += '<div class="pdf-desc" style="color:#c62828;margin-top:6px;">Catatan: engine offline tidak membuat berkas linearized (Fast Web View) sungguhan.</div>';
                } else if (doc && s.sub === 'protect') {
                    html += '<div class="pdf-section">' + escapeHtml(doc.name) + '</div>';
                    html += '<input class="pdf-input" type="password" placeholder="Kata sandi pembuka" value="' + escapeHtml(s.pUserPw) + '" oninput="pdfSet(\'pUserPw\',this.value)" style="margin-bottom:6px;">';
                    html += '<input class="pdf-input" type="password" placeholder="Kata sandi pemilik (opsional)" value="' + escapeHtml(s.pOwnerPw) + '" oninput="pdfSet(\'pOwnerPw\',this.value)" style="margin-bottom:8px;">';
                    html += '<label style="display:flex;align-items:center;gap:8px;font-size:14px;"><input type="checkbox" ' + (s.pPrint ? 'checked' : '') + ' onchange="pdfSetBool(\'pPrint\',this.checked)"> Izinkan mencetak</label>';
                    html += '<label style="display:flex;align-items:center;gap:8px;font-size:14px;"><input type="checkbox" ' + (s.pCopy ? 'checked' : '') + ' onchange="pdfSetBool(\'pCopy\',this.checked)"> Izinkan menyalin teks</label>';
                    html += '<label style="display:flex;align-items:center;gap:8px;font-size:14px;"><input type="checkbox" ' + (s.pModify ? 'checked' : '') + ' onchange="pdfSetBool(\'pModify\',this.checked)"> Izinkan mengubah/anotasi</label>';
                } else if (doc && s.sub === 'unlock') {
                    html += '<div class="pdf-section">' + escapeHtml(doc.name) + '</div>';
                    html += '<input class="pdf-input" type="password" placeholder="Kata sandi" value="' + escapeHtml(s.uPw) + '" oninput="pdfSet(\'uPw\',this.value)">';
                    html += '<div class="pdf-desc" style="margin-top:6px;">Jika hanya dibatasi hak akses (tanpa sandi buka), coba kosongkan lalu jalankan.</div>';
                } else if (doc && s.sub === 'ocr') {
                    html += '<div class="pdf-section">' + escapeHtml(doc.name) + ' - ' + doc.pageCount + ' halaman</div>';
                    html += pdfSegRow(['150', '200', '300'], String(s.ocrDpi), 'ocrDpi', null, true);
                    html += '<div class="pdf-desc" style="margin-top:6px;">Pengenalan teks on-device. Teks hasil baca jadi lapisan tak terlihat agar bisa disalin/dicari.</div>';
                } else if (s.sub === 'compare') {
                    html += '<div class="pdf-section">PDF A: ' + (doc ? escapeHtml(doc.name) : '(pilih lewat tombol di atas)') + '</div>';
                    html += '<div><button class="pdf-btn pdf-btn-ghost" onclick="document.getElementById(\'pdfCmpB\').click()" ' + (s.busy ? 'disabled' : '') + '><i class="bi bi-folder2-open"></i><span>' + (s.cmpB ? escapeHtml(s.cmpB.name) : 'Pilih PDF B') + '</span></button>';
                    html += '<input type="file" id="pdfCmpB" accept=".pdf,application/pdf" style="display:none;" onchange="pdfChooseCompareB(this)"></div>';
                    if (!doc) html += '<div class="pdf-desc" style="margin-top:6px;">Pilih PDF A lewat tombol "Pilih PDF" di atas, lalu PDF B di sini.</div>';
                }
            }

            // Tombol jalankan
            let runLabel = 'Terapkan';
            if (s.sub === 'merge') runLabel = 'Gabungkan';
            else if (s.sub === 'split') runLabel = 'Pisahkan';
            else if (s.sub === 'reorder') runLabel = 'Simpan urutan';
            else if (s.sub === 'delete') runLabel = 'Hapus halaman';
            else if (s.sub === 'extract') runLabel = 'Ekstrak halaman';
            else if (s.sub === 'rotate') runLabel = 'Terapkan putaran';
            else if (s.sub === 'edit') runLabel = 'Simpan suntingan';
            else if (s.sub === 'redact') runLabel = 'Hitamkan';
            else if (s.sub === 'sign') runLabel = 'Terapkan tanda tangan';
            else if (s.sub === 'watermark') runLabel = 'Terapkan tanda air';
            else if (s.sub === 'pagenum') runLabel = 'Beri nomor halaman';
            else if (s.sub === 'overlay') runLabel = 'Buat overlay';
            else if (s.sub === 'img2pdf') runLabel = 'Buat PDF';
            else if (s.sub === 'pdf2img') runLabel = 'Ekspor ZIP';
            else if (s.sub === 'extractimg') runLabel = 'Ekstrak ZIP';
            else if (s.sub === 'office') runLabel = (s.officeDir === 'o2p') ? 'Buat PDF' : 'Konversi';
            else if (s.sub === 'web2pdf') runLabel = 'Simpan PDF';
            else if (s.sub === 'create') runLabel = 'Buat PDF';
            else if (s.sub === 'compress') runLabel = 'Kompres PDF';
            else if (s.sub === 'optimize') runLabel = 'Optimasi untuk Web';
            else if (s.sub === 'protect') runLabel = 'Lindungi PDF';
            else if (s.sub === 'unlock') runLabel = 'Buka Kunci PDF';
            else if (s.sub === 'ocr') runLabel = 'Jalankan OCR';
            else if (s.sub === 'compare') runLabel = 'Bandingkan';
            let canRun = (s.sub === 'merge') ? (s.docs.length >= 2) : !!doc;
            if (s.sub === 'overlay') canRun = !!doc && !!s.ovlDoc;
            else if (s.sub === 'protect') canRun = !!doc && (!!String(s.pUserPw) || !!String(s.pOwnerPw));
            else if (s.sub === 'compare') canRun = !!doc && !!s.cmpB;
            else if (s.sub === 'img2pdf') canRun = s.imgs.length > 0;
            else if (s.sub === 'web2pdf') canRun = !!String(s.url).trim();
            else if (s.sub === 'create') canRun = !!String(s.cTitle).trim() || !!String(s.cBody).trim();
            else if (s.sub === 'office') canRun = (s.officeDir === 'o2p') ? !!s.officeId : !!doc;
            html += '<div style="margin-top:14px;"><button class="pdf-btn pdf-btn-primary" onclick="pdfRun()" ' + ((s.busy || !canRun) ? 'disabled' : '') + '><i class="bi bi-check-lg"></i><span>' + runLabel + '</span></button></div>';

            if (s.busy) html += '<div class="pdf-status"><i class="bi bi-hourglass-split"></i> ' + escapeHtml(s.status || 'Memproses...') + '</div>';
            else if (s.status) html += '<div class="pdf-status">' + escapeHtml(s.status) + '</div>';

            // Hasil
            if (s.results.length) {
                html += '<div class="pdf-section">Hasil</div>';
                s.results.forEach(function (oid, i) {
                    var base = pdfBaseName(doc ? doc.name : (s.officeName || s.imgName || (s.sub === 'web2pdf' ? (s.webTitle || pdfBaseFromUrl(s.url)) : '')));
                    var nm;
                    if (s.sub === 'split') nm = base + '_bagian_' + (i + 1) + '.pdf';
                    else if (s.sub === 'pdf2img') nm = base + '_ke_gambar.zip';
                    else if (s.sub === 'extractimg') nm = base + '_gambar.zip';
                    else if (s.sub === 'office' && s.officeDir === 'p2o') { var tgt = s.officeTarget || 'docx'; nm = base + '_ke_' + tgt + '.' + tgt; }
                    else if (s.sub === 'office' && s.officeDir === 'o2p') nm = pdfBaseName(s.officeName) + '_ke_pdf.pdf';
                    else nm = base + '_' + pdfSuffix(s.sub) + '.pdf';
                    html += '<div class="pdf-result"><i class="bi bi-file-earmark-pdf" style="color:' + PDF_ACCENT + ';"></i>'
                        + '<span class="pdf-file-name">' + escapeHtml(nm) + '</span>'
                        + '<button class="pdf-btn pdf-btn-primary" style="padding:6px 12px;" onclick="pdfDownload(\'' + oid + '\',\'' + nm + '\')"><i class="bi bi-download"></i><span>Unduh</span></button></div>';
                });
            }

            // Hasil bandingkan (diff teks per halaman)
            if (s.sub === 'compare' && s.diff && s.diff.pages) {
                html += '<div class="pdf-section">Hasil perbandingan &mdash; ' + (s.diff.changedCount || 0) + ' halaman berbeda</div>';
                s.diff.pages.forEach(function (pg) {
                    const bg = pg.changed ? 'rgba(198,40,40,.10)' : 'rgba(148,163,184,.08)';
                    html += '<div style="border:1px solid rgba(100,116,139,.25);border-radius:10px;padding:8px 10px;margin-bottom:8px;background:' + bg + ';">';
                    html += '<div style="font-weight:700;font-size:13px;margin-bottom:4px;">Halaman ' + (pg.page + 1) + (pg.changed ? '' : ' (sama)') + '</div>';
                    if (!pg.lines || !pg.lines.length) html += '<div class="pdf-desc">(kosong)</div>';
                    pg.lines.forEach(function (ln) {
                        const pre = ln.type === 1 ? '- ' : (ln.type === 2 ? '+ ' : '  ');
                        const col = ln.type === 1 ? '#c62828' : (ln.type === 2 ? '#1565c0' : 'inherit');
                        const bgl = ln.type === 1 ? 'rgba(198,40,40,.12)' : (ln.type === 2 ? 'rgba(21,101,192,.12)' : 'transparent');
                        html += '<div style="white-space:pre-wrap;font-family:monospace;font-size:12px;color:' + col + ';background:' + bgl + ';padding:1px 4px;border-radius:4px;">' + escapeHtml(pre + ln.text) + '</div>';
                    });
                    html += '</div>';
                });
            }

            html += '</div>';
            host.innerHTML = html;
        }
        """
    }
}
