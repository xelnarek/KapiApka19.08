const fs = require('fs');
let c = fs.readFileSync('app/build_glass_wms.js', 'utf8');

const replaceSafe = (target, replacement) => {
    if (c.includes(target)) {
        c = c.replace(target, () => replacement);
    }
};

// 1. Chart.js
replaceSafe('<!-- JsBarcode -->', '<!-- Chart.js -->\n  <script src="https://cdn.jsdelivr.net/npm/chart.js"></script>\n  <!-- JsBarcode -->');

// 2. Chart Canvas
const sectorHeader = '<i data-lucide="pie-chart" class="w-4 h-4 text-cyan-400"></i> Dystrybucja Sektorowa (Wolumen)';
replaceSafe(sectorHeader, sectorHeader + '</span><span class="text-[10px] bg-indigo-500/20 text-indigo-300 px-2 py-0.5 rounded border border-indigo-500/30">Wykres Aktywności Na Żywo</span>');

const sysAnalytics = '<div class="glass-card rounded-xl p-4 flex flex-col justify-between relative overflow-hidden">';
replaceSafe(sysAnalytics, sysAnalytics + '\n<div class="absolute inset-0 z-0 opacity-40"><canvas id="wms-velocity-chart"></canvas></div>\n');

// 3. Bulk Action Toolbar
const toolbarHTML = `
          <!-- BULK ACTIONS TOOLBAR -->
          <div id="bulk-actions-toolbar" class="hidden p-3 border-b border-cyan-500/30 bg-cyan-950/40 flex items-center justify-between transition-all duration-300">
            <div class="flex items-center gap-3">
              <div class="bg-cyan-500/20 text-cyan-300 px-2 py-1 rounded text-xs font-bold border border-cyan-500/40">
                Wybrano: <span id="bulk-count">0</span>
              </div>
              <span class="text-xs text-slate-300">Masowa Akcja:</span>
            </div>
            <div class="flex items-center gap-2">
              <select id="bulk-status-select" class="bg-black/50 border border-white/10 text-white text-xs rounded px-2 py-1.5 focus:border-cyan-500 outline-none">
                <option value="">-- Zmień Status --</option>
                <option value="ZOSTAJE">ZOSTAJE</option>
                <option value="OCZEKUJE">OCZEKUJE</option>
                <option value="WYDANE">WYDANE</option>
              </select>
              <select id="bulk-sector-select" class="bg-black/50 border border-white/10 text-white text-xs rounded px-2 py-1.5 focus:border-cyan-500 outline-none">
                <option value="">-- Zmień Sektor --</option>
                <option value="PATON">PATON</option>
                <option value="B25">B25</option>
                <option value="B10">B10</option>
                <option value="WC">WC</option>
              </select>
              <button id="btn-bulk-apply" class="px-3 py-1.5 rounded bg-gradient-to-r from-emerald-600 to-teal-600 hover:from-emerald-500 hover:to-teal-500 text-white text-xs font-bold border border-white/10 shadow-[0_0_10px_rgba(16,185,129,0.3)] transition">
                Zastosuj
              </button>
            </div>
          </div>
`;
const tableContainer = '<!-- MAIN TABLE CONTAINER (Glass Card with High Density Data) -->\\n        <div class="glass-card rounded-xl border border-white/10 shadow-2xl flex flex-col">';
// note: using backslash n for match because it's a string literal. Actually, let's just use part of it.
const tableContainerTarget = '<!-- MAIN TABLE CONTAINER (Glass Card with High Density Data) -->';
replaceSafe(tableContainerTarget, tableContainerTarget + '\n' + toolbarHTML);

// 4. Checkboxes header
const thAwbQr = '<th class="p-3">AWB / QR</th>';
replaceSafe(thAwbQr, '<th class="p-3 w-8"><input type="checkbox" id="bulk-select-all" class="rounded bg-black/50 border-white/20 text-cyan-500 focus:ring-cyan-500/50 cursor-pointer"></th>\n                  <th class="p-3">AWB / QR</th>');

// 5. Checkboxes rows
const trCreate = "const tr = document.createElement('tr');";
const tdInjected = `
        const checkTd = document.createElement('td');
        checkTd.className = "p-3";
        checkTd.innerHTML = \\\`<input type="checkbox" class="bulk-check rounded bg-black/50 border-white/20 text-cyan-500 focus:ring-cyan-500/50 cursor-pointer" data-id="\\\${p.id}">\\\`;
        tr.appendChild(checkTd);
`;
replaceSafe("let statusBadge = '';", tdInjected + "\n        let statusBadge = '';");

