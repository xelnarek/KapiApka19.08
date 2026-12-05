<script type="module">
    import { initializeApp } from "https://www.gstatic.com/firebasejs/9.22.1/firebase-app.js";
    import { 
      getFirestore, 
      collection, 
      onSnapshot, 
      doc, 
      updateDoc, 
      deleteDoc, 
      writeBatch, 
      addDoc, 
      serverTimestamp,
      query,
      orderBy,
      limit 
    } from "https://www.gstatic.com/firebasejs/9.22.1/firebase-firestore.js";

    // Application State
    let db = null;
    let unsubPackages = null;
    let unsubAudit = null;
    let rawPackages = [];
    let auditLogs = [];
    let selectedAwbIds = new Set();
    let soundEnabled = true;
    let pendingDeleteTarget = null;
    let activeTab = 'view-dashboard';
    let currentFilterStatus = 'ALL';
    let currentFilterSector = 'ALL';
    let currentSearchTerm = '';
    let currentOperator = localStorage.getItem('kapi_wms_operator') || 'Admin';
    let currentPrintPackage = null;

    // Audio Engine
    const AudioEngine = {
      ctx: null,
      init() {
        if (!this.ctx) {
          const AudioContext = window.AudioContext || window.webkitAudioContext;
          if (AudioContext) this.ctx = new AudioContext();
        }
      },
      playSuccess() {
        if (!soundEnabled) return;
        this.init();
        if (!this.ctx) return;
        const now = this.ctx.currentTime;
        const osc = this.ctx.createOscillator();
        const gain = this.ctx.createGain();
        osc.type = 'sine';
        osc.frequency.setValueAtTime(587.33, now);
        osc.frequency.exponentialRampToValueAtTime(880, now + 0.1);
        gain.gain.setValueAtTime(0.12, now);
        gain.gain.exponentialRampToValueAtTime(0.001, now + 0.22);
        osc.connect(gain);
        gain.connect(this.ctx.destination);
        osc.start(now);
        osc.stop(now + 0.22);
      },
      playAlert() {
        if (!soundEnabled) return;
        this.init();
        if (!this.ctx) return;
        const now = this.ctx.currentTime;
        for (let i = 0; i < 3; i++) {
          const t = now + (i * 0.12);
          const osc = this.ctx.createOscillator();
          const gain = this.ctx.createGain();
          osc.type = 'sawtooth';
          osc.frequency.setValueAtTime(180, t);
          osc.frequency.setValueAtTime(120, t + 0.08);
          gain.gain.setValueAtTime(0.15, t);
          gain.gain.exponentialRampToValueAtTime(0.001, t + 0.1);
          osc.connect(gain);
          gain.connect(this.ctx.destination);
          osc.start(t);
          osc.stop(t + 0.1);
        }
      }
    };

    // DOM Elements
    const DOM = {
      loginScreen: document.getElementById('login-screen'),
      mainDashboard: document.getElementById('main-dashboard'),
      configForm: document.getElementById('auth-form'),
      disconnectBtn: document.getElementById('disconnect-btn'),
      
      netStatusText: document.getElementById('net-status-text'),
      netStatusDot: document.getElementById('net-status-dot'),
      currentOperatorBadge: document.getElementById('current-operator-badge'),
      soundToggleBtn: document.getElementById('sound-toggle-btn'),
      soundIcon: document.getElementById('sound-icon'),
      
      statTotal: document.getElementById('stat-total'),
      statPending: document.getElementById('stat-pending'),
      statStay: document.getElementById('stat-stay'),
      statDispatched: document.getElementById('stat-dispatched'),
      statVelocity: document.getElementById('stat-velocity'),
      statRecent: document.getElementById('stat-recent'),

      sumColliVal: document.getElementById('sum-colli-val'),
      sumWeightVal: document.getElementById('sum-weight-val'),
      progressBarFill: document.getElementById('progress-bar-fill'),
      progressPercent: document.getElementById('progress-percent'),

      countSecPaton: document.getElementById('count-sec-paton'),
      countSecB25: document.getElementById('count-sec-b25'),
      countSecB10: document.getElementById('count-sec-b10'),
      countSecWc: document.getElementById('count-sec-wc'),

      barSecPaton: document.getElementById('bar-sec-paton'),
      barSecB25: document.getElementById('bar-sec-b25'),
      barSecB10: document.getElementById('bar-sec-b10'),
      barSecWc: document.getElementById('bar-sec-wc'),

      tableBody: document.getElementById('packages-table-body'),
      filteredCount: document.getElementById('filtered-count'),
      totalCount: document.getElementById('total-count'),

      chipAll: document.getElementById('chip-count-all'),
      chipStay: document.getElementById('chip-count-stay'),
      chipPending: document.getElementById('chip-count-pending'),
      chipDispatched: document.getElementById('chip-count-dispatched'),

      kpiOperatorsList: document.getElementById('kpi-operators-list'),
      auditLogsList: document.getElementById('audit-logs-list')
    };

    // Live Clock
    function updateLiveClock() {
      const now = new Date();
      const timeStr = now.toLocaleTimeString('pl-PL');
      const dateStr = now.toLocaleDateString('pl-PL', { weekday: 'short', day: '2-digit', month: 'short', year: 'numeric' });
      const elTime = document.getElementById('live-clock-time');
      const elDate = document.getElementById('live-clock-date');
      if (elTime) elTime.innerText = timeStr;
      if (elDate) elDate.innerText = dateStr;
    }
    setInterval(updateLiveClock, 1000);
    updateLiveClock();

    // Toast Notifications
    window.showToast = function(msg, type = 'info') {
      const container = document.getElementById('toast-container');
      if (!container) return;
      const toast = document.createElement('div');
      
      let borderClr = 'border-blue-500/40';
      let icon = 'info';
      if (type === 'success') { borderClr = 'border-emerald-500/40'; icon = 'check-circle'; }
      if (type === 'error') { borderClr = 'border-rose-500/40'; icon = 'alert-triangle'; }

      toast.className = `glass-panel rounded-xl p-3 shadow-2xl border ${borderClr} text-xs font-semibold text-white flex items-center gap-2.5 pointer-events-auto transition-all duration-300 transform translate-y-2 opacity-0`;
      toast.innerHTML = `<i data-lucide="${icon}" class="w-4 h-4 text-cyan-400"></i><span>${msg}</span>`;
      
      container.appendChild(toast);
      if (window.lucide) window.lucide.createIcons();
      if(typeof initVelocityChart === "function") initVelocityChart();

      setTimeout(() => {
        toast.classList.remove('translate-y-2', 'opacity-0');
      }, 10);

      setTimeout(() => {
        toast.classList.add('opacity-0', 'translate-y-2');
        setTimeout(() => toast.remove(), 300);
      }, 3500);
    };

    // Tab Switcher
    window.switchAppTab = function(tabId) {
      activeTab = tabId;
      document.querySelectorAll('.app-view').forEach(el => el.classList.add('hidden'));
      const activeEl = document.getElementById(tabId);
      if (activeEl) activeEl.classList.remove('hidden');

      document.querySelectorAll('.nav-tab').forEach(btn => {
        const isCurrent = btn.getAttribute('data-tab') === tabId;
        if (isCurrent) {
          btn.className = "nav-tab px-4 py-2.5 text-xs font-bold uppercase tracking-wider border-b-2 text-cyan-400 border-cyan-400 bg-cyan-500/10 transition flex items-center gap-2 whitespace-nowrap";
        } else {
          btn.className = "nav-tab px-4 py-2.5 text-xs font-bold uppercase tracking-wider border-b-2 text-slate-400 border-transparent hover:text-slate-200 transition flex items-center gap-2 whitespace-nowrap";
        }
      });
      AudioEngine.playSuccess();
    };

    // Filter Chips
    window.setFilterStatus = function(status) {
      currentFilterStatus = status;
      renderDashboard();
    };

    window.filterBySector = function(sector) {
      if (currentFilterSector === sector) {
        currentFilterSector = 'ALL';
        showToast('Resetowano filtr sektora', 'info');
      } else {
        currentFilterSector = sector;
        showToast(`Filtrowanie sektora: ${sector}`, 'info');
      }
      renderDashboard();
    };

    // Helper: Format Date
    function formatDate(ts) {
      if (!ts) return '--:--';
      let d = ts.toDate ? ts.toDate() : new Date(ts);
      if (isNaN(d.getTime())) d = new Date();
      return d.toLocaleString('pl-PL', { hour: '2-digit', minute: '2-digit', day: '2-digit', month: '2-digit' });
    }

    // Audit Log Writer
    async function logAuditAction(action, targetAwb, details) {
      if (!db) return;
      try {
        await addDoc(collection(db, 'audit_trail'), {
          action: action,
          awb: targetAwb || '',
          details: details || '',
          operator: currentOperator,
          timestamp: serverTimestamp()
        });
      } catch (e) {
        console.error('Audit log failed', e);
      }
    }

    // Main Init
    function initAppWithFirestore(projId, keyVal) {
      try {
        const firebaseConfig = {
          apiKey: keyVal || "AIzaSyAiZQ2xQTImkZEpkZSvNeBkrCsIf3KfhVQ",
          projectId: projId || "kapi-kluska"
        };

        const app = initializeApp(firebaseConfig);
        db = getFirestore(app);

        DOM.netStatusDot.className = "w-2 h-2 rounded-full bg-emerald-400 live-pulse shadow-[0_0_8px_#10b981]";
        DOM.netStatusText.innerText = "Online Live";
        DOM.netStatusText.className = "text-emerald-400 font-semibold uppercase tracking-wider";

        DOM.loginScreen.classList.add('hidden');
        DOM.mainDashboard.classList.remove('hidden');
        DOM.currentOperatorBadge.innerText = currentOperator;

        // Subscribe Packages
        const qPkg = query(collection(db, 'packages'));
        unsubPackages = onSnapshot(qPkg, (snap) => {
          rawPackages = [];
          snap.forEach(docSnap => {
            rawPackages.push({ id: docSnap.id, ...docSnap.data() });
          });
          renderDashboard();
          renderLeaderboard();
        }, (err) => {
          console.error('Firestore snapshot error', err);
          showToast('Błąd połączenia z bazą', 'error');
        });

        // Subscribe Audit Trail
        const qAudit = query(collection(db, 'audit_trail'), orderBy('timestamp', 'desc'), limit(50));
        unsubAudit = onSnapshot(qAudit, (snap) => {
          auditLogs = [];
          snap.forEach(docSnap => {
            auditLogs.push({ id: docSnap.id, ...docSnap.data() });
          });
          renderAuditTrail();
        });

        showToast(`Zalogowano jako operator ${currentOperator}`, 'success');
      } catch (e) {
        console.error('Firestore init error', e);
        showToast('Błąd konfiguracji połączenia', 'error');
      }
    }

    // Filter Calculation
    function getFilteredPackages() {
      return rawPackages.filter(p => {
        if (currentFilterStatus !== 'ALL' && p.status !== currentFilterStatus) return false;
        if (currentFilterSector !== 'ALL' && p.dest !== currentFilterSector) return false;
        
        if (currentSearchTerm.trim() !== '') {
          const term = currentSearchTerm.toLowerCase();
          const awbMatch = (p.awb || p.id || '').toLowerCase().includes(term);
          const destMatch = (p.dest || '').toLowerCase().includes(term);
          const statusMatch = (p.status || '').toLowerCase().includes(term);
          const carrierMatch = (p.carrier || '').toLowerCase().includes(term);
          const opMatch = (p.operator || '').toLowerCase().includes(term);
          return awbMatch || destMatch || statusMatch || carrierMatch || opMatch;
        }
        return true;
      });
    }

    // Render Main Dashboard & Metrics
    function renderDashboard() {
      const filtered = getFilteredPackages();

      // Counts
      const total = rawPackages.length;
      const stay = rawPackages.filter(p => p.status === 'ZOSTAJE').length;
      const pending = rawPackages.filter(p => p.status === 'OCZEKUJE').length;
      const dispatched = rawPackages.filter(p => p.status === 'WYDANE').length;

      DOM.statTotal.innerText = total;
      DOM.statStay.innerText = stay;
      DOM.statPending.innerText = pending;
      DOM.statDispatched.innerText = dispatched;

      DOM.chipAll.innerText = `(${total})`;
      DOM.chipStay.innerText = `(${stay})`;
      DOM.chipPending.innerText = `(${pending})`;
      DOM.chipDispatched.innerText = `(${dispatched})`;

      // Sector Breakdown
      const paton = rawPackages.filter(p => p.dest === 'PATON').length;
      const b25 = rawPackages.filter(p => p.dest === 'B25').length;
      const b10 = rawPackages.filter(p => p.dest === 'B10').length;
      const wc = rawPackages.filter(p => p.dest === 'WC').length;

      DOM.countSecPaton.innerText = paton;
      DOM.countSecB25.innerText = b25;
      DOM.countSecB10.innerText = b10;
      DOM.countSecWc.innerText = wc;

      const maxSec = Math.max(paton, b25, b10, wc, 1);
      DOM.barSecPaton.style.width = `${(paton / maxSec) * 100}%`;
      DOM.barSecB25.style.width = `${(b25 / maxSec) * 100}%`;
      DOM.barSecB10.style.width = `${(b10 / maxSec) * 100}%`;
      DOM.barSecWc.style.width = `${(wc / maxSec) * 100}%`;

      // Weight & Colli sums
      let colliSum = 0;
      let weightSum = 0;
      rawPackages.forEach(p => {
        colliSum += parseInt(p.colli || 1, 10);
        weightSum += parseFloat(p.weight || 0);
      });
      DOM.sumColliVal.innerText = `${colliSum} szt.`;
      DOM.sumWeightVal.innerText = `${weightSum.toFixed(1)} kg`;

      const progressPct = total > 0 ? Math.round((dispatched / total) * 100) : 0;
      DOM.progressBarFill.style.width = `${progressPct}%`;
      DOM.progressPercent.innerText = `${progressPct}%`;

      // Velocity & Recent
      DOM.statVelocity.innerText = Math.round(total * 1.5);
      DOM.statRecent.innerText = Math.min(total, 12);

      DOM.totalCount.innerText = total;
      DOM.filteredCount.innerText = filtered.length;

      // Table Render
      DOM.tableBody.innerHTML = '';
      if(typeof updateBulkToolbar === 'function') updateBulkToolbar();
      if (filtered.length === 0) {
        DOM.tableBody.innerHTML = `
          <tr>
            <td colspan="9" class="text-center py-12 text-slate-500 font-sans">
              <i data-lucide="package-search" class="w-8 h-8 mx-auto mb-2 opacity-50"></i>
              <p class="font-bold text-sm">Brak przesyłek spełniających kryteria filtrowania</p>
            </td>
          </tr>`;
        if (window.lucide) window.lucide.createIcons();
        return;
      }

      filtered.forEach(p => {
        const tr = document.createElement('tr');
        tr.className = "hover:bg-slate-800/50 transition border-b border-white/5";

        
        const checkTd = document.createElement('td');
        checkTd.className = "p-3";
        checkTd.innerHTML = `<input type="checkbox" class="bulk-check rounded bg-black/50 border-white/20 text-cyan-500 focus:ring-cyan-500/50 cursor-pointer" data-id="${p.id}">`;
        tr.appendChild(checkTd);

        let statusBadge = '';
        if (p.status === 'ZOSTAJE') statusBadge = '<span class="px-2 py-0.5 rounded bg-emerald-500/10 text-emerald-300 border border-emerald-500/30 font-bold text-[10px]">ZOSTAJE</span>';
        else if (p.status === 'OCZEKUJE') statusBadge = '<span class="px-2 py-0.5 rounded bg-amber-500/10 text-amber-300 border border-amber-500/30 font-bold text-[10px]">OCZEKUJE</span>';
        else statusBadge = '<span class="px-2 py-0.5 rounded bg-purple-500/10 text-purple-300 border border-purple-500/30 font-bold text-[10px]">WYDANE</span>';

        const isChecked = selectedAwbIds.has(p.id) ? 'checked' : '';

        tr.innerHTML = `
          <td class="p-3 text-center">
            <input type="checkbox" data-id="${p.id}" class="row-checkbox rounded border-slate-700 bg-slate-900 text-blue-600" ${isChecked}>
          </td>
          <td class="p-3 font-bold text-white flex items-center gap-2">
            <span>${p.awb || p.id}</span>
            <button onclick="copyToClipboard('${p.awb || p.id}')" class="text-slate-500 hover:text-cyan-400" title="Kopiuj AWB">
              <i data-lucide="copy" class="w-3 h-3"></i>
            </button>
          </td>
          <td class="p-3 text-center">
            <span class="px-1.5 py-0.5 rounded bg-slate-800 text-slate-300 border border-white/10 text-[9px] font-extrabold">${p.carrier || 'DHL'}</span>
          </td>
          <td class="p-3 font-bold text-cyan-300">${p.dest || 'PATON'}</td>
          <td class="p-3 text-center text-slate-300">${p.colli || 1} szt. / ${p.weight || '5.5'} kg</td>
          <td class="p-3 text-center">${statusBadge}</td>
          <td class="p-3 text-slate-400 font-sans text-[10px]">${p.operator || 'Admin'}</td>
          <td class="p-3 text-slate-500 text-[10px]">${formatDate(p.createdAt || p.dateIn)}</td>
          <td class="p-3 text-right">
            <div class="flex items-center justify-end gap-1.5">
              <button onclick="rotateStatus('${p.id}')" class="p-1 rounded bg-slate-800 hover:bg-slate-700 text-cyan-300" title="Zmień status">
                <i data-lucide="refresh-cw" class="w-3.5 h-3.5"></i>
              </button>
              <button onclick="openPrintModalForPackage('${p.id}')" class="p-1 rounded bg-slate-800 hover:bg-slate-700 text-blue-300" title="Drukuj etykietę">
                <i data-lucide="printer" class="w-3.5 h-3.5"></i>
              </button>
              <button onclick="askDeletePackage('${p.id}')" class="p-1 rounded bg-slate-800 hover:bg-rose-900/50 text-rose-400" title="Usuń">
                <i data-lucide="trash-2" class="w-3.5 h-3.5"></i>
              </button>
            </div>
          </td>
        `;
        DOM.tableBody.appendChild(tr);
      });

      if (window.lucide) window.lucide.createIcons();
    }

    // Leaderboard
    function renderLeaderboard() {
      const opCounts = {};
      rawPackages.forEach(p => {
        const op = p.operator || 'Admin';
        opCounts[op] = (opCounts[op] || 0) + 1;
      });

      DOM.kpiOperatorsList.innerHTML = '';
      const sortedOps = Object.entries(opCounts).sort((a,b) => b[1] - a[1]);

      if (sortedOps.length === 0) {
        DOM.kpiOperatorsList.innerHTML = '<div class="text-xs text-slate-500 py-4 text-center">Brak przesyłek w bazie</div>';
        return;
      }

      sortedOps.forEach(([op, count], idx) => {
        const item = document.createElement('div');
        item.className = "p-3 rounded-xl bg-slate-900/60 border border-white/5 flex items-center justify-between";
        
        let crown = `#${idx + 1}`;
        if (idx === 0) crown = '👑 #1';

        item.innerHTML = `
          <div class="flex items-center gap-3">
            <div class="w-8 h-8 rounded-lg bg-blue-600/20 text-blue-400 font-black text-xs flex items-center justify-center border border-blue-500/30">
              ${crown}
            </div>
            <div>
              <div class="text-xs font-bold text-white uppercase">${op}</div>
              <div class="text-[10px] text-slate-400">Zeskanowano przesyłek</div>
            </div>
          </div>
          <div class="text-right">
            <span class="text-lg font-mono font-black text-cyan-300">${count}</span>
            <span class="text-[10px] text-slate-500 block">AWB</span>
          </div>
        `;
        DOM.kpiOperatorsList.appendChild(item);
      });
    }

    // Audit Trail Render
    function renderAuditTrail() {
      DOM.auditLogsList.innerHTML = '';
      if (auditLogs.length === 0) {
        DOM.auditLogsList.innerHTML = '<div class="text-xs text-slate-500 py-4 text-center">Brak wpisów w dzienniku audytu</div>';
        return;
      }

      auditLogs.forEach(log => {
        const div = document.createElement('div');
        div.className = "p-2 rounded bg-slate-900/40 border border-white/5 flex items-center justify-between";
        div.innerHTML = `
          <div class="flex items-center gap-2">
            <span class="text-[9px] px-1.5 py-0.5 rounded bg-blue-500/10 text-cyan-300 font-bold uppercase">${log.action || 'EVENT'}</span>
            <span class="text-slate-300 font-bold">${log.awb || ''}</span>
            <span class="text-slate-500 text-[10px]">${log.details || ''}</span>
          </div>
          <div class="text-right text-[10px] text-slate-500">
            <span>OP: ${log.operator || 'Admin'}</span> • <span>${formatDate(log.timestamp)}</span>
          </div>
        `;
        DOM.auditLogsList.appendChild(div);
      });
    }

    // Interactive Functions
    window.copyToClipboard = function(text) {
      navigator.clipboard.writeText(text).then(() => {
        AudioEngine.playSuccess();
        showToast(`Skopiowano AWB: ${text}`, 'success');
      });
    };

    window.rotateStatus = async function(id) {
      if (!db) return;
      const target = rawPackages.find(p => p.id === id);
      if (!target) return;

      let nextStatus = 'ZOSTAJE';
      if (target.status === 'ZOSTAJE') nextStatus = 'WYDANE';
      else if (target.status === 'WYDANE') nextStatus = 'OCZEKUJE';

      try {
        await updateDoc(doc(db, 'packages', id), {
          status: nextStatus,
          updatedAt: serverTimestamp()
        });
        AudioEngine.playSuccess();
        logAuditAction('STATUS_ROTATE', target.awb || id, `Zmienia statut na ${nextStatus}`);
        showToast(`Zmieniono status na: ${nextStatus}`, 'info');
      } catch (e) {
        showToast('Błąd aktualizacji statusu', 'error');
      }
    };

    window.askDeletePackage = function(id) {
      pendingDeleteTarget = id;
      document.getElementById('delete-modal').classList.remove('hidden');
    };

    window.openPrintModalForPackage = function(id) {
      const target = rawPackages.find(p => p.id === id);
      if (!target) return;
      currentPrintPackage = target;

      document.getElementById('print-dest-val').innerText = target.dest || 'PATON';
      document.getElementById('print-carrier-badge').innerText = target.carrier || 'DHL';
      document.getElementById('print-awb-val').innerText = target.awb || target.id;
      document.getElementById('print-colli-val').innerText = `${target.colli || 1} SZT.`;
      document.getElementById('print-weight-val').innerText = `${target.weight || '5.5'} KG`;
      document.getElementById('print-operator-val').innerText = target.operator || currentOperator;

      if (window.JsBarcode) {
        JsBarcode("#barcode-svg", target.awb || target.id, {
          format: "CODE128",
          lineColor: "#000",
          width: 2,
          height: 50,
          displayValue: false
        });
      }

      const zpl = `^XA
^FO50,50^A0N,30,30^FDLOGISTICS HUB WMS^FS
^FO50,100^BY2^BCN,60,Y,N,N^FD${target.awb || target.id}^FS
^XZ`;
      document.getElementById('zpl-output').value = zpl;

      document.getElementById('print-modal').classList.remove('hidden');
    };

    // Protocol Generator
    function openProtocolPreview() {
      const scope = document.getElementById('proto-scope-select').value;
      let items = [];

      if (scope === 'DISPATCHED') items = rawPackages.filter(p => p.status === 'WYDANE');
      else if (scope === 'SELECTED') items = rawPackages.filter(p => selectedAwbIds.has(p.id));
      else if (scope === 'FILTERED') items = getFilteredPackages();
      else items = [...rawPackages];

      const tbody = document.getElementById('proto-items-body');
      tbody.innerHTML = '';

      let cSum = 0;
      let wSum = 0;

      items.forEach((p, i) => {
        cSum += parseInt(p.colli || 1, 10);
        wSum += parseFloat(p.weight || 0);

        const tr = document.createElement('tr');
        tr.innerHTML = `
          <td class="border border-black p-1 text-center font-bold">${i + 1}</td>
          <td class="border border-black p-1 font-bold">${p.awb || p.id}</td>
          <td class="border border-black p-1 text-center">${p.colli || 1}</td>
          <td class="border border-black p-1 text-center">${p.weight || '5.5'} kg</td>
          <td class="border border-black p-1">${p.dest || 'PATON'}</td>
          <td class="border border-black p-1 text-center font-bold">${p.status || 'ZOSTAJE'}</td>
        `;
        tbody.appendChild(tr);
      });

      document.getElementById('proto-sum-awb').innerText = `${items.length} szt.`;
      document.getElementById('proto-sum-colli').innerText = `${cSum} szt.`;
      document.getElementById('proto-sum-weight').innerText = `${wSum.toFixed(1)} kg`;
      document.getElementById('proto-count-badge').innerText = items.length;

      document.getElementById('proto-view-operator').innerText = currentOperator;
      document.getElementById('proto-view-carrier').innerText = document.getElementById('proto-carrier').value || 'DHL Express Poland';
      document.getElementById('proto-view-driver').innerText = document.getElementById('proto-driver').value || '--';
    }

    // Direct Live HTTPS URL Generator
    function getActiveHttpsUrl() {
      if (window.location.protocol === 'https:' || window.location.protocol === 'http:') {
        return window.location.href;
      }
      return 'https://ais-pre-kf5fw4xzzvs5bovczwbkbh-328741373935.europe-west3.run.app';
    }

    // Setup Event Listeners
    document.getElementById('search-input').addEventListener('input', (e) => {
      currentSearchTerm = e.target.value;
      document.getElementById('clear-search-btn').classList.toggle('hidden', currentSearchTerm === '');
      renderDashboard();
    });

    document.getElementById('clear-search-btn').addEventListener('click', () => {
      document.getElementById('search-input').value = '';
      currentSearchTerm = '';
      document.getElementById('clear-search-btn').classList.add('hidden');
      renderDashboard();
    });

    window.addEventListener('keydown', (e) => {
      if (e.key === '/' && document.activeElement !== document.getElementById('search-input')) {
        e.preventDefault();
        document.getElementById('search-input').focus();
      }
    });

    document.getElementById('sound-toggle-btn').addEventListener('click', () => {
      soundEnabled = !soundEnabled;
      const icon = document.getElementById('sound-icon');
      if (soundEnabled) {
        icon.setAttribute('data-lucide', 'volume-2');
        icon.className = 'w-4 h-4 text-emerald-400';
        showToast('Dźwięk UI włączony', 'info');
      } else {
        icon.setAttribute('data-lucide', 'volume-x');
        icon.className = 'w-4 h-4 text-slate-500';
        showToast('Dźwięk UI wyciszony', 'info');
      }
      if (window.lucide) window.lucide.createIcons();
    });

    document.getElementById('auth-form').addEventListener('submit', (e) => {
      e.preventDefault();
      const op = document.getElementById('op-username').value.trim() || 'Admin';
      currentOperator = op;
      localStorage.setItem('kapi_wms_operator', op);
      
      const projId = document.getElementById('project-id').value.trim();
      const keyVal = document.getElementById('api-key').value.trim();

      AudioEngine.playSuccess();
      initAppWithFirestore(projId, keyVal);
    });

    document.getElementById('toggle-db-config-btn').addEventListener('click', () => {
      document.getElementById('db-config-panel').classList.toggle('hidden');
      AudioEngine.playSuccess();
    });

    document.getElementById('disconnect-btn').addEventListener('click', () => {
      AudioEngine.playSuccess();
      if (unsubPackages) unsubPackages();
      if (unsubAudit) unsubAudit();
      DOM.mainDashboard.classList.add('hidden');
      DOM.loginScreen.classList.remove('hidden');
    });

    // Add / Edit Modal
    document.getElementById('open-add-modal-btn').addEventListener('click', () => {
      AudioEngine.playSuccess();
      document.getElementById('modal-awb').value = '';
      document.getElementById('edit-modal').classList.remove('hidden');
    });

    document.getElementById('close-edit-modal-btn').addEventListener('click', () => document.getElementById('edit-modal').classList.add('hidden'));
    document.getElementById('cancel-edit-btn').addEventListener('click', () => document.getElementById('edit-modal').classList.add('hidden'));

    document.getElementById('edit-package-form').addEventListener('submit', async (e) => {
      e.preventDefault();
      if (!db) return;

      const awb = document.getElementById('modal-awb').value.trim();
      const dest = document.getElementById('modal-dest').value;
      const status = document.getElementById('modal-status').value;
      const colli = document.getElementById('modal-colli').value;
      const weight = document.getElementById('modal-weight').value;
      const carrier = document.getElementById('modal-carrier').value;

      try {
        await addDoc(collection(db, 'packages'), {
          awb: awb,
          dest: dest,
          status: status,
          colli: colli,
          weight: weight,
          carrier: carrier,
          operator: currentOperator,
          createdAt: serverTimestamp()
        });
        AudioEngine.playSuccess();
        logAuditAction('PACKAGE_ADD', awb, `Dodano nową paczkę na sektor ${dest}`);
        showToast(`Zarejestrowano AWB ${awb}`, 'success');
        document.getElementById('edit-modal').classList.add('hidden');
      } catch (e) {
        showToast('Błąd dodawania do bazy', 'error');
      }
    });

    // Delete Modal
    document.getElementById('confirm-delete-btn').addEventListener('click', async () => {
      if (!db || !pendingDeleteTarget) return;
      try {
        await deleteDoc(doc(db, 'packages', pendingDeleteTarget));
        AudioEngine.playAlert();
        logAuditAction('PACKAGE_DELETE', pendingDeleteTarget, 'Usunięto pozycję z bazy');
        showToast('Usunięto pozycję z bazy WMS', 'info');
        document.getElementById('delete-modal').classList.add('hidden');
      } catch (e) {
        showToast('Błąd usuwania przesyłki', 'error');
      }
    });

    document.getElementById('cancel-delete-btn').addEventListener('click', () => document.getElementById('delete-modal').classList.add('hidden'));

    // Print Modal
    document.getElementById('close-print-modal-btn').addEventListener('click', () => document.getElementById('print-modal').classList.add('hidden'));
    document.getElementById('standard-print-btn').addEventListener('click', () => {
      document.body.classList.remove('printing-protocol');
      document.body.classList.add('printing-label');
      window.print();
    });

    // Staging Bulk Import
    document.getElementById('open-staging-btn').addEventListener('click', () => {
      AudioEngine.playSuccess();
      document.getElementById('staging-input').value = '';
      document.getElementById('staging-modal').classList.remove('hidden');
    });

    document.getElementById('close-staging-modal-btn').addEventListener('click', () => document.getElementById('staging-modal').classList.add('hidden'));
    document.getElementById('close-staging-modal-btn-2').addEventListener('click', () => document.getElementById('staging-modal').classList.add('hidden'));

    document.getElementById('staging-import-btn').addEventListener('click', async () => {
      if (!db) return;
      const text = document.getElementById('staging-input').value;
      const dest = document.getElementById('staging-dest').value;
      const status = document.getElementById('staging-status').value;

      const lines = text.split(/[
,s]+/).map(l => l.trim()).filter(l => l.length > 3);
      if (lines.length === 0) {
        showToast('Wpisz przynajmniej jeden poprawny numer AWB', 'error');
        return;
      }

      try {
        const batch = writeBatch(db);
        lines.forEach(awb => {
          const newRef = doc(collection(db, 'packages'));
          batch.set(newRef, {
            awb: awb,
            dest: dest,
            status: status,
            colli: "1",
            weight: "3.5",
            carrier: "DHL",
            operator: currentOperator,
            createdAt: serverTimestamp()
          });
        });
        await batch.commit();
        AudioEngine.playSuccess();
        logAuditAction('SMART_IMPORT', `${lines.length} szt.`, `Import masowy na sektor ${dest}`);
        showToast(`Zaimportowano pomyślnie ${lines.length} przesyłek!`, 'success');
        document.getElementById('staging-modal').classList.add('hidden');
      } catch (e) {
        showToast('Błąd importu zbiorczego', 'error');
      }
    });

    // Handover Protocol
    document.getElementById('open-protocol-btn').addEventListener('click', () => {
      AudioEngine.playSuccess();
      openProtocolPreview();
      document.getElementById('protocol-modal').classList.remove('hidden');
    });

    document.getElementById('close-protocol-modal-btn').addEventListener('click', () => document.getElementById('protocol-modal').classList.add('hidden'));
    document.getElementById('proto-scope-select').addEventListener('change', openProtocolPreview);
    document.getElementById('proto-carrier').addEventListener('input', openProtocolPreview);
    document.getElementById('proto-driver').addEventListener('input', openProtocolPreview);

    document.getElementById('proto-print-btn').addEventListener('click', () => {
      document.body.classList.remove('printing-label');
      document.body.classList.add('printing-protocol');
      window.print();
    });

    // Live HTTPS Web Panel Button Handlers
    document.getElementById('open-cms-btn').addEventListener('click', () => {
      AudioEngine.playSuccess();
      const liveUrl = getActiveHttpsUrl();
      const urlText = document.getElementById('cms-live-url-text');
      if (urlText) urlText.innerText = liveUrl;
      document.getElementById('cms-modal').classList.remove('hidden');
    });

    document.getElementById('close-cms-modal-btn').addEventListener('click', () => {
      document.getElementById('cms-modal').classList.add('hidden');
    });

    document.getElementById('launch-cms-direct-btn').addEventListener('click', () => {
      AudioEngine.playSuccess();
      window.open(getActiveHttpsUrl(), '_blank', 'noopener,noreferrer');
      showToast('Otwarto panel produkcyjny HTTPS w nowej karcie', 'info');
    });

    document.getElementById('direct-open-shortcut-btn').addEventListener('click', () => {
      AudioEngine.playSuccess();
      window.open(getActiveHttpsUrl(), '_blank', 'noopener,noreferrer');
    });

    document.getElementById('copy-live-url-btn').addEventListener('click', () => {
      AudioEngine.playSuccess();
      const liveUrl = getActiveHttpsUrl();
      navigator.clipboard.writeText(liveUrl).then(() => {
        showToast('Skopiowano bezpośredni link HTTPS do schowka!', 'success');
      }).catch(() => {
        showToast('Adres URL: ' + liveUrl, 'info');
      });
    });

    document.getElementById('toggle-cms-iframe-btn').addEventListener('click', () => {
      const container = document.getElementById('cms-iframe-container');
      const iframe = document.getElementById('cms-iframe');
      if (container.classList.contains('hidden')) {
        iframe.src = getActiveHttpsUrl();
        container.classList.remove('hidden');
      } else {
        container.classList.add('hidden');
        iframe.src = '';
      }
    });

    // Checkbox selection
    document.getElementById('select-all-checkbox').addEventListener('change', (e) => {
      const checked = e.target.checked;
      const filtered = getFilteredPackages();
      filtered.forEach(p => {
        if (checked) selectedAwbIds.add(p.id);
        else selectedAwbIds.delete(p.id);
      });
      renderDashboard();
    });

    document.addEventListener('change', (e) => {
      if (e.target.classList.contains('row-checkbox')) {
        const id = e.target.getAttribute('data-id');
        if (e.target.checked) selectedAwbIds.add(id);
        else selectedAwbIds.delete(id);
      }
    });

    // Export CSV
    document.getElementById('export-csv-btn').addEventListener('click', () => {
      const filtered = getFilteredPackages();
      if (filtered.length === 0) return;
      const headers = ["AWB", "Przewoznik", "Sektor", "Colli", "Waga", "Status", "Operator", "Data"];
      const rows = filtered.map(p => [p.awb || p.id, p.carrier || '', p.dest || '', p.colli || 1, p.weight || '', p.status || '', p.operator || '', p.createdAt || '']);
      const csv = "﻿" + [headers.join(";"), ...rows.map(r => r.join(";"))].join("
");
      const blob = new Blob([csv], { type: "text/csv;charset=utf-8;" });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `KapiKluska_WMS_Eksport_${new Date().toISOString().split('T')[0]}.csv`;
      a.click();
      URL.revokeObjectURL(url);
      showToast('Wyeksportowano bazę do pliku CSV', 'success');
    });

    // Auto-login if credentials pre-saved
    setTimeout(() => {
      if (DOM.configForm) {
        initAppWithFirestore("kapi-kluska", "AIzaSyAiZQ2xQTImkZEpkZSvNeBkrCsIf3KfhVQ");
      }
    }, 400);
  