const fs = require('fs');

const htmlContent = `<!DOCTYPE html>
<html lang="pl" class="dark">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0">
  <title>KapiKluska Control Tower — Enterprise WMS</title>
  
  <!-- Fonts -->
  <link rel="preconnect" href="https://fonts.googleapis.com">
  <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
  <link href="https://fonts.googleapis.com/css2?family=JetBrains+Mono:ital,wght@0,400;0,500;0,600;0,700;0,800;1,400&family=Plus+Jakarta+Sans:wght@300;400;500;600;700;800&display=swap" rel="stylesheet">
  
  <!-- Tailwind CSS -->
  <script src="https://cdn.tailwindcss.com"></script>
  <!-- Lucide Icons -->
  <script src="https://unpkg.com/lucide@latest"></script>
  <!-- Chart.js -->
  <script src="https://cdn.jsdelivr.net/npm/chart.js"></script>
  <!-- JsBarcode -->
  <script src="https://cdn.jsdelivr.net/npm/jsbarcode@3.11.5/dist/JsBarcode.all.min.js"></script>
  
  <!-- Firebase Compat (100% Reliable in WebViews, local files, and browsers) -->
  <script src="https://www.gstatic.com/firebasejs/9.22.1/firebase-app-compat.js"></script>
  <script src="https://www.gstatic.com/firebasejs/9.22.1/firebase-firestore-compat.js"></script>

  <script>
    tailwind.config = {
      darkMode: 'class',
      theme: {
        extend: {
          fontFamily: {
            sans: ['"Plus Jakarta Sans"', 'system-ui', 'sans-serif'],
            mono: ['"JetBrains Mono"', 'monospace']
          },
          colors: {
            obsidian: {
              950: '#06090e',
              900: '#0a0f18',
              850: '#0f1623',
              800: '#151e2e',
              700: '#1f2b40'
            },
            wms: {
              brand: '#3b82f6',
              cyan: '#06b6d4',
              emerald: '#10b981',
              amber: '#f59e0b',
              purple: '#a855f7',
              rose: '#f43f5e'
            }
          }
        }
      }
    }
  </script>

  <style>
    /* Custom Scrollbar */
    ::-webkit-scrollbar { width: 6px; height: 6px; }
    ::-webkit-scrollbar-track { background: rgba(10, 15, 24, 0.6); }
    ::-webkit-scrollbar-thumb { background: rgba(100, 116, 139, 0.4); border-radius: 9999px; }
    ::-webkit-scrollbar-thumb:hover { background: rgba(148, 163, 184, 0.6); }

    /* Glassmorphic Utilities */
    .glass-panel {
      background: linear-gradient(135deg, rgba(15, 23, 42, 0.75) 0%, rgba(10, 15, 26, 0.85) 100%);
      backdrop-filter: blur(16px);
      -webkit-backdrop-filter: blur(16px);
      border: 1px solid rgba(255, 255, 255, 0.08);
      box-shadow: 0 8px 32px 0 rgba(0, 0, 0, 0.37);
    }
    .glass-card {
      background: linear-gradient(135deg, rgba(30, 41, 59, 0.55) 0%, rgba(15, 23, 42, 0.65) 100%);
      backdrop-filter: blur(12px);
      -webkit-backdrop-filter: blur(12px);
      border: 1px solid rgba(255, 255, 255, 0.07);
      box-shadow: 0 4px 20px -2px rgba(0, 0, 0, 0.4);
    }
    .glass-card-hover {
      transition: all 0.25s cubic-bezier(0.4, 0, 0.2, 1);
    }
    .glass-card-hover:hover {
      background: linear-gradient(135deg, rgba(30, 41, 59, 0.8) 0%, rgba(15, 23, 42, 0.85) 100%);
      border-color: rgba(96, 165, 250, 0.35);
      box-shadow: 0 10px 25px -3px rgba(37, 99, 235, 0.2), 0 4px 6px -4px rgba(0, 0, 0, 0.3);
      transform: translateY(-2px);
    }
    .glass-input {
      background: rgba(6, 10, 18, 0.7);
      backdrop-filter: blur(8px);
      border: 1px solid rgba(255, 255, 255, 0.12);
      color: #f8fafc;
      transition: all 0.2s ease;
    }
    .glass-input:focus {
      background: rgba(10, 15, 26, 0.9);
      border-color: #3b82f6;
      box-shadow: 0 0 0 2px rgba(59, 130, 246, 0.3);
      outline: none;
    }

    /* Pulse animation */
    @keyframes livePulse {
      0%, 100% { transform: scale(1); opacity: 1; }
      50% { transform: scale(1.3); opacity: 0.6; }
    }
    .live-pulse { animation: livePulse 2s cubic-bezier(0.4, 0, 0.6, 1) infinite; }

    /* Print styles */
    @media print {
      body.printing-label {
        width: 100mm !important;
        height: 150mm !important;
        margin: 0 !important;
        padding: 0 !important;
        background: #ffffff !important;
        color: #000000 !important;
      }
      body.printing-label @page { size: 100mm 150mm; margin: 0; }
      body.printing-label * { visibility: hidden !important; }
      body.printing-label #print-area, body.printing-label #print-area * { visibility: visible !important; }
      body.printing-label #print-area {
        position: fixed !important;
        left: 0 !important;
        top: 0 !important;
        width: 100mm !important;
        height: 150mm !important;
        padding: 5mm !important;
        border: none !important;
        display: flex !important;
        flex-direction: column !important;
        justify-content: space-between !important;
        z-index: 999999 !important;
      }
      body.printing-protocol {
        width: 100% !important;
        margin: 0 !important;
        padding: 0 !important;
        background: #ffffff !important;
        color: #000000 !important;
      }
      body.printing-protocol @page { size: A4 portrait; margin: 10mm; }
      body.printing-protocol * { visibility: hidden !important; }
      body.printing-protocol #protocol-print-area, body.printing-protocol #protocol-print-area * { visibility: visible !important; }
      body.printing-protocol #protocol-print-area {
        position: absolute !important;
        left: 0 !important;
        top: 0 !important;
        width: 100% !important;
        z-index: 999999 !important;
      }
    }
  </style>
</head>
<body class="bg-obsidian-950 text-slate-100 min-h-screen font-sans selection:bg-blue-600 selection:text-white relative overflow-x-hidden antialiased">

  <!-- Ambient Glows -->
  <div class="fixed top-0 left-1/4 w-96 h-96 bg-blue-600/10 rounded-full blur-[100px] pointer-events-none"></div>
  <div class="fixed bottom-0 right-1/4 w-96 h-96 bg-purple-600/10 rounded-full blur-[120px] pointer-events-none"></div>

  <!-- FLOATING TOAST NOTIFICATION CONTAINER -->
  <div id="toast-container" class="fixed bottom-5 right-5 z-[9999] flex flex-col gap-2 pointer-events-none"></div>

  <!-- APP CONTAINER -->
  <div id="app" class="relative z-10 flex flex-col min-h-screen">
    
    <!-- TOP NAVIGATION BAR -->
    <header class="sticky top-0 z-40 glass-panel border-b border-white/10 px-4 lg:px-6 py-3 flex items-center justify-between shadow-xl">
      <div class="flex items-center gap-3">
        <div class="w-10 h-10 rounded-xl bg-gradient-to-tr from-blue-600 via-indigo-500 to-purple-600 flex items-center justify-center shadow-[0_0_20px_rgba(59,130,246,0.4)] border border-white/20">
          <i data-lucide="scan-barcode" class="w-5 h-5 text-white"></i>
        </div>
        <div>
          <div class="flex items-center gap-2">
            <span class="font-extrabold text-base tracking-tight text-white">KapiKluska WMS</span>
            <span class="text-[10px] font-bold px-2 py-0.5 rounded-full bg-blue-500/20 text-blue-400 border border-blue-500/30 uppercase tracking-wider">Control Tower</span>
          </div>
          <p class="text-[11px] text-slate-400 font-medium">Dyspozytornia & Analityka Magazynowa</p>
        </div>
      </div>

      <!-- CENTER: Live Clock & Status Badge -->
      <div class="hidden md:flex items-center gap-4">
        <div id="live-clock" class="text-xs font-mono font-semibold px-3 py-1.5 rounded-lg bg-obsidian-900/80 border border-white/5 text-slate-300">
          --:--:--
        </div>
        <div id="connection-badge" class="flex items-center gap-2 px-3 py-1.5 rounded-lg bg-obsidian-900/80 border border-white/10 text-xs font-mono">
          <span id="net-status-dot" class="w-2 h-2 rounded-full bg-amber-400 live-pulse"></span>
          <span id="net-status-text" class="text-amber-400 font-bold uppercase tracking-wider text-[11px]">Łączenie...</span>
        </div>
      </div>

      <!-- RIGHT: Actions, Sound & Operator -->
      <div class="flex items-center gap-2 sm:gap-3">
        <button id="sound-toggle-btn" title="Przełącz dźwięki" class="p-2 rounded-lg bg-obsidian-850 hover:bg-slate-800 text-slate-300 border border-white/10 transition">
          <i id="sound-icon" data-lucide="volume-2" class="w-4 h-4 text-cyan-400"></i>
        </button>

        <button id="refresh-data-btn" title="Odśwież dane" class="p-2 rounded-lg bg-obsidian-850 hover:bg-slate-800 text-slate-300 border border-white/10 transition flex items-center gap-1.5 text-xs font-semibold">
          <i data-lucide="refresh-cw" class="w-4 h-4 text-blue-400"></i>
          <span class="hidden sm:inline">Odśwież</span>
        </button>

        <div class="flex items-center gap-2 pl-2 border-l border-white/10">
          <div class="w-8 h-8 rounded-full bg-gradient-to-tr from-blue-500 to-indigo-600 flex items-center justify-center text-xs font-bold text-white shadow-md">
            <span id="operator-avatar">OP</span>
          </div>
          <div class="hidden lg:block text-left">
            <div id="current-operator-name" class="text-xs font-bold text-white leading-tight">Admin</div>
            <div class="text-[10px] text-emerald-400 font-semibold">Zalogowany</div>
          </div>
        </div>
      </div>
    </header>

    <!-- NAVIGATION TABS -->
    <nav class="bg-obsidian-900/90 border-b border-white/5 px-4 lg:px-6 py-2 flex items-center gap-2 overflow-x-auto">
      <button data-tab="view-dashboard" class="tab-btn active px-4 py-2 rounded-xl text-xs font-bold transition flex items-center gap-2 bg-blue-600/20 text-blue-400 border border-blue-500/30">
        <i data-lucide="layout-grid" class="w-4 h-4"></i>
        <span>Pulpit Operacyjny</span>
      </button>
      <button data-tab="view-analytics" class="tab-btn px-4 py-2 rounded-xl text-xs font-bold transition flex items-center gap-2 text-slate-400 hover:text-slate-200 hover:bg-white/5">
        <i data-lucide="trending-up" class="w-4 h-4"></i>
        <span>Analityka & Wykresy</span>
      </button>
      <button data-tab="view-audit" class="tab-btn px-4 py-2 rounded-xl text-xs font-bold transition flex items-center gap-2 text-slate-400 hover:text-slate-200 hover:bg-white/5">
        <i data-lucide="shield-check" class="w-4 h-4"></i>
        <span>Dziennik Audytu (Audit Trail)</span>
      </button>
      <button data-tab="view-leaderboard" class="tab-btn px-4 py-2 rounded-xl text-xs font-bold transition flex items-center gap-2 text-slate-400 hover:text-slate-200 hover:bg-white/5">
        <i data-lucide="award" class="w-4 h-4"></i>
        <span>Ranking Operatorów</span>
      </button>
    </nav>

    <!-- FLOATING BULK ACTIONS TOOLBAR (Pojawia się gdy zaznaczono paczki) -->
    <div id="bulk-toolbar" class="hidden fixed bottom-6 left-1/2 -translate-x-1/2 z-50 glass-panel border border-blue-500/40 rounded-2xl px-5 py-3 shadow-[0_10px_35px_rgba(0,0,0,0.6)] flex items-center gap-4 transition-all">
      <div class="flex items-center gap-2 text-xs font-bold text-white">
        <span class="w-2.5 h-2.5 rounded-full bg-blue-400 animate-pulse"></span>
        <span>Zaznaczono: <strong id="bulk-count" class="text-cyan-400 text-sm font-mono">0</strong> paczek</span>
      </div>

      <div class="h-5 w-px bg-white/20"></div>

      <!-- Akcja 1: Zmiana statusu -->
      <div class="flex items-center gap-2">
        <select id="bulk-status-select" class="glass-input rounded-lg px-2.5 py-1.5 text-xs font-semibold">
          <option value="ZOSTAJE">Ustaw: ZOSTAJE</option>
          <option value="WYDANE">Ustaw: WYDANE</option>
          <option value="OCZEKIWANIE">Ustaw: OCZEKIWANIE</option>
          <option value="WSTRZYMANA">Ustaw: WSTRZYMANA</option>
          <option value="USZKODZONA">Ustaw: USZKODZONA</option>
        </select>
        <button id="bulk-apply-status-btn" class="px-3 py-1.5 rounded-lg bg-blue-600 hover:bg-blue-500 text-white text-xs font-bold transition flex items-center gap-1">
          <i data-lucide="check" class="w-3.5 h-3.5"></i>
          <span>Zastosuj</span>
        </button>
      </div>

      <!-- Akcja 2: Zmiana sektora -->
      <div class="flex items-center gap-2">
        <select id="bulk-dest-select" class="glass-input rounded-lg px-2.5 py-1.5 text-xs font-semibold">
          <option value="PATON">Do sektora: PATON</option>
          <option value="B25">Do sektora: B25</option>
          <option value="B10">Do sektora: B10</option>
          <option value="WC">Do sektora: WC</option>
          <option value="RAMPA">Do sektora: RAMPA</option>
          <option value="ZWROT">Do sektora: ZWROT</option>
        </select>
        <button id="bulk-apply-dest-btn" class="px-3 py-1.5 rounded-lg bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-bold transition flex items-center gap-1">
          <i data-lucide="corner-down-right" class="w-3.5 h-3.5"></i>
          <span>Przenieś</span>
        </button>
      </div>

      <!-- Akcja 3: Usuń zaznaczone -->
      <button id="bulk-delete-btn" class="px-3 py-1.5 rounded-lg bg-rose-600/80 hover:bg-rose-600 text-white text-xs font-bold transition flex items-center gap-1">
        <i data-lucide="trash-2" class="w-3.5 h-3.5"></i>
        <span>Usuń</span>
      </button>

      <!-- Anuluj -->
      <button id="bulk-clear-btn" class="p-1.5 rounded-lg hover:bg-white/10 text-slate-400 hover:text-white transition" title="Odznacz wszystko">
        <i data-lucide="x" class="w-4 h-4"></i>
      </button>
    </div>

    <!-- MAIN CONTENT AREA -->
    <main class="flex-1 p-4 lg:p-6 max-w-7xl w-full mx-auto space-y-6">
      
      <!-- TAB 1: PULPIT OPERACYJNY -->
      <div id="tab-view-dashboard" class="tab-content space-y-6">
        
        <!-- KPI METRICS GRID -->
        <div class="grid grid-cols-2 md:grid-cols-4 lg:grid-cols-6 gap-3 lg:gap-4">
          <!-- Total -->
          <div class="glass-card glass-card-hover rounded-2xl p-4 border border-blue-500/20">
            <div class="flex items-center justify-between text-slate-400 text-xs font-bold uppercase tracking-wider">
              <span>Wszystkie</span>
              <i data-lucide="layers" class="w-4 h-4 text-blue-400"></i>
            </div>
            <div id="stat-total" class="text-2xl lg:text-3xl font-black font-mono text-white mt-2">0</div>
            <div class="text-[11px] text-slate-400 mt-1">Łączny wolumen</div>
          </div>

          <!-- Zostaje (Magazyn) -->
          <div class="glass-card glass-card-hover rounded-2xl p-4 border border-emerald-500/20">
            <div class="flex items-center justify-between text-slate-400 text-xs font-bold uppercase tracking-wider">
              <span>Na Magazynie</span>
              <i data-lucide="warehouse" class="w-4 h-4 text-emerald-400"></i>
            </div>
            <div id="stat-stay" class="text-2xl lg:text-3xl font-black font-mono text-emerald-400 mt-2">0</div>
            <div class="text-[11px] text-slate-400 mt-1">Status: ZOSTAJE</div>
          </div>

          <!-- Oczekiwanie -->
          <div class="glass-card glass-card-hover rounded-2xl p-4 border border-amber-500/20">
            <div class="flex items-center justify-between text-slate-400 text-xs font-bold uppercase tracking-wider">
              <span>Oczekujące</span>
              <i data-lucide="clock" class="w-4 h-4 text-amber-400"></i>
            </div>
            <div id="stat-pending" class="text-2xl lg:text-3xl font-black font-mono text-amber-400 mt-2">0</div>
            <div class="text-[11px] text-slate-400 mt-1">Do przyjęcia / skanu</div>
          </div>

          <!-- Wydane -->
          <div class="glass-card glass-card-hover rounded-2xl p-4 border border-purple-500/20">
            <div class="flex items-center justify-between text-slate-400 text-xs font-bold uppercase tracking-wider">
              <span>Wydane</span>
              <i data-lucide="truck" class="w-4 h-4 text-purple-400"></i>
            </div>
            <div id="stat-dispatched" class="text-2xl lg:text-3xl font-black font-mono text-purple-400 mt-2">0</div>
            <div class="text-[11px] text-slate-400 mt-1">Wydane kurierom</div>
          </div>

          <!-- Suma Colli -->
          <div class="glass-card glass-card-hover rounded-2xl p-4 border border-cyan-500/20">
            <div class="flex items-center justify-between text-slate-400 text-xs font-bold uppercase tracking-wider">
              <span>Suma Colli</span>
              <i data-lucide="boxes" class="w-4 h-4 text-cyan-400"></i>
            </div>
            <div id="sum-colli-val" class="text-2xl lg:text-3xl font-black font-mono text-cyan-400 mt-2">0</div>
            <div class="text-[11px] text-slate-400 mt-1">Ilość opakowań</div>
          </div>

          <!-- Suma Wagi -->
          <div class="glass-card glass-card-hover rounded-2xl p-4 border border-slate-700/50">
            <div class="flex items-center justify-between text-slate-400 text-xs font-bold uppercase tracking-wider">
              <span>Masa Towaru</span>
              <i data-lucide="scale" class="w-4 h-4 text-slate-400"></i>
            </div>
            <div id="sum-weight-val" class="text-2xl lg:text-3xl font-black font-mono text-slate-200 mt-2">0 kg</div>
            <div class="text-[11px] text-slate-400 mt-1">Tonaż całkowity</div>
          </div>
        </div>

        <!-- SECTOR LIVE DISTRIBUTION BARS -->
        <div class="glass-panel rounded-2xl p-5 border border-white/10">
          <div class="flex items-center justify-between mb-4">
            <div class="flex items-center gap-2">
              <i data-lucide="map-pin" class="w-4 h-4 text-cyan-400"></i>
              <h2 class="text-sm font-bold text-white uppercase tracking-wider">Obłożenie Sektorów Magazynu</h2>
            </div>
            <div class="text-xs text-slate-400">
              Realizacja: <strong id="progress-percent" class="text-emerald-400 font-mono font-bold">0%</strong>
            </div>
          </div>

          <div class="grid grid-cols-2 sm:grid-cols-4 gap-3">
            <!-- PATON -->
            <div class="p-3 rounded-xl bg-obsidian-900/80 border border-blue-500/20">
              <div class="flex justify-between text-xs font-bold mb-1">
                <span class="text-blue-400">PATON</span>
                <span id="count-sec-paton" class="font-mono text-white">0</span>
              </div>
              <div class="w-full h-2 rounded-full bg-obsidian-950 overflow-hidden">
                <div id="bar-sec-paton" class="h-full bg-gradient-to-r from-blue-600 to-cyan-400 rounded-full transition-all duration-500" style="width: 0%"></div>
              </div>
            </div>

            <!-- B25 -->
            <div class="p-3 rounded-xl bg-obsidian-900/80 border border-indigo-500/20">
              <div class="flex justify-between text-xs font-bold mb-1">
                <span class="text-indigo-400">B25</span>
                <span id="count-sec-b25" class="font-mono text-white">0</span>
              </div>
              <div class="w-full h-2 rounded-full bg-obsidian-950 overflow-hidden">
                <div id="bar-sec-b25" class="h-full bg-gradient-to-r from-indigo-500 to-purple-500 rounded-full transition-all duration-500" style="width: 0%"></div>
              </div>
            </div>

            <!-- B10 -->
            <div class="p-3 rounded-xl bg-obsidian-900/80 border border-purple-500/20">
              <div class="flex justify-between text-xs font-bold mb-1">
                <span class="text-purple-400">B10</span>
                <span id="count-sec-b10" class="font-mono text-white">0</span>
              </div>
              <div class="w-full h-2 rounded-full bg-obsidian-950 overflow-hidden">
                <div id="bar-sec-b10" class="h-full bg-gradient-to-r from-purple-500 to-pink-500 rounded-full transition-all duration-500" style="width: 0%"></div>
              </div>
            </div>

            <!-- WC -->
            <div class="p-3 rounded-xl bg-obsidian-900/80 border border-emerald-500/20">
              <div class="flex justify-between text-xs font-bold mb-1">
                <span class="text-emerald-400">WC</span>
                <span id="count-sec-wc" class="font-mono text-white">0</span>
              </div>
              <div class="w-full h-2 rounded-full bg-obsidian-950 overflow-hidden">
                <div id="bar-sec-wc" class="h-full bg-gradient-to-r from-emerald-500 to-teal-400 rounded-full transition-all duration-500" style="width: 0%"></div>
              </div>
            </div>
          </div>
        </div>

        <!-- SEARCH, FILTERS & ACTION BAR -->
        <div class="flex flex-col lg:flex-row gap-3 items-stretch lg:items-center justify-between">
          
          <!-- Search input -->
          <div class="relative flex-1">
            <i data-lucide="search" class="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2"></i>
            <input type="text" id="search-input" placeholder="Wyszukaj po numerze AWB, sektorze, statusie lub przewoźniku..." class="glass-input w-full rounded-xl pl-10 pr-10 py-2.5 text-xs font-semibold">
            <button id="clear-search-btn" class="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-white">
              <i data-lucide="x" class="w-3.5 h-3.5"></i>
            </button>
          </div>

          <!-- Status Filters -->
          <div class="flex items-center gap-1.5 overflow-x-auto py-1">
            <button data-filter-status="ALL" class="filter-status-chip active px-3 py-1.5 rounded-lg text-xs font-bold bg-blue-600 text-white shadow-md">
              Wszystkie (<span id="chip-count-all">0</span>)
            </button>
            <button data-filter-status="ZOSTAJE" class="filter-status-chip px-3 py-1.5 rounded-lg text-xs font-bold bg-obsidian-850 hover:bg-slate-800 text-slate-300 border border-white/5">
              Zostaje (<span id="chip-count-stay">0</span>)
            </button>
            <button data-filter-status="OCZEKIWANIE" class="filter-status-chip px-3 py-1.5 rounded-lg text-xs font-bold bg-obsidian-850 hover:bg-slate-800 text-slate-300 border border-white/5">
              Oczekujące (<span id="chip-count-pending">0</span>)
            </button>
            <button data-filter-status="WYDANE" class="filter-status-chip px-3 py-1.5 rounded-lg text-xs font-bold bg-obsidian-850 hover:bg-slate-800 text-slate-300 border border-white/5">
              Wydane (<span id="chip-count-dispatched">0</span>)
            </button>
          </div>

          <!-- Quick Modals Buttons -->
          <div class="flex items-center gap-2">
            <button id="open-add-modal-btn" class="px-3.5 py-2.5 rounded-xl bg-blue-600 hover:bg-blue-500 text-white text-xs font-bold shadow-[0_0_15px_rgba(37,99,235,0.4)] transition flex items-center gap-1.5">
              <i data-lucide="plus-circle" class="w-4 h-4"></i>
              <span>Nowa Paczka</span>
            </button>
            <button id="open-staging-btn" class="px-3.5 py-2.5 rounded-xl bg-obsidian-850 hover:bg-slate-800 text-cyan-400 border border-cyan-500/30 text-xs font-bold transition flex items-center gap-1.5">
              <i data-lucide="file-up" class="w-4 h-4"></i>
              <span>Import Listy</span>
            </button>
            <button id="open-protocol-btn" class="px-3.5 py-2.5 rounded-xl bg-obsidian-850 hover:bg-slate-800 text-purple-400 border border-purple-500/30 text-xs font-bold transition flex items-center gap-1.5">
              <i data-lucide="printer" class="w-4 h-4"></i>
              <span>Protokół A4</span>
            </button>
            <button id="export-csv-btn" class="p-2.5 rounded-xl bg-obsidian-850 hover:bg-slate-800 text-emerald-400 border border-emerald-500/30 text-xs font-bold transition" title="Eksportuj do CSV">
              <i data-lucide="download" class="w-4 h-4"></i>
            </button>
          </div>
        </div>

        <!-- PACKAGES DATA TABLE -->
        <div class="glass-panel rounded-2xl overflow-hidden border border-white/10 shadow-2xl">
          <div class="px-4 py-3 bg-obsidian-900/60 border-b border-white/10 flex items-center justify-between">
            <div class="flex items-center gap-2">
              <i data-lucide="package" class="w-4 h-4 text-blue-400"></i>
              <span class="text-xs font-bold text-white uppercase tracking-wider">Rejestr Przesyłek Live</span>
            </div>
            <div class="text-[11px] text-slate-400 font-mono">
              Wyświetlono: <strong id="filtered-count" class="text-cyan-400">0</strong> z <strong id="total-count" class="text-slate-300">0</strong>
            </div>
          </div>

          <div class="overflow-x-auto">
            <table class="w-full text-left border-collapse">
              <thead>
                <tr class="border-b border-white/10 bg-obsidian-950/70 text-[11px] font-bold text-slate-400 uppercase tracking-wider">
                  <th class="p-3 w-10 text-center">
                    <input type="checkbox" id="select-all-checkbox" class="rounded bg-obsidian-800 border-white/20 text-blue-500 focus:ring-0">
                  </th>
                  <th class="p-3">Numer AWB</th>
                  <th class="p-3">Przewoźnik</th>
                  <th class="p-3">Sektor</th>
                  <th class="p-3">Colli</th>
                  <th class="p-3">Waga</th>
                  <th class="p-3">Status</th>
                  <th class="p-3">Operator</th>
                  <th class="p-3 text-right">Akcje</th>
                </tr>
              </thead>
              <tbody id="packages-table-body" class="divide-y divide-white/5 text-xs font-medium">
                <!-- Rows will be injected by JavaScript -->
              </tbody>
            </table>
          </div>
        </div>
      </div>

      <!-- TAB 2: ANALITYKA & WYKRESY -->
      <div id="tab-view-analytics" class="tab-content hidden space-y-6">
        <div class="glass-panel rounded-2xl p-6 border border-white/10">
          <div class="flex items-center justify-between mb-4">
            <div>
              <h2 class="text-base font-bold text-white flex items-center gap-2">
                <i data-lucide="trending-up" class="w-5 h-5 text-blue-400"></i>
                <span>Wykres Aktywności Magazynu (Chart.js)</span>
              </h2>
              <p class="text-xs text-slate-400 mt-0.5">Analiza wolumenu skanów i rozkładu godzinowego</p>
            </div>
            <div class="flex items-center gap-2">
              <span class="text-xs text-slate-400 font-mono">Dynamiczny silnik telemetryczny</span>
            </div>
          </div>
          <div class="w-full h-80 relative">
            <canvas id="activity-chart"></canvas>
          </div>
        </div>
      </div>

      <!-- TAB 3: DZIENNIK AUDYTU -->
      <div id="tab-view-audit" class="tab-content hidden space-y-6">
        <div class="glass-panel rounded-2xl p-6 border border-white/10">
          <div class="flex items-center justify-between mb-4">
            <div>
              <h2 class="text-base font-bold text-white flex items-center gap-2">
                <i data-lucide="shield-check" class="w-5 h-5 text-emerald-400"></i>
                <span>Niezmienny Dziennik Audytu (Audit Trail)</span>
              </h2>
              <p class="text-xs text-slate-400 mt-0.5">Każda zmiana statusu, skan i operacja administratora jest trwale rejestrowana</p>
            </div>
          </div>
          <div id="audit-logs-list" class="space-y-2 max-h-[600px] overflow-y-auto pr-2">
            <!-- Logs injected dynamically -->
          </div>
        </div>
      </div>

      <!-- TAB 4: RANKING OPERATORÓW -->
      <div id="tab-view-leaderboard" class="tab-content hidden space-y-6">
        <div class="glass-panel rounded-2xl p-6 border border-white/10">
          <h2 class="text-base font-bold text-white flex items-center gap-2 mb-4">
            <i data-lucide="award" class="w-5 h-5 text-amber-400"></i>
            <span>Ranking Wydajności Operatorów Magazynu</span>
          </h2>
          <div id="kpi-operators-list" class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
            <!-- Injected by JS -->
          </div>
        </div>
      </div>

    </main>
  </div>

  <!-- MODAL: ADD / EDIT PACKAGE -->
  <div id="package-modal" class="hidden fixed inset-0 z-50 bg-black/80 backdrop-blur-sm flex items-center justify-center p-4">
    <div class="glass-panel border border-white/20 rounded-2xl max-w-lg w-full p-6 shadow-2xl space-y-4">
      <div class="flex items-center justify-between border-b border-white/10 pb-3">
        <h3 id="modal-title" class="text-sm font-bold text-white flex items-center gap-2">
          <i data-lucide="edit-3" class="w-4 h-4 text-blue-400"></i>
          <span>Edycja Przesyłki</span>
        </h3>
        <button id="close-modal-btn" class="p-1 rounded-lg hover:bg-white/10 text-slate-400 hover:text-white">
          <i data-lucide="x" class="w-4 h-4"></i>
        </button>
      </div>

      <form id="package-form" class="space-y-3">
        <input type="hidden" id="form-pkg-id">
        
        <div>
          <label class="block text-[11px] font-bold text-slate-400 uppercase tracking-wider mb-1">Numer AWB</label>
          <input type="text" id="form-awb" required placeholder="np. JJD0000300000000000" class="glass-input w-full rounded-xl px-3 py-2 text-xs font-mono font-bold">
        </div>

        <div class="grid grid-cols-2 gap-3">
          <div>
            <label class="block text-[11px] font-bold text-slate-400 uppercase tracking-wider mb-1">Przewoźnik</label>
            <select id="form-carrier" class="glass-input w-full rounded-xl px-3 py-2 text-xs font-semibold">
              <option value="DHL">DHL Express</option>
              <option value="FEDEX">FedEx Express</option>
              <option value="DPD">DPD</option>
              <option value="UPS">UPS</option>
              <option value="INPOST">InPost</option>
              <option value="INNY">Inny</option>
            </select>
          </div>

          <div>
            <label class="block text-[11px] font-bold text-slate-400 uppercase tracking-wider mb-1">Sektor Magazynowy</label>
            <select id="form-dest" class="glass-input w-full rounded-xl px-3 py-2 text-xs font-semibold">
              <option value="PATON">PATON (Główny)</option>
              <option value="B25">B25 (Regał Wysoki)</option>
              <option value="B10">B10 (Strefa Szybka)</option>
              <option value="WC">WC (Strefa Zwrotów)</option>
              <option value="RAMPA">RAMPA</option>
              <option value="ZWROT">ZWROT</option>
            </select>
          </div>
        </div>

        <div class="grid grid-cols-3 gap-3">
          <div>
            <label class="block text-[11px] font-bold text-slate-400 uppercase tracking-wider mb-1">Ilość Colli</label>
            <input type="number" id="form-colli" min="1" value="1" class="glass-input w-full rounded-xl px-3 py-2 text-xs font-mono font-bold">
          </div>

          <div>
            <label class="block text-[11px] font-bold text-slate-400 uppercase tracking-wider mb-1">Waga (kg)</label>
            <input type="number" step="0.1" id="form-weight" placeholder="0.0" class="glass-input w-full rounded-xl px-3 py-2 text-xs font-mono">
          </div>

          <div>
            <label class="block text-[11px] font-bold text-slate-400 uppercase tracking-wider mb-1">Status</label>
            <select id="form-status" class="glass-input w-full rounded-xl px-3 py-2 text-xs font-semibold">
              <option value="ZOSTAJE">ZOSTAJE</option>
              <option value="OCZEKIWANIE">OCZEKIWANIE</option>
              <option value="WYDANE">WYDANE</option>
              <option value="WSTRZYMANA">WSTRZYMANA</option>
              <option value="USZKODZONA">USZKODZONA</option>
            </select>
          </div>
        </div>

        <div class="pt-3 border-t border-white/10 flex items-center justify-end gap-2">
          <button type="button" id="cancel-modal-btn" class="px-4 py-2 rounded-xl bg-obsidian-850 hover:bg-slate-800 text-slate-300 text-xs font-bold">
            Anuluj
          </button>
          <button type="submit" class="px-4 py-2 rounded-xl bg-blue-600 hover:bg-blue-500 text-white text-xs font-bold shadow-lg">
            Zapisz Przesyłkę
          </button>
        </div>
      </form>
    </div>
  </div>

  <!-- MODAL: STAGING IMPORT -->
  <div id="staging-modal" class="hidden fixed inset-0 z-50 bg-black/80 backdrop-blur-sm flex items-center justify-center p-4">
    <div class="glass-panel border border-white/20 rounded-2xl max-w-xl w-full p-6 shadow-2xl space-y-4">
      <div class="flex items-center justify-between border-b border-white/10 pb-3">
        <h3 class="text-sm font-bold text-white flex items-center gap-2">
          <i data-lucide="file-up" class="w-4 h-4 text-cyan-400"></i>
          <span>Import Masowy Awizacji (Wklej Numery AWB)</span>
        </h3>
        <button id="close-staging-btn" class="p-1 rounded-lg hover:bg-white/10 text-slate-400 hover:text-white">
          <i data-lucide="x" class="w-4 h-4"></i>
        </button>
      </div>

      <div>
        <label class="block text-[11px] font-bold text-slate-400 uppercase tracking-wider mb-1.5">Wklej listę AWB (jeden na linię lub oddzielone spacjami/przecinkami):</label>
        <textarea id="staging-textarea" rows="6" placeholder="JJD0000302910192801&#10;003590077382910291&#10;794910291029" class="glass-input w-full rounded-xl p-3 text-xs font-mono"></textarea>
      </div>

      <div class="grid grid-cols-2 gap-3">
        <div>
          <label class="block text-[11px] font-bold text-slate-400 uppercase tracking-wider mb-1">Domyślny Sektor</label>
          <select id="staging-dest" class="glass-input w-full rounded-xl px-3 py-2 text-xs font-semibold">
            <option value="PATON">PATON</option>
            <option value="B25">B25</option>
            <option value="B10">B10</option>
            <option value="WC">WC</option>
          </select>
        </div>
        <div>
          <label class="block text-[11px] font-bold text-slate-400 uppercase tracking-wider mb-1">Domyślny Przewoźnik</label>
          <select id="staging-carrier" class="glass-input w-full rounded-xl px-3 py-2 text-xs font-semibold">
            <option value="DHL">DHL</option>
            <option value="FEDEX">FedEx</option>
            <option value="DPD">DPD</option>
          </select>
        </div>
      </div>

      <div class="pt-3 border-t border-white/10 flex items-center justify-end gap-2">
        <button type="button" id="cancel-staging-btn" class="px-4 py-2 rounded-xl bg-obsidian-850 hover:bg-slate-800 text-slate-300 text-xs font-bold">
          Anuluj
        </button>
        <button id="submit-staging-btn" class="px-4 py-2 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-bold shadow-lg flex items-center gap-1.5">
          <i data-lucide="check-circle" class="w-4 h-4"></i>
          <span>Zaimportuj do Bazy</span>
        </button>
      </div>
    </div>
  </div>

  <!-- MODAL: PRINT PROTOCOL A4 -->
  <div id="protocol-modal" class="hidden fixed inset-0 z-50 bg-black/80 backdrop-blur-sm flex items-center justify-center p-4">
    <div class="glass-panel border border-white/20 rounded-2xl max-w-3xl w-full p-6 shadow-2xl space-y-4 max-h-[90vh] overflow-y-auto">
      <div class="flex items-center justify-between border-b border-white/10 pb-3">
        <h3 class="text-sm font-bold text-white flex items-center gap-2">
          <i data-lucide="printer" class="w-4 h-4 text-purple-400"></i>
          <span>Protokół Przekazania Przesyłek (Wydruk A4)</span>
        </h3>
        <button id="close-protocol-btn" class="p-1 rounded-lg hover:bg-white/10 text-slate-400 hover:text-white">
          <i data-lucide="x" class="w-4 h-4"></i>
        </button>
      </div>

      <div class="grid grid-cols-3 gap-3">
        <div>
          <label class="block text-[11px] font-bold text-slate-400 uppercase tracking-wider mb-1">Kurier / Przewoźnik</label>
          <input type="text" id="proto-carrier" value="DHL Express" class="glass-input w-full rounded-xl px-3 py-2 text-xs font-semibold">
        </div>
        <div>
          <label class="block text-[11px] font-bold text-slate-400 uppercase tracking-wider mb-1">Kierowca</label>
          <input type="text" id="proto-driver" placeholder="Imię i nazwisko" class="glass-input w-full rounded-xl px-3 py-2 text-xs font-semibold">
        </div>
        <div>
          <label class="block text-[11px] font-bold text-slate-400 uppercase tracking-wider mb-1">Nr Rejestracyjny</label>
          <input type="text" id="proto-plates" placeholder="np. WI 9821K" class="glass-input w-full rounded-xl px-3 py-2 text-xs font-semibold">
        </div>
      </div>

      <!-- Podgląd wydruku A4 -->
      <div id="protocol-print-area" class="bg-white text-slate-900 p-6 rounded-xl border border-slate-300 font-sans text-xs">
        <div class="flex justify-between items-start border-b-2 border-slate-900 pb-3 mb-4">
          <div>
            <h1 class="text-lg font-black tracking-tight text-slate-900">PROTOKÓŁ PRZEKAZANIA PRZESYŁEK</h1>
            <p class="text-[11px] text-slate-600 font-semibold">Magazyn Główny KapiKluska WMS • DTA Logistics</p>
          </div>
          <div class="text-right">
            <div id="proto-date" class="font-mono font-bold text-slate-800">Data: --</div>
            <div id="proto-doc-num" class="text-[10px] text-slate-500 font-mono">NR: KK-2026/08/--</div>
          </div>
        </div>

        <div class="grid grid-cols-2 gap-4 bg-slate-100 p-3 rounded-lg mb-4 text-[11px]">
          <div>
            <span class="text-slate-500 font-bold">Wydający (Magazyn):</span> <strong id="proto-issuer">Admin Piotr</strong><br>
            <span class="text-slate-500 font-bold">Przewoźnik:</span> <strong id="proto-view-carrier">DHL Express</strong>
          </div>
          <div>
            <span class="text-slate-500 font-bold">Kierowca / Odbierający:</span> <strong id="proto-view-driver">Brak</strong><br>
            <span class="text-slate-500 font-bold">Pojazd:</span> <strong id="proto-view-plates">Brak</strong>
          </div>
        </div>

        <table class="w-full text-left border border-slate-300 mb-6 text-[10px]">
          <thead class="bg-slate-200 border-b border-slate-300 font-bold">
            <tr>
              <th class="p-1.5 border-r border-slate-300">Lp.</th>
              <th class="p-1.5 border-r border-slate-300">Numer AWB</th>
              <th class="p-1.5 border-r border-slate-300">Sektor</th>
              <th class="p-1.5 border-r border-slate-300">Colli</th>
              <th class="p-1.5">Waga (kg)</th>
            </tr>
          </thead>
          <tbody id="proto-table-body" class="divide-y divide-slate-300">
            <!-- Injected by JS -->
          </tbody>
        </table>

        <div class="grid grid-cols-2 gap-8 pt-8 border-t border-slate-400 text-center">
          <div>
            <div class="h-10 border-b border-dashed border-slate-400"></div>
            <p class="text-[10px] text-slate-500 font-semibold mt-1">Podpis osoby wydającej (Magazynier)</p>
          </div>
          <div>
            <div class="h-10 border-b border-dashed border-slate-400"></div>
            <p class="text-[10px] text-slate-500 font-semibold mt-1">Podpis kierowcy (Potwierdzenie odbioru)</p>
          </div>
        </div>
      </div>

      <div class="pt-3 border-t border-white/10 flex items-center justify-end gap-2">
        <button type="button" id="cancel-protocol-btn" class="px-4 py-2 rounded-xl bg-obsidian-850 hover:bg-slate-800 text-slate-300 text-xs font-bold">
          Zamknij
        </button>
        <button id="do-print-protocol-btn" class="px-5 py-2 rounded-xl bg-purple-600 hover:bg-purple-500 text-white text-xs font-bold shadow-lg flex items-center gap-1.5">
          <i data-lucide="printer" class="w-4 h-4"></i>
          <span>Wydrukuj Protokół A4</span>
        </button>
      </div>
    </div>
  </div>

  <!-- MODAL: PRINT BARCODE LABEL -->
  <div id="label-modal" class="hidden fixed inset-0 z-50 bg-black/80 backdrop-blur-sm flex items-center justify-center p-4">
    <div class="glass-panel border border-white/20 rounded-2xl max-w-md w-full p-6 shadow-2xl space-y-4 text-center">
      <div class="flex items-center justify-between border-b border-white/10 pb-3">
        <h3 class="text-sm font-bold text-white flex items-center gap-2">
          <i data-lucide="barcode" class="w-4 h-4 text-cyan-400"></i>
          <span>Etykieta Termiczna 100x150mm</span>
        </h3>
        <button id="close-label-btn" class="p-1 rounded-lg hover:bg-white/10 text-slate-400 hover:text-white">
          <i data-lucide="x" class="w-4 h-4"></i>
        </button>
      </div>

      <div id="print-area" class="bg-white text-black p-4 rounded-xl shadow-md flex flex-col items-center">
        <h4 class="text-xs font-black uppercase tracking-wider text-slate-800">KapiKluska WMS Logistics</h4>
        <div id="label-dest" class="text-3xl font-black font-mono my-2 text-slate-900 border-2 border-black px-4 py-1 rounded">PATON</div>
        <svg id="label-barcode" class="w-full max-w-[280px] my-2"></svg>
        <div id="label-awb" class="font-mono text-sm font-bold text-slate-900 tracking-wider">JJD00000000000</div>
        <div class="flex justify-between w-full text-[10px] font-bold text-slate-700 mt-3 pt-2 border-t border-slate-300">
          <span>Colli: <strong id="label-colli">1/1</strong></span>
          <span>Waga: <strong id="label-weight">-- kg</strong></span>
          <span>Data: <strong id="label-date">2026-08-22</strong></span>
        </div>
      </div>

      <div class="pt-3 border-t border-white/10 flex items-center justify-end gap-2">
        <button type="button" id="cancel-label-btn" class="px-4 py-2 rounded-xl bg-obsidian-850 hover:bg-slate-800 text-slate-300 text-xs font-bold">
          Zamknij
        </button>
        <button id="do-print-label-btn" class="px-5 py-2 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-bold shadow-lg flex items-center gap-1.5">
          <i data-lucide="printer" class="w-4 h-4"></i>
          <span>Drukuj Etykietę</span>
        </button>
      </div>
    </div>
  </div>

  <!-- JAVASCRIPT ENGINE -->
  <script>
    // State
    let rawPackages = [];
    let auditLogs = [];
    let selectedAwbIds = new Set();
    let soundEnabled = true;
    let currentFilterStatus = 'ALL';
    let currentFilterSector = 'ALL';
    let currentSearchTerm = '';
    let currentOperator = 'Admin';
    let connectionType = 'CONNECTING'; // 'NATIVE', 'FIREBASE', 'LOCAL'
    let activityChart = null;

    // Web Audio Synthesizer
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
        for (let i = 0; i < 2; i++) {
          const t = now + (i * 0.12);
          const osc = this.ctx.createOscillator();
          const gain = this.ctx.createGain();
          osc.type = 'sawtooth';
          osc.frequency.setValueAtTime(220, t);
          osc.frequency.setValueAtTime(140, t + 0.08);
          gain.gain.setValueAtTime(0.15, t);
          gain.gain.exponentialRampToValueAtTime(0.001, t + 0.1);
          osc.connect(gain);
          gain.connect(this.ctx.destination);
          osc.start(t);
          osc.stop(t + 0.1);
        }
      }
    };

    // Toast Notification System
    function showToast(message, type = 'info') {
      const container = document.getElementById('toast-container');
      const toast = document.createElement('div');
      const colors = {
        success: 'bg-emerald-600/90 border-emerald-400 text-white',
        error: 'bg-rose-600/90 border-rose-400 text-white',
        info: 'bg-blue-600/90 border-blue-400 text-white',
        warning: 'bg-amber-600/90 border-amber-400 text-white'
      };
      toast.className = \`px-4 py-2.5 rounded-xl border shadow-2xl backdrop-blur-md text-xs font-semibold flex items-center gap-2 transform transition-all duration-300 opacity-0 translate-y-2 pointer-events-auto \${colors[type] || colors.info}\`;
      toast.innerHTML = \`<span>\${message}</span>\`;
      container.appendChild(toast);
      
      requestAnimationFrame(() => {
        toast.classList.remove('opacity-0', 'translate-y-2');
      });

      setTimeout(() => {
        toast.classList.add('opacity-0', 'translate-y-2');
        setTimeout(() => toast.remove(), 300);
      }, 3500);
    }

    // Set Connection Status Badge
    function setConnectionStatus(status, label) {
      const dot = document.getElementById('net-status-dot');
      const text = document.getElementById('net-status-text');
      connectionType = status;

      if (status === 'NATIVE') {
        dot.className = "w-2 h-2 rounded-full bg-emerald-400 live-pulse shadow-[0_0_8px_#10b981]";
        text.innerText = "Mostek Android (Live)";
        text.className = "text-emerald-400 font-bold uppercase tracking-wider text-[11px]";
      } else if (status === 'FIREBASE') {
        dot.className = "w-2 h-2 rounded-full bg-cyan-400 live-pulse shadow-[0_0_8px_#06b6d4]";
        text.innerText = "Chmura Firebase (Live)";
        text.className = "text-cyan-400 font-bold uppercase tracking-wider text-[11px]";
      } else {
        dot.className = "w-2 h-2 rounded-full bg-amber-400 shadow-[0_0_8px_#f59e0b]";
        text.innerText = label || "Bufor Lokalny (Offline)";
        text.className = "text-amber-400 font-bold uppercase tracking-wider text-[11px]";
      }
    }

    // Load from Native Android Bridge
    function syncFromNativeBridge() {
      if (!window.AndroidBridge) return false;
      try {
        const pkgsJson = window.AndroidBridge.getPackagesJson();
        const logsJson = window.AndroidBridge.getAuditLogsJson();
        const op = window.AndroidBridge.getOperatorName();

        if (op) {
          currentOperator = op;
          document.getElementById('current-operator-name').innerText = op;
          document.getElementById('operator-avatar').innerText = op.substring(0, 2).toUpperCase();
        }

        rawPackages = JSON.parse(pkgsJson || '[]');
        auditLogs = JSON.parse(logsJson || '[]');
        setConnectionStatus('NATIVE');
        renderDashboard();
        renderAuditLogs();
        renderLeaderboard();
        updateActivityChart();
        return true;
      } catch (e) {
        console.error('Error syncing from Native Android Bridge:', e);
        return false;
      }
    }

    // Expose callback for Android Kotlin to push updates
    window.onNativeDataUpdate = function() {
      syncFromNativeBridge();
    };

    // Initialize Firebase (Compat mode for standalone browser)
    function initFirebaseCompat() {
      try {
        if (typeof firebase === 'undefined') {
          throw new Error('Firebase library not loaded');
        }

        const firebaseConfig = {
          apiKey: "AIzaSyAiZQ2xQTImkZEpkZSvNeBkrCsIf3KfhVQ",
          projectId: "kapi-kluska"
        };

        if (!firebase.apps.length) {
          firebase.initializeApp(firebaseConfig);
        }

        const db = firebase.firestore();

        // Listen to packages
        db.collection('packages').onSnapshot((snap) => {
          const list = [];
          snap.forEach(doc => {
            list.push({ id: doc.id, ...doc.data() });
          });
          rawPackages = list;
          setConnectionStatus('FIREBASE');
          renderDashboard();
          renderLeaderboard();
          updateActivityChart();
        }, (err) => {
          console.warn('Firestore snapshot warning:', err);
          fallbackToLocalStorage();
        });

        // Listen to audit logs
        db.collection('audit_logs').orderBy('timestamp', 'desc').limit(50).onSnapshot((snap) => {
          const list = [];
          snap.forEach(doc => {
            list.push({ id: doc.id, ...doc.data() });
          });
          auditLogs = list;
          renderAuditLogs();
        }, (err) => {
          console.warn('Audit logs snapshot warning:', err);
        });

        return true;
      } catch (e) {
        console.warn('Firebase init fallback:', e);
        fallbackToLocalStorage();
        return false;
      }
    }

    // Fallback to Local Storage buffer
    function fallbackToLocalStorage() {
      setConnectionStatus('LOCAL', 'Bufor Lokalny');
      const saved = localStorage.getItem('kapi_wms_local_pkgs');
      if (saved) {
        try {
          rawPackages = JSON.parse(saved);
        } catch (e) {
          rawPackages = [];
        }
      }
      if (rawPackages.length === 0) {
        // Sample starter data if completely empty
        rawPackages = [
          { id: "JJD0000302910192801", awb: "JJD0000302910192801", carrier: "DHL", dest: "PATON", colli: 1, weight: 4.5, status: "ZOSTAJE", operator: "Admin", createdAt: "2026-08-22 10:15" },
          { id: "003590077382910291", awb: "003590077382910291", carrier: "FEDEX", dest: "B25", colli: 2, weight: 12.0, status: "ZOSTAJE", operator: "Admin", createdAt: "2026-08-22 10:30" },
          { id: "794910291029", awb: "794910291029", carrier: "DPD", dest: "B10", colli: 1, weight: 2.1, status: "OCZEKIWANIE", operator: "Admin", createdAt: "2026-08-22 11:00" }
        ];
      }
      renderDashboard();
      renderAuditLogs();
      renderLeaderboard();
      updateActivityChart();
    }

    // Filter Packages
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
          if (!awbMatch && !destMatch && !statusMatch && !carrierMatch && !opMatch) return false;
        }
        return true;
      });
    }

    // Render Dashboard & Table
    function renderDashboard() {
      const filtered = getFilteredPackages();

      // Counts
      const total = rawPackages.length;
      const stay = rawPackages.filter(p => p.status === 'ZOSTAJE').length;
      const pending = rawPackages.filter(p => p.status === 'OCZEKIWANIE').length;
      const dispatched = rawPackages.filter(p => p.status === 'WYDANE').length;
      const sumColli = rawPackages.reduce((acc, p) => acc + (Number(p.colli) || 1), 0);
      const sumWeight = rawPackages.reduce((acc, p) => acc + (Number(p.weight) || 0), 0);

      document.getElementById('stat-total').innerText = total;
      document.getElementById('stat-stay').innerText = stay;
      document.getElementById('stat-pending').innerText = pending;
      document.getElementById('stat-dispatched').innerText = dispatched;
      document.getElementById('sum-colli-val').innerText = sumColli;
      document.getElementById('sum-weight-val').innerText = sumWeight.toFixed(1) + ' kg';

      document.getElementById('chip-count-all').innerText = total;
      document.getElementById('chip-count-stay').innerText = stay;
      document.getElementById('chip-count-pending').innerText = pending;
      document.getElementById('chip-count-dispatched').innerText = dispatched;

      document.getElementById('filtered-count').innerText = filtered.length;
      document.getElementById('total-count').innerText = total;

      // Sektor breakdown
      const secPaton = rawPackages.filter(p => p.dest === 'PATON').length;
      const secB25 = rawPackages.filter(p => p.dest === 'B25').length;
      const secB10 = rawPackages.filter(p => p.dest === 'B10').length;
      const secWc = rawPackages.filter(p => p.dest === 'WC').length;

      document.getElementById('count-sec-paton').innerText = secPaton;
      document.getElementById('count-sec-b25').innerText = secB25;
      document.getElementById('count-sec-b10').innerText = secB10;
      document.getElementById('count-sec-wc').innerText = secWc;

      const maxSec = Math.max(1, total);
      document.getElementById('bar-sec-paton').style.width = \`\${(secPaton / maxSec) * 100}%\`;
      document.getElementById('bar-sec-b25').style.width = \`\${(secB25 / maxSec) * 100}%\`;
      document.getElementById('bar-sec-b10').style.width = \`\${(secB10 / maxSec) * 100}%\`;
      document.getElementById('bar-sec-wc').style.width = \`\${(secWc / maxSec) * 100}%\`;

      const progress = total > 0 ? Math.round((stay / total) * 100) : 0;
      document.getElementById('progress-percent').innerText = \`\${progress}%\`;

      // Render Table Rows
      const tbody = document.getElementById('packages-table-body');
      if (filtered.length === 0) {
        tbody.innerHTML = \`
          <tr>
            <td colspan="9" class="p-8 text-center text-slate-500 font-medium">
              <i data-lucide="inbox" class="w-8 h-8 mx-auto mb-2 text-slate-600"></i>
              Brak przesyłek spełniających kryteria filtrów
            </td>
          </tr>
        \`;
      } else {
        tbody.innerHTML = filtered.map(p => {
          const isSelected = selectedAwbIds.has(p.id);
          const statusColors = {
            'ZOSTAJE': 'bg-emerald-500/20 text-emerald-400 border-emerald-500/30',
            'OCZEKIWANIE': 'bg-amber-500/20 text-amber-400 border-amber-500/30',
            'WYDANE': 'bg-purple-500/20 text-purple-400 border-purple-500/30',
            'WSTRZYMANA': 'bg-rose-500/20 text-rose-400 border-rose-500/30',
            'USZKODZONA': 'bg-red-500/20 text-red-400 border-red-500/30'
          };
          const badgeClass = statusColors[p.status] || 'bg-slate-700 text-slate-300';

          return \`
            <tr class="hover:bg-white/[0.03] transition-colors border-b border-white/5 \${isSelected ? 'bg-blue-600/10' : ''}">
              <td class="p-3 text-center">
                <input type="checkbox" data-id="\${p.id}" class="row-checkbox rounded bg-obsidian-800 border-white/20 text-blue-500 focus:ring-0" \${isSelected ? 'checked' : ''}>
              </td>
              <td class="p-3">
                <div class="font-mono font-bold text-white tracking-wide">\${p.awb || p.id}</div>
                <div class="text-[10px] text-slate-400">\${p.createdAt || ''}</div>
              </td>
              <td class="p-3">
                <span class="px-2 py-0.5 rounded text-[10px] font-bold bg-obsidian-800 text-slate-300 border border-white/10">\${p.carrier || 'DHL'}</span>
              </td>
              <td class="p-3">
                <span class="font-mono font-bold text-cyan-400">\${p.dest || 'PATON'}</span>
              </td>
              <td class="p-3 font-mono font-semibold text-slate-200">
                \${p.colli || 1}
              </td>
              <td class="p-3 font-mono text-slate-300">
                \${p.weight ? p.weight + ' kg' : '--'}
              </td>
              <td class="p-3">
                <span class="px-2 py-0.5 rounded-full text-[10px] font-extrabold uppercase border \${badgeClass}">
                  \${p.status || 'ZOSTAJE'}
                </span>
              </td>
              <td class="p-3 text-slate-400 text-[11px]">
                \${p.operator || 'Admin'}
              </td>
              <td class="p-3 text-right">
                <div class="flex items-center justify-end gap-1">
                  <button onclick="openEditPackageModal('\${p.id}')" class="p-1.5 rounded-lg hover:bg-blue-600/20 text-slate-400 hover:text-blue-400 transition" title="Edytuj">
                    <i data-lucide="edit-2" class="w-3.5 h-3.5"></i>
                  </button>
                  <button onclick="openLabelPrintModal('\${p.id}')" class="p-1.5 rounded-lg hover:bg-cyan-600/20 text-slate-400 hover:text-cyan-400 transition" title="Drukuj Etykietę">
                    <i data-lucide="printer" class="w-3.5 h-3.5"></i>
                  </button>
                  <button onclick="deleteSinglePackage('\${p.id}')" class="p-1.5 rounded-lg hover:bg-rose-600/20 text-slate-400 hover:text-rose-400 transition" title="Usuń">
                    <i data-lucide="trash-2" class="w-3.5 h-3.5"></i>
                  </button>
                </div>
              </td>
            </tr>
          \`;
        }).join('');
      }

      lucide.createIcons();
      updateBulkToolbar();
    }

    // Render Audit Logs
    function renderAuditLogs() {
      const container = document.getElementById('audit-logs-list');
      if (!container) return;

      if (auditLogs.length === 0) {
        container.innerHTML = '<p class="text-xs text-slate-500 py-4 text-center">Brak wpisów w dzienniku audytu</p>';
        return;
      }

      container.innerHTML = auditLogs.map(l => \`
        <div class="p-3 rounded-xl bg-obsidian-900/80 border border-white/5 flex items-center justify-between text-xs">
          <div class="flex items-center gap-3">
            <span class="w-2 h-2 rounded-full bg-cyan-400"></span>
            <div>
              <span class="font-bold text-white uppercase font-mono">\${l.action || 'OPERACJA'}</span>
              <span class="text-slate-400 ml-2">\${l.details || ''}</span>
            </div>
          </div>
          <div class="text-right text-[10px] text-slate-500 font-mono">
            <span>\${l.operator || 'System'}</span> • <span>\${l.timestamp || ''}</span>
          </div>
        </div>
      \`).join('');
    }

    // Render Leaderboard
    function renderLeaderboard() {
      const container = document.getElementById('kpi-operators-list');
      if (!container) return;

      const opStats = {};
      rawPackages.forEach(p => {
        const op = p.operator || 'Admin';
        if (!opStats[op]) opStats[op] = { name: op, count: 0, colli: 0 };
        opStats[op].count += 1;
        opStats[op].colli += (Number(p.colli) || 1);
      });

      const sorted = Object.values(opStats).sort((a, b) => b.colli - a.colli);
      if (sorted.length === 0) {
        sorted.push({ name: 'Admin', count: 0, colli: 0 });
      }

      container.innerHTML = sorted.map((op, idx) => \`
        <div class="glass-card rounded-xl p-4 border border-white/10 flex items-center justify-between">
          <div class="flex items-center gap-3">
            <div class="w-8 h-8 rounded-lg bg-gradient-to-tr from-amber-500 to-orange-600 flex items-center justify-center font-black text-white text-xs">
              #\${idx + 1}
            </div>
            <div>
              <h4 class="text-xs font-bold text-white">\${op.name}</h4>
              <p class="text-[10px] text-slate-400">\${op.count} obsłużonych AWB</p>
            </div>
          </div>
          <div class="text-right font-mono">
            <div class="text-base font-black text-amber-400">\${op.colli}</div>
            <div class="text-[9px] text-slate-500 uppercase">Colli</div>
          </div>
        </div>
      \`).join('');
    }

    // Activity Chart (Chart.js)
    function updateActivityChart() {
      const ctx = document.getElementById('activity-chart');
      if (!ctx) return;

      const sectors = ['PATON', 'B25', 'B10', 'WC', 'INNE'];
      const sectorCounts = sectors.map(s => {
        if (s === 'INNE') return rawPackages.filter(p => !['PATON', 'B25', 'B10', 'WC'].includes(p.dest)).length;
        return rawPackages.filter(p => p.dest === s).length;
      });

      if (activityChart) {
        activityChart.data.datasets[0].data = sectorCounts;
        activityChart.update();
        return;
      }

      activityChart = new Chart(ctx, {
        type: 'bar',
        data: {
          labels: sectors,
          datasets: [{
            label: 'Liczba Przesyłek w Sektorze',
            data: sectorCounts,
            backgroundColor: [
              'rgba(59, 130, 246, 0.7)',
              'rgba(99, 102, 241, 0.7)',
              'rgba(168, 85, 247, 0.7)',
              'rgba(16, 185, 129, 0.7)',
              'rgba(245, 158, 11, 0.7)'
            ],
            borderColor: [
              '#3b82f6',
              '#6366f1',
              '#a855f7',
              '#10b981',
              '#f59e0b'
            ],
            borderWidth: 1,
            borderRadius: 8
          }]
        },
        options: {
          responsive: true,
          maintainAspectRatio: false,
          plugins: {
            legend: { display: false }
          },
          scales: {
            y: {
              beginAtZero: true,
              grid: { color: 'rgba(255, 255, 255, 0.05)' },
              ticks: { color: '#94a3b8', font: { family: '"JetBrains Mono"' } }
            },
            x: {
              grid: { display: false },
              ticks: { color: '#cbd5e1', font: { weight: 'bold' } }
            }
          }
        }
      });
    }

    // Bulk Toolbar Management
    function updateBulkToolbar() {
      const toolbar = document.getElementById('bulk-toolbar');
      const countSpan = document.getElementById('bulk-count');
      const selectAll = document.getElementById('select-all-checkbox');

      countSpan.innerText = selectedAwbIds.size;
      if (selectedAwbIds.size > 0) {
        toolbar.classList.remove('hidden');
      } else {
        toolbar.classList.add('hidden');
      }

      const filtered = getFilteredPackages();
      if (filtered.length > 0 && filtered.every(p => selectedAwbIds.has(p.id))) {
        selectAll.checked = true;
      } else {
        selectAll.checked = false;
      }
    }

    // Bulk Apply Status
    document.getElementById('bulk-apply-status-btn').addEventListener('click', () => {
      const newStatus = document.getElementById('bulk-status-select').value;
      if (selectedAwbIds.size === 0) return;

      const ids = Array.from(selectedAwbIds);
      if (window.AndroidBridge) {
        window.AndroidBridge.bulkUpdatePackages(JSON.stringify(ids), newStatus, "");
      } else if (typeof firebase !== 'undefined' && firebase.apps.length) {
        const batch = firebase.firestore().batch();
        ids.forEach(id => {
          batch.update(firebase.firestore().collection('packages').doc(id), { status: newStatus });
        });
        batch.commit();
      } else {
        rawPackages = rawPackages.map(p => ids.includes(p.id) ? { ...p, status: newStatus } : p);
        localStorage.setItem('kapi_wms_local_pkgs', JSON.stringify(rawPackages));
        renderDashboard();
      }

      AudioEngine.playSuccess();
      showToast(\`Zaktualizowano status \${ids.length} przesyłek na \${newStatus}\`, 'success');
      selectedAwbIds.clear();
      updateBulkToolbar();
    });

    // Bulk Apply Destination
    document.getElementById('bulk-apply-dest-btn').addEventListener('click', () => {
      const newDest = document.getElementById('bulk-dest-select').value;
      if (selectedAwbIds.size === 0) return;

      const ids = Array.from(selectedAwbIds);
      if (window.AndroidBridge) {
        window.AndroidBridge.bulkUpdatePackages(JSON.stringify(ids), "", newDest);
      } else if (typeof firebase !== 'undefined' && firebase.apps.length) {
        const batch = firebase.firestore().batch();
        ids.forEach(id => {
          batch.update(firebase.firestore().collection('packages').doc(id), { dest: newDest });
        });
        batch.commit();
      } else {
        rawPackages = rawPackages.map(p => ids.includes(p.id) ? { ...p, dest: newDest } : p);
        localStorage.setItem('kapi_wms_local_pkgs', JSON.stringify(rawPackages));
        renderDashboard();
      }

      AudioEngine.playSuccess();
      showToast(\`Przeniesiono \${ids.length} przesyłek do sektora \${newDest}\`, 'success');
      selectedAwbIds.clear();
      updateBulkToolbar();
    });

    // Bulk Delete
    document.getElementById('bulk-delete-btn').addEventListener('click', () => {
      if (selectedAwbIds.size === 0) return;
      if (!confirm(\`Czy na pewno chcesz usunąć \${selectedAwbIds.size} przesyłek?\`)) return;

      const ids = Array.from(selectedAwbIds);
      if (window.AndroidBridge) {
        window.AndroidBridge.bulkDeletePackages(JSON.stringify(ids));
      } else if (typeof firebase !== 'undefined' && firebase.apps.length) {
        const batch = firebase.firestore().batch();
        ids.forEach(id => {
          batch.delete(firebase.firestore().collection('packages').doc(id));
        });
        batch.commit();
      } else {
        rawPackages = rawPackages.filter(p => !ids.includes(p.id));
        localStorage.setItem('kapi_wms_local_pkgs', JSON.stringify(rawPackages));
        renderDashboard();
      }

      AudioEngine.playAlert();
      showToast(\`Usunięto \${ids.length} przesyłek\`, 'warning');
      selectedAwbIds.clear();
      updateBulkToolbar();
    });

    // Clear Selection
    document.getElementById('bulk-clear-btn').addEventListener('click', () => {
      selectedAwbIds.clear();
      updateBulkToolbar();
      renderDashboard();
    });

    // Checkbox Change Handlers
    document.getElementById('select-all-checkbox').addEventListener('change', (e) => {
      const filtered = getFilteredPackages();
      if (e.target.checked) {
        filtered.forEach(p => selectedAwbIds.add(p.id));
      } else {
        selectedAwbIds.clear();
      }
      renderDashboard();
    });

    document.addEventListener('change', (e) => {
      if (e.target.classList.contains('row-checkbox')) {
        const id = e.target.getAttribute('data-id');
        if (e.target.checked) selectedAwbIds.add(id);
        else selectedAwbIds.delete(id);
        updateBulkToolbar();
      }
    });

    // Search & Filter Listeners
    document.getElementById('search-input').addEventListener('input', (e) => {
      currentSearchTerm = e.target.value;
      renderDashboard();
    });
    document.getElementById('clear-search-btn').addEventListener('click', () => {
      document.getElementById('search-input').value = '';
      currentSearchTerm = '';
      renderDashboard();
    });

    document.querySelectorAll('.filter-status-chip').forEach(btn => {
      btn.addEventListener('click', () => {
        document.querySelectorAll('.filter-status-chip').forEach(b => {
          b.classList.remove('active', 'bg-blue-600', 'text-white');
          b.classList.add('bg-obsidian-850', 'text-slate-300');
        });
        btn.classList.add('active', 'bg-blue-600', 'text-white');
        btn.classList.remove('bg-obsidian-850', 'text-slate-300');
        currentFilterStatus = btn.getAttribute('data-filter-status');
        renderDashboard();
      });
    });

    // Navigation Tabs
    document.querySelectorAll('.tab-btn').forEach(btn => {
      btn.addEventListener('click', () => {
        document.querySelectorAll('.tab-btn').forEach(b => {
          b.classList.remove('active', 'bg-blue-600/20', 'text-blue-400', 'border', 'border-blue-500/30');
          b.classList.add('text-slate-400');
        });
        btn.classList.add('active', 'bg-blue-600/20', 'text-blue-400', 'border', 'border-blue-500/30');
        btn.classList.remove('text-slate-400');

        const targetTab = btn.getAttribute('data-tab');
        document.querySelectorAll('.tab-content').forEach(c => c.classList.add('hidden'));
        document.getElementById('tab-' + targetTab).classList.remove('hidden');

        if (targetTab === 'view-analytics') {
          setTimeout(updateActivityChart, 100);
        }
      });
    });

    // Single Package Delete
    window.deleteSinglePackage = function(id) {
      if (!confirm(\`Usunąć przesyłkę \${id}?\`)) return;
      if (window.AndroidBridge) {
        window.AndroidBridge.deletePackage(id);
      } else if (typeof firebase !== 'undefined' && firebase.apps.length) {
        firebase.firestore().collection('packages').doc(id).delete();
      } else {
        rawPackages = rawPackages.filter(p => p.id !== id);
        localStorage.setItem('kapi_wms_local_pkgs', JSON.stringify(rawPackages));
        renderDashboard();
      }
      AudioEngine.playAlert();
      showToast(\`Usunięto przesyłkę \${id}\`, 'warning');
    };

    // Open Edit Modal
    window.openEditPackageModal = function(id) {
      const p = rawPackages.find(x => x.id === id);
      if (!p) return;
      document.getElementById('modal-title').innerHTML = '<i data-lucide="edit-3" class="w-4 h-4 text-blue-400"></i><span>Edycja Przesyłki</span>';
      document.getElementById('form-pkg-id').value = p.id;
      document.getElementById('form-awb').value = p.awb || p.id;
      document.getElementById('form-carrier').value = p.carrier || 'DHL';
      document.getElementById('form-dest').value = p.dest || 'PATON';
      document.getElementById('form-colli').value = p.colli || 1;
      document.getElementById('form-weight').value = p.weight || '';
      document.getElementById('form-status').value = p.status || 'ZOSTAJE';
      document.getElementById('package-modal').classList.remove('hidden');
      lucide.createIcons();
    };

    // Open Add Modal
    document.getElementById('open-add-modal-btn').addEventListener('click', () => {
      document.getElementById('modal-title').innerHTML = '<i data-lucide="plus-circle" class="w-4 h-4 text-blue-400"></i><span>Nowa Przesyłka</span>';
      document.getElementById('form-pkg-id').value = '';
      document.getElementById('form-awb').value = '';
      document.getElementById('form-colli').value = '1';
      document.getElementById('form-weight').value = '';
      document.getElementById('form-dest').value = 'PATON';
      document.getElementById('form-status').value = 'ZOSTAJE';
      document.getElementById('package-modal').classList.remove('hidden');
      lucide.createIcons();
    });

    document.getElementById('close-modal-btn').addEventListener('click', () => document.getElementById('package-modal').classList.add('hidden'));
    document.getElementById('cancel-modal-btn').addEventListener('click', () => document.getElementById('package-modal').classList.add('hidden'));

    // Submit Add/Edit Form
    document.getElementById('package-form').addEventListener('submit', (e) => {
      e.preventDefault();
      const id = document.getElementById('form-pkg-id').value;
      const awb = document.getElementById('form-awb').value.trim();
      const carrier = document.getElementById('form-carrier').value;
      const dest = document.getElementById('form-dest').value;
      const colli = parseInt(document.getElementById('form-colli').value, 10) || 1;
      const weight = parseFloat(document.getElementById('form-weight').value) || 0.0;
      const status = document.getElementById('form-status').value;

      if (!awb) return;

      if (window.AndroidBridge) {
        if (id) {
          window.AndroidBridge.updatePackageStatus(id, status, dest);
        } else {
          window.AndroidBridge.addManualPackage(awb, colli, weight, dest, status);
        }
      } else if (typeof firebase !== 'undefined' && firebase.apps.length) {
        const pkgData = {
          awb, carrier, dest, colli, weight, status,
          operator: currentOperator,
          createdAt: new Date().toISOString().replace('T', ' ').substring(0, 16)
        };
        firebase.firestore().collection('packages').doc(id || awb).set(pkgData, { merge: true });
      } else {
        const existingIdx = rawPackages.findIndex(p => p.id === (id || awb));
        const item = {
          id: id || awb, awb, carrier, dest, colli, weight, status,
          operator: currentOperator,
          createdAt: new Date().toISOString().replace('T', ' ').substring(0, 16)
        };
        if (existingIdx >= 0) rawPackages[existingIdx] = item;
        else rawPackages.unshift(item);
        localStorage.setItem('kapi_wms_local_pkgs', JSON.stringify(rawPackages));
        renderDashboard();
      }

      AudioEngine.playSuccess();
      showToast(\`Zapisano przesyłkę \${awb}\`, 'success');
      document.getElementById('package-modal').classList.add('hidden');
    });

    // Staging Import Modal
    document.getElementById('open-staging-btn').addEventListener('click', () => document.getElementById('staging-modal').classList.remove('hidden'));
    document.getElementById('close-staging-btn').addEventListener('click', () => document.getElementById('staging-modal').classList.add('hidden'));
    document.getElementById('cancel-staging-btn').addEventListener('click', () => document.getElementById('staging-modal').classList.add('hidden'));
    
    document.getElementById('submit-staging-btn').addEventListener('click', () => {
      const text = document.getElementById('staging-textarea').value.trim();
      const defaultDest = document.getElementById('staging-dest').value;
      const defaultCarrier = document.getElementById('staging-carrier').value;
      if (!text) return;

      const lines = text.split(/[\\r\\n,;]+/).map(l => l.trim()).filter(l => l.length > 2);
      if (lines.length === 0) return;

      lines.forEach(awb => {
        if (window.AndroidBridge) {
          window.AndroidBridge.addManualPackage(awb, 1, 0.0, defaultDest, 'OCZEKIWANIE');
        } else if (typeof firebase !== 'undefined' && firebase.apps.length) {
          firebase.firestore().collection('packages').doc(awb).set({
            awb, carrier: defaultCarrier, dest: defaultDest, colli: 1, weight: 0.0,
            status: 'OCZEKIWANIE', operator: currentOperator,
            createdAt: new Date().toISOString().replace('T', ' ').substring(0, 16)
          }, { merge: true });
        } else {
          rawPackages.unshift({
            id: awb, awb, carrier: defaultCarrier, dest: defaultDest, colli: 1, weight: 0.0,
            status: 'OCZEKIWANIE', operator: currentOperator,
            createdAt: new Date().toISOString().replace('T', ' ').substring(0, 16)
          });
        }
      });

      if (!window.AndroidBridge && (!firebase || !firebase.apps.length)) {
        localStorage.setItem('kapi_wms_local_pkgs', JSON.stringify(rawPackages));
        renderDashboard();
      }

      AudioEngine.playSuccess();
      showToast(\`Zaimportowano \${lines.length} przesyłek awizowanych\`, 'success');
      document.getElementById('staging-textarea').value = '';
      document.getElementById('staging-modal').classList.add('hidden');
    });

    // Protocol A4 Modal
    document.getElementById('open-protocol-btn').addEventListener('click', () => {
      const dateStr = new Date().toLocaleDateString('pl-PL');
      document.getElementById('proto-date').innerText = \`Data: \${dateStr}\`;
      document.getElementById('proto-doc-num').innerText = \`NR: KK-\${Date.now().toString().slice(-6)}\`;
      document.getElementById('proto-issuer').innerText = currentOperator;
      
      const filtered = getFilteredPackages().filter(p => p.status === 'ZOSTAJE' || p.status === 'WYDANE');
      const targetList = filtered.length > 0 ? filtered : rawPackages;

      document.getElementById('proto-table-body').innerHTML = targetList.map((p, idx) => \`
        <tr>
          <td class="p-1.5 border-r border-slate-300 font-mono">\${idx + 1}</td>
          <td class="p-1.5 border-r border-slate-300 font-mono font-bold">\${p.awb || p.id}</td>
          <td class="p-1.5 border-r border-slate-300">\${p.dest || 'PATON'}</td>
          <td class="p-1.5 border-r border-slate-300 font-mono">\${p.colli || 1}</td>
          <td class="p-1.5 font-mono">\${p.weight ? p.weight + ' kg' : '--'}</td>
        </tr>
      \`).join('');

      document.getElementById('protocol-modal').classList.remove('hidden');
    });
    document.getElementById('close-protocol-btn').addEventListener('click', () => document.getElementById('protocol-modal').classList.add('hidden'));
    document.getElementById('cancel-protocol-btn').addEventListener('click', () => document.getElementById('protocol-modal').classList.add('hidden'));
    document.getElementById('do-print-protocol-btn').addEventListener('click', () => {
      document.body.className = 'printing-protocol';
      window.print();
      document.body.className = 'bg-obsidian-950 text-slate-100 min-h-screen font-sans';
    });

    // Label Print Modal
    window.openLabelPrintModal = function(id) {
      const p = rawPackages.find(x => x.id === id);
      if (!p) return;
      document.getElementById('label-dest').innerText = p.dest || 'PATON';
      document.getElementById('label-awb').innerText = p.awb || p.id;
      document.getElementById('label-colli').innerText = \`1/\${p.colli || 1}\`;
      document.getElementById('label-weight').innerText = p.weight ? \`\${p.weight} kg\` : '-- kg';
      document.getElementById('label-date').innerText = new Date().toLocaleDateString('pl-PL');
      
      JsBarcode("#label-barcode", p.awb || p.id, {
        format: "CODE128",
        lineColor: "#000000",
        width: 2,
        height: 50,
        displayValue: false
      });

      document.getElementById('label-modal').classList.remove('hidden');
    };
    document.getElementById('close-label-btn').addEventListener('click', () => document.getElementById('label-modal').classList.add('hidden'));
    document.getElementById('cancel-label-btn').addEventListener('click', () => document.getElementById('label-modal').classList.add('hidden'));
    document.getElementById('do-print-label-btn').addEventListener('click', () => {
      document.body.className = 'printing-label';
      window.print();
      document.body.className = 'bg-obsidian-950 text-slate-100 min-h-screen font-sans';
    });

    // Export CSV
    document.getElementById('export-csv-btn').addEventListener('click', () => {
      const filtered = getFilteredPackages();
      if (filtered.length === 0) {
        showToast('Brak danych do eksportu', 'warning');
        return;
      }
      const headers = ["AWB", "Przewoznik", "Sektor", "Colli", "Waga_KG", "Status", "Operator", "Data"];
      const rows = filtered.map(p => [
        p.awb || p.id,
        p.carrier || 'DHL',
        p.dest || 'PATON',
        p.colli || 1,
        p.weight || 0,
        p.status || 'ZOSTAJE',
        p.operator || 'Admin',
        p.createdAt || ''
      ]);
      const csvContent = "\\uFEFF" + [headers.join(";"), ...rows.map(r => r.join(";"))].join("\\n");
      const blob = new Blob([csvContent], { type: 'text/csv;charset=utf-8;' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = \`KapiKluska_WMS_Eksport_\${new Date().toISOString().slice(0, 10)}.csv\`;
      a.click();
      URL.revokeObjectURL(url);
      AudioEngine.playSuccess();
      showToast('Pomyślnie wyeksportowano plik CSV', 'success');
    });

    // Sound toggle
    document.getElementById('sound-toggle-btn').addEventListener('click', () => {
      soundEnabled = !soundEnabled;
      document.getElementById('sound-icon').setAttribute('data-lucide', soundEnabled ? 'volume-2' : 'volume-x');
      lucide.createIcons();
      showToast(soundEnabled ? 'Dźwięki aktywne' : 'Dźwięki wyciszone', 'info');
    });

    // Refresh Button
    document.getElementById('refresh-data-btn').addEventListener('click', () => {
      AudioEngine.playSuccess();
      if (window.AndroidBridge) {
        syncFromNativeBridge();
        showToast('Zsynchronizowano z aplikacją Android', 'success');
      } else {
        initFirebaseCompat();
        showToast('Odświeżono stan bazy danych', 'info');
      }
    });

    // Live Clock
    setInterval(() => {
      const now = new Date();
      const clock = document.getElementById('live-clock');
      if (clock) clock.innerText = now.toLocaleTimeString('pl-PL');
    }, 1000);

    // Initial Engine Bootstrap
    window.addEventListener('load', () => {
      lucide.createIcons();
      
      // Step 1: Try Native Android Bridge first
      if (window.AndroidBridge) {
        const synced = syncFromNativeBridge();
        if (synced) return;
      }

      // Step 2: Try Firebase Compat if standalone
      setTimeout(() => {
        if (!syncFromNativeBridge()) {
          initFirebaseCompat();
        }
      }, 200);
    });
  </script>
</body>
</html>`;

fs.writeFileSync('./app/KapiKluska_Web_Admin_Standalone.html', htmlContent, 'utf8');
fs.writeFileSync('./app/src/main/assets/admin_panel.html', htmlContent, 'utf8');
console.log('Successfully generated standalone HTML and Android asset admin_panel.html!');
