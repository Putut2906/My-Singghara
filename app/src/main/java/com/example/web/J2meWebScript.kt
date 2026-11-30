package com.example.web

// Halaman "J2ME Loader" untuk Web Connect / PC. Struktur, teks, dan tata letaknya
// mengikuti J2meLoaderScreen.kt (mobile): header ikon bulat + judul + penghitung game,
// kartu info, tombol tambah, kartu status, label PUSTAKA GAME, keadaan kosong, lalu
// daftar berkas dengan tombol Jalankan dan Hapus.
//
// Pustaka dibaca dan ditulis lewat rute api j2me (games, add, remove) yang memakai
// berkas preferensi dan kunci
// yang sama dengan mobile (mysingghara_prefs / j2me_loader_games), jadi daftar di PC dan
// di HP adalah daftar yang sama.
//
// BATAS PLATFORM yang perlu diketahui: layar mobile sendiri bukan emulator. Ia menyerahkan
// berkas .jar ke engine J2ME-Loader native lewat Intent (lihat launchGame di mobile,
// runtime JVM + MicroEmulator + dexlib/ASM + Mascot Capsule). Browser tidak bisa menjalankan
// bytecode Java ME maupun mengirim Intent, jadi tombol Jalankan di sini tidak dapat
// memulai permainan. Ini bukan pekerjaan yang tertinggal, melainkan batas teknis.
//
// PENTING: raw string di bawah tidak boleh berisi karakter dollar dan tidak boleh memuat
// urutan karakter pembuka komentar blok, karena keduanya merusak template Kotlin.
object J2meWebScript {
    fun getScript(dol: String): String {
        return """
        // =========================================================================
        // --- J2ME LOADER (pustaka game, engine native ada di aplikasi Android/DeX) ---
        // =========================================================================
        const J2M_ACCENT = '#306230';
        const J2M_ACCENT_SOFT = 'rgba(48, 98, 48, 0.10)';
        const J2M_ACCENT_BORDER = 'rgba(48, 98, 48, 0.35)';

        window.j2meGames = [];
        window.j2meStatus = null;
        window.j2meBusy = false;

        function j2mEnsureStyle() {
            if (document.getElementById('j2mStyles')) return;
            const st = document.createElement('style');
            st.id = 'j2mStyles';
            st.textContent =
                '.j2m-page{max-width:760px;margin:0 auto;padding:4px 2px 16px;}'
                + '.j2m-head{display:flex;align-items:center;gap:10px;padding-bottom:12px;}'
                + '.j2m-avatar{width:38px;height:38px;border-radius:50%;background:' + J2M_ACCENT_SOFT + ';'
                + 'display:flex;align-items:center;justify-content:center;flex-shrink:0;color:' + J2M_ACCENT + ';font-size:22px;}'
                + '.j2m-title{font-size:18px;font-weight:700;color:var(--text-main,#1e293b);line-height:1.2;}'
                + '.j2m-subtitle{font-size:12px;color:var(--text-secondary,#64748B);margin-top:2px;}'
                + '.j2m-count{margin-left:auto;font-size:12px;font-weight:600;color:' + J2M_ACCENT + ';white-space:nowrap;}'
                + '.j2m-info{border-radius:18px;padding:16px;font-size:13px;line-height:19px;'
                + 'color:var(--text-secondary,#475569);background:var(--bg-hover,rgba(148,163,184,.10));'
                + 'border:1px solid var(--border-color,rgba(100,116,139,.25));}'
                + '.j2m-add{width:100%;height:52px;margin-top:14px;border:none;border-radius:16px;'
                + 'background:' + J2M_ACCENT + ';color:#fff;font-size:15px;font-weight:700;cursor:pointer;'
                + 'display:flex;align-items:center;justify-content:center;gap:8px;transition:.15s;}'
                + '.j2m-add:hover{background:#274d27;}'
                + '.j2m-add:disabled{opacity:.6;cursor:default;}'
                + '.j2m-status{margin-top:10px;border-radius:12px;padding:12px;font-size:12px;'
                + 'color:var(--text-main,#1e293b);background:' + J2M_ACCENT_SOFT + ';border:1px solid ' + J2M_ACCENT_BORDER + ';}'
                + '.j2m-section{font-size:11px;font-weight:700;letter-spacing:1px;text-transform:uppercase;'
                + 'color:var(--text-secondary,#64748B);margin:16px 0 6px;}'
                + '.j2m-empty{display:flex;flex-direction:column;align-items:center;padding:40px 12px;text-align:center;}'
                + '.j2m-empty i{font-size:40px;color:var(--text-secondary,#64748B);opacity:.5;}'
                + '.j2m-empty p{margin:8px 0 0;font-size:13px;color:var(--text-secondary,#64748B);line-height:1.55;}'
                + '.j2m-list{display:flex;flex-direction:column;gap:8px;}'
                + '.j2m-item{display:flex;align-items:center;gap:10px;padding:10px 12px;border-radius:14px;'
                + 'background:var(--bg-hover,rgba(148,163,184,.08));border:1px solid var(--border-color,rgba(100,116,139,.25));}'
                + '.j2m-item-icon{color:' + J2M_ACCENT + ';font-size:20px;flex-shrink:0;}'
                + '.j2m-item-name{flex:1;font-size:14px;font-weight:500;color:var(--text-main,#1e293b);'
                + 'white-space:nowrap;overflow:hidden;text-overflow:ellipsis;}'
                + '.j2m-item-meta{font-size:11px;color:var(--text-secondary,#64748B);white-space:nowrap;}'
                + '.j2m-ic{width:34px;height:34px;border-radius:50%;border:none;background:transparent;cursor:pointer;'
                + 'display:flex;align-items:center;justify-content:center;font-size:17px;flex-shrink:0;transition:.15s;}'
                + '.j2m-ic:hover{background:' + J2M_ACCENT_SOFT + ';}'
                + '.j2m-ic-play{color:' + J2M_ACCENT + ';}'
                + '.j2m-ic-del{color:var(--text-secondary,#64748B);}'
                + '.j2m-ic-del:hover{color:#DC2626;background:rgba(220,38,38,.10);}'
                + 'body.dark .j2m-title,body.dark .j2m-item-name,body.dark .j2m-status{color:#e2e8f0;}';
            document.head.appendChild(st);
        }

        // Aturan nama mengikuti displayName() di mobile: segmen path terakhir tanpa ekstensi.
        function j2mName(uriStr) {
            let seg = uriStr;
            const hash = seg.indexOf('#');
            if (hash !== -1) seg = seg.substring(0, hash);
            seg = seg.split('?')[0];
            const parts = seg.split('/').filter(function (x) { return x.length; });
            seg = parts.length ? parts[parts.length - 1] : uriStr;
            const dot = seg.lastIndexOf('.');
            return dot > 0 ? seg.substring(0, dot) : seg;
        }

        function j2mIsLocal(uriStr) {
            return uriStr.indexOf('file://') === 0;
        }

        async function j2mFetchJson(url, opts) {
            const res = await fetch(url, opts);
            return res.json();
        }

        async function j2meLoadGames() {
            try {
                const data = await j2mFetchJson('/api/j2me/games');
                window.j2meGames = (data && data.games) ? data.games : [];
            } catch (e) {
                window.j2meGames = [];
                window.j2meStatus = 'Gagal memuat pustaka game dari perangkat.';
            }
        }

        function j2mRender() {
            j2mEnsureStyle();
            const host = document.getElementById('tab-content');
            if (!host) return;
            const n = window.j2meGames.length;

            let html = '<div class="j2m-page">';

            // Header
            html += '<div class="j2m-head">'
                + '<div class="j2m-avatar"><i class="bi bi-controller"></i></div>'
                + '<div><div class="j2m-title">J2ME Loader</div>'
                + '<div class="j2m-subtitle">Emulator Game Jadul (Java ME)</div></div>'
                + '<div class="j2m-count">' + n + ' game</div>'
                + '</div>';

            // Kartu info (teks sama seperti mobile)
            html += '<div class="j2m-info">Jalankan game/aplikasi .jar/.jad lawas '
                + '(Nokia, Samsung, Sony Ericsson, dll) secara native di dalam aplikasi. '
                + 'Tambahkan game dari penyimpanan perangkat.</div>';

            // Tombol tambah
            html += '<button class="j2m-add" onclick="j2mPickFile()" ' + (window.j2meBusy ? 'disabled' : '') + '>'
                + '<i class="bi bi-plus-lg"></i><span>Tambah Game (.jar / .jad)</span></button>';
            html += '<input type="file" id="j2mFileInput" accept=".jar,.jad,application/java-archive" '
                + 'style="display:none;" onchange="j2mFileChosen(this)">';

            // Kartu status
            if (window.j2meStatus) {
                html += '<div class="j2m-status">' + escapeHtml(window.j2meStatus) + '</div>';
            }

            html += '<div class="j2m-section">Pustaka Game</div>';

            if (n === 0) {
                html += '<div class="j2m-empty"><i class="bi bi-folder2-open"></i>'
                    + '<p>Belum ada game. Tekan tombol di atas untuk menambahkan file .jar/.jad.</p></div>';
            } else {
                html += '<div class="j2m-list">';
                window.j2meGames.forEach(function (g) {
                    const name = g.name || j2mName(g.uri);
                    const kind = (g.uri.toLowerCase().indexOf('.jad') !== -1) ? '.jad' : '.jar';
                    const src = j2mIsLocal(g.uri) ? 'dari PC' : 'dari HP';
                    html += '<div class="j2m-item">'
                        + '<i class="bi bi-controller j2m-item-icon"></i>'
                        + '<div style="flex:1;min-width:0;">'
                        + '<div class="j2m-item-name">' + escapeHtml(name) + '</div>'
                        + '<div class="j2m-item-meta">' + kind + ' ' + src + '</div>'
                        + '</div>'
                        + '<button class="j2m-ic j2m-ic-play" title="Jalankan" onclick="j2mLaunch(' + DQ() + g.uri.replace(/"/g, '') + DQ() + ')">'
                        + '<i class="bi bi-play-fill"></i></button>'
                        + '<button class="j2m-ic j2m-ic-del" title="Hapus" onclick="j2mRemove(' + DQ() + g.uri.replace(/"/g, '') + DQ() + ')">'
                        + '<i class="bi bi-trash3"></i></button>'
                        + '</div>';
                });
                html += '</div>';
            }

            html += '</div>';
            host.innerHTML = html;
        }

        function DQ() { return String.fromCharCode(39); }

        function j2mPickFile() {
            const inp = document.getElementById('j2mFileInput');
            if (inp) inp.click();
        }

        function j2mFileChosen(input) {
            const f = input.files && input.files[0];
            if (!f) return;
            const lower = f.name.toLowerCase();
            if (lower.indexOf('.jar') === -1 && lower.indexOf('.jad') === -1) {
                window.j2meStatus = 'Hanya berkas .jar atau .jad yang diterima.';
                j2mRender();
                return;
            }
            window.j2meBusy = true;
            window.j2meStatus = 'Mengunggah ' + f.name + ' ke perangkat...';
            j2mRender();
            const reader = new FileReader();
            reader.onload = function () {
                const dataUrl = String(reader.result);
                j2mFetchJson('/api/j2me/add', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify({ name: f.name, data: dataUrl })
                }).then(function (res) {
                    window.j2meBusy = false;
                    if (res && res.success) {
                        window.j2meStatus = 'Ditambahkan: ' + (res.name || f.name) + '. Buka J2ME Loader di HP untuk menjalankannya.';
                        j2meLoadGames().then(j2mRender);
                    } else {
                        window.j2meStatus = 'Gagal menambahkan: ' + ((res && res.message) || 'tidak diketahui');
                        j2mRender();
                    }
                }).catch(function () {
                    window.j2meBusy = false;
                    window.j2meStatus = 'Gagal menambahkan: koneksi terputus.';
                    j2mRender();
                });
            };
            reader.onerror = function () {
                window.j2meBusy = false;
                window.j2meStatus = 'Gagal membaca berkas.';
                j2mRender();
            };
            reader.readAsDataURL(f);
        }

        function j2mRemove(uriStr) {
            window.j2meBusy = true;
            j2mRender();
            j2mFetchJson('/api/j2me/remove', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ uri: uriStr })
            }).then(function () {
                window.j2meBusy = false;
                window.j2meStatus = 'Game dihapus dari pustaka.';
                return j2meLoadGames();
            }).then(j2mRender).catch(function () {
                window.j2meBusy = false;
                window.j2meStatus = 'Gagal menghapus.';
                j2mRender();
            });
        }

        // Engine Java ME bersifat native Android (Intent ke ru.playsoftware.j2meloader.MainActivity),
        // jadi browser tidak dapat menjalankannya. Pesan ini memakai kartu status yang sama
        // seperti layar mobile.
        function j2mLaunch(uriStr) {
            const name = j2mName(uriStr);
            window.j2meStatus = name + ' hanya dapat dijalankan di aplikasi My Singghara pada HP '
                + 'atau Samsung DeX. Engine Java ME bersifat native Android dan tidak bisa berjalan '
                + 'di browser PC. Buka menu Game & Emulator di HP untuk memainkannya.';
            j2mRender();
        }

        window.loadJ2me = function () {
            j2mEnsureStyle();
            j2mRender();
            j2meLoadGames().then(j2mRender);
        };
        """
    }
}
