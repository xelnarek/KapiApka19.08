const fs = require('fs');

let html = fs.readFileSync('app/src/main/assets/admin_panel.html', 'utf8');

// Ensure Bulk Toolbar is in the HTML
if (!html.includes('id="bulk-actions-toolbar"')) {
  const tableContainer = '<div class="overflow-x-auto">';
  const bulkToolbarHtml = `<!-- BULK ACTIONS TOOLBAR -->
        <div id="bulk-actions-toolbar" class="hidden mb-3 p-3 rounded-xl bg-gradient-to-r from-blue-950/80 via-slate-900/90 to-cyan-950/80 border border-cyan-500/40 shadow-xl flex flex-wrap items-center justify-between gap-3 animate-pulse-subtle">
          <div class="flex items-center gap-2.5">
            <span class="p-1.5 rounded-lg bg-cyan-500/20 text-cyan-300 font-mono text-xs font-bold" id="bulk-selected-count">0 zaznaczono</span>
            <span class="text-xs text-slate-300 hidden sm:inline">Wybierz akcję masową dla zaznaczonych:</span>
          </div>
          <div class="flex items-center gap-2 flex-wrap">
            <button id="bulk-status-stay-btn" class="px-3 py-1.5 rounded-lg bg-emerald-500/20 hover:bg-emerald-500/30 text-emerald-300 border border-emerald-500/30 text-xs font-bold transition flex items-center gap-1.5">
              <i data-lucide="check" class="w-3.5 h-3.5"></i>
              <span>Ustaw: ZOSTAJE</span>
            </button>
            <button id="bulk-status-pending-btn" class="px-3 py-1.5 rounded-lg bg-amber-500/20 hover:bg-amber-500/30 text-amber-300 border border-amber-500/30 text-xs font-bold transition flex items-center gap-1.5">
              <i data-lucide="clock" class="w-3.5 h-3.5"></i>
              <span>Ustaw: OCZEKIWANIE</span>
            </button>
            <button id="bulk-status-dispatched-btn" class="px-3 py-1.5 rounded-lg bg-blue-500/20 hover:bg-blue-500/30 text-blue-300 border border-blue-500/30 text-xs font-bold transition flex items-center gap-1.5">
              <i data-lucide="arrow-up-right" class="w-3.5 h-3.5"></i>
              <span>Ustaw: WYDANE</span>
            </button>
            <button id="bulk-clear-selection-btn" class="px-2.5 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-400 text-xs font-semibold transition">
              Odznacz
            </button>
          </div>
        </div>
        ` + tableContainer;
  html = html.replace(tableContainer, bulkToolbarHtml);
}

// Write the universal hybrid script
const scriptStartIdx = html.indexOf('<script type="module">');
const scriptEndIdx = html.lastIndexOf('</script>') + 9;

const newScript = `<script type="module">
    import { initializeApp, getApps, getApp } from "https://www.gstatic.com/firebasejs/9.22.1/firebase-app.js";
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
    let isAppBridge = false;

    // Velocity Chart instance
    let velocityChartInstance = null;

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
        try {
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
        } catch(e){}
      },
      playAlert() {
        if (!soundEnabled) return;
        this.init();
        if (!this.ctx) return;
        try {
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
        } catch(e){}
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
      auditLogsList: document.getElementById('audit-logs-list'),
      bulkToolbar: document.getElementById('bulk-actions-toolbar'),
      bulkCount: document.getElementById('bulk-selected-count')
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

      toast.className = \`glass-panel rounded-xl p-3 shadow-2xl border \${borderClr} text-xs font-semibold text-white flex items-center gap-2.5 pointer-events-auto transition-all duration-300 transform translate-y-2 opacity-0\`;
      toast.innerHTML = \`<i data-lucide="\${icon}" class="w-4 h-4 text-cyan-400"></i><span>\${msg}</span>\`;
      
      container.appendChild(toast);
      if (window.lucide) window.lucide.createIcons();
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
        showToast(\`Filtrowanie sektora: \${sector}\`, 'info');
      }
      renderDashboard();
    };

    // Helper: Format Date
    function formatDate(ts, fallbackStr) {
      if (fallbackStr && typeof fallbackStr === 'string' && fallbackStr.trim() !== '') return fallbackStr;
      if (!ts) return '--:--';
      let d = ts.toDate ? ts.toDate() : new Date(ts);
      if (isNaN(d.getTime())) return typeof ts === 'string' ? ts : '--:--';
      return d.toLocaleString('pl-PL', { hour: '2-digit', minute: '2-digit', day: '2-digit', month: '2-digit' });
    }

    // Chart.js Velocity Curve
    function updateVelocityChart() {
      const canvas = document.getElementById('velocity-chart-canvas');
      if (!canvas || typeof Chart === 'undefined') return;

      const hourlyBuckets = { '08:00': 0, '10:00': 0, '12:00': 0, '14:00': 0, '16:00': 0, '18:00': 0, '20:00': 0 };
      rawPackages.forEach(p => {
        const timeStr = p.dateIn || p.createdAt || p.historyTime || '';
        const hour = parseInt(timeStr.split(':')[0] || timeStr.split(' ')[1]?.split(':')[0] || '12', 10);
        if (hour < 9) hourlyBuckets['08:00']++;
        else if (hour < 11) hourlyBuckets['10:00']++;
        else if (hour < 13) hourlyBuckets['12:00']++;
        else if (hour < 15) hourlyBuckets['14:00']++;
        else if (hour < 17) hourlyBuckets['16:00']++;
        else if (hour < 19) hourlyBuckets['18:00']++;
        else hourlyBuckets['20:00']++;
      });

      const labels = Object.keys(hourlyBuckets);
      const dataValues = Object.values(hourlyBuckets);

      if (velocityChartInstance) {
        velocityChartInstance.data.labels = labels;
        velocityChartInstance.data.datasets[0].data = dataValues;
        velocityChartInstance.update('none');
        return;
      }

      const ctx = canvas.getContext('2d');
      const gradient = ctx.createLinearGradient(0, 0, 0, 180);
      gradient.addColorStop(0, 'rgba(6, 182, 212, 0.45)');
      gradient.addColorStop(1, 'rgba(6, 182, 212, 0.0)');

      velocityChartInstance = new Chart(ctx, {
        type: 'line',
        data: {
          labels: labels,
          datasets: [{
            label: 'Skany na godzinę',
            data: dataValues,
            borderColor: '#06b6d4',
            borderWidth: 2.5,
            pointBackgroundColor: '#38bdf8',
            pointRadius: 3,
            backgroundColor: gradient,
            fill: true,
            tension: 0.4
          }]
        },
        options: {
          responsive: true,
          maintainAspectRatio: false,
          plugins: { legend: { display: false } },
          scales: {
            x: { grid: { color: 'rgba(255, 255, 255, 0.05)' }, ticks: { color: '#94a3b8', font: { size: 9 } } },
            y: { grid: { color: 'rgba(255, 255, 255, 0.05)' }, ticks: { color: '#94a3b8', font: { size: 9 }, stepSize: 2 }, beginAtZero: true }
          }
        }
      });
    }

    // Android App Bridge Receiver
    window.onNativeDataUpdate = function() {
      if (window.AndroidBridge) {
        try {
          const pkgsJson = window.AndroidBridge.getPackagesJson();
          rawPackages = JSON.parse(pkgsJson) || [];
          const logsJson = window.AndroidBridge.getAuditLogsJson();
          auditLogs = JSON.parse(logsJson) || [];
          currentOperator = window.AndroidBridge.getOperatorName() || currentOperator;
          
          DOM.currentOperatorBadge.innerText = currentOperator;
          renderDashboard();
          renderLeaderboard();
          renderAuditTrail();
          updateVelocityChart();
        } catch(e) {
          console.warn('Native update error', e);
        }
      }
    };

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
          const carrierMatch = (p.carrier || p.source || '').toLowerCase().includes(term);
          return awbMatch || destMatch || statusMatch || carrierMatch;
        }
        return true;
      });
    }

    // Render Dashboard
    function renderDashboard() {
      const filtered = getFilteredPackages();

      const total = rawPackages.length;
      const stayCount = rawPackages.filter(p => p.status === 'ZOSTAJE').length;
      const pendingCount = rawPackages.filter(p => p.status === 'OCZEKIWANIE').length;
      const dispatchedCount = rawPackages.filter(p => p.status === 'WYDANE').length;

      if (DOM.statTotal) DOM.statTotal.innerText = total;
      if (DOM.statStay) DOM.statStay.innerText = stayCount;
      if (DOM.statPending) DOM.statPending.innerText = pendingCount;
      if (DOM.statDispatched) DOM.statDispatched.innerText = dispatchedCount;

      if (DOM.chipAll) DOM.chipAll.innerText = total;
      if (DOM.chipStay) DOM.chipStay.innerText = stayCount;
      if (DOM.chipPending) DOM.chipPending.innerText = pendingCount;
      if (DOM.chipDispatched) DOM.chipDispatched.innerText = dispatchedCount;

      if (DOM.filteredCount) DOM.filteredCount.innerText = filtered.length;
      if (DOM.totalCount) DOM.totalCount.innerText = total;

      // Colli & Weight Sums
      let sumColli = 0;
      let sumWeight = 0;
      filtered.forEach(p => {
        sumColli += (p.colli ? parseInt(p.colli) : 1);
        if (p.weight) sumWeight += parseFloat(p.weight) || 0;
      });
      if (DOM.sumColliVal) DOM.sumColliVal.innerText = sumColli;
      if (DOM.sumWeightVal) DOM.sumWeightVal.innerText = sumWeight.toFixed(1) + ' kg';

      // Completion Progress
      const processed = stayCount + dispatchedCount;
      const pct = total > 0 ? Math.round((processed / total) * 100) : 100;
      if (DOM.progressBarFill) DOM.progressBarFill.style.width = pct + '%';
      if (DOM.progressPercent) DOM.progressPercent.innerText = pct + '%';

      // Sector Breakdown
      const sPaton = rawPackages.filter(p => p.dest === 'PATON').length;
      const sB25 = rawPackages.filter(p => p.dest === 'B25').length;
      const sB10 = rawPackages.filter(p => p.dest === 'B10').length;
      const sWc = rawPackages.filter(p => p.dest === 'WC').length;

      if (DOM.countSecPaton) DOM.countSecPaton.innerText = sPaton;
      if (DOM.countSecB25) DOM.countSecB25.innerText = sB25;
      if (DOM.countSecB10) DOM.countSecB10.innerText = sB10;
      if (DOM.countSecWc) DOM.countSecWc.innerText = sWc;

      const maxSec = Math.max(1, sPaton, sB25, sB10, sWc);
      if (DOM.barSecPaton) DOM.barSecPaton.style.width = \`\${(sPaton / maxSec) * 100}%\`;
      if (DOM.barSecB25) DOM.barSecB25.style.width = \`\${(sB25 / maxSec) * 100}%\`;
      if (DOM.barSecB10) DOM.barSecB10.style.width = \`\${(sB10 / maxSec) * 100}%\`;
      if (DOM.barSecWc) DOM.barSecWc.style.width = \`\${(sWc / maxSec) * 100}%\`;

      // Render Table
      if (!DOM.tableBody) return;
      DOM.tableBody.innerHTML = '';

      if (filtered.length === 0) {
        DOM.tableBody.innerHTML = \`
          <tr>
            <td colspan="8" class="text-center py-12 text-slate-500 text-xs">
              <i data-lucide="inbox" class="w-8 h-8 mx-auto mb-2 opacity-30 text-cyan-400"></i>
              Brak przesyłek pasujących do wybranego filtra.
            </td>
          </tr>\`;
        if (window.lucide) window.lucide.createIcons();
        updateBulkToolbar();
        return;
      }

      filtered.forEach(p => {
        const tr = document.createElement('tr');
        tr.className = "border-b border-white/5 hover:bg-white/[0.03] transition group text-xs";
        
        let statusBadge = '';
        if (p.status === 'ZOSTAJE') {
          statusBadge = '<span class="px-2.5 py-1 rounded-full bg-emerald-500/10 text-emerald-400 border border-emerald-500/30 text-[10px] font-bold">ZOSTAJE</span>';
        } else if (p.status === 'OCZEKIWANIE') {
          statusBadge = '<span class="px-2.5 py-1 rounded-full bg-amber-500/10 text-amber-400 border border-amber-500/30 text-[10px] font-bold">OCZEKIWANIE</span>';
        } else {
          statusBadge = '<span class="px-2.5 py-1 rounded-full bg-blue-500/10 text-blue-400 border border-blue-500/30 text-[10px] font-bold">WYDANE</span>';
        }

        let sectorBadge = '';
        if (p.dest === 'PATON') sectorBadge = '<span class="px-2 py-0.5 rounded bg-emerald-950 text-emerald-300 font-bold border border-emerald-500/40">PATON</span>';
        else if (p.dest === 'B25') sectorBadge = '<span class="px-2 py-0.5 rounded bg-cyan-950 text-cyan-300 font-bold border border-cyan-500/40">B25</span>';
        else if (p.dest === 'B10') sectorBadge = '<span class="px-2 py-0.5 rounded bg-amber-950 text-amber-300 font-bold border border-amber-500/40">B10</span>';
        else if (p.dest === 'WC') sectorBadge = '<span class="px-2 py-0.5 rounded bg-rose-950 text-rose-300 font-bold border border-rose-500/40">WC</span>';
        else sectorBadge = '<span class="px-2 py-0.5 rounded bg-slate-800 text-slate-400">BRAK</span>';

        const isChecked = selectedAwbIds.has(p.id);

        tr.innerHTML = \`
          <td class="p-3 text-center">
            <input type="checkbox" data-id="\${p.id}" class="awb-select-checkbox rounded bg-slate-800 border-white/20 text-cyan-500 focus:ring-0 cursor-pointer" \${isChecked ? 'checked' : ''}>
          </td>
          <td class="p-3 font-mono font-bold text-white tracking-wide flex items-center gap-2">
            <span>\${p.awb || p.id}</span>
          </td>
          <td class="p-3">\${statusBadge}</td>
          <td class="p-3">\${sectorBadge}</td>
          <td class="p-3 font-mono text-slate-300 text-center">\${p.colli || 1}</td>
          <td class="p-3 font-mono text-slate-400 text-center">\${p.weight ? p.weight + ' kg' : '--'}</td>
          <td class="p-3 text-slate-400 font-mono text-[11px]">\${formatDate(p.createdAt || p.dateIn || p.historyTime, p.dateIn)}</td>
          <td class="p-3 text-right space-x-1 whitespace-nowrap">
            <button class="action-edit-btn p-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-cyan-300 border border-white/10 transition" data-id="\${p.id}" title="Edytuj przesyłkę">
              <i data-lucide="edit-3" class="w-3.5 h-3.5"></i>
            </button>
            <button class="action-print-btn p-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-300 border border-white/10 transition" data-id="\${p.id}" title="Drukuj etykietę AWB">
              <i data-lucide="printer" class="w-3.5 h-3.5"></i>
            </button>
            <button class="action-delete-btn p-1.5 rounded-lg bg-rose-950/40 hover:bg-rose-900/60 text-rose-400 border border-rose-500/20 transition" data-id="\${p.id}" title="Usuń z bazy">
              <i data-lucide="trash-2" class="w-3.5 h-3.5"></i>
            </button>
          </td>
        \`;

        DOM.tableBody.appendChild(tr);
      });

      if (window.lucide) window.lucide.createIcons();
      updateBulkToolbar();
      attachTableEvents();
    }

    function updateBulkToolbar() {
      if (!DOM.bulkToolbar || !DOM.bulkCount) return;
      const count = selectedAwbIds.size;
      DOM.bulkCount.innerText = \`\${count} zaznaczono\`;
      if (count > 0) {
        DOM.bulkToolbar.classList.remove('hidden');
      } else {
        DOM.bulkToolbar.classList.add('hidden');
      }
    }

    function attachTableEvents() {
      // Checkbox events
      document.querySelectorAll('.awb-select-checkbox').forEach(cb => {
        cb.addEventListener('change', (e) => {
          const id = e.target.getAttribute('data-id');
          if (e.target.checked) selectedAwbIds.add(id);
          else selectedAwbIds.delete(id);
          updateBulkToolbar();
        });
      });

      // Edit package event
      document.querySelectorAll('.action-edit-btn').forEach(btn => {
        btn.addEventListener('click', (e) => {
          const id = btn.getAttribute('data-id');
          const p = rawPackages.find(x => x.id === id);
          if (!p) return;
          openEditModal(p);
        });
      });

      // Print label event
      document.querySelectorAll('.action-print-btn').forEach(btn => {
        btn.addEventListener('click', (e) => {
          const id = btn.getAttribute('data-id');
          const p = rawPackages.find(x => x.id === id);
          if (!p) return;
          openPrintModal(p);
        });
      });

      // Delete package event
      document.querySelectorAll('.action-delete-btn').forEach(btn => {
        btn.addEventListener('click', (e) => {
          const id = btn.getAttribute('data-id');
          pendingDeleteTarget = id;
          document.getElementById('delete-modal').classList.remove('hidden');
        });
      });
    }

    function openEditModal(pkg) {
      document.getElementById('edit-awb-input').value = pkg.awb || pkg.id;
      document.getElementById('edit-colli-input').value = pkg.colli || 1;
      document.getElementById('edit-weight-input').value = pkg.weight || '';
      document.getElementById('edit-dest-select').value = pkg.dest || 'BRAK';
      document.getElementById('edit-status-select').value = pkg.status || 'ZOSTAJE';
      document.getElementById('edit-modal').setAttribute('data-target-id', pkg.id);
      document.getElementById('edit-modal').classList.remove('hidden');
      AudioEngine.playSuccess();
    }

    function openPrintModal(pkg) {
      currentPrintPackage = pkg;
      document.getElementById('label-print-awb').innerText = pkg.awb || pkg.id;
      document.getElementById('label-print-dest').innerText = pkg.dest || 'BRAK';
      document.getElementById('label-print-colli').innerText = (pkg.colli || 1) + ' szt.';
      document.getElementById('label-print-weight').innerText = pkg.weight ? pkg.weight + ' kg' : '--';
      document.getElementById('label-print-date').innerText = formatDate(pkg.createdAt || pkg.dateIn, pkg.dateIn);
      
      // Barcode generation
      if (typeof JsBarcode !== 'undefined') {
        try {
          JsBarcode("#barcode-canvas", pkg.awb || pkg.id, {
            format: "CODE128",
            width: 2,
            height: 50,
            displayValue: false,
            background: "transparent",
            lineColor: "#ffffff"
          });
        } catch(e) {
          console.warn('Barcode gen error', e);
        }
      }
      document.getElementById('print-modal').classList.remove('hidden');
      AudioEngine.playSuccess();
    }

    function renderLeaderboard() {
      if (!DOM.kpiOperatorsList) return;
      const opCounts = {};
      rawPackages.forEach(p => {
        const op = p.operator || p.source || 'Skaner 1';
        opCounts[op] = (opCounts[op] || 0) + 1;
      });

      DOM.kpiOperatorsList.innerHTML = '';
      Object.entries(opCounts).forEach(([name, count]) => {
        const div = document.createElement('div');
        div.className = "flex items-center justify-between p-2 rounded-lg bg-slate-900/60 border border-white/5 text-xs";
        div.innerHTML = \`
          <div class="flex items-center gap-2">
            <div class="w-6 h-6 rounded-full bg-cyan-500/20 text-cyan-400 flex items-center justify-center font-bold text-[10px]">\${name.substring(0, 2).toUpperCase()}</div>
            <span class="text-slate-200 font-semibold">\${name}</span>
          </div>
          <span class="font-mono text-cyan-300 font-bold">\${count} skanów</span>
        \`;
        DOM.kpiOperatorsList.appendChild(div);
      });
    }

    function renderAuditTrail() {
      if (!DOM.auditLogsList) return;
      DOM.auditLogsList.innerHTML = '';
      if (auditLogs.length === 0) {
        DOM.auditLogsList.innerHTML = '<div class="text-center text-slate-500 py-6 text-xs">Brak ostatnich wpisów audytowych.</div>';
        return;
      }
      auditLogs.forEach(log => {
        const div = document.createElement('div');
        div.className = "p-2.5 rounded-lg bg-slate-900/60 border border-white/5 text-xs space-y-1";
        div.innerHTML = \`
          <div class="flex items-center justify-between">
            <span class="font-bold text-cyan-400 font-mono">\${log.action || log.type || 'AKCJA'}</span>
            <span class="text-[10px] text-slate-500 font-mono">\${formatDate(log.timestamp, log.timestamp)}</span>
          </div>
          <p class="text-slate-300 text-[11px]">\${log.details || log.message || ''}</p>
          <div class="text-[10px] text-slate-500">Operator: \${log.operator || log.user || 'Admin'}</div>
        \`;
        DOM.auditLogsList.appendChild(div);
      });
    }

    // Universal Data Updater
    window.performUpdatePackage = async function(id, status, dest) {
      if (window.AndroidBridge) {
        window.AndroidBridge.updatePackageStatus(id, status, dest);
        showToast('Zaktualizowano status w aplikacji', 'success');
        return;
      }
      if (db) {
        try {
          const docRef = doc(db, 'packages', id);
          await updateDoc(docRef, { status: status, dest: dest });
          showToast('Zaktualizowano w chmurze Firestore', 'success');
        } catch(e) {
          console.error(e);
          showToast('Błąd zapisu do chmury', 'error');
        }
      }
    };

    window.performBulkUpdate = async function(status, dest) {
      if (selectedAwbIds.size === 0) return;
      const ids = Array.from(selectedAwbIds);

      if (window.AndroidBridge) {
        window.AndroidBridge.bulkUpdatePackages(JSON.stringify(ids), status, dest);
        selectedAwbIds.clear();
        updateBulkToolbar();
        showToast(\`Masowo zaktualizowano \${ids.length} przesyłek\`, 'success');
        return;
      }

      if (db) {
        try {
          const batch = writeBatch(db);
          ids.forEach(id => {
            const ref = doc(db, 'packages', id);
            batch.update(ref, { status: status, dest: dest });
          });
          await batch.commit();
          selectedAwbIds.clear();
          updateBulkToolbar();
          showToast(\`Masowo zaktualizowano \${ids.length} przesyłek w Firestore\`, 'success');
        } catch(e) {
          console.error(e);
          showToast('Błąd masowej aktualizacji Firestore', 'error');
        }
      }
    };

    window.performDeletePackage = async function(id) {
      if (window.AndroidBridge) {
        window.AndroidBridge.deletePackage(id);
        showToast('Usunięto przesyłkę z bazy', 'success');
        return;
      }
      if (db) {
        try {
          await deleteDoc(doc(db, 'packages', id));
          showToast('Usunięto przesyłkę z Firestore', 'success');
        } catch(e) {
          console.error(e);
          showToast('Błąd usuwania z Firestore', 'error');
        }
      }
    };

    // Bulk Buttons Click Handlers
    document.getElementById('bulk-status-stay-btn')?.addEventListener('click', () => {
      performBulkUpdate('ZOSTAJE', currentFilterSector === 'ALL' ? 'BRAK' : currentFilterSector);
    });
    document.getElementById('bulk-status-pending-btn')?.addEventListener('click', () => {
      performBulkUpdate('OCZEKIWANIE', currentFilterSector === 'ALL' ? 'BRAK' : currentFilterSector);
    });
    document.getElementById('bulk-status-dispatched-btn')?.addEventListener('click', () => {
      performBulkUpdate('WYDANE', currentFilterSector === 'ALL' ? 'BRAK' : currentFilterSector);
    });
    document.getElementById('bulk-clear-selection-btn')?.addEventListener('click', () => {
      selectedAwbIds.clear();
      renderDashboard();
    });

    // Select All Checkbox
    document.getElementById('select-all-checkbox')?.addEventListener('change', (e) => {
      const filtered = getFilteredPackages();
      if (e.target.checked) {
        filtered.forEach(p => selectedAwbIds.add(p.id));
      } else {
        selectedAwbIds.clear();
      }
      renderDashboard();
    });

    // Search Input
    document.getElementById('search-input')?.addEventListener('input', (e) => {
      currentSearchTerm = e.target.value;
      renderDashboard();
    });

    // Edit Save Modal
    document.getElementById('save-edit-btn')?.addEventListener('click', () => {
      const modal = document.getElementById('edit-modal');
      const targetId = modal.getAttribute('data-target-id');
      const newStatus = document.getElementById('edit-status-select').value;
      const newDest = document.getElementById('edit-dest-select').value;
      performUpdatePackage(targetId, newStatus, newDest);
      modal.classList.add('hidden');
    });
    document.getElementById('close-edit-modal-btn')?.addEventListener('click', () => {
      document.getElementById('edit-modal').classList.add('hidden');
    });

    // Delete Confirm Modal
    document.getElementById('confirm-delete-btn')?.addEventListener('click', () => {
      if (pendingDeleteTarget) {
        performDeletePackage(pendingDeleteTarget);
        pendingDeleteTarget = null;
      }
      document.getElementById('delete-modal').classList.add('hidden');
    });
    document.getElementById('cancel-delete-btn')?.addEventListener('click', () => {
      pendingDeleteTarget = null;
      document.getElementById('delete-modal').classList.add('hidden');
    });

    // Print Modal Close & Action
    document.getElementById('close-print-modal-btn')?.addEventListener('click', () => {
      document.getElementById('print-modal').classList.add('hidden');
    });
    document.getElementById('trigger-print-btn')?.addEventListener('click', () => {
      window.print();
    });

    // Sound Toggle
    DOM.soundToggleBtn?.addEventListener('click', () => {
      soundEnabled = !soundEnabled;
      DOM.soundIcon.className = soundEnabled ? "w-4 h-4 text-cyan-400" : "w-4 h-4 text-slate-500";
      showToast(soundEnabled ? 'Dźwięki włączone' : 'Dźwięki wyciszone', 'info');
    });

    // CSV Export
    document.getElementById('export-csv-btn')?.addEventListener('click', () => {
      const filtered = getFilteredPackages();
      const headers = ["AWB", "Przewoznik", "Sektor", "Colli", "Waga", "Status", "Operator", "Data"];
      const rows = filtered.map(p => [p.awb || p.id, p.carrier || p.source || '', p.dest || '', p.colli || 1, p.weight || '', p.status || '', p.operator || '', p.dateIn || p.createdAt || '']);
      const csv = "\\uFEFF" + [headers.join(";"), ...rows.map(r => r.join(";"))].join("\\r\\n");
      const blob = new Blob([csv], { type: "text/csv;charset=utf-8;" });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = \`KapiKluska_WMS_Eksport_\${new Date().toISOString().split('T')[0]}.csv\`;
      a.click();
      URL.revokeObjectURL(url);
      showToast('Wyeksportowano bazę do pliku CSV', 'success');
    });

    // Main Init
    function initAppWithFirestore(projId, keyVal) {
      // 1. First priority: Check if running inside Android App WebView
      if (window.AndroidBridge) {
        isAppBridge = true;
        try {
          const pkgsJson = window.AndroidBridge.getPackagesJson();
          rawPackages = JSON.parse(pkgsJson) || [];
          const logsJson = window.AndroidBridge.getAuditLogsJson();
          auditLogs = JSON.parse(logsJson) || [];
          currentOperator = window.AndroidBridge.getOperatorName() || 'Admin';
        } catch(e) {
          console.warn('Bridge init parsing error', e);
        }

        DOM.netStatusDot.className = "w-2 h-2 rounded-full bg-emerald-400 live-pulse shadow-[0_0_8px_#10b981]";
        DOM.netStatusText.innerText = "App Bridge Live";
        DOM.netStatusText.className = "text-emerald-400 font-semibold uppercase tracking-wider";
        DOM.loginScreen.classList.add('hidden');
        DOM.mainDashboard.classList.remove('hidden');
        DOM.currentOperatorBadge.innerText = currentOperator;
        renderDashboard();
        renderLeaderboard();
        renderAuditTrail();
        updateVelocityChart();
        showToast(\`Połączono z aplikacją Android (Bridge Live)\`, 'success');
        return;
      }

      // 2. Second priority: Standard Web Browser Firebase Firestore SDK v9
      try {
        const firebaseConfig = {
          apiKey: keyVal || "AIzaSyAiZQ2xQTImkZEpkZSvNeBkrCsIf3KfhVQ",
          projectId: projId || "kapi-kluska"
        };
        const app = getApps().length > 0 ? getApp() : initializeApp(firebaseConfig);
        db = getFirestore(app);

        DOM.netStatusDot.className = "w-2 h-2 rounded-full bg-emerald-400 live-pulse shadow-[0_0_8px_#10b981]";
        DOM.netStatusText.innerText = "Firestore Live";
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
          updateVelocityChart();
        }, (err) => {
          console.error('Firestore snapshot error', err);
          DOM.netStatusDot.className = "w-2 h-2 rounded-full bg-amber-400";
          DOM.netStatusText.innerText = "Tryb Offline";
          DOM.netStatusText.className = "text-amber-400 font-semibold uppercase tracking-wider";
          showToast('Uruchomiono w trybie pamięci lokalnej (Brak połączenia Firestore)', 'info');
        });

        // Subscribe Audit Trail
        const qAudit = query(collection(db, 'audit_logs'), orderBy('timestamp', 'desc'), limit(50));
        unsubAudit = onSnapshot(qAudit, (snap) => {
          auditLogs = [];
          snap.forEach(docSnap => {
            auditLogs.push({ id: docSnap.id, ...docSnap.data() });
          });
          renderAuditTrail();
        }, (err) => {
          console.warn('Audit logs query notice', err);
        });

        showToast(\`Zalogowano jako operator \${currentOperator}\`, 'success');
      } catch (e) {
        console.error('Firestore init error', e);
        DOM.loginScreen.classList.add('hidden');
        DOM.mainDashboard.classList.remove('hidden');
        DOM.netStatusDot.className = "w-2 h-2 rounded-full bg-amber-400";
        DOM.netStatusText.innerText = "Tryb Lokalny";
        renderDashboard();
        showToast('Uruchomiono w trybie lokalnym offline', 'info');
      }
    }

    // Auto-login or Bridge detection on startup
    setTimeout(() => {
      initAppWithFirestore("kapi-kluska", "AIzaSyAiZQ2xQTImkZEpkZSvNeBkrCsIf3KfhVQ");
    }, 150);
  </script>`;

html = html.substring(0, scriptStartIdx) + newScript + html.substring(scriptEndIdx);

fs.writeFileSync('app/src/main/assets/admin_panel.html', html, 'utf8');
fs.writeFileSync('app/KapiKluska_Web_Admin_Standalone.html', html, 'utf8');
console.log('Successfully updated assets and standalone HTML!');
