const fs = require('fs');
let c = fs.readFileSync('app/build_glass_wms.js', 'utf8');

// 1. Add Chart.js to <head>
if (!c.includes('chart.js')) {
    c = c.replace(
        '<!-- JsBarcode -->',
        '<!-- Chart.js -->\n  <script src="https://cdn.jsdelivr.net/npm/chart.js"></script>\n  <!-- JsBarcode -->'
    );
}

// 2. Add Heatmap/Chart Canvas right after Sector Breakdown
const sectorHeader = '<i data-lucide="pie-chart" class="w-4 h-4 text-cyan-400"></i> Dystrybucja Sektorowa (Wolumen)';
if (c.includes(sectorHeader) && !c.includes('wms-velocity-chart')) {
    c = c.replace(
        sectorHeader,
        sectorHeader + '</span><span class="text-[10px] bg-indigo-500/20 text-indigo-300 px-2 py-0.5 rounded border border-indigo-500/30">Wykres Aktywności Na Żywo</span>'
    );
    
    // We can inject a canvas below the bars. Let's find the closing div of Sector Distribution
    // Actually, let's just add it to the third column (System Analytics) which is currently right next to Sector Distribution.
    const sysAnalytics = '<div class="glass-card rounded-xl p-4 flex flex-col justify-between relative overflow-hidden">';
    if (c.includes(sysAnalytics)) {
        c = c.replace(
            sysAnalytics,
            sysAnalytics + '\n<div class="absolute inset-0 z-0 opacity-40"><canvas id="wms-velocity-chart"></canvas></div>\n'
        );
    }
}

// 3. Add bulk action toolbar HTML above the table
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
const tableContainer = '<!-- MAIN TABLE CONTAINER (Glass Card with High Density Data) -->\n        <div class="glass-card rounded-xl border border-white/10 shadow-2xl flex flex-col">';
if (c.includes(tableContainer) && !c.includes('id="bulk-actions-toolbar"')) {
    c = c.replace(tableContainer, tableContainer + '\n' + toolbarHTML);
}

// 4. Inject checkboxes into the table header
const thAkcje = '<th class="p-3 text-right">Akcje</th>';
if (c.includes(thAkcje) && !c.includes('id="bulk-select-all"')) {
    c = c.replace(
        '<th class="p-3">AWB / QR</th>',
        '<th class="p-3 w-8"><input type="checkbox" id="bulk-select-all" class="rounded bg-black/50 border-white/20 text-cyan-500 focus:ring-cyan-500/50 cursor-pointer"></th>\n                  <th class="p-3">AWB / QR</th>'
    );
}

// 5. Inject checkboxes into table rows
const trCreate = "const tr = document.createElement('tr');";
if (c.includes(trCreate) && !c.includes('bulk-check')) {
    const tdInjected = `
        const checkTd = document.createElement('td');
        checkTd.className = "p-3";
        checkTd.innerHTML = \`<input type="checkbox" class="bulk-check rounded bg-black/50 border-white/20 text-cyan-500 focus:ring-cyan-500/50 cursor-pointer" data-id="\${p.id}">\`;
        tr.appendChild(checkTd);
    `;
    c = c.replace(
        "let statusBadge = '';",
        tdInjected + "\n        let statusBadge = '';"
    );
}

fs.writeFileSync('app/build_glass_wms.js', c, 'utf8');
console.log('Patched JS!');
