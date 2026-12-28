package com.example.web

object TransferFileWebScript {
    fun getScript(dol: String): String {
        return """
        // =========================================================================
        // --- TRANSFER FILE (100% OFFLINE ANTARA HP DAN PC BROWSER) ---
        // =========================================================================

        window.transferSharedFiles = [];
        window.transferReceivedFiles = [];
        window.transferLogs = [];
        window.transferInfo = null;
        window.transferActiveTab = 'send_to_phone'; // 'send_to_phone', 'files_from_phone', 'received_in_phone', 'phone_to_phone', 'logs'
        window.transferUploading = false;
        window.transferUploadProgress = 0;
        window.transferUploadStatus = '';
        window.transferPendingFiles = [];
        window.transferAutoSyncTimer = null;
        window.transferEventSource = null;
        window.transferLastSignature = '';
        window.transferPeers = [];
        window.transferP2pJobs = [];
        window.transferP2pSelected = '';
        window.transferP2pFiles = [];
        window.transferP2pBusy = false;
        window.transferP2pNotice = '';
        window.transferP2pRelayFile = null;
        window.transferStorage = { path: '', entries: [], loading: false, error: '', view: 'grid', sel: [], clip: null };

        async function loadTransferFile() {
            renderTransferFileUI();
            await fetchTransferData();
            startTransferAutoSync();
        }

        async function fetchTransferData() {
            try {
                const res = await fetch('/api/transfer_file?action=state', { cache: 'no-store' });
                if (!res.ok) return;
                applyTransferData(await res.json());
            } catch (err) {
                console.warn('Gagal memuat data transfer:', err);
            }
            renderTransferFileUI();
        }

        function applyTransferData(data) {
            window.transferInfo = data.info || window.transferInfo;
            window.transferSharedFiles = data.shared || [];
            window.transferReceivedFiles = data.received || [];
            window.transferLogs = data.logs || [];
            window.transferLastSignature = buildTransferSignature(
                window.transferSharedFiles, window.transferReceivedFiles, window.transferLogs);
        }

        function buildTransferSignature(shared, received, logs) {
            const key = (list) => (list || []).map(item =>
                String(item.id || '') + ':' + String(item.size || '') + ':' + String(item.timestamp || '')
            ).join('|');
            return key(shared) + '#' + key(received) + '#' + key(logs);
        }

        // Berkas yang dikirim dari HP harus langsung terlihat di PC tanpa tekan F5.
        // Halaman berlangganan jalur peristiwa server (SSE); polling tetap berjalan
        // sebagai cadangan bila koneksi peristiwa terputus atau dibatasi browser.
        function startTransferAutoSync() {
            stopTransferAutoSync();
            startTransferLiveFeed();
            window.transferAutoSyncTimer = setInterval(() => {
                if (currentTab === 'transfer_file') {
                    refreshTransferSilently();
                    if (window.transferActiveTab === 'phone_to_phone') fetchP2pData(false);
                } else {
                    stopTransferAutoSync();
                }
            }, 5000);
        }

        function startTransferLiveFeed() {
            if (!window.EventSource) return;
            try {
                const source = new EventSource('/api/transfer_file?action=events');
                window.transferEventSource = source;
                source.addEventListener('change', () => { refreshTransferSilently(); });
                source.addEventListener('ready', () => { refreshTransferSilently(); });
            } catch (err) {
                window.transferEventSource = null;
            }
        }

        function stopTransferAutoSync() {
            if (window.transferAutoSyncTimer) {
                clearInterval(window.transferAutoSyncTimer);
                window.transferAutoSyncTimer = null;
            }
            if (window.transferEventSource) {
                try { window.transferEventSource.close(); } catch (err) {}
                window.transferEventSource = null;
            }
        }

        // PC yang sedang di-minimize tidak mendapat timer; saat kembali dibuka,
        // daftar langsung ditarik ulang supaya tidak perlu F5.
        document.addEventListener('visibilitychange', () => {
            if (!document.hidden && currentTab === 'transfer_file') refreshTransferSilently();
        });
        window.addEventListener('focus', () => {
            if (currentTab === 'transfer_file') refreshTransferSilently();
        });

        async function refreshTransferSilently() {
            if (window.transferUploading || window.transferSyncBusy) return;
            window.transferSyncBusy = true;
            try {
                const res = await fetch('/api/transfer_file?action=state', { cache: 'no-store' });
                if (!res.ok) return;
                const data = await res.json();
                const shared = data.shared || [];
                const received = data.received || [];
                const logs = data.logs || [];
                const signature = buildTransferSignature(shared, received, logs);
                if (signature === window.transferLastSignature) return;

                const knownIds = {};
                (window.transferSharedFiles || []).forEach(item => { knownIds[item.id] = true; });
                const arrivals = shared.filter(item => !knownIds[item.id] && !item.isSelfApk);

                window.transferInfo = data.info || window.transferInfo;
                window.transferSharedFiles = shared;
                window.transferReceivedFiles = received;
                window.transferLogs = logs;
                window.transferLastSignature = signature;

                // Tab kirim punya input berkas native: render ulang di tab itu bisa
                // membatalkan jendela pemilihan berkas yang sedang terbuka.
                if (window.transferActiveTab === 'send_to_phone') updateTransferCounters();
                else renderTransferFileUI();

                if (arrivals.length > 0) {
                    showTransferNotification(arrivals.length + ' berkas baru dari HP siap diunduh', 'success');
                }
            } catch (err) {
                console.warn('Sinkron otomatis transfer gagal:', err);
            } finally {
                window.transferSyncBusy = false;
            }
        }

        function updateTransferCounters() {
            const sharedEl = document.getElementById('transferCountShared');
            if (sharedEl) sharedEl.textContent = '(' + (window.transferSharedFiles || []).length + ')';
            const receivedEl = document.getElementById('transferCountReceived');
            if (receivedEl) receivedEl.textContent = '(' + (window.transferReceivedFiles || []).length + ')';
        }

        function setTransferTab(tab) {
            window.transferActiveTab = tab;
            hideTransferMenu();
            if (tab === 'phone_storage' && !(window.transferStorage && window.transferStorage.entries.length) && !(window.transferStorage && window.transferStorage.error)) {
                fetchBrowseStorage('');
            }
            renderTransferFileUI();
            if (tab === 'phone_to_phone') fetchP2pData(true);
        }

        function toggleTransferMenu(ev) {
            if (ev) ev.stopPropagation();
            const m = document.getElementById('transferMenu');
            if (m) m.style.display = (m.style.display === 'none' || !m.style.display) ? 'block' : 'none';
        }

        function hideTransferMenu() {
            const m = document.getElementById('transferMenu');
            if (m) m.style.display = 'none';
        }

        function transferSectionMeta(k) {
            const map = {
                send_to_phone: { icon: 'bi-upload', label: 'Kirim File ke HP' },
                files_from_phone: { icon: 'bi-download', label: 'Berkas dari HP' },
                received_in_phone: { icon: 'bi-folder-check', label: 'Berkas Diterima di HP' },
                phone_to_phone: { icon: 'bi-arrow-left-right', label: 'HP ke HP' },
                logs: { icon: 'bi-clock-history', label: 'Riwayat Transfer' },
                phone_storage: { icon: 'bi-hdd', label: 'Penyimpanan HP' }
            };
            return map[k] || { icon: 'bi-arrow-left-right', label: 'Transfer File' };
        }

        if (!window._transferDocBound) {
            window._transferDocBound = true;
            document.addEventListener('click', function () { hideTransferMenu(); hideBrowseCtx(); });
        }

        function formatTransferFileSize(bytes) {
            bytes = Number(bytes) || 0;
            if (bytes <= 0) return "0 B";
            const units = ["B", "KB", "MB", "GB"];
            const digitGroups = Math.floor(Math.log10(bytes) / Math.log10(1024));
            const idx = Math.min(Math.max(digitGroups, 0), units.length - 1);
            return (bytes / Math.pow(1024, idx)).toFixed(1) + " " + units[idx];
        }

        function getTransferFileIcon(ext, mime) {
            ext = (ext || '').toUpperCase();
            mime = (mime || '').toLowerCase();
            if (ext === 'APK') return 'bi-android2 text-success';
            if (ext === 'PDF' || mime.includes('pdf')) return 'bi-file-earmark-pdf-fill text-danger';
            if (['JPG', 'JPEG', 'PNG', 'WEBP', 'GIF'].includes(ext) || mime.includes('image')) return 'bi-file-earmark-image-fill text-warning';
            if (['MP3', 'WAV', 'M4A', 'FLAC', 'AAC'].includes(ext) || mime.includes('audio')) return 'bi-file-earmark-music-fill text-info';
            if (['MP4', 'MKV', 'AVI', 'MOV'].includes(ext) || mime.includes('video')) return 'bi-file-earmark-play-fill text-primary';
            if (['ZIP', 'RAR', '7Z', 'TAR'].includes(ext) || mime.includes('zip')) return 'bi-file-earmark-zip-fill text-purple';
            if (['DOC', 'DOCX', 'XLS', 'XLSX', 'PPT', 'PPTX', 'TXT'].includes(ext) || mime.includes('document')) return 'bi-file-earmark-text-fill text-primary';
            return 'bi-file-earmark-fill text-secondary';
        }

        function renderTransferFileUI() {
            const container = document.getElementById('tab-content') || document.getElementById('main-content');
            if (!container) return;

            const sharedCount = (window.transferSharedFiles || []).length;
            const receivedCount = (window.transferReceivedFiles || []).length;

            container.innerHTML = `
                <div class="d-flex flex-column gap-3 p-1 p-md-3" style="max-width: 1100px; margin: 0 auto;">

                    <!-- PEMILIH BAGIAN: menu titik-tiga (rapi, bukan tab) -->
                    <div class="d-flex align-items-center justify-content-between pb-2 transfer-tabs-nav">
                        <span class="fw-semibold text-primary small"><i class="bi ${dol}{transferSectionMeta(window.transferActiveTab).icon} me-1"></i>${dol}{transferSectionMeta(window.transferActiveTab).label}</span>
                        <div style="position: relative;">
                            <button class="btn btn-sm btn-outline-secondary" onclick="toggleTransferMenu(event)" title="Bagian"><i class="bi bi-three-dots-vertical"></i></button>
                            <div id="transferMenu" style="display:none; position:absolute; right:0; top:38px; z-index:1050; min-width:230px; background:var(--bs-body-bg,#fff); border:1px solid rgba(0,0,0,.12); border-radius:12px; box-shadow:0 10px 30px rgba(0,0,0,.18); padding:6px;">
                                ${dol}{['send_to_phone','files_from_phone','received_in_phone','phone_to_phone','logs','phone_storage'].map(function (k) {
                                    const mm = transferSectionMeta(k);
                                    const on = window.transferActiveTab === k;
                                    let badge = '';
                                    if (k === 'send_to_phone' && window.transferPendingFiles.length) badge = '<span class="badge bg-danger ms-1">' + window.transferPendingFiles.length + '</span>';
                                    if (k === 'files_from_phone') badge = '<span class="text-muted ms-1">(' + sharedCount + ')</span>';
                                    if (k === 'received_in_phone') badge = '<span class="text-muted ms-1">(' + receivedCount + ')</span>';
                                    if (k === 'phone_to_phone') badge = '<span class="text-muted ms-1">(' + ((window.transferPeers || []).length) + ')</span>';
                                    return '<button class="btn btn-sm w-100 text-start d-flex align-items-center gap-2 ' + (on ? 'btn-primary' : 'btn-light') + '" style="border-radius:8px;margin-bottom:2px;" onclick="setTransferTab(\'' + k + '\')"><i class="bi ' + mm.icon + '"></i><span class="flex-grow-1">' + mm.label + '</span>' + badge + '</button>';
                                }).join('')}
                            </div>
                        </div>
                    </div>

                    <!-- TAB CONTENT AREA -->
                    <div id="transferTabContent">
                        ${dol}{renderTransferActiveTabContent()}
                    </div>

                </div>
            `;

            setupTransferDropzone();
        }

        function renderTransferActiveTabContent() {
            switch(window.transferActiveTab) {
                case 'send_to_phone':
                    return renderSendToPhoneTab();
                case 'files_from_phone':
                    return renderFilesFromPhoneTab();
                case 'received_in_phone':
                    return renderReceivedInPhoneTab();
                case 'phone_to_phone':
                    return renderPhoneToPhoneTab();
                case 'logs':
                    return renderTransferLogsTab();
                case 'phone_storage':
                    return renderPhoneStorageTab();
                default:
                    return renderSendToPhoneTab();
            }
        }

        // --- 1. TAB: KIRIM FILE DARI PC KE HP ---
        function renderSendToPhoneTab() {
            const hasPending = window.transferPendingFiles.length > 0;
            const isUploading = window.transferUploading;

            return `
                <div class="card border-0 shadow-sm rounded-4 p-3 p-md-4 transfer-card">
                    <div class="d-flex justify-content-between align-items-center mb-3">
                        <div>
                            <h6 class="fw-bold mb-1"><i class="bi bi-cloud-arrow-up-fill text-primary me-2"></i>Pilih Berkas dari PC untuk Dikirim ke HP</h6>
                            <div class="small text-muted">Berkas akan dikirim langsung ke memori HP melalui Wi-Fi lokal tanpa internet.</div>
                        </div>
                    </div>

                    <!-- DROPZONE -->
                    <div id="transferDropzone" class="p-4 p-md-5 text-center rounded-4 border border-2 border-dashed position-relative transfer-dropzone" 
                         style="cursor: pointer; transition: all 0.2s;">
                        <input type="file" id="transferFileInput" multiple class="position-absolute top-0 start-0 w-100 h-100 opacity-0" style="cursor: pointer;" onchange="handleTransferFilesSelected(event)" />
                        <div class="mb-3">
                            <i class="bi bi-cloud-arrow-up text-primary" style="font-size: 3.5rem;"></i>
                        </div>
                        <h6 class="fw-bold text-main mb-1">Klik atau Seret Berkas ke Area Ini</h6>
                        <p class="text-muted small mb-0">Dapat memilih satu atau banyak berkas sekaligus (Foto, Dokumen, Video, Musik, ZIP, dll)</p>
                    </div>

                    <!-- PENDING FILES LIST -->
                    ${dol}{hasPending ? `
                        <div class="mt-4">
                            <div class="d-flex justify-content-between align-items-center mb-2">
                                <span class="fw-bold small text-main">Daftar Berkas Siap Dikirim (${dol}{window.transferPendingFiles.length} berkas)</span>
                                <button class="btn btn-sm btn-link text-danger text-decoration-none p-0" onclick="clearTransferPendingFiles()" ${dol}{isUploading ? 'disabled' : ''}>
                                    <i class="bi bi-trash"></i> Bersihkan
                                </button>
                            </div>

                            <div class="list-group list-group-flush border rounded-3 mb-3 transfer-list-group" style="max-height: 280px; overflow-y: auto;">
                                ${dol}{window.transferPendingFiles.map((file, idx) => `
                                    <div class="list-group-item d-flex justify-content-between align-items-center py-2 px-3 transfer-list-item">
                                        <div class="d-flex align-items-center gap-2 text-truncate me-2">
                                            <i class="bi ${dol}{getTransferFileIcon(file.name.split('.').pop(), file.type)} fs-5"></i>
                                            <div class="text-truncate">
                                                <div class="text-truncate fw-semibold small" style="max-width: 400px;">${dol}{escapeHtml(file.name)}</div>
                                                <div class="text-muted" style="font-size: 11px;">${dol}{formatTransferFileSize(file.size)}</div>
                                            </div>
                                        </div>
                                        <button class="btn btn-sm btn-outline-danger border-0 p-1" onclick="removeTransferPendingFile(${dol}{idx})" ${dol}{isUploading ? 'disabled' : ''}>
                                            <i class="bi bi-x-lg"></i>
                                        </button>
                                    </div>
                                `).join('')}
                            </div>

                            <!-- UPLOAD PROGRESS -->
                            ${dol}{isUploading ? `
                                <div class="mb-3">
                                    <div class="d-flex justify-content-between small fw-bold mb-1">
                                        <span>${dol}{escapeHtml(window.transferUploadStatus || 'Mengirim berkas ke HP...')}</span>
                                        <span>${dol}{window.transferUploadProgress}%</span>
                                    </div>
                                    <div class="progress transfer-progress" style="height: 8px;">
                                        <div class="progress-bar progress-bar-striped progress-bar-animated bg-primary" style="width: ${dol}{window.transferUploadProgress}%"></div>
                                    </div>
                                </div>
                            ` : ''}

                            <!-- SUBMIT BUTTON -->
                            <button class="btn btn-primary w-100 py-2 fw-bold d-flex align-items-center justify-content-center gap-2 shadow-sm rounded-3" 
                                    onclick="startUploadToPhone()" ${dol}{isUploading ? 'disabled' : ''}>
                                ${dol}{isUploading ? `
                                    <span class="spinner-border spinner-border-sm"></span>
                                    <span>Mengirim ke HP (${dol}{window.transferUploadProgress}%)...</span>
                                ` : `
                                    <i class="bi bi-send-fill"></i>
                                    <span>Kirim ${dol}{window.transferPendingFiles.length} Berkas Sekarang</span>
                                `}
                            </button>
                        </div>
                    ` : ''}
                </div>
            `;
        }

        function setupTransferDropzone() {
            const dz = document.getElementById('transferDropzone');
            if (!dz) return;
            const isDark = () => document.documentElement.getAttribute('data-theme') === 'dark' || document.body.classList.contains('dark');
            ['dragenter', 'dragover'].forEach(eventName => {
                dz.addEventListener(eventName, (e) => {
                    e.preventDefault();
                    dz.style.backgroundColor = isDark() ? 'rgba(56, 189, 248, 0.15)' : 'rgba(2, 132, 199, 0.12)';
                }, false);
            });
            ['dragleave', 'drop'].forEach(eventName => {
                dz.addEventListener(eventName, (e) => {
                    e.preventDefault();
                    dz.style.backgroundColor = isDark() ? '#0f172a' : '#f8fafc';
                }, false);
            });
        }

        function handleTransferFilesSelected(event) {
            const files = event.target.files;
            if (!files || files.length === 0) return;
            for (let i = 0; i < files.length; i++) {
                window.transferPendingFiles.push(files[i]);
            }
            renderTransferFileUI();
        }

        function removeTransferPendingFile(index) {
            window.transferPendingFiles.splice(index, 1);
            renderTransferFileUI();
        }

        function clearTransferPendingFiles() {
            window.transferPendingFiles = [];
            renderTransferFileUI();
        }

        async function startUploadToPhone() {
            if (window.transferPendingFiles.length === 0 || window.transferUploading) return;
            try {
                window.transferUploading = true;
                window.transferUploadProgress = 0;
                renderTransferFileUI();

                const total = window.transferPendingFiles.length;
                let successCount = 0;
                let lastPaint = -1;

                for (let i = 0; i < total; i++) {
                    const file = window.transferPendingFiles[i];
                    window.transferUploadStatus = 'Mengirim berkas (' + (i + 1) + '/' + total + '): ' + file.name;
                    window.transferUploadProgress = Math.round((i / total) * 100);
                    renderTransferFileUI();

                    try {
                        // Body request = byte berkas murni. Dulu berkas di-base64 lalu dibungkus
                        // JSON, sehingga mentok di batas body 128 MB dan membebani memori HP.
                        const ok = await uploadRawFile(file, '/api/transfer_file?action=upload_raw', '', (loaded, size) => {
                            const part = size > 0 ? loaded / size : 0;
                            const pct = Math.min(99, Math.round(((i + part) / total) * 100));
                            if (pct !== lastPaint) {
                                lastPaint = pct;
                                window.transferUploadProgress = pct;
                                renderTransferFileUI();
                            }
                        });
                        if (ok) successCount++;
                    } catch (e) {
                        console.error('Gagal upload berkas:', file.name, e);
                    }
                }

                window.transferUploadProgress = 100;
                window.transferUploadStatus = 'Selesai! ' + successCount + ' berkas berhasil dikirim ke HP.';
                renderTransferFileUI();

                setTimeout(async () => {
                    window.transferUploading = false;
                    window.transferPendingFiles = [];
                    window.transferUploadProgress = 0;
                    window.transferUploadStatus = '';
                    await fetchTransferData();
                    const pesan = successCount > 0
                        ? 'Sukses mengirim ' + successCount + ' berkas ke HP!'
                        : 'Tidak ada berkas yang berhasil dikirim ke HP.';
                    showTransferNotification(pesan, successCount > 0 ? 'success' : 'info');
                }, 1200);
            } catch (err) {
                // Flag harus selalu dilepas: selama transferUploading masih true,
                // refreshTransferSilently dibekukan, jadi daftar hanya mau muncul
                // sesudah tekan F5.
                console.error('Upload berhenti karena galat:', err);
                window.transferUploading = false;
                window.transferUploadStatus = 'Pengiriman gagal: ' + (err && err.message ? err.message : 'galat tidak dikenal');
                renderTransferFileUI();
                showTransferNotification(window.transferUploadStatus, 'error');
            }
        }

        /**
         * Unggah satu File sebagai stream lewat XMLHttpRequest supaya progres per-byte
         * ada (fetch tidak memberi kabar unggah) dan HP penerima bisa menulis ke disk
         * tanpa menelan seluruh berkas ke memori.
         */
        function uploadRawFile(file, url, peerId, onProgress) {
            return new Promise((resolve) => {
                const xhr = new XMLHttpRequest();
                xhr.open('POST', url, true);
                xhr.setRequestHeader('Content-Type', 'application/octet-stream');
                xhr.setRequestHeader('X-Filename', encodeURIComponent(file.name));
                if (peerId) xhr.setRequestHeader('X-Peer', peerId);
                xhr.upload.onprogress = (ev) => {
                    if (ev.lengthComputable && typeof onProgress === 'function') onProgress(ev.loaded, ev.total);
                };
                xhr.onload = () => {
                    let ok = xhr.status >= 200 && xhr.status < 300;
                    let message = '';
                    try {
                        const parsed = JSON.parse(xhr.responseText || '{}');
                        if (parsed && parsed.status) ok = parsed.status === 'success';
                        message = parsed.message || '';
                    } catch (e) {}
                    if (!ok && message) window.transferP2pNotice = message;
                    resolve(ok);
                };
                xhr.onerror = () => resolve(false);
                xhr.ontimeout = () => resolve(false);
                xhr.send(file);
            });
        }

        // --- 2. TAB: BERKAS DARI HP (SIAP DIUNDUH KE PC) ---
        function renderFilesFromPhoneTab() {
            const files = window.transferSharedFiles || [];

            return `
                <div class="card border-0 shadow-sm rounded-4 p-3 p-md-4 transfer-card">
                    <div class="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3">
                        <div>
                            <h6 class="fw-bold mb-1"><i class="bi bi-phone-fill text-success me-2"></i>Berkas dari HP (Siap Diunduh ke PC)</h6>
                            <div class="small text-muted">Berkas yang dibagikan dari aplikasi My Singghara di HP.</div>
                        </div>
                        ${dol}{files.length > 0 ? `
                            <a href="/api/transfer_file?action=download_all" class="btn btn-sm btn-primary fw-semibold shadow-sm d-flex align-items-center gap-1">
                                <i class="bi bi-file-earmark-zip-fill"></i> Download Semua (ZIP)
                            </a>
                        ` : ''}
                    </div>

                    ${dol}{files.length === 0 ? `
                        <div class="text-center py-5">
                            <i class="bi bi-inbox text-secondary" style="font-size: 3rem;"></i>
                            <h6 class="fw-bold text-main mt-3 mb-1">Belum Ada Berkas dari HP</h6>
                            <p class="text-muted small mb-3">Di aplikasi My Singghara (HP), buka menu <b>Transfer File</b> lalu pilih berkas yang ingin dikirim ke PC.</p>
                            <button class="btn btn-sm btn-outline-primary" onclick="fetchTransferData()">
                                <i class="bi bi-arrow-clockwise me-1"></i> Segarkan Sekarang
                            </button>
                        </div>
                    ` : `
                        <div class="table-responsive">
                            <table class="table table-hover align-middle mb-0 transfer-table">
                                <thead class="transfer-thead small">
                                    <tr>
                                        <th>Nama Berkas</th>
                                        <th>Ukuran</th>
                                        <th>Keterangan</th>
                                        <th class="text-end">Aksi</th>
                                    </tr>
                                </thead>
                                <tbody>
                                    ${dol}{files.map(item => `
                                        <tr>
                                            <td>
                                                <div class="d-flex align-items-center gap-2">
                                                    <i class="bi ${dol}{getTransferFileIcon(item.extension, item.mimeType)} fs-4"></i>
                                                    <div>
                                                        <div class="fw-bold small text-main text-truncate" style="max-width: 380px;">${dol}{escapeHtml(item.name)}</div>
                                                        <span class="badge ${dol}{item.isSelfApk ? 'bg-success' : 'bg-secondary'} bg-opacity-25 ${dol}{item.isSelfApk ? 'text-success' : 'text-secondary'}" style="font-size: 10px;">
                                                            ${dol}{item.isSelfApk ? 'Aplikasi APK My Singghara' : item.extension || 'BERKAS'}
                                                        </span>
                                                    </div>
                                                </div>
                                            </td>
                                            <td class="small fw-semibold">${dol}{item.formattedSize || formatTransferFileSize(item.size)}</td>
                                            <td class="small text-muted">${dol}{item.isSelfApk ? 'Installer resmi aplikasi' : 'Dari HP'}</td>
                                            <td class="text-end">
                                                <a href="/api/transfer_file?action=download&id=${dol}{encodeURIComponent(item.id)}" 
                                                   class="btn btn-sm btn-outline-primary fw-semibold d-inline-flex align-items-center gap-1">
                                                    <i class="bi bi-download"></i> Unduh
                                                </a>
                                            </td>
                                        </tr>
                                    `).join('')}
                                </tbody>
                            </table>
                        </div>
                    `}
                </div>
            `;
        }

        // --- 3. TAB: BERKAS DITERIMA DI HP ---
        function renderReceivedInPhoneTab() {
            const files = window.transferReceivedFiles || [];

            return `
                <div class="card border-0 shadow-sm rounded-4 p-3 p-md-4 transfer-card">
                    <div class="d-flex justify-content-between align-items-center mb-3">
                        <div>
                            <h6 class="fw-bold mb-1"><i class="bi bi-folder-check text-primary me-2"></i>Berkas yang Berhasil Diterima di HP</h6>
                            <div class="small text-muted">Daftar berkas yang telah dikirimkan dari PC dan tersimpan di HP.</div>
                        </div>
                        <button class="btn btn-sm btn-outline-secondary" onclick="fetchTransferData()">
                            <i class="bi bi-arrow-clockwise"></i> Segarkan
                        </button>
                    </div>

                    ${dol}{files.length === 0 ? `
                        <div class="text-center py-5">
                            <i class="bi bi-cloud-arrow-up text-secondary" style="font-size: 3rem;"></i>
                            <h6 class="fw-bold text-main mt-3 mb-1">Belum Ada Berkas Diterima di HP</h6>
                            <p class="text-muted small mb-0">Kirim berkas dari tab <b>Kirim File ke HP</b> di atas.</p>
                        </div>
                    ` : `
                        <div class="table-responsive">
                            <table class="table table-hover align-middle mb-0 transfer-table">
                                <thead class="transfer-thead small">
                                    <tr>
                                        <th>Nama Berkas</th>
                                        <th>Ukuran</th>
                                        <th class="text-end">Aksi</th>
                                    </tr>
                                </thead>
                                <tbody>
                                    ${dol}{files.map(item => `
                                        <tr>
                                            <td>
                                                <div class="d-flex align-items-center gap-2">
                                                    <i class="bi ${dol}{getTransferFileIcon(item.extension, item.mimeType)} fs-4"></i>
                                                    <div>
                                                        <div class="fw-bold small text-main text-truncate" style="max-width: 380px;">${dol}{escapeHtml(item.name)}</div>
                                                        <span class="badge bg-info bg-opacity-25 text-info" style="font-size: 10px;">
                                                            ${dol}{item.extension || 'BERKAS'}
                                                        </span>
                                                    </div>
                                                </div>
                                            </td>
                                            <td class="small fw-semibold">${dol}{item.formattedSize || formatTransferFileSize(item.size)}</td>
                                            <td class="text-end">
                                                <a href="/api/transfer_file?action=download&id=${dol}{encodeURIComponent(item.id)}" 
                                                   class="btn btn-sm btn-outline-secondary fw-semibold d-inline-flex align-items-center gap-1 me-1">
                                                    <i class="bi bi-download"></i> Unduh Ulang
                                                </a>
                                                <button class="btn btn-sm btn-outline-danger" onclick="deleteReceivedFile('${dol}{escapeJs(item.id)}')">
                                                    <i class="bi bi-trash"></i>
                                                </button>
                                            </td>
                                        </tr>
                                    `).join('')}
                                </tbody>
                            </table>
                        </div>
                    `}
                </div>
            `;
        }

        async function deleteReceivedFile(id) {
            if (!confirm('Hapus berkas ini dari HP?')) return;
            try {
                const res = await fetch('/api/transfer_file?action=delete_received', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify({ id: id })
                });
                if (res.ok) {
                    await fetchTransferData();
                    showTransferNotification('Berkas dihapus dari HP', 'info');
                }
            } catch (e) {
                console.error(e);
            }
        }

        // --- 4. TAB: RIWAYAT AKTIVITAS TRANSFER ---
        function renderTransferLogsTab() {
            const logs = window.transferLogs || [];

            return `
                <div class="card border-0 shadow-sm rounded-4 p-3 p-md-4 transfer-card">
                    <div class="d-flex justify-content-between align-items-center mb-3">
                        <div>
                            <h6 class="fw-bold mb-1"><i class="bi bi-clock-history text-warning me-2"></i>Riwayat Aktivitas Transfer</h6>
                            <div class="small text-muted">Log berkas yang dikirim dan diterima secara offline.</div>
                        </div>
                        ${dol}{logs.length > 0 ? `
                            <button class="btn btn-sm btn-outline-danger" onclick="clearTransferLogs()">
                                <i class="bi bi-trash me-1"></i> Hapus Riwayat
                            </button>
                        ` : ''}
                    </div>

                    ${dol}{logs.length === 0 ? `
                        <div class="text-center py-5">
                            <i class="bi bi-journal-text text-secondary" style="font-size: 3rem;"></i>
                            <h6 class="fw-bold text-main mt-3 mb-1">Belum Ada Aktivitas</h6>
                            <p class="text-muted small mb-0">Aktivitas kirim dan terima berkas akan tercatat otomatis di sini.</p>
                        </div>
                    ` : `
                        <div class="list-group list-group-flush border rounded-3 transfer-log-group">
                            ${dol}{logs.map(log => {
                                const isIncoming = log.isIncoming;
                                const dateStr = new Date(log.timestamp).toLocaleString('id-ID');
                                return `
                                    <div class="list-group-item d-flex justify-content-between align-items-center py-3 transfer-log-item">
                                        <div class="d-flex align-items-center gap-3">
                                            <div class="rounded-circle d-flex align-items-center justify-content-center ${dol}{isIncoming ? 'bg-success' : 'bg-primary'} bg-opacity-25" style="width: 40px; height: 40px;">
                                                <i class="bi ${dol}{isIncoming ? 'bi-arrow-down-left text-success' : 'bi-arrow-up-right text-primary'} fs-5"></i>
                                            </div>
                                            <div>
                                                <div class="fw-bold small text-main">
                                                    ${dol}{escapeHtml(log.title)}
                                                    ${dol}{log.channel === 'HP' ? '<span class="badge bg-primary bg-opacity-25 text-primary ms-1" style="font-size: 10px;">HP ke HP</span>' : ''}
                                                </div>
                                                <div class="text-muted small">${dol}{escapeHtml(log.description)}</div>
                                            </div>
                                        </div>
                                        <span class="small text-muted">${dol}{dateStr}</span>
                                    </div>
                                `;
                            }).join('')}
                        </div>
                    `}
                </div>
            `;
        }

        async function clearTransferLogs() {
            if (!confirm('Bersihkan semua riwayat transfer?')) return;
            try {
                await fetch('/api/transfer_file?action=clear_logs', { method: 'POST' });
                await fetchTransferData();
            } catch (e) {
                console.error(e);
            }
        }

        // --- 5. TAB: HP KE HP (dua perangkat Android bertukar berkas offline) ---
        // Browser PC tidak boleh memanggil HP kedua lintas-origin, jadi semua permintaan
        // HP↔HP dilewatkan melalui HP yang sedang dibuka halamannya ini (perantara).
        async function fetchP2pData(forceRender) {
            try {
                const res = await fetch('/api/transfer_file?action=p2p_peers', { cache: 'no-store' });
                if (!res.ok) return;
                const data = await res.json();
                const peers = data.peers || [];
                const jobs = data.jobs || [];
                const signature = peers.map(p => String(p.id) + ':' + String(p.reachable) + ':' + String(p.lastSeen)).join('|')
                    + '#' + jobs.map(j => String(j.id) + ':' + String(j.state) + ':' + String(j.doneBytes)).join('|');
                window.transferP2pInfo = data;
                window.transferPeers = peers;
                window.transferP2pJobs = jobs;
                const changed = signature !== window.transferP2pSignature;
                window.transferP2pSignature = signature;
                const countEl = document.getElementById('transferCountP2p');
                if (countEl) countEl.textContent = '(' + peers.length + ')';
                if (changed || forceRender) renderTransferFileUI();
            } catch (err) {
                console.warn('Gagal memuat data HP ke HP:', err);
            }
        }

        async function scanP2pPeers() {
            window.transferP2pBusy = true;
            window.transferP2pNotice = 'Mencari HP My Singghara lain di jaringan lokal...';
            renderTransferFileUI();
            try {
                const res = await fetch('/api/transfer_file?action=p2p_scan', { method: 'POST' });
                const data = await res.json();
                window.transferPeers = data.peers || [];
                window.transferP2pJobs = data.jobs || [];
                const online = window.transferPeers.filter(p => p.reachable);
                window.transferP2pNotice = online.length > 0
                    ? online.length + ' HP siap diajak transfer.'
                    : (window.transferPeers.length > 0
                        ? 'Ada ' + window.transferPeers.length + ' perangkat tercatat tetapi tidak menjawab. Nyalakan Web Connect di HP tujuan.'
                        : 'Belum ada HP lain. Kedua HP harus satu Wi-Fi/hotspot dan Web Connect HP tujuan harus menyala.');
            } catch (err) {
                window.transferP2pNotice = 'Pencarian gagal: ' + err;
            }
            window.transferP2pBusy = false;
            renderTransferFileUI();
        }

        function selectP2pPeer(id) {
            window.transferP2pSelected = id;
            window.transferP2pFiles = [];
            window.transferP2pRelayFile = null;
            loadP2pPeerFiles();
        }

        async function loadP2pPeerFiles() {
            if (!window.transferP2pSelected) return;
            window.transferP2pBusy = true;
            window.transferP2pNotice = 'Mengambil daftar berkas dari HP tujuan...';
            renderTransferFileUI();
            try {
                const res = await fetch('/api/transfer_file?action=p2p_state&peer=' + encodeURIComponent(window.transferP2pSelected), { cache: 'no-store' });
                const data = await res.json();
                if (data.status === 'ok') {
                    window.transferP2pFiles = data.shared || [];
                    window.transferP2pPeerName = data.peerName || '';
                    window.transferP2pNotice = window.transferP2pFiles.length === 0
                        ? 'HP tujuan belum membagikan berkas. Di HP itu buka Transfer File tab "Kirim ke PC" lalu pilih berkas.'
                        : '';
                } else {
                    window.transferP2pNotice = data.message || 'Gagal membaca HP tujuan.';
                }
            } catch (err) {
                window.transferP2pNotice = 'HP tujuan tidak menjawab.';
            }
            window.transferP2pBusy = false;
            renderTransferFileUI();
        }

        async function takeP2pFile(id, label) {
            window.transferP2pBusy = true;
            window.transferP2pNotice = 'Mengambil ' + label + ' ke HP ini...';
            renderTransferFileUI();
            try {
                const res = await fetch('/api/transfer_file?action=p2p_take', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify({ peer: window.transferP2pSelected, id: id })
                });
                const data = await res.json();
                window.transferP2pNotice = data.status === 'success'
                    ? 'Berkas ' + (data.fileName || label) + ' tersimpan di HP ini.'
                    : (data.message || 'Gagal mengambil berkas.');
            } catch (err) {
                window.transferP2pNotice = 'Gagal mengambil berkas.';
            }
            window.transferP2pBusy = false;
            await fetchTransferData();
            fetchP2pData(false);
        }

        function handleP2pRelayPick(event) {
            const files = event.target.files;
            window.transferP2pRelayFile = (files && files.length > 0) ? files[0] : null;
            renderTransferFileUI();
        }

        async function sendP2pRelay() {
            const file = window.transferP2pRelayFile;
            if (!file || !window.transferP2pSelected || window.transferP2pBusy) return;
            window.transferP2pBusy = true;
            window.transferP2pNotice = 'Meneruskan ' + file.name + ' ke HP tujuan...';
            renderTransferFileUI();
            const ok = await uploadRawFile(file, '/api/transfer_file?action=p2p_relay', window.transferP2pSelected, null);
            window.transferP2pNotice = ok
                ? file.name + ' terkirim ke HP tujuan.'
                : (window.transferP2pNotice || 'Gagal mengirim ke HP tujuan.');
            window.transferP2pRelayFile = null;
            window.transferP2pBusy = false;
            renderTransferFileUI();
            fetchP2pData(false);
        }

        async function forgetP2pPeer(id) {
            try {
                await fetch('/api/transfer_file?action=p2p_forget', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify({ peer: id })
                });
            } catch (err) {}
            if (window.transferP2pSelected === id) {
                window.transferP2pSelected = '';
                window.transferP2pFiles = [];
            }
            await fetchP2pData(true);
        }

        function copyP2pAddress() {
            const info = window.transferP2pInfo || window.transferInfo || {};
            const addr = 'http://' + (info.selfIp || info.ip || '') + ':' + (info.port || 8080);
            try { navigator.clipboard.writeText(addr); } catch (e) {}
            showTransferNotification('Alamat HP disalin: ' + addr, 'success');
        }

        function renderPhoneToPhoneTab() {
            const info = window.transferP2pInfo || window.transferInfo || {};
            const peers = window.transferPeers || [];
            const jobs = window.transferP2pJobs || [];
            const selected = peers.find(p => p.id === window.transferP2pSelected) || null;
            const files = window.transferP2pFiles || [];
            const busy = window.transferP2pBusy;
            const myAddress = 'http://' + (info.selfIp || info.ip || '?') + ':' + (info.port || 8080);

            return `
                <div class="card border-0 shadow-sm rounded-4 p-3 p-md-4 transfer-card">
                    <div class="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-2">
                        <div>
                            <h6 class="fw-bold mb-1"><i class="bi bi-arrow-left-right text-primary me-2"></i>Transfer Antar HP (100% Offline)</h6>
                            <div class="small text-muted">
                                HP ini: <b>${dol}{escapeHtml(info.selfName || info.deviceName || 'HP Android')}</b>
                                <span class="mx-1">•</span> ${dol}{myAddress}
                                <span class="badge ${dol}{info.listening ? 'bg-success' : 'bg-warning'} bg-opacity-25 ${dol}{info.listening ? 'text-success' : 'text-warning'} ms-1" style="font-size: 10px;">
                                    ${dol}{info.listening ? 'Menunggu HP lain' : 'Penemuan belum aktif'}
                                </span>
                            </div>
                        </div>
                        <div class="d-flex gap-2">
                            <button class="btn btn-sm btn-outline-secondary" onclick="copyP2pAddress()">
                                <i class="bi bi-clipboard"></i> Salin
                            </button>
                            <button class="btn btn-sm btn-primary fw-semibold" onclick="scanP2pPeers()" ${dol}{busy ? 'disabled' : ''}>
                                <i class="bi bi-broadcast me-1"></i> ${dol}{busy ? 'Bekerja...' : 'Cari HP'}
                            </button>
                        </div>
                    </div>

                    <div class="alert alert-info small py-2 px-3 mb-3 rounded-3">
                        <i class="bi bi-info-circle me-1"></i>
                        Buka menu <b>Transfer File &rarr; HP ke HP</b> di HP tujuan (Web Connect harus aktif), lalu pindai QR HP itu dari HP pengirim,
                        atau pilih HP-nya di daftar ini.
                    </div>

                    ${dol}{peers.length === 0 ? `
                        <div class="text-center py-4">
                            <i class="bi bi-phone text-secondary" style="font-size: 2.6rem;"></i>
                            <h6 class="fw-bold text-main mt-2 mb-1">Belum Ada HP Terdeteksi</h6>
                            <p class="text-muted small mb-0">Tekan <b>Cari HP</b>. Kedua HP wajib satu jaringan Wi-Fi atau hotspot.</p>
                        </div>
                    ` : `
                        <div class="table-responsive mb-3">
                            <table class="table table-hover align-middle mb-0 transfer-table">
                                <thead class="transfer-thead small">
                                    <tr><th>Perangkat</th><th>Alamat</th><th>Status</th><th class="text-end">Aksi</th></tr>
                                </thead>
                                <tbody>
                                    ${dol}{peers.map(p => `
                                        <tr>
                                            <td class="small fw-bold text-main"><i class="bi bi-phone me-1 text-primary"></i>${dol}{escapeHtml(p.label)}</td>
                                            <td class="small text-muted">${dol}{p.ip}:${dol}{p.port}</td>
                                            <td class="small">
                                                <span class="badge ${dol}{p.reachable ? 'bg-success' : 'bg-secondary'} bg-opacity-25 ${dol}{p.reachable ? 'text-success' : 'text-secondary'}" style="font-size: 10px;">
                                                    ${dol}{p.reachable ? 'Online' : 'Riwayat'}
                                                </span>
                                            </td>
                                            <td class="text-end">
                                                <button class="btn btn-sm ${dol}{p.id === window.transferP2pSelected ? 'btn-primary' : 'btn-outline-primary'} fw-semibold me-1"
                                                        onclick="selectP2pPeer('${dol}{escapeJs(p.id)}')" ${dol}{busy ? 'disabled' : ''}>
                                                    <i class="bi bi-link-45deg"></i> Hubungi
                                                </button>
                                                <button class="btn btn-sm btn-outline-danger border-0" onclick="forgetP2pPeer('${dol}{escapeJs(p.id)}')">
                                                    <i class="bi bi-x-lg"></i>
                                                </button>
                                            </td>
                                        </tr>
                                    `).join('')}
                                </tbody>
                            </table>
                        </div>
                    `}

                    ${dol}{window.transferP2pNotice ? `
                        <div class="small fw-semibold text-primary mb-3"><i class="bi bi-bell me-1"></i>${dol}{escapeHtml(window.transferP2pNotice)}</div>
                    ` : ''}

                    ${dol}{selected ? `
                        <div class="border-top pt-3 mt-1">
                            <div class="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-2">
                                <h6 class="fw-bold mb-0 small"><i class="bi bi-folder2-open text-primary me-1"></i>Berkas di ${dol}{escapeHtml(selected.label)}</h6>
                                <button class="btn btn-sm btn-outline-secondary" onclick="loadP2pPeerFiles()" ${dol}{busy ? 'disabled' : ''}>
                                    <i class="bi bi-arrow-clockwise"></i> Segarkan
                                </button>
                            </div>
                            ${dol}{files.length === 0 ? `
                                <div class="text-muted small py-2">Daftar berkas kosong.</div>
                            ` : `
                                <div class="table-responsive">
                                    <table class="table table-hover align-middle mb-3 transfer-table">
                                        <thead class="transfer-thead small">
                                            <tr><th>Nama Berkas</th><th>Ukuran</th><th class="text-end">Aksi</th></tr>
                                        </thead>
                                        <tbody>
                                            ${dol}{files.map(f => `
                                                <tr>
                                                    <td>
                                                        <div class="d-flex align-items-center gap-2">
                                                            <i class="bi ${dol}{getTransferFileIcon(f.extension, f.mimeType)} fs-5"></i>
                                                            <span class="fw-bold small text-main text-truncate" style="max-width: 340px;">${dol}{escapeHtml(f.name)}</span>
                                                        </div>
                                                    </td>
                                                    <td class="small fw-semibold">${dol}{f.formattedSize || formatTransferFileSize(f.size)}</td>
                                                    <td class="text-end">
                                                        <button class="btn btn-sm btn-outline-primary fw-semibold me-1"
                                                                onclick="takeP2pFile('${dol}{escapeJs(f.id)}', '${dol}{escapeJs(f.name)}')" ${dol}{busy ? 'disabled' : ''}>
                                                            <i class="bi bi-phone-arrow-down"></i> Ke HP Ini
                                                        </button>
                                                        <a class="btn btn-sm btn-outline-secondary fw-semibold"
                                                           href="/api/transfer_file?action=p2p_download&peer=${dol}{encodeURIComponent(selected.id)}&id=${dol}{encodeURIComponent(f.id)}">
                                                            <i class="bi bi-download"></i> Ke PC
                                                        </a>
                                                    </td>
                                                </tr>
                                            `).join('')}
                                        </tbody>
                                    </table>
                                </div>
                            `}

                            <div class="border rounded-3 p-3 mt-2 transfer-list-group">
                                <div class="fw-bold small mb-2"><i class="bi bi-upload me-1 text-primary"></i>Kirim Berkas dari PC ke ${dol}{escapeHtml(selected.label)}</div>
                                <div class="d-flex flex-wrap align-items-center gap-2">
                                    <input type="file" id="p2pRelayInput" class="form-control form-control-sm" style="max-width: 340px;"
                                           onchange="handleP2pRelayPick(event)" />
                                    <button class="btn btn-sm btn-primary fw-semibold" onclick="sendP2pRelay()"
                                            ${dol}{busy || !window.transferP2pRelayFile ? 'disabled' : ''}>
                                        <i class="bi bi-send me-1"></i> Teruskan
                                    </button>
                                </div>
                                <div class="text-muted mt-2" style="font-size: 11px;">
                                    Berkas mengalir PC &rarr; HP ini &rarr; ${dol}{escapeHtml(selected.label)}, semuanya lewat kabel/Wi-Fi lokal.
                                </div>
                            </div>
                        </div>
                    ` : ''}

                    ${dol}{jobs.length > 0 ? `
                        <div class="mt-3">
                            <div class="fw-bold small mb-2">Proses Berjalan</div>
                            ${dol}{jobs.map(j => `
                                <div class="d-flex justify-content-between align-items-center small py-1">
                                    <span class="text-truncate me-2">
                                        <i class="bi ${dol}{j.direction === 'out' ? 'bi-arrow-up-right text-primary' : 'bi-arrow-down-left text-success'} me-1"></i>
                                        ${dol}{escapeHtml(j.fileName)} &rarr; ${dol}{escapeHtml(j.peerLabel)}
                                    </span>
                                    <span class="text-muted">${dol}{j.state === 'running' ? (j.totalBytes > 0 ? Math.round((j.doneBytes / j.totalBytes) * 100) + '%' : '...') : (j.state === 'done' ? 'Selesai' : 'Gagal')}</span>
                                </div>
                            `).join('')}
                        </div>
                    ` : ''}
                </div>
            `;
        }

        function browseToken() {
            try { return localStorage.getItem('singghara_auth_token') || (typeof activeAuthToken !== 'undefined' ? activeAuthToken : ''); }
            catch (e) { return (typeof activeAuthToken !== 'undefined' ? activeAuthToken : ''); }
        }

        function browseFmtSize(n) {
            if (!n || n <= 0) return '';
            if (n < 1024) return n + ' B';
            if (n < 1048576) return (n / 1024).toFixed(1) + ' KB';
            if (n < 1073741824) return (n / 1048576).toFixed(1) + ' MB';
            return (n / 1073741824).toFixed(2) + ' GB';
        }

        async function fetchBrowseStorage(path) {
            const st = window.transferStorage;
            st.loading = true; st.error = '';
            renderTransferFileUI();
            try {
                const url = '/api/browse?action=list&path=' + encodeURIComponent(path || '') + '&token=' + encodeURIComponent(browseToken());
                const res = await fetch(url, { cache: 'no-store' });
                const data = await res.json().catch(function () { return {}; });
                if (res.status === 403 || (data && data.error === 'unauthorized')) {
                    st.error = 'unauthorized';
                } else if (data && data.success) {
                    st.path = data.path || '';
                    st.entries = data.entries || [];
                } else {
                    st.error = (data && data.message) || 'Gagal memuat folder.';
                }
            } catch (e) {
                st.error = 'Gagal: ' + e.message;
            }
            st.loading = false;
            renderTransferFileUI();
        }

        function browseEnter(path) { fetchBrowseStorage(path); }

        function browseCrumb(idx) {
            const paths = window._browseCrumbPaths || [];
            if (idx >= 0 && idx < paths.length) fetchBrowseStorage(paths[idx]);
        }

        function browseUp() {
            const cur = window.transferStorage.path || '';
            if (!cur) return;
            const cut = cur.lastIndexOf('/');
            fetchBrowseStorage(cut > 0 ? cur.substring(0, cut) : '');
        }

        function browseDownload(path, name) {
            const url = '/api/browse?action=file&path=' + encodeURIComponent(path) + '&token=' + encodeURIComponent(browseToken());
            const a = document.createElement('a');
            a.href = url; a.download = name || ''; document.body.appendChild(a); a.click();
            setTimeout(function () { try { a.remove(); } catch (e) {} }, 1000);
        }

        function renderPhoneStorageTab() {
            const st = window.transferStorage || { path: '', entries: [], loading: false, error: '', view: 'grid', sel: [], clip: null };
            if (!st.sel) st.sel = [];
            if (!st.view) st.view = 'grid';
            const sel = st.sel;
            let head = '';
            if (st.error === 'unauthorized') {
                head = `<div class="alert alert-warning small mb-2"><i class="bi bi-shield-lock me-1"></i>Belum disetujui. Setujui permintaan akses Web Connect di HP, lalu <b>Muat ulang</b>.</div>`;
            } else if (st.error) {
                head = `<div class="alert alert-danger small mb-2"><i class="bi bi-exclamation-triangle me-1"></i> ${dol}{escapeHtml(st.error)}</div>`;
            }
            const crumbPaths = [''];
            let accPath = '';
            (st.path ? st.path.split('/') : []).forEach(function (seg) {
                if (!seg) return;
                accPath = accPath ? (accPath + '/' + seg) : seg;
                crumbPaths.push(accPath);
            });
            window._browseCrumbPaths = crumbPaths;
            let crumbHtml = '';
            crumbPaths.forEach(function (p, idx) {
                const label = idx === 0 ? 'Penyimpanan' : p.split('/').pop();
                if (idx > 0) crumbHtml += '<span class="text-muted mx-1">/</span>';
                const last = idx === crumbPaths.length - 1;
                crumbHtml += last
                    ? '<span class="fw-semibold">' + escapeHtml(label) + '</span>'
                    : '<a href="#" class="text-decoration-none" onclick="browseCrumb(' + idx + ');return false;">' + escapeHtml(label) + '</a>';
            });
            const tool = `
                <div class="d-flex align-items-center gap-2 mb-2 flex-wrap">
                    <button class="btn btn-sm btn-outline-secondary" onclick="fetchBrowseStorage('')" title="Beranda"><i class="bi bi-house-door"></i></button>
                    <button class="btn btn-sm btn-outline-secondary" onclick="browseUp()" ${dol}{st.path ? '' : 'disabled'} title="Naik"><i class="bi bi-arrow-up"></i></button>
                    <span class="small text-truncate" style="max-width:55%;">${dol}{crumbHtml}</span>
                    <div class="btn-group btn-group-sm ms-auto" role="group">
                        <button class="btn ${dol}{st.view === 'grid' ? 'btn-primary' : 'btn-outline-secondary'}" onclick="browseSetView('grid')" title="Grid"><i class="bi bi-grid-3x3-gap-fill"></i></button>
                        <button class="btn ${dol}{st.view === 'list' ? 'btn-primary' : 'btn-outline-secondary'}" onclick="browseSetView('list')" title="List"><i class="bi bi-list-ul"></i></button>
                    </div>
                    <button class="btn btn-sm btn-outline-secondary" onclick="fetchBrowseStorage(window.transferStorage.path)" title="Muat ulang"><i class="bi bi-arrow-clockwise"></i></button>
                </div>
                <input type="file" id="browseFileInput" multiple style="display:none" onchange="browseUploadFiles(this)">
                <input type="file" id="browseDirInput" webkitdirectory multiple style="display:none" onchange="browseUploadFolder(this)">`;
            const hint = '';
            let body = '';
            if (st.loading) {
                body = `<div class="text-center text-muted py-4"><div class="spinner-border spinner-border-sm me-2"></div>Memuat...</div>`;
            } else if (!st.entries.length && !st.error) {
                body = `<div class="text-center text-muted py-4"><i class="bi bi-folder-x fs-3 d-block mb-2"></i>Folder kosong. Klik kanan untuk membuat folder / mengunggah.</div>`;
            } else if (st.view === 'grid') {
                body = `<div style="display:grid;grid-template-columns:repeat(auto-fill,minmax(120px,1fr));gap:10px;">` + st.entries.map(function (e, i) {
                    const ext = (e.name && e.name.indexOf('.') >= 0) ? e.name.split('.').pop() : '';
                    const ic = getTransferFileIcon(ext, '');
                    const on = sel.indexOf(e.path) >= 0;
                    return `<div class="browse-tile" style="border:1px solid ${dol}{on ? '#0d6efd' : 'rgba(0,0,0,.1)'};background:${dol}{on ? 'rgba(13,110,253,.08)' : 'transparent'};border-radius:12px;padding:12px 8px;text-align:center;cursor:pointer;" onclick="browseItemClick(${dol}{i},event)" ondblclick="browseItemOpen(${dol}{i})" oncontextmenu="browseCtx(event,${dol}{i})">
                        ${dol}{browseTileVisual(e, ic, true)}
                        <div class="small text-truncate mt-1" title="${dol}{escapeHtml(e.name)}">${dol}{escapeHtml(e.name)}</div>
                        <div class="text-muted" style="font-size:11px;">${dol}{e.dir ? '' : browseFmtSize(e.size)}</div>
                    </div>`;
                }).join('') + `</div>`;
            } else {
                body = `<div class="table-responsive"><table class="table table-sm align-middle mb-0"><thead><tr><th></th><th>Nama</th><th class="text-end">Ukuran</th></tr></thead><tbody>` + st.entries.map(function (e, i) {
                    const ext = (e.name && e.name.indexOf('.') >= 0) ? e.name.split('.').pop() : '';
                    const ic = getTransferFileIcon(ext, '');
                    const on = sel.indexOf(e.path) >= 0;
                    return `<tr style="cursor:pointer;${dol}{on ? 'background:rgba(13,110,253,.08);' : ''}" onclick="browseItemClick(${dol}{i},event)" ondblclick="browseItemOpen(${dol}{i})" oncontextmenu="browseCtx(event,${dol}{i})">
                        <td style="width:30px;">${dol}{browseTileVisual(e, ic, false)}</td><td>${dol}{escapeHtml(e.name)}</td><td class="text-end text-muted small">${dol}{e.dir ? '' : browseFmtSize(e.size)}</td></tr>`;
                }).join('') + `</tbody></table></div>`;
            }
            return `<div class="card border-0 shadow-sm rounded-4 p-3 p-md-4 transfer-card" oncontextmenu="browseCtxEmpty(event)">
                <div class="mb-1"><h6 class="fw-bold mb-0"><i class="bi bi-hdd text-primary me-2"></i>Penyimpanan HP</h6></div>
                ${dol}{head}${dol}{tool}${dol}{hint}${dol}{body}
            </div>
            <div id="browseCtx" style="display:none;position:fixed;z-index:2000;min-width:210px;background:#fff;border:1px solid rgba(0,0,0,.15);border-radius:10px;box-shadow:0 10px 30px rgba(0,0,0,.2);padding:6px;">
                <button class="btn btn-sm w-100 text-start" style="border-radius:7px;margin-bottom:2px;" onclick="browseNewFolder()"><i class="bi bi-folder-plus me-2"></i>Folder baru</button>
                <button class="btn btn-sm w-100 text-start" style="border-radius:7px;margin-bottom:2px;" onclick="document.getElementById('browseFileInput').click()"><i class="bi bi-upload me-2"></i>Unggah berkas</button>
                <button class="btn btn-sm w-100 text-start" style="border-radius:7px;margin-bottom:2px;" onclick="document.getElementById('browseDirInput').click()"><i class="bi bi-folder-symlink me-2"></i>Unggah folder</button>
                <hr style="margin:4px 0;">
                <button class="btn btn-sm w-100 text-start" style="border-radius:7px;margin-bottom:2px;" onclick="browseOpenSel()"><i class="bi bi-eye me-2"></i>Buka / Pratinjau</button>
                <button class="btn btn-sm w-100 text-start" style="border-radius:7px;margin-bottom:2px;" onclick="browseDownloadSel()"><i class="bi bi-download me-2"></i>Unduh / ZIP</button>
                <hr style="margin:4px 0;">
                <button class="btn btn-sm w-100 text-start" style="border-radius:7px;margin-bottom:2px;" onclick="browseCopySel()"><i class="bi bi-copy me-2"></i>Salin (Ctrl+C)</button>
                <button class="btn btn-sm w-100 text-start" style="border-radius:7px;margin-bottom:2px;" onclick="browseCutSel()"><i class="bi bi-scissors me-2"></i>Potong (Ctrl+X)</button>
                <button class="btn btn-sm w-100 text-start" style="border-radius:7px;margin-bottom:2px;" onclick="browsePaste()"><i class="bi bi-clipboard me-2"></i>Tempel (Ctrl+V)</button>
                <hr style="margin:4px 0;">
                <button class="btn btn-sm w-100 text-start text-danger" style="border-radius:7px;" onclick="browseDeleteSel()"><i class="bi bi-trash me-2"></i>Hapus</button>
            </div>`;
        }

        function browseSetView(v) { window.transferStorage.view = v; renderTransferFileUI(); }

        function browseItemClick(i, ev) {
            const st = window.transferStorage; const e = st.entries[i]; if (!e) return;
            if (ev && (ev.ctrlKey || ev.metaKey)) {
                const k = st.sel.indexOf(e.path);
                if (k >= 0) st.sel.splice(k, 1); else st.sel.push(e.path);
            } else {
                st.sel = [e.path];
            }
            renderTransferFileUI();
        }

        function browseItemOpen(i) {
            const st = window.transferStorage; const e = st.entries[i]; if (!e) return;
            if (e.dir) fetchBrowseStorage(e.path); else browseOpenFile(e);
        }

        function browseViewUrl(path) {
            return '/api/browse?action=view&path=' + encodeURIComponent(path) + '&token=' + encodeURIComponent(browseToken());
        }

        function browseThumbUrl(path) {
            return '/api/browse?action=thumb&path=' + encodeURIComponent(path) + '&token=' + encodeURIComponent(browseToken());
        }

        function browseExt(name) {
            return (name && name.indexOf('.') >= 0) ? name.split('.').pop().toLowerCase() : '';
        }

        function browseViewKind(ext) {
            if (['png', 'jpg', 'jpeg', 'gif', 'webp', 'bmp', 'svg'].indexOf(ext) >= 0) return 'image';
            if (ext === 'pdf') return 'pdf';
            if (['mp3', 'wav', 'm4a', 'flac', 'aac', 'ogg', 'oga', 'opus'].indexOf(ext) >= 0) return 'audio';
            if (['mp4', 'webm', 'mov', 'm4v', 'mkv', 'ogv'].indexOf(ext) >= 0) return 'video';
            if (['txt', 'log', 'md', 'csv', 'json', 'xml', 'html', 'htm', 'js', 'css', 'ini', 'conf'].indexOf(ext) >= 0) return 'text';
            return 'other';
        }

        // Buka sesuai tipe: video -> pemutar video aplikasi (inline, tetap di halaman ini); image/pdf/audio/text -> tab baru full page; lain -> unduh.
        function browseOpenFile(e) {
            const ext = browseExt(e.name);
            const kind = browseViewKind(ext);
            if (kind === 'video') { browseOpenInVideoPlayer(e); return; }
            if (kind === 'other') { browseDownload(e.path, e.name); return; }
            window.open(browseViewUrl(e.path), '_blank');
        }

        function browseMime(name) {
            const ext = browseExt(name);
            const m = { mp4: 'video/mp4', m4v: 'video/mp4', webm: 'video/webm', mov: 'video/quicktime', mkv: 'video/x-matroska', ogv: 'video/ogg' };
            return m[ext] || 'video/mp4';
        }

        // Buka video di pemutar video aplikasi, TANPA pindah submenu: tetap di halaman Penyimpanan HP.
        function browseOpenInVideoPlayer(e) {
            const id = 'browse_video_' + Date.now();
            if (!window.webVideoList) window.webVideoList = [];
            window.webVideoList.push({
                id: id, origin: 'phone', name: e.name, folder: 'Penyimpanan HP',
                size: e.size || 0, duration: 0, type: browseMime(e.name),
                url: browseViewUrl(e.path), artUrl: browseThumbUrl(e.path)
            });
            window.webVideoActiveId = id;
            if (window.playWebVideo) window.playWebVideo(id);
        }

        // Thumbnail preview (image/video/audio) dengan badge tipe di pojok kanan-bawah + fallback ikon.
        function browseTileVisual(e, ic, big) {
            if (e.dir) return '<i class="bi bi-folder-fill text-warning' + (big ? ' fs-2' : '') + '"></i>';
            const ext = browseExt(e.name);
            const kind = browseViewKind(ext);
            let badge = '';
            if (kind === 'video') badge = 'bi-play-circle-fill';
            else if (kind === 'audio') badge = 'bi-music-note-beamed';
            else if (kind === 'image') badge = 'bi-image-fill';
            if (badge) {
                const src = (kind === 'image') ? browseViewUrl(e.path) : browseThumbUrl(e.path);
                const dim = big ? 'width:78px;height:78px;' : 'width:26px;height:26px;';
                const bsize = big ? 'font-size:16px;' : 'font-size:10px;';
                return '<span class="browse-thumb-wrap" style="position:relative;display:inline-block;line-height:0;">' +
                    '<img src="' + src + '" loading="lazy" data-fb="' + ic + (big ? ' fs-2' : '') + '" onerror="browseThumbFail(this)" alt="" style="' + dim + 'object-fit:cover;border-radius:8px;background:rgba(0,0,0,.06);">' +
                    '<i class="bi ' + badge + ' text-white" style="position:absolute;right:3px;bottom:3px;' + bsize + 'text-shadow:0 1px 3px rgba(0,0,0,.85);"></i>' +
                    '</span>';
            }
            return '<i class="bi ' + ic + (big ? ' fs-2' : '') + '"></i>';
        }

        function browseThumbFail(el) {
            const fb = el.getAttribute('data-fb') || 'bi-file-earmark';
            const i = document.createElement('i'); i.className = 'bi ' + fb;
            const wrap = el.closest ? el.closest('.browse-thumb-wrap') : null;
            const target = wrap || el;
            if (target.parentNode) target.parentNode.replaceChild(i, target);
        }

        function browseOpenSel() {
            hideBrowseCtx();
            const st = window.transferStorage; if (!st || !st.sel.length) return;
            const idx = st.entries.findIndex(function (x) { return x.path === st.sel[0]; });
            if (idx < 0) return; const e = st.entries[idx];
            if (e.dir) { fetchBrowseStorage(e.path); return; }
            browseOpenFile(e);
        }

        function browseDownloadSel() {
            hideBrowseCtx();
            const st = window.transferStorage; if (!st || !st.sel.length) return;
            const paths = st.sel.slice();
            if (paths.length === 1) {
                const e = st.entries.find(function (x) { return x.path === paths[0]; });
                if (e && !e.dir) { browseDownload(e.path, e.name); return; }
            }
            browseZipSel(paths);
        }

        function browseZipSel(paths) {
            showTransferNotification('Mengemas ' + paths.length + ' item ke ZIP...', 'info');
            const url = '/api/browse?action=zip&token=' + encodeURIComponent(browseToken());
            fetch(url, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ items: paths }) })
                .then(function (r) {
                    if (!r.ok) { return r.json().then(function (j) { throw new Error((j && j.message) ? j.message : 'Gagal'); }).catch(function () { throw new Error('Gagal mengemas ZIP'); }); }
                    var cd = r.headers.get('Content-Disposition') || '';
                    var fn = 'MySingghara.zip'; var mm = cd.match(/filename="?([^"]+)"?/); if (mm && mm[1]) fn = mm[1];
                    return r.blob().then(function (b) { return { b: b, fn: fn }; });
                })
                .then(function (res) {
                    const objUrl = URL.createObjectURL(res.b);
                    const a = document.createElement('a'); a.href = objUrl; a.download = res.fn; document.body.appendChild(a); a.click();
                    setTimeout(function () { try { document.body.removeChild(a); URL.revokeObjectURL(objUrl); } catch (e) {} }, 1000);
                    showTransferNotification('ZIP "' + res.fn + '" berhasil diunduh.', 'success');
                })
                .catch(function (err) { showTransferNotification('Gagal membuat ZIP: ' + (err && err.message ? err.message : 'error'), 'error'); });
        }

        function showBrowseCtx(x, y) {
            const m = document.getElementById('browseCtx'); if (!m) return;
            m.style.display = 'block';
            const w = m.offsetWidth, h = m.offsetHeight;
            if (x + w > window.innerWidth) x = window.innerWidth - w - 6;
            if (y + h > window.innerHeight) y = window.innerHeight - h - 6;
            m.style.left = Math.max(4, x) + 'px'; m.style.top = Math.max(4, y) + 'px';
        }

        function hideBrowseCtx() { const m = document.getElementById('browseCtx'); if (m) m.style.display = 'none'; }

        function browseCtx(ev, i) {
            if (ev) { ev.preventDefault(); ev.stopPropagation(); }
            const st = window.transferStorage; const e = st.entries[i]; if (!e) return;
            if (st.sel.indexOf(e.path) < 0) st.sel = [e.path];
            renderTransferFileUI();
            showBrowseCtx(ev.clientX, ev.clientY);
        }

        function browseCtxEmpty(ev) {
            if (ev && ev.target && (ev.target.closest && ev.target.closest('.browse-tile'))) return;
            if (ev) ev.preventDefault();
            const st = window.transferStorage; if (st) st.sel = [];
            showBrowseCtx(ev ? ev.clientX : 10, ev ? ev.clientY : 10);
        }

        async function browseOp(action, items, dst) {
            const url = '/api/browse?action=' + action + '&token=' + encodeURIComponent(browseToken());
            const res = await fetch(url, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ items: items, dst: dst || '' }) });
            return await res.json().catch(function () { return {}; });
        }

        async function browseNewFolder() {
            const st = window.transferStorage;
            const name = window.prompt('Nama folder baru:', '');
            if (!name) return;
            const url = '/api/browse?action=mkdir&path=' + encodeURIComponent(st.path || '') + '&name=' + encodeURIComponent(name) + '&token=' + encodeURIComponent(browseToken());
            const res = await fetch(url, { cache: 'no-store' });
            const d = await res.json().catch(function () { return {}; });
            if (d && d.success) { showTransferNotification('Folder dibuat: ' + name); fetchBrowseStorage(st.path); }
            else showTransferNotification((d && d.message) || 'Gagal membuat folder.', 'error');
        }

        async function browsePostFile(relPath, file) {
            const st = window.transferStorage;
            const url = '/api/browse?action=upload&path=' + encodeURIComponent(st.path || '') + '&token=' + encodeURIComponent(browseToken());
            await fetch(url, { method: 'POST', headers: { 'X-Filename': encodeURIComponent(relPath), 'Content-Type': 'application/octet-stream' }, body: file });
        }

        async function browseUploadFiles(input) {
            const files = Array.prototype.slice.call(input.files || []); if (!files.length) return;
            window.transferStorage.loading = true; renderTransferFileUI();
            for (let i = 0; i < files.length; i++) { try { await browsePostFile(files[i].name, files[i]); } catch (e) {} }
            showTransferNotification(files.length + ' berkas diunggah.');
            input.value = ''; fetchBrowseStorage(window.transferStorage.path);
        }

        async function browseUploadFolder(input) {
            const files = Array.prototype.slice.call(input.files || []); if (!files.length) return;
            window.transferStorage.loading = true; renderTransferFileUI();
            for (let i = 0; i < files.length; i++) { const rel = files[i].webkitRelativePath || files[i].name; try { await browsePostFile(rel, files[i]); } catch (e) {} }
            showTransferNotification(files.length + ' berkas diunggah (folder).');
            input.value = ''; fetchBrowseStorage(window.transferStorage.path);
        }

        function browseCopySel() { const st = window.transferStorage; if (st.sel.length) { st.clip = { mode: 'copy', items: st.sel.slice() }; showTransferNotification('Disalin: ' + st.sel.length + ' item.'); } hideBrowseCtx(); renderTransferFileUI(); }
        function browseCutSel() { const st = window.transferStorage; if (st.sel.length) { st.clip = { mode: 'cut', items: st.sel.slice() }; showTransferNotification('Dipotong: ' + st.sel.length + ' item.'); } hideBrowseCtx(); renderTransferFileUI(); }

        async function browsePaste() {
            const st = window.transferStorage; if (!st.clip || !st.clip.items.length) { showTransferNotification('Clipboard kosong.', 'error'); return; }
            hideBrowseCtx();
            const action = st.clip.mode === 'cut' ? 'move' : 'copy';
            const d = await browseOp(action, st.clip.items, st.path);
            if (d && d.success) { if (st.clip.mode === 'cut') st.clip = null; showTransferNotification((d.count || 0) + ' item ditempel.'); fetchBrowseStorage(st.path); }
            else showTransferNotification((d && d.message) || 'Gagal menempel.', 'error');
        }

        async function browseDeleteSel() {
            const st = window.transferStorage; if (!st.sel.length) { hideBrowseCtx(); return; }
            hideBrowseCtx();
            if (!window.confirm('Hapus ' + st.sel.length + ' item terpilih?')) return;
            const d = await browseOp('delete', st.sel, '');
            if (d && d.success) { st.sel = []; showTransferNotification((d.count || 0) + ' item dihapus.'); fetchBrowseStorage(st.path); }
            else showTransferNotification((d && d.message) || 'Gagal menghapus.', 'error');
        }

        function browseSelectAll() { const st = window.transferStorage; st.sel = st.entries.map(function (e) { return e.path; }); renderTransferFileUI(); }

        if (!window._browseKeys) {
            window._browseKeys = true;
        document.addEventListener('keydown', function (ev) {
            if (typeof currentTab === 'undefined' || currentTab !== 'transfer_file') return;
            if (window.transferActiveTab !== 'phone_storage') return;
                const tag = (document.activeElement && document.activeElement.tagName) || '';
                if (tag === 'INPUT' || tag === 'TEXTAREA') return;
                const ctrl = ev.ctrlKey || ev.metaKey;
                if (ctrl && (ev.key === 'a' || ev.key === 'A')) { ev.preventDefault(); browseSelectAll(); }
                else if (ctrl && (ev.key === 'c' || ev.key === 'C')) { ev.preventDefault(); browseCopySel(); }
                else if (ctrl && (ev.key === 'x' || ev.key === 'X')) { ev.preventDefault(); browseCutSel(); }
                else if (ctrl && (ev.key === 'v' || ev.key === 'V')) { ev.preventDefault(); browsePaste(); }
                else if (ev.key === 'Delete') { ev.preventDefault(); browseDeleteSel(); }
                else if (ev.key === 'Escape') { hideBrowseCtx(); }
            });
        }

        function showTransferNotification(msg, type = 'success') {
            const toastEl = document.createElement('div');
            toastEl.className = 'toast align-items-center text-white border-0 show shadow-lg position-fixed bottom-0 end-0 m-3';
            toastEl.style.backgroundColor = type === 'success' ? '#0F766E' : '#1E293B';
            toastEl.style.borderRadius = '12px';
            toastEl.style.zIndex = '99999';
            toastEl.innerHTML = `
                <div class="d-flex p-3 align-items-center">
                    <i class="bi bi-check-circle-fill fs-5 me-2"></i>
                    <div class="toast-body p-0 flex-grow-1 small fw-semibold">${dol}{escapeHtml(msg)}</div>
                    <button type="button" class="btn-close btn-close-white ms-2 m-auto" onclick="this.closest('.toast').remove()"></button>
                </div>
            `;
            document.body.appendChild(toastEl);
            setTimeout(() => { try { toastEl.remove(); } catch(e) {} }, 3000);
        }
        """
    }
}