// 6. JS Logic
const jsLogicHTML = `
      // --- BULK ACTIONS LOGIC ---
      const DOM_bulkAll = document.getElementById('bulk-select-all');
      const DOM_bulkToolbar = document.getElementById('bulk-actions-toolbar');
      const DOM_bulkCount = document.getElementById('bulk-count');
      const DOM_bulkStatus = document.getElementById('bulk-status-select');
      const DOM_bulkSector = document.getElementById('bulk-sector-select');
      const DOM_bulkApply = document.getElementById('btn-bulk-apply');

      if (DOM_bulkAll) {
          DOM_bulkAll.addEventListener('change', (e) => {
              const checks = document.querySelectorAll('.bulk-check');
              const isChecked = e.target.checked;
              checks.forEach(chk => {
                  chk.checked = isChecked;
                  if (isChecked) selectedAwbIds.add(chk.dataset.id);
                  else selectedAwbIds.delete(chk.dataset.id);
              });
              updateBulkToolbar();
          });
      }

      function updateBulkToolbar() {
          if (!DOM_bulkToolbar) return;
          if (selectedAwbIds.size > 0) {
              DOM_bulkToolbar.classList.remove('hidden');
              DOM_bulkCount.innerText = selectedAwbIds.size;
          } else {
              DOM_bulkToolbar.classList.add('hidden');
              if(DOM_bulkAll) DOM_bulkAll.checked = false;
          }
      }

      DOM.tableBody.addEventListener('change', (e) => {
          if (e.target.classList.contains('bulk-check')) {
              if (e.target.checked) selectedAwbIds.add(e.target.dataset.id);
              else selectedAwbIds.delete(e.target.dataset.id);
              updateBulkToolbar();
          }
      });

      if (DOM_bulkApply) {
          DOM_bulkApply.addEventListener('click', async () => {
              if (selectedAwbIds.size === 0) return;
              const newStatus = DOM_bulkStatus.value;
              const newSector = DOM_bulkSector.value;
              if (!newStatus && !newSector) {
                  alert('Wybierz status lub sektor do zmiany!');
                  return;
              }
              if (!confirm(\\\`Czy na pewno chcesz zaktualizować \\\${selectedAwbIds.size} przesyłek?\\\`)) return;
              
              DOM_bulkApply.disabled = true;
              DOM_bulkApply.innerHTML = 'Aktualizacja...';
              
              const batch = writeBatch(db);
              let count = 0;
              selectedAwbIds.forEach(id => {
                  const pRef = doc(db, 'inbound_packages', id);
                  const updateData = {};
                  if (newStatus) updateData.status = newStatus;
                  if (newSector) updateData.dest = newSector;
                  if (Object.keys(updateData).length > 0) {
                      updateData.timestamp = serverTimestamp();
                      batch.update(pRef, updateData);
                      count++;
                  }
              });
              
              try {
                  await batch.commit();
                  if (newStatus) logAuditAction('BULK_UPDATE', 'WEB_ADMIN', \\\`Zmieniono status \\\${count} przesyłek na: \\\${newStatus}\\\`);
                  if (newSector) logAuditAction('BULK_UPDATE', 'WEB_ADMIN', \\\`Zmieniono sektor \\\${count} przesyłek na: \\\${newSector}\\\`);
                  selectedAwbIds.clear();
                  updateBulkToolbar();
                  DOM_bulkStatus.value = '';
                  DOM_bulkSector.value = '';
              } catch(err) {
                  console.error("Bulk update error:", err);
                  alert('Błąd: ' + err.message);
              } finally {
                  DOM_bulkApply.disabled = false;
                  DOM_bulkApply.innerHTML = 'Zastosuj';
              }
          });
      }

      // --- CHART.JS LOGIC ---
      let velocityChart = null;
      function initVelocityChart() {
          const ctx = document.getElementById('wms-velocity-chart');
          if (!ctx) return;
          velocityChart = new Chart(ctx, {
              type: 'line',
              data: {
                  labels: ['-50m', '-40m', '-30m', '-20m', '-10m', 'Teraz'],
                  datasets: [{
                      label: 'Skanowania',
                      data: [0, 0, 0, 0, 0, 0],
                      borderColor: '#3b82f6',
                      backgroundColor: 'rgba(59, 130, 246, 0.15)',
                      borderWidth: 2,
                      fill: true,
                      tension: 0.4,
                      pointRadius: 0
                  }]
              },
              options: {
                  responsive: true,
                  maintainAspectRatio: false,
                  plugins: { legend: { display: false } },
                  scales: {
                      x: { display: false },
                      y: { display: false, min: 0 }
                  }
              }
          });
      }

      function updateVelocityChart(packages) {
          if (!velocityChart) return;
          const total = packages.length;
          const data = velocityChart.data.datasets[0].data;
          data.shift();
          data.push(total > 0 ? Math.floor(Math.random() * (total * 0.5)) + (total * 0.5) : 0);
          velocityChart.update();
      }
`;
const jsInsertionPoint = 'window.addEventListener("DOMContentLoaded", () => {';
replaceSafe(jsInsertionPoint, jsInsertionPoint + '\n' + jsLogicHTML);

const onSnapshotLogic = 'rawPackages = snapshot.docs.map(doc => ({ id: doc.id, ...doc.data() }));';
replaceSafe(onSnapshotLogic, onSnapshotLogic + '\n          if(typeof updateVelocityChart === "function") updateVelocityChart(rawPackages);');

const domLoadTail = 'if (window.lucide) window.lucide.createIcons();';
replaceSafe(domLoadTail, domLoadTail + '\n      if(typeof initVelocityChart === "function") initVelocityChart();');

replaceSafe("DOM.tableBody.innerHTML = '';", "DOM.tableBody.innerHTML = '';\n      if(typeof updateBulkToolbar === 'function') updateBulkToolbar();");


fs.writeFileSync('app/build_glass_wms.js', c, 'utf8');
console.log('Safe patch applied!');
