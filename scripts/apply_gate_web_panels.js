#!/usr/bin/env node
"use strict";

const fs = require("node:fs");
const path = require("node:path");
const assert = require("node:assert/strict");

const root = path.resolve(__dirname, "..");
const adminPanelPath = path.join(root, "app/src/main/assets/admin_panel.html");
const standalonePanelPath = path.join(root, "app/KapiKluska_Web_Admin_Standalone.html");

const clientJs = fs.readFileSync(path.join(__dirname, "gate_web_client.js"), "utf8");

// Shared Navigation Tab Buttons
const navButtons = `      <button data-tab="view-gate" class="tab-btn px-4 py-2 rounded-xl text-xs font-bold transition flex items-center gap-2 text-slate-400 hover:text-slate-200 hover:bg-white/5 shrink-0">
        <i data-lucide="truck" class="w-4 h-4"></i>
        <span>Gate CFS & E-Brama</span>
        <span id="nav-gate-badge" class="hidden px-1.5 py-0.5 text-[10px] font-extrabold rounded-full bg-rose-500/20 text-rose-300 border border-rose-500/30">0</span>
      </button>
      <button data-tab="view-t1" class="tab-btn px-4 py-2 rounded-xl text-xs font-bold transition flex items-center gap-2 text-slate-400 hover:text-slate-200 hover:bg-white/5 shrink-0">
        <i data-lucide="file-check-2" class="w-4 h-4"></i>
        <span>Rejestr Celny T1/MRN</span>
        <span id="nav-t1-badge" class="hidden px-1.5 py-0.5 text-[10px] font-extrabold rounded-full bg-blue-500/20 text-blue-300 border border-blue-500/30">0</span>
      </button>`;

// Gate and T1 Content
const gateAndT1ContentSnippet = `
      <!-- TAB 5: GATE CFS & E-BRAMA -->
      <div id="tab-view-gate" class="tab-content hidden space-y-6">
        <!-- Gate Header with Sub-Nav & Quick Actions -->
        <div class="glass-panel rounded-2xl p-4 sm:p-5 border border-white/10 flex flex-col lg:flex-row lg:items-center justify-between gap-4">
          <div>
            <div class="flex items-center gap-2.5">
              <div class="w-9 h-9 rounded-xl bg-gradient-to-tr from-amber-500 to-rose-600 flex items-center justify-center shadow-lg border border-white/10">
                <i data-lucide="truck" class="w-5 h-5 text-white"></i>
              </div>
              <div>
                <h2 class="text-base font-extrabold text-white flex items-center gap-2">
                  <span>Dyspozytornia Gate CFS & E-Brama</span>
                  <span class="text-[10px] font-bold px-2 py-0.5 rounded-full bg-amber-500/20 text-amber-300 border border-amber-500/30 font-mono">EXPORT / IMPORT</span>
                </h2>
                <p class="text-xs text-slate-400">Dostawy, jednostki buforowe, wydania TIR, rampy, kierowcy oraz audyt zdarzeń</p>
              </div>
            </div>
          </div>

          <!-- Quick Action Buttons -->
          <div class="flex flex-wrap items-center gap-2">
            <button id="gate-open-new-delivery-btn" class="px-3.5 py-2 rounded-xl bg-gradient-to-r from-blue-600 to-indigo-600 hover:from-blue-500 hover:to-indigo-500 text-white text-xs font-bold transition flex items-center gap-1.5 shadow-md shadow-blue-600/30">
              <i data-lucide="plus-circle" class="w-4 h-4"></i>
              <span>+ Dostawa</span>
            </button>
            <button id="gate-open-new-dispatch-btn" class="px-3.5 py-2 rounded-xl bg-gradient-to-r from-purple-600 to-pink-600 hover:from-purple-500 hover:to-pink-500 text-white text-xs font-bold transition flex items-center gap-1.5 shadow-md shadow-purple-600/30">
              <i data-lucide="send" class="w-4 h-4"></i>
              <span>+ Wydanie TIR</span>
            </button>
            <button id="gate-open-new-driver-btn" class="px-3.5 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-200 border border-white/10 text-xs font-bold transition flex items-center gap-1.5">
              <i data-lucide="user-plus" class="w-4 h-4 text-emerald-400"></i>
              <span>+ Kierowca</span>
            </button>
            <button id="gate-export-csv-btn" class="px-3.5 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-200 border border-white/10 text-xs font-bold transition flex items-center gap-1.5">
              <i data-lucide="download" class="w-4 h-4 text-cyan-400"></i>
              <span>Eksport CSV</span>
            </button>
            <button id="gate-sync-btn" class="p-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-200 border border-white/10 text-xs font-bold transition" title="Wymuś synchronizację Gate">
              <i data-lucide="refresh-cw" class="w-4 h-4 text-amber-400"></i>
            </button>
          </div>
        </div>

        <!-- Alert Banners (Duplicate Bookings & Unreported Exports) -->
        <div id="gate-alert-banners" class="hidden space-y-2"></div>

        <!-- KPI Strip -->
        <div class="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-6 gap-3">
          <div class="glass-card rounded-xl p-3 border border-white/10">
            <span class="text-[11px] text-slate-400 font-semibold block">Otwarte Dostawy</span>
            <div class="flex items-baseline gap-1 mt-1">
              <span id="gate-kpi-open-del" class="text-xl font-mono font-extrabold text-blue-400">0</span>
              <span id="gate-kpi-closed-del" class="text-xs font-mono text-slate-500">/ 0 zamkn.</span>
            </div>
            <span id="gate-kpi-sla-badge" class="text-[10px] font-bold text-emerald-400 mt-0.5 block">SLA 100% na czas</span>
          </div>

          <div class="glass-card rounded-xl p-3 border border-white/10">
            <span class="text-[11px] text-slate-400 font-semibold block">Bufor E-Brama (Staging)</span>
            <div class="flex items-baseline gap-1 mt-1">
              <span id="gate-kpi-staging-units" class="text-xl font-mono font-extrabold text-amber-400">0</span>
              <span class="text-xs font-mono text-slate-400">jednostek</span>
            </div>
            <span id="gate-kpi-blocked-units" class="text-[10px] font-bold text-rose-400 mt-0.5 block">0 kwarantanna</span>
          </div>

          <div class="glass-card rounded-xl p-3 border border-white/10">
            <span class="text-[11px] text-slate-400 font-semibold block">Wydania TIR / Kontenery</span>
            <div class="flex items-baseline gap-1 mt-1">
              <span id="gate-kpi-open-disp" class="text-xl font-mono font-extrabold text-purple-400">0</span>
              <span id="gate-kpi-disp-loaded" class="text-xs font-mono text-slate-400">w toku</span>
            </div>
            <span id="gate-kpi-disp-weight" class="text-[10px] font-mono text-slate-400 mt-0.5 block">0 kg załad.</span>
          </div>

          <div class="glass-card rounded-xl p-3 border border-white/10">
            <span class="text-[11px] text-slate-400 font-semibold block">Kierowcy na Bramie</span>
            <div class="flex items-baseline gap-1 mt-1">
              <span id="gate-kpi-active-drivers" class="text-xl font-mono font-extrabold text-emerald-400">0</span>
              <span class="text-xs font-mono text-slate-400">na terenie</span>
            </div>
            <span id="gate-kpi-avg-dwell" class="text-[10px] font-bold text-slate-400 mt-0.5 block">Śr. dwell: 0 min</span>
          </div>

          <div class="glass-card rounded-xl p-3 border border-white/10">
            <span class="text-[11px] text-slate-400 font-semibold block">Wskaźnik Devanning</span>
            <div class="flex items-baseline gap-1 mt-1">
              <span id="gate-kpi-devanning-pct" class="text-xl font-mono font-extrabold text-cyan-400">0%</span>
            </div>
            <span id="gate-kpi-devanning-ratio" class="text-[10px] font-mono text-slate-400 mt-0.5 block">0 / 0 rozładowano</span>
          </div>

          <div class="glass-card rounded-xl p-3 border border-white/10">
            <span class="text-[11px] text-slate-400 font-semibold block">Zdjęcia Dowodowe Gate</span>
            <div class="flex items-baseline gap-1 mt-1">
              <span id="gate-kpi-photos-count" class="text-xl font-mono font-extrabold text-pink-400">0</span>
              <span class="text-xs font-mono text-slate-400">plików</span>
            </div>
            <span id="gate-kpi-sync-pending" class="text-[10px] font-bold text-amber-400 mt-0.5 block">0 do wysłania</span>
          </div>
        </div>

        <!-- Sub-Navigation Tabs inside Gate -->
        <div class="flex items-center gap-2 border-b border-white/10 pb-2 overflow-x-auto">
          <button data-gate-sub="deliveries" class="gate-sub-btn active px-3.5 py-1.5 rounded-lg text-xs font-bold bg-amber-500/20 text-amber-300 border border-amber-500/30 flex items-center gap-1.5 shrink-0">
            <i data-lucide="package-search" class="w-3.5 h-3.5"></i>
            <span>Dostawy Export/Import</span>
            <span id="sub-del-count" class="px-1.5 py-0.2 rounded-full bg-white/10 text-[10px]">0</span>
          </button>
          <button data-gate-sub="dispatches" class="gate-sub-btn px-3.5 py-1.5 rounded-lg text-xs font-bold text-slate-400 hover:text-slate-200 hover:bg-white/5 flex items-center gap-1.5 shrink-0">
            <i data-lucide="truck" class="w-3.5 h-3.5"></i>
            <span>Wydania & Załadunek TIR</span>
            <span id="sub-disp-count" class="px-1.5 py-0.2 rounded-full bg-white/10 text-[10px]">0</span>
          </button>
          <button data-gate-sub="units" class="gate-sub-btn px-3.5 py-1.5 rounded-lg text-xs font-bold text-slate-400 hover:text-slate-200 hover:bg-white/5 flex items-center gap-1.5 shrink-0">
            <i data-lucide="layers" class="w-3.5 h-3.5"></i>
            <span>Rejestr E-Brama & Alejki</span>
            <span id="sub-units-count" class="px-1.5 py-0.2 rounded-full bg-white/10 text-[10px]">0</span>
          </button>
          <button data-gate-sub="drivers" class="gate-sub-btn px-3.5 py-1.5 rounded-lg text-xs font-bold text-slate-400 hover:text-slate-200 hover:bg-white/5 flex items-center gap-1.5 shrink-0">
            <i data-lucide="users" class="w-3.5 h-3.5"></i>
            <span>Kierowcy, Rampy & Audyt</span>
            <span id="sub-drivers-count" class="px-1.5 py-0.2 rounded-full bg-white/10 text-[10px]">0</span>
          </button>
          <button data-gate-sub="photos" class="gate-sub-btn px-3.5 py-1.5 rounded-lg text-xs font-bold text-slate-400 hover:text-slate-200 hover:bg-white/5 flex items-center gap-1.5 shrink-0">
            <i data-lucide="camera" class="w-3.5 h-3.5"></i>
            <span>Zdjęcia Dowodowe</span>
            <span id="sub-photos-count" class="px-1.5 py-0.2 rounded-full bg-white/10 text-[10px]">0</span>
          </button>
        </div>

        <!-- Subviews -->
        <div id="gate-subview-deliveries" class="gate-subview space-y-4">
          <div class="flex flex-wrap items-center justify-between gap-3">
            <div class="flex items-center gap-2">
              <input type="text" id="gate-del-search" placeholder="Szukaj po ref, booking, HBL, dostawcy..." class="glass-input px-3 py-1.5 rounded-lg text-xs w-64">
              <select id="gate-del-filter-kind" class="glass-input px-2.5 py-1.5 rounded-lg text-xs">
                <option value="ALL">Wszystkie rodzaje</option>
                <option value="EXPORT">Tylko EXPORT</option>
                <option value="IMPORT">Tylko IMPORT</option>
                <option value="KRAJOWE">Tylko KRAJOWE</option>
                <option value="PRZESUNIECIE">Tylko PRZESUNIĘCIE</option>
              </select>
              <select id="gate-del-filter-status" class="glass-input px-2.5 py-1.5 rounded-lg text-xs">
                <option value="OPEN">Tylko OTWARTE</option>
                <option value="CLOSED">Tylko ZAMKNIĘTE</option>
                <option value="ALL">Wszystkie statusy</option>
              </select>
            </div>
            <div class="text-xs text-slate-400 font-mono">
              Znaleziono: <span id="gate-del-match-count" class="text-white font-bold">0</span> dostaw
            </div>
          </div>
          <div id="gate-deliveries-list" class="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-4"></div>
        </div>

        <div id="gate-subview-dispatches" class="gate-subview hidden space-y-4">
          <div class="flex items-center justify-between">
            <h3 class="text-sm font-bold text-white flex items-center gap-2">
              <i data-lucide="truck" class="w-4 h-4 text-purple-400"></i>
              <span>Rejestr Wydań TIR i Załadunków</span>
            </h3>
            <button id="gate-sub-new-dispatch-btn" class="px-3 py-1.5 rounded-lg bg-purple-600 hover:bg-purple-500 text-white text-xs font-bold transition flex items-center gap-1">
              <i data-lucide="plus" class="w-3.5 h-3.5"></i>
              <span>Nowe Wydanie</span>
            </button>
          </div>
          <div id="gate-dispatches-list" class="space-y-4"></div>
        </div>

        <div id="gate-subview-units" class="gate-subview hidden space-y-4">
          <div class="flex flex-wrap items-center justify-between gap-3">
            <div class="flex items-center gap-2">
              <input type="text" id="gate-unit-search" placeholder="Szukaj kodu palety / plomby..." class="glass-input px-3 py-1.5 rounded-lg text-xs w-56">
              <select id="gate-unit-filter-alley" class="glass-input px-2.5 py-1.5 rounded-lg text-xs">
                <option value="ALL">Wszystkie strefy/alejki</option>
              </select>
              <select id="gate-unit-filter-state" class="glass-input px-2.5 py-1.5 rounded-lg text-xs">
                <option value="ALL">Wszystkie statusy</option>
                <option value="STAGING">STAGING (W buforze)</option>
                <option value="LOADED">LOADED (Załadowane)</option>
                <option value="BLOCKED">BLOCKED (Kwarantanna)</option>
                <option value="REMOVED">REMOVED (Usunięte)</option>
              </select>
            </div>
            <div class="text-xs text-slate-400 font-mono">
              Łącznie w strefach: <span id="gate-unit-match-count" class="text-amber-400 font-bold">0</span> jednostek
            </div>
          </div>
          <div class="glass-panel rounded-2xl overflow-hidden border border-white/10">
            <div class="overflow-x-auto">
              <table class="w-full text-left border-collapse text-xs">
                <thead>
                  <tr class="bg-obsidian-900/90 text-slate-400 uppercase tracking-wider font-mono border-b border-white/10">
                    <th class="p-3">Kod Jednostki</th>
                    <th class="p-3">Typ & Wymiary</th>
                    <th class="p-3">Dostawa / Wydanie</th>
                    <th class="p-3">Alejka / Lokacja</th>
                    <th class="p-3">Waga / Colli</th>
                    <th class="p-3">Plomba</th>
                    <th class="p-3">Status / Wiekowanie</th>
                    <th class="p-3 text-right">Akcje</th>
                  </tr>
                </thead>
                <tbody id="gate-units-table-body" class="divide-y divide-white/5 font-mono"></tbody>
              </table>
            </div>
          </div>
        </div>

        <div id="gate-subview-drivers" class="gate-subview hidden space-y-6">
          <div class="space-y-3">
            <div class="flex items-center justify-between">
              <h3 class="text-sm font-bold text-white flex items-center gap-2">
                <i data-lucide="users" class="w-4 h-4 text-emerald-400"></i>
                <span>Kierowcy i Pojazdy na Terenie Magazynu</span>
              </h3>
              <button id="gate-sub-new-driver-btn" class="px-3 py-1.5 rounded-lg bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-bold transition flex items-center gap-1">
                <i data-lucide="plus" class="w-3.5 h-3.5"></i>
                <span>Zamelduj Kierowcę</span>
              </button>
            </div>
            <div id="gate-drivers-list" class="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-4"></div>
          </div>

          <div class="grid grid-cols-1 lg:grid-cols-2 gap-4">
            <div class="glass-panel rounded-2xl p-4 border border-white/10 space-y-3">
              <h4 class="text-xs font-bold text-white uppercase tracking-wider flex items-center gap-1.5">
                <i data-lucide="unlock" class="w-4 h-4 text-rose-400"></i>
                <span>Historia Ponownych Otwarć Wydań (Min. 8 znaków powodu)</span>
              </h4>
              <div id="gate-reopen-history-list" class="space-y-2 max-h-60 overflow-y-auto text-xs font-mono"></div>
            </div>

            <div class="glass-panel rounded-2xl p-4 border border-white/10 space-y-3">
              <h4 class="text-xs font-bold text-white uppercase tracking-wider flex items-center gap-1.5">
                <i data-lucide="shield-alert" class="w-4 h-4 text-cyan-400"></i>
                <span>Dziennik Audytu Zdarzeń Gate CFS</span>
              </h4>
              <div id="gate-audit-events-list" class="space-y-2 max-h-60 overflow-y-auto text-xs font-mono"></div>
            </div>
          </div>
        </div>

        <div id="gate-subview-photos" class="gate-subview hidden space-y-4">
          <div class="flex flex-wrap items-center justify-between gap-3">
            <div class="flex items-center gap-2">
              <select id="gate-photo-filter-category" class="glass-input px-2.5 py-1.5 rounded-lg text-xs">
                <option value="ALL">Wszystkie kategorie</option>
                <option value="SEAL">PLOMBA (SEAL)</option>
                <option value="DAMAGE">USZKODZENIE (DAMAGE)</option>
                <option value="CONTAINER">KONTENER (CONTAINER)</option>
                <option value="LOADING">ZAŁADUNEK (LOADING)</option>
                <option value="DOCUMENT">DOKUMENT (DOCUMENT)</option>
                <option value="CIR">RAPORT C.I.R.</option>
                <option value="OTHER">INNE</option>
              </select>
              <input type="text" id="gate-photo-search" placeholder="Szukaj po ref dostawy..." class="glass-input px-3 py-1.5 rounded-lg text-xs w-48">
            </div>
            <div class="text-xs text-slate-400 font-mono">
              Zdjęcia w bazie: <span id="gate-photo-match-count" class="text-pink-400 font-bold">0</span>
            </div>
          </div>
          <div id="gate-photos-gallery" class="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6 gap-3"></div>
        </div>
      </div>

      <!-- TAB 6: REJESTR CELNY T1/MRN (KK-NST) -->
      <div id="tab-view-t1" class="tab-content hidden space-y-6">
        <div class="glass-panel rounded-2xl p-4 sm:p-5 border border-white/10 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div class="flex items-center gap-2.5">
            <div class="w-9 h-9 rounded-xl bg-gradient-to-tr from-cyan-500 to-blue-600 flex items-center justify-center shadow-lg border border-white/10">
              <i data-lucide="file-check-2" class="w-5 h-5 text-white"></i>
            </div>
            <div>
              <h2 class="text-base font-extrabold text-white flex items-center gap-2">
                <span>Rejestr Zgłoszeń Celnych T1 / MRN</span>
                <span class="text-[10px] font-bold px-2 py-0.5 rounded-full bg-cyan-500/20 text-cyan-300 border border-cyan-500/30 font-mono">KK-NST</span>
              </h2>
              <p class="text-xs text-slate-400">Ewidencja dokumentów celnych, statusów paczek (W MAGAZYNIE / WYDANA) i synchronizacji</p>
            </div>
          </div>

          <div class="flex items-center gap-2">
            <button id="t1-open-add-btn" class="px-3.5 py-2 rounded-xl bg-gradient-to-r from-cyan-600 to-blue-600 hover:from-cyan-500 hover:to-blue-500 text-white text-xs font-bold transition flex items-center gap-1.5 shadow-md shadow-cyan-600/30">
              <i data-lucide="plus-circle" class="w-4 h-4"></i>
              <span>+ Nowe Zgłoszenie T1/MRN</span>
            </button>
            <button id="t1-refresh-btn" class="p-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-200 border border-white/10 text-xs font-bold transition" title="Odśwież rejestr T1">
              <i data-lucide="refresh-cw" class="w-4 h-4 text-cyan-400"></i>
            </button>
          </div>
        </div>

        <!-- T1 Stats Strip -->
        <div class="grid grid-cols-2 sm:grid-cols-4 gap-3">
          <div class="glass-card rounded-xl p-3 border border-white/10">
            <span class="text-[11px] text-slate-400 font-semibold block">Zgłoszenia Dokumentowe</span>
            <span id="t1-stat-doc-count" class="text-xl font-mono font-extrabold text-white mt-1 block">0</span>
            <span class="text-[10px] text-slate-500">dokumentów celnych</span>
          </div>
          <div class="glass-card rounded-xl p-3 border border-white/10">
            <span class="text-[11px] text-slate-400 font-semibold block">Paczki W MAGAZYNIE</span>
            <span id="t1-stat-in-stock" class="text-xl font-mono font-extrabold text-emerald-400 mt-1 block">0</span>
            <span class="text-[10px] text-emerald-500 font-semibold">Pod nadzorem celnym</span>
          </div>
          <div class="glass-card rounded-xl p-3 border border-white/10">
            <span class="text-[11px] text-slate-400 font-semibold block">Paczki WYDANE</span>
            <span id="t1-stat-released" class="text-xl font-mono font-extrabold text-blue-400 mt-1 block">0</span>
            <span class="text-[10px] text-blue-400 font-semibold">Wydane do odbiorcy</span>
          </div>
          <div class="glass-card rounded-xl p-3 border border-white/10">
            <span class="text-[11px] text-slate-400 font-semibold block">Status Synchronizacji</span>
            <span id="t1-stat-sync" class="text-xs font-mono font-bold text-amber-400 mt-1 block truncate">LOKALNY</span>
            <span id="t1-stat-pending" class="text-[10px] text-slate-500">0 oczekujących zmian</span>
          </div>
        </div>

        <!-- Filter & Search Toolbar -->
        <div class="flex flex-wrap items-center justify-between gap-3">
          <div class="flex items-center gap-2">
            <input type="text" id="t1-search" placeholder="Szukaj po numerze T1/MRN, przewoźniku, uwagach..." class="glass-input px-3 py-1.5 rounded-lg text-xs w-72">
            <select id="t1-filter-type" class="glass-input px-2.5 py-1.5 rounded-lg text-xs">
              <option value="ALL">Wszystkie typy</option>
              <option value="T1">T1</option>
              <option value="MRN">MRN</option>
              <option value="KK-NST">KK-NST</option>
            </select>
          </div>
          <div class="text-xs text-slate-400 font-mono">
            Wyświetlono: <span id="t1-match-count" class="text-white font-bold">0</span> dokumentów
          </div>
        </div>

        <div id="t1-documents-container" class="space-y-4"></div>
      </div>`;

// Shared Modals
const gateAndT1ModalsSnippet = `
  <!-- MODAL: GATE DELIVERY DOSSIER & ACTIONS -->
  <div id="gate-delivery-modal" class="hidden fixed inset-0 z-50 bg-black/80 backdrop-blur-sm flex items-center justify-center p-3 sm:p-4 overflow-y-auto">
    <div class="glass-panel border border-white/20 rounded-2xl max-w-2xl w-full p-5 sm:p-6 shadow-2xl space-y-4 my-auto">
      <div class="flex items-center justify-between border-b border-white/10 pb-3">
        <h3 id="gate-del-modal-title" class="text-sm font-bold text-white flex items-center gap-2">
          <i data-lucide="file-text" class="w-4 h-4 text-amber-400"></i>
          <span>Kartoteka Dostawy Gate CFS</span>
        </h3>
        <button onclick="closeModal('gate-delivery-modal')" class="text-slate-400 hover:text-white p-1 rounded-lg">
          <i data-lucide="x" class="w-5 h-5"></i>
        </button>
      </div>

      <form id="gate-del-form" class="space-y-4 text-xs">
        <input type="hidden" id="gate-del-id">
        <div class="grid grid-cols-1 sm:grid-cols-2 gap-3">
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Nr Referencyjny *</label>
            <input type="text" id="gate-del-ref" class="w-full glass-input rounded-xl px-3 py-2 font-mono" placeholder="DEL-2026-..." required>
          </div>
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Rodzaj Operacji *</label>
            <select id="gate-del-kind" class="w-full glass-input rounded-xl px-3 py-2 font-semibold">
              <option value="EXPORT">EXPORT (Eksport)</option>
              <option value="IMPORT">IMPORT (Import)</option>
              <option value="KRAJOWE">KRAJOWE</option>
              <option value="PRZESUNIECIE">PRZESUNIĘCIE</option>
            </select>
          </div>
        </div>

        <div class="grid grid-cols-1 sm:grid-cols-3 gap-3">
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Dostawca / Przewoźnik</label>
            <input type="text" id="gate-del-supplier" class="w-full glass-input rounded-xl px-3 py-2" placeholder="Dostawca...">
          </div>
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Zleceniodawca (Principal)</label>
            <input type="text" id="gate-del-principal" class="w-full glass-input rounded-xl px-3 py-2" placeholder="Klient / spedytor...">
          </div>
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Nr Bookingu</label>
            <input type="text" id="gate-del-booking" class="w-full glass-input rounded-xl px-3 py-2 font-mono" placeholder="BKG-...">
          </div>
        </div>

        <div class="grid grid-cols-1 sm:grid-cols-3 gap-3">
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Plik / HBL</label>
            <input type="text" id="gate-del-hbl" class="w-full glass-input rounded-xl px-3 py-2 font-mono" placeholder="HBL / File...">
          </div>
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Shipper (Nadawca)</label>
            <input type="text" id="gate-del-shipper" class="w-full glass-input rounded-xl px-3 py-2" placeholder="Shipper...">
          </div>
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Consignee (Odbiorca)</label>
            <input type="text" id="gate-del-consignee" class="w-full glass-input rounded-xl px-3 py-2" placeholder="Consignee...">
          </div>
        </div>

        <div class="grid grid-cols-2 sm:grid-cols-4 gap-3">
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Plan. Jednostki</label>
            <input type="number" id="gate-del-planned-units" min="0" class="w-full glass-input rounded-xl px-3 py-2" placeholder="0">
          </div>
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Waga brutto (kg)</label>
            <input type="number" step="0.1" id="gate-del-weight" class="w-full glass-input rounded-xl px-3 py-2" placeholder="kg">
          </div>
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Alejka / Strefa</label>
            <input type="text" id="gate-del-alley" class="w-full glass-input rounded-xl px-3 py-2 font-mono" placeholder="A1, B2...">
          </div>
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Rampa</label>
            <input type="text" id="gate-del-ramp" class="w-full glass-input rounded-xl px-3 py-2 font-mono" placeholder="Rampa 1...">
          </div>
        </div>

        <!-- Section: ADR -->
        <div class="border border-amber-500/30 rounded-xl p-3 bg-amber-500/5 space-y-2">
          <div class="flex items-center justify-between">
            <span class="font-bold text-amber-400 flex items-center gap-1.5 text-xs">
              <i data-lucide="alert-triangle" class="w-3.5 h-3.5"></i>
              <span>Towary Niebezpieczne (ADR)</span>
            </span>
            <span class="text-[10px] text-slate-400">Wypełnij jeśli dotyczy</span>
          </div>
          <div class="grid grid-cols-1 sm:grid-cols-3 gap-2">
            <input type="text" id="gate-del-adr-un" class="glass-input rounded-lg px-2.5 py-1.5 font-mono text-xs" placeholder="Kod UN (np. UN1263)">
            <input type="text" id="gate-del-adr-class" class="glass-input rounded-lg px-2.5 py-1.5 text-xs" placeholder="Klasa ADR (np. 3)">
            <input type="text" id="gate-del-adr-pg" class="glass-input rounded-lg px-2.5 py-1.5 text-xs" placeholder="Grupa pak. (np. II)">
          </div>
          <input type="text" id="gate-del-adr-notes" class="w-full glass-input rounded-lg px-2.5 py-1.5 text-xs" placeholder="Uwagi i ograniczenia ADR...">
        </div>

        <!-- Section: CIR & Seals -->
        <div class="grid grid-cols-1 sm:grid-cols-2 gap-3">
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Numery Plomb (oddzielone przecinkiem)</label>
            <input type="text" id="gate-del-seals" class="w-full glass-input rounded-xl px-3 py-2 font-mono" placeholder="PLB-001, PLB-002...">
          </div>
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Raport C.I.R. (Container Inspection)</label>
            <select id="gate-del-cir-status" class="w-full glass-input rounded-xl px-3 py-2 font-semibold">
              <option value="">Brak raportu</option>
              <option value="W_TOKU">W trakcie inspekcji</option>
              <option value="ZATWIERDZONY">Zatwierdzony (Bez uwag)</option>
              <option value="USZKODZENIE">Uszkodzenie kontenera</option>
            </select>
          </div>
        </div>

        <div>
          <label class="block text-slate-400 font-semibold mb-1">Notatki Dyspozytorskie</label>
          <textarea id="gate-del-notes" rows="2" class="w-full glass-input rounded-xl px-3 py-2 text-xs" placeholder="Wszelkie instrukcje rozładunku..."></textarea>
        </div>

        <div class="flex items-center justify-between pt-3 border-t border-white/10">
          <div class="flex items-center gap-2">
            <button type="button" id="gate-del-btn-report" class="px-3 py-2 rounded-xl bg-cyan-600/30 hover:bg-cyan-600/50 text-cyan-300 border border-cyan-500/40 font-bold transition">
              Raport 100%
            </button>
            <button type="button" id="gate-del-btn-close" class="px-3 py-2 rounded-xl bg-emerald-600/30 hover:bg-emerald-600/50 text-emerald-300 border border-emerald-500/40 font-bold transition">
              Zamknij dostawę
            </button>
          </div>
          <div class="flex items-center gap-2">
            <button type="button" onclick="closeModal('gate-delivery-modal')" class="px-3 py-2 rounded-xl bg-slate-800 text-slate-300 hover:bg-slate-700 font-semibold">
              Anuluj
            </button>
            <button type="submit" class="px-4 py-2 rounded-xl bg-blue-600 hover:bg-blue-500 text-white font-bold transition shadow-lg shadow-blue-600/30">
              Zapisz Dostawę
            </button>
          </div>
        </div>
      </form>
    </div>
  </div>

  <!-- MODAL: ADD STAGING UNIT WITH PRESETS -->
  <div id="gate-add-unit-modal" class="hidden fixed inset-0 z-50 bg-black/80 backdrop-blur-sm flex items-center justify-center p-3 sm:p-4">
    <div class="glass-panel border border-white/20 rounded-2xl max-w-md w-full p-5 sm:p-6 shadow-2xl space-y-4">
      <div class="flex items-center justify-between border-b border-white/10 pb-3">
        <h3 class="text-sm font-bold text-white flex items-center gap-2">
          <i data-lucide="layers" class="w-4 h-4 text-amber-400"></i>
          <span>Rejestracja Jednostki E-Brama</span>
        </h3>
        <button onclick="closeModal('gate-add-unit-modal')" class="text-slate-400 hover:text-white p-1 rounded-lg">
          <i data-lucide="x" class="w-5 h-5"></i>
        </button>
      </div>

      <form id="gate-add-unit-form" class="space-y-3 text-xs">
        <input type="hidden" id="gate-unit-del-id">
        <div>
          <label class="block text-slate-400 font-semibold mb-1">Dostawa Macierzysta</label>
          <div id="gate-unit-del-ref-label" class="px-3 py-1.5 rounded-lg bg-obsidian-900 border border-white/10 text-white font-mono font-bold">--</div>
        </div>

        <div>
          <label class="block text-slate-400 font-semibold mb-1">Kod Kreskowy / SSCC Jednostki *</label>
          <input type="text" id="gate-unit-code" class="w-full glass-input rounded-xl px-3 py-2 font-mono" placeholder="PLT-..." required>
        </div>

        <div>
          <label class="block text-slate-400 font-semibold mb-1">Preset Wymiarów</label>
          <div class="grid grid-cols-3 gap-1.5">
            <button type="button" onclick="setUnitDimensionsPreset(120, 80, 144, 'PALETA')" class="px-2 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-200 text-[11px] font-semibold">EUR 120x80</button>
            <button type="button" onclick="setUnitDimensionsPreset(120, 100, 160, 'PRZEMYSLOWA')" class="px-2 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-200 text-[11px] font-semibold">Przem. 120x100</button>
            <button type="button" onclick="setUnitDimensionsPreset(80, 60, 100, 'POLPALETA')" class="px-2 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-200 text-[11px] font-semibold">Półpaleta</button>
          </div>
        </div>

        <div class="grid grid-cols-3 gap-2">
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Dł. (cm)</label>
            <input type="number" id="gate-unit-len" class="w-full glass-input rounded-xl px-2.5 py-1.5 font-mono" placeholder="120">
          </div>
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Szer. (cm)</label>
            <input type="number" id="gate-unit-wid" class="w-full glass-input rounded-xl px-2.5 py-1.5 font-mono" placeholder="80">
          </div>
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Wys. (cm)</label>
            <input type="number" id="gate-unit-hgt" class="w-full glass-input rounded-xl px-2.5 py-1.5 font-mono" placeholder="144">
          </div>
        </div>

        <div class="grid grid-cols-2 gap-2">
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Waga brutto (kg)</label>
            <input type="number" step="0.1" id="gate-unit-weight" class="w-full glass-input rounded-xl px-3 py-2 font-mono" placeholder="np. 450">
          </div>
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Colli (kartony)</label>
            <input type="number" id="gate-unit-colli" min="1" value="1" class="w-full glass-input rounded-xl px-3 py-2 font-mono">
          </div>
        </div>

        <div class="grid grid-cols-2 gap-2">
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Lokacja / Alejka</label>
            <input type="text" id="gate-unit-loc" class="w-full glass-input rounded-xl px-3 py-2 font-mono" placeholder="A1-STAGING">
          </div>
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Nr Plomby</label>
            <input type="text" id="gate-unit-seal" class="w-full glass-input rounded-xl px-3 py-2 font-mono" placeholder="Opcjonalna">
          </div>
        </div>

        <div class="flex items-center justify-end gap-2 pt-3 border-t border-white/10">
          <button type="button" onclick="closeModal('gate-add-unit-modal')" class="px-3 py-2 rounded-xl bg-slate-800 text-slate-300 hover:bg-slate-700 font-semibold">Anuluj</button>
          <button type="submit" class="px-4 py-2 rounded-xl bg-amber-600 hover:bg-amber-500 text-white font-bold transition shadow-lg shadow-amber-600/30">Zarejestruj Jednostkę</button>
        </div>
      </form>
    </div>
  </div>

  <!-- MODAL: UNIT EDIT / QUARANTINE / ACTIONS -->
  <div id="gate-unit-modal" class="hidden fixed inset-0 z-50 bg-black/80 backdrop-blur-sm flex items-center justify-center p-3 sm:p-4">
    <div class="glass-panel border border-white/20 rounded-2xl max-w-md w-full p-5 sm:p-6 shadow-2xl space-y-4">
      <div class="flex items-center justify-between border-b border-white/10 pb-3">
        <h3 class="text-sm font-bold text-white flex items-center gap-2">
          <i data-lucide="layers" class="w-4 h-4 text-cyan-400"></i>
          <span>Zarządzanie Jednostką E-Brama</span>
        </h3>
        <button onclick="closeModal('gate-unit-modal')" class="text-slate-400 hover:text-white p-1 rounded-lg">
          <i data-lucide="x" class="w-5 h-5"></i>
        </button>
      </div>

      <div class="space-y-3 text-xs">
        <input type="hidden" id="edit-unit-id">
        <div class="flex items-center justify-between p-3 rounded-xl bg-obsidian-900 border border-white/10 font-mono">
          <div>
            <span class="text-slate-400 block text-[10px]">KOD JEDNOSTKI</span>
            <span id="edit-unit-code-label" class="text-white font-bold text-sm">--</span>
          </div>
          <div id="edit-unit-state-pill" class="px-2 py-0.5 rounded-full text-[10px] font-bold">--</div>
        </div>

        <div class="grid grid-cols-2 gap-2">
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Lokacja / Alejka</label>
            <input type="text" id="edit-unit-location" class="w-full glass-input rounded-xl px-3 py-2 font-mono">
          </div>
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Nr Plomby</label>
            <input type="text" id="edit-unit-seal" class="w-full glass-input rounded-xl px-3 py-2 font-mono">
          </div>
        </div>

        <div class="grid grid-cols-2 gap-2">
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Waga brutto (kg)</label>
            <input type="number" step="0.1" id="edit-unit-weight" class="w-full glass-input rounded-xl px-3 py-2 font-mono">
          </div>
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Paczki (Colli)</label>
            <input type="number" id="edit-unit-colli" min="1" class="w-full glass-input rounded-xl px-3 py-2 font-mono">
          </div>
        </div>

        <div class="border border-white/10 rounded-xl p-3 bg-white/5 space-y-2">
          <span class="font-bold text-white block">Status Kwarantanny / Blokada</span>
          <div id="edit-unit-block-info" class="text-[11px] text-slate-400">Brak blokady.</div>
          <div class="flex items-center gap-2 pt-1">
            <button type="button" id="edit-unit-btn-block" class="px-3 py-1.5 rounded-lg bg-rose-600/30 hover:bg-rose-600/50 text-rose-300 border border-rose-500/30 font-bold transition text-xs">
              Zablokuj (Kwarantanna)
            </button>
            <button type="button" id="edit-unit-btn-unblock" class="px-3 py-1.5 rounded-lg bg-emerald-600/30 hover:bg-emerald-600/50 text-emerald-300 border border-emerald-500/30 font-bold transition text-xs">
              Odblokuj
            </button>
          </div>
        </div>

        <div class="flex items-center justify-between pt-3 border-t border-white/10">
          <div class="flex items-center gap-2">
            <button type="button" id="edit-unit-btn-trace" class="px-3 py-2 rounded-xl bg-slate-800 text-cyan-400 hover:bg-slate-700 font-bold transition text-xs flex items-center gap-1">
              <i data-lucide="git-branch" class="w-3.5 h-3.5"></i>
              <span>Trace</span>
            </button>
            <button type="button" id="edit-unit-btn-remove" class="px-3 py-2 rounded-xl bg-rose-900/40 text-rose-400 hover:bg-rose-900/60 font-semibold text-xs">
              Usuń ze strefy
            </button>
          </div>
          <button type="button" id="edit-unit-btn-save" class="px-4 py-2 rounded-xl bg-blue-600 hover:bg-blue-500 text-white font-bold transition">
            Zapisz Zmiany
          </button>
        </div>
      </div>
    </div>
  </div>

  <!-- MODAL: UNIT TRACE HISTORY -->
  <div id="gate-trace-modal" class="hidden fixed inset-0 z-50 bg-black/80 backdrop-blur-sm flex items-center justify-center p-3 sm:p-4">
    <div class="glass-panel border border-white/20 rounded-2xl max-w-xl w-full p-5 sm:p-6 shadow-2xl space-y-4">
      <div class="flex items-center justify-between border-b border-white/10 pb-3">
        <h3 class="text-sm font-bold text-white flex items-center gap-2">
          <i data-lucide="git-branch" class="w-4 h-4 text-cyan-400"></i>
          <span>Historia Śledzenia Palety (Unit Trace)</span>
        </h3>
        <button onclick="closeModal('gate-trace-modal')" class="text-slate-400 hover:text-white p-1 rounded-lg">
          <i data-lucide="x" class="w-5 h-5"></i>
        </button>
      </div>
      <div id="gate-trace-content" class="space-y-3 text-xs max-h-[70vh] overflow-y-auto pr-1"></div>
    </div>
  </div>

  <!-- MODAL: CREATE DISPATCH TIR -->
  <div id="gate-dispatch-create-modal" class="hidden fixed inset-0 z-50 bg-black/80 backdrop-blur-sm flex items-center justify-center p-3 sm:p-4">
    <div class="glass-panel border border-white/20 rounded-2xl max-w-lg w-full p-5 sm:p-6 shadow-2xl space-y-4">
      <div class="flex items-center justify-between border-b border-white/10 pb-3">
        <h3 class="text-sm font-bold text-white flex items-center gap-2">
          <i data-lucide="send" class="w-4 h-4 text-purple-400"></i>
          <span>Nowe Wydanie TIR / Kontenerowe</span>
        </h3>
        <button onclick="closeModal('gate-dispatch-create-modal')" class="text-slate-400 hover:text-white p-1 rounded-lg">
          <i data-lucide="x" class="w-5 h-5"></i>
        </button>
      </div>

      <form id="gate-dispatch-create-form" class="space-y-3 text-xs">
        <div>
          <label class="block text-slate-400 font-semibold mb-1">Nr Referencyjny Wydania *</label>
          <input type="text" id="gate-disp-ref" class="w-full glass-input rounded-xl px-3 py-2 font-mono" placeholder="TIR-2026-..." required>
        </div>
        <div class="grid grid-cols-2 gap-2">
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Nr Rejestracyjny Pojazdu *</label>
            <input type="text" id="gate-disp-vehicle" class="w-full glass-input rounded-xl px-3 py-2 font-mono" placeholder="GD 12345" required>
          </div>
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Imię i Nazwisko Kierowcy *</label>
            <input type="text" id="gate-disp-driver" class="w-full glass-input rounded-xl px-3 py-2" placeholder="Jan Kowalski" required>
          </div>
        </div>
        <div class="grid grid-cols-2 gap-2">
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Rampa Wydaniowa</label>
            <input type="text" id="gate-disp-ramp" class="w-full glass-input rounded-xl px-3 py-2 font-mono" placeholder="Rampa 3">
          </div>
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Okno Czasowe Slotu</label>
            <select id="gate-disp-slot-hour" class="w-full glass-input rounded-xl px-3 py-2 font-semibold">
              <option value="6">06:00 - 08:00</option>
              <option value="8" selected>08:00 - 10:00</option>
              <option value="10">10:00 - 12:00</option>
              <option value="12">12:00 - 14:00</option>
              <option value="14">14:00 - 16:00</option>
              <option value="16">16:00 - 18:00</option>
              <option value="18">18:00 - 20:00</option>
              <option value="20">20:00 - 22:00</option>
            </select>
          </div>
        </div>

        <div>
          <label class="block text-slate-400 font-semibold mb-1">Przypisz Jednostki ze Strefy Buforowej (Kody oddzielone spacją lub nową linią)</label>
          <textarea id="gate-disp-codes-text" rows="3" class="w-full glass-input rounded-xl px-3 py-2 font-mono text-xs" placeholder="Wpisz lub wklej kody palet..."></textarea>
          <div id="gate-disp-staging-picker" class="mt-2 flex flex-wrap gap-1 max-h-32 overflow-y-auto p-1.5 rounded-lg bg-obsidian-900 border border-white/5"></div>
        </div>

        <div class="flex items-center justify-end gap-2 pt-3 border-t border-white/10">
          <button type="button" onclick="closeModal('gate-dispatch-create-modal')" class="px-3 py-2 rounded-xl bg-slate-800 text-slate-300 hover:bg-slate-700 font-semibold">Anuluj</button>
          <button type="submit" class="px-4 py-2 rounded-xl bg-purple-600 hover:bg-purple-500 text-white font-bold transition shadow-lg shadow-purple-600/30">Utwórz Wydanie</button>
        </div>
      </form>
    </div>
  </div>

  <!-- MODAL: DISPATCH LOAD / SCAN VERIFY / REOPEN -->
  <div id="gate-dispatch-load-modal" class="hidden fixed inset-0 z-50 bg-black/80 backdrop-blur-sm flex items-center justify-center p-3 sm:p-4">
    <div class="glass-panel border border-white/20 rounded-2xl max-w-xl w-full p-5 sm:p-6 shadow-2xl space-y-4">
      <div class="flex items-center justify-between border-b border-white/10 pb-3">
        <h3 id="gate-load-modal-title" class="text-sm font-bold text-white flex items-center gap-2">
          <i data-lucide="check-circle-2" class="w-4 h-4 text-purple-400"></i>
          <span>Załadunek TIR & Weryfikacja Skanem</span>
        </h3>
        <button onclick="closeModal('gate-dispatch-load-modal')" class="text-slate-400 hover:text-white p-1 rounded-lg">
          <i data-lucide="x" class="w-5 h-5"></i>
        </button>
      </div>

      <div class="space-y-3 text-xs">
        <input type="hidden" id="gate-load-dispatch-id">
        <div class="p-3 rounded-xl bg-obsidian-900 border border-white/10 space-y-2">
          <div class="flex items-center justify-between font-mono">
            <span class="text-slate-400">POSTĘP ZAŁADUNKU:</span>
            <span id="gate-load-progress-label" class="text-white font-bold">0 / 0 jednostek</span>
          </div>
          <div class="w-full h-2 rounded-full bg-slate-800 overflow-hidden">
            <div id="gate-load-progress-bar" class="h-full bg-gradient-to-r from-purple-500 to-pink-500 transition-all duration-300" style="width: 0%"></div>
          </div>
          <div class="flex items-center justify-between text-[11px] text-slate-400 font-mono">
            <span>Załadowana waga: <strong id="gate-load-weight-label" class="text-purple-400">0 kg</strong></span>
            <span id="gate-load-status-badge" class="px-2 py-0.5 rounded-full font-bold">W TOKU</span>
          </div>
        </div>

        <div class="flex items-center gap-2">
          <input type="text" id="gate-load-scan-input" placeholder="Zeskanuj lub wpisz kod palety..." class="flex-1 glass-input rounded-xl px-3 py-2 font-mono text-xs">
          <button type="button" id="gate-load-scan-btn" class="px-4 py-2 rounded-xl bg-purple-600 hover:bg-purple-500 text-white font-bold transition flex items-center gap-1.5 shrink-0">
            <i data-lucide="scan" class="w-4 h-4"></i>
            <span>Załaduj</span>
          </button>
        </div>

        <div id="gate-load-units-checklist" class="space-y-1.5 max-h-56 overflow-y-auto pr-1"></div>

        <div class="pt-3 border-t border-white/10 flex flex-col sm:flex-row items-center justify-between gap-2">
          <button type="button" id="gate-load-reopen-btn" class="w-full sm:w-auto px-3 py-2 rounded-xl bg-rose-600/30 hover:bg-rose-600/50 text-rose-300 border border-rose-500/30 font-bold transition text-xs">
            Otwórz ponownie wydanie
          </button>
          <div class="flex items-center gap-2 w-full sm:w-auto justify-end">
            <button type="button" onclick="closeModal('gate-dispatch-load-modal')" class="px-3 py-2 rounded-xl bg-slate-800 text-slate-300 hover:bg-slate-700 font-semibold">Zamknij</button>
            <button type="button" id="gate-load-complete-btn" class="px-4 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white font-bold transition shadow-lg shadow-emerald-600/30">
              Zakończ i Zamknij TIR
            </button>
          </div>
        </div>
      </div>
    </div>
  </div>

  <!-- MODAL: DRIVER CHECKIN / EDIT -->
  <div id="gate-driver-modal" class="hidden fixed inset-0 z-50 bg-black/80 backdrop-blur-sm flex items-center justify-center p-3 sm:p-4">
    <div class="glass-panel border border-white/20 rounded-2xl max-w-md w-full p-5 sm:p-6 shadow-2xl space-y-4">
      <div class="flex items-center justify-between border-b border-white/10 pb-3">
        <h3 id="gate-driver-modal-title" class="text-sm font-bold text-white flex items-center gap-2">
          <i data-lucide="user-plus" class="w-4 h-4 text-emerald-400"></i>
          <span>Meldunek Kierowcy na Bramie</span>
        </h3>
        <button onclick="closeModal('gate-driver-modal')" class="text-slate-400 hover:text-white p-1 rounded-lg">
          <i data-lucide="x" class="w-5 h-5"></i>
        </button>
      </div>

      <form id="gate-driver-form" class="space-y-3 text-xs">
        <input type="hidden" id="gate-driver-id">
        <div>
          <label class="block text-slate-400 font-semibold mb-1">Imię i Nazwisko Kierowcy *</label>
          <input type="text" id="gate-driver-name" class="w-full glass-input rounded-xl px-3 py-2" placeholder="Jan Kowalski" required>
        </div>
        <div class="grid grid-cols-2 gap-2">
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Firma Spedycyjna</label>
            <input type="text" id="gate-driver-company" class="w-full glass-input rounded-xl px-3 py-2" placeholder="Firma transportowa...">
          </div>
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Nr Rejestracyjny *</label>
            <input type="text" id="gate-driver-plate" class="w-full glass-input rounded-xl px-3 py-2 font-mono" placeholder="GD 12345" required>
          </div>
        </div>
        <div class="grid grid-cols-2 gap-2">
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Telefon</label>
            <input type="tel" id="gate-driver-phone" class="w-full glass-input rounded-xl px-3 py-2 font-mono" placeholder="+48 ...">
          </div>
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Nr Przepustki (Badge)</label>
            <input type="text" id="gate-driver-badge" class="w-full glass-input rounded-xl px-3 py-2 font-mono" placeholder="B-12">
          </div>
        </div>
        <div>
          <label class="block text-slate-400 font-semibold mb-1">Powiązana Dostawa (opcjonalnie)</label>
          <select id="gate-driver-delivery-select" class="w-full glass-input rounded-xl px-3 py-2 font-mono">
            <option value="">Brak powiązania</option>
          </select>
        </div>
        <div>
          <label class="block text-slate-400 font-semibold mb-1">Notatki dyspozytora</label>
          <input type="text" id="gate-driver-notes" class="w-full glass-input rounded-xl px-3 py-2" placeholder="Uwagi...">
        </div>

        <div class="flex items-center justify-end gap-2 pt-3 border-t border-white/10">
          <button type="button" onclick="closeModal('gate-driver-modal')" class="px-3 py-2 rounded-xl bg-slate-800 text-slate-300 hover:bg-slate-700 font-semibold">Anuluj</button>
          <button type="submit" class="px-4 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white font-bold transition shadow-lg shadow-emerald-600/30">Zapisz Meldunek</button>
        </div>
      </form>
    </div>
  </div>

  <!-- MODAL: PHOTO LIGHTBOX -->
  <div id="gate-photo-lightbox-modal" class="hidden fixed inset-0 z-50 bg-black/90 backdrop-blur-md flex items-center justify-center p-3 sm:p-4">
    <div class="glass-panel border border-white/20 rounded-2xl max-w-3xl w-full p-4 sm:p-5 shadow-2xl space-y-3">
      <div class="flex items-center justify-between border-b border-white/10 pb-2">
        <div>
          <h3 id="gate-photo-lightbox-title" class="text-sm font-bold text-white">Podgląd Zdjęcia Dowodowego</h3>
          <span id="gate-photo-lightbox-meta" class="text-xs text-slate-400 font-mono">--</span>
        </div>
        <button onclick="closeModal('gate-photo-lightbox-modal')" class="text-slate-400 hover:text-white p-1 rounded-lg">
          <i data-lucide="x" class="w-5 h-5"></i>
        </button>
      </div>
      <div class="relative bg-black/60 rounded-xl overflow-hidden flex items-center justify-center min-h-[300px] max-h-[65vh]">
        <img id="gate-photo-lightbox-img" src="" alt="Zdjęcie dowodowe" class="max-w-full max-h-[65vh] object-contain">
      </div>
      <div class="flex items-center justify-between pt-2">
        <span id="gate-photo-lightbox-badge" class="px-2.5 py-0.5 rounded-full text-xs font-bold font-mono">--</span>
        <button type="button" id="gate-photo-delete-btn" class="px-3 py-1.5 rounded-xl bg-rose-600/80 hover:bg-rose-600 text-white text-xs font-bold transition flex items-center gap-1.5">
          <i data-lucide="trash-2" class="w-3.5 h-3.5"></i>
          <span>Usuń zdjęcie</span>
        </button>
      </div>
    </div>
  </div>

  <!-- MODAL: T1 ADD DOCUMENT -->
  <div id="t1-add-modal" class="hidden fixed inset-0 z-50 bg-black/80 backdrop-blur-sm flex items-center justify-center p-3 sm:p-4">
    <div class="glass-panel border border-white/20 rounded-2xl max-w-md w-full p-5 sm:p-6 shadow-2xl space-y-4">
      <div class="flex items-center justify-between border-b border-white/10 pb-3">
        <h3 class="text-sm font-bold text-white flex items-center gap-2">
          <i data-lucide="file-check-2" class="w-4 h-4 text-cyan-400"></i>
          <span>Nowe Zgłoszenie Celne T1 / MRN</span>
        </h3>
        <button onclick="closeModal('t1-add-modal')" class="text-slate-400 hover:text-white p-1 rounded-lg">
          <i data-lucide="x" class="w-5 h-5"></i>
        </button>
      </div>

      <form id="t1-add-form" class="space-y-3 text-xs">
        <div>
          <label class="block text-slate-400 font-semibold mb-1">Numer Dokumentu Celnego *</label>
          <input type="text" id="t1-form-num" class="w-full glass-input rounded-xl px-3 py-2 font-mono" placeholder="26PL301010..." required>
        </div>
        <div class="grid grid-cols-2 gap-2">
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Rodzaj Dokumentu</label>
            <select id="t1-form-type" class="w-full glass-input rounded-xl px-3 py-2 font-semibold">
              <option value="T1">T1 (Tranzyt)</option>
              <option value="MRN">MRN</option>
              <option value="KK-NST">KK-NST</option>
            </select>
          </div>
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Przewoźnik</label>
            <select id="t1-form-carrier" class="w-full glass-input rounded-xl px-3 py-2 font-semibold">
              <option value="DHL">DHL Express</option>
              <option value="FEDEX">FedEx</option>
              <option value="UPS">UPS</option>
              <option value="INNE">Inny przewoźnik</option>
            </select>
          </div>
        </div>
        <div>
          <label class="block text-slate-400 font-semibold mb-1">Liczba Paczek w Zgłoszeniu (1–999) *</label>
          <input type="number" id="t1-form-count" min="1" max="999" value="1" class="w-full glass-input rounded-xl px-3 py-2 font-mono font-bold" required>
        </div>
        <div>
          <label class="block text-slate-400 font-semibold mb-1">Uwagi celne</label>
          <input type="text" id="t1-form-notes" class="w-full glass-input rounded-xl px-3 py-2" placeholder="Odprawa w toku, depozyt...">
        </div>

        <div class="flex items-center justify-end gap-2 pt-3 border-t border-white/10">
          <button type="button" onclick="closeModal('t1-add-modal')" class="px-3 py-2 rounded-xl bg-slate-800 text-slate-300 hover:bg-slate-700 font-semibold">Anuluj</button>
          <button type="submit" class="px-4 py-2 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white font-bold transition shadow-lg shadow-cyan-600/30">Dodaj Dokument</button>
        </div>
      </form>
    </div>
  </div>

  <!-- MODAL: T1 GROUP EDIT / BULK -->
  <div id="t1-group-modal" class="hidden fixed inset-0 z-50 bg-black/80 backdrop-blur-sm flex items-center justify-center p-3 sm:p-4">
    <div class="glass-panel border border-white/20 rounded-2xl max-w-md w-full p-5 sm:p-6 shadow-2xl space-y-4">
      <div class="flex items-center justify-between border-b border-white/10 pb-3">
        <h3 class="text-sm font-bold text-white flex items-center gap-2">
          <i data-lucide="edit-3" class="w-4 h-4 text-cyan-400"></i>
          <span>Edycja Grupy Dokumentu T1/MRN</span>
        </h3>
        <button onclick="closeModal('t1-group-modal')" class="text-slate-400 hover:text-white p-1 rounded-lg">
          <i data-lucide="x" class="w-5 h-5"></i>
        </button>
      </div>

      <div class="space-y-3 text-xs">
        <input type="hidden" id="t1-edit-group-id">
        <div>
          <label class="block text-slate-400 font-semibold mb-1">Numer Dokumentu Celnego</label>
          <input type="text" id="t1-edit-doc-num" class="w-full glass-input rounded-xl px-3 py-2 font-mono">
        </div>
        <div class="grid grid-cols-2 gap-2">
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Rodzaj</label>
            <select id="t1-edit-doc-type" class="w-full glass-input rounded-xl px-3 py-2 font-semibold">
              <option value="T1">T1</option>
              <option value="MRN">MRN</option>
              <option value="KK-NST">KK-NST</option>
            </select>
          </div>
          <div>
            <label class="block text-slate-400 font-semibold mb-1">Przewoźnik</label>
            <input type="text" id="t1-edit-carrier" class="w-full glass-input rounded-xl px-3 py-2">
          </div>
        </div>
        <div>
          <label class="block text-slate-400 font-semibold mb-1">Uwagi</label>
          <input type="text" id="t1-edit-notes" class="w-full glass-input rounded-xl px-3 py-2">
        </div>

        <div class="border border-white/10 rounded-xl p-3 bg-white/5 space-y-2">
          <span class="font-bold text-white block">Masowa Zmiana Statusu Wszystkich Paczek Grupy</span>
          <div class="flex items-center gap-2">
            <button type="button" id="t1-btn-bulk-stock" class="flex-1 px-3 py-2 rounded-xl bg-emerald-600/30 hover:bg-emerald-600/50 text-emerald-300 border border-emerald-500/40 font-bold transition text-xs">
              Wszystkie W MAGAZYNIE
            </button>
            <button type="button" id="t1-btn-bulk-release" class="flex-1 px-3 py-2 rounded-xl bg-blue-600/30 hover:bg-blue-600/50 text-blue-300 border border-blue-500/40 font-bold transition text-xs">
              Wszystkie WYDANE
            </button>
          </div>
        </div>

        <div class="flex items-center justify-between pt-3 border-t border-white/10">
          <button type="button" id="t1-btn-delete-group" class="px-3 py-2 rounded-xl bg-rose-900/40 text-rose-400 hover:bg-rose-900/60 font-semibold text-xs">
            Usuń Zgłoszenie
          </button>
          <div class="flex items-center gap-2">
            <button type="button" onclick="closeModal('t1-group-modal')" class="px-3 py-2 rounded-xl bg-slate-800 text-slate-300 hover:bg-slate-700 font-semibold">Anuluj</button>
            <button type="button" id="t1-btn-save-group" class="px-4 py-2 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white font-bold transition">Zapisz Zmiany</button>
          </div>
        </div>
      </div>
    </div>
  </div>`;

// 1. PATCH admin_panel.html
console.log("Checking admin_panel.html...");
let adminHtml = fs.readFileSync(adminPanelPath, "utf8");

if (!adminHtml.includes('id="tab-view-gate"')) {
  console.log("Patching admin_panel.html...");
  const navTarget = `<a href="/audyt.pdf" target="_blank"`;
  assert.ok(adminHtml.includes(navTarget), "admin_panel.html must contain audyt.pdf link");
  adminHtml = adminHtml.replace(navTarget, navButtons + "\n      " + navTarget);

  const mainTarget = `</main>`;
  assert.ok(adminHtml.includes(mainTarget), "admin_panel.html must contain </main>");
  adminHtml = adminHtml.replace(mainTarget, gateAndT1ContentSnippet + "\n\n    " + mainTarget);

  const modalTarget = `<!-- MODAL: ADD / EDIT PACKAGE -->`;
  assert.ok(adminHtml.includes(modalTarget), "admin_panel.html must contain package-modal");
  adminHtml = adminHtml.replace(modalTarget, gateAndT1ModalsSnippet + "\n\n  " + modalTarget);

  const scriptTarget = `  </script>\n</body>`;
  assert.ok(adminHtml.includes(scriptTarget), "admin_panel.html must contain closing script tag");
  const jsInjection = `\n    // Gate CFS & T1 Engine\n` + clientJs + `\n\n    // Bootstrap Gate & T1 Engine\n    window.addEventListener('load', () => {\n      setTimeout(() => {\n        if (typeof window.initGateAndT1Engine === 'function') window.initGateAndT1Engine();\n      }, 200);\n    });\n`;
  adminHtml = adminHtml.replace(scriptTarget, jsInjection + "\n" + scriptTarget);

  fs.writeFileSync(adminPanelPath, adminHtml, "utf8");
  console.log("admin_panel.html successfully patched!");
} else {
  console.log("admin_panel.html already has Gate & T1 elements.");
}

// 2. PATCH KapiKluska_Web_Admin_Standalone.html
console.log("Checking KapiKluska_Web_Admin_Standalone.html...");
let standaloneHtml = fs.readFileSync(standalonePanelPath, "utf8");

if (!standaloneHtml.includes('id="tab-view-gate"')) {
  console.log("Patching KapiKluska_Web_Admin_Standalone.html...");
  const headerCenterTarget = `</div>\n      </div>\n\n      <!-- RIGHT: Actions, Sound & Operator -->`;
  const lanButton = `        <button id="lan-config-btn" title="Konfiguracja połączenia LAN z telefonem Android" class="hidden sm:flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-obsidian-900/80 hover:bg-slate-800 border border-white/10 text-xs font-mono text-cyan-400 transition">
          <i data-lucide="wifi" class="w-3.5 h-3.5"></i>
          <span id="lan-ip-label">Połącz z telefonem (LAN)</span>
        </button>`;

  if (standaloneHtml.includes(headerCenterTarget)) {
    standaloneHtml = standaloneHtml.replace(headerCenterTarget, lanButton + "\n      " + headerCenterTarget);
  }

  const navCloseTarget = `</nav>`;
  assert.ok(standaloneHtml.includes(navCloseTarget), "standalone must contain </nav>");
  standaloneHtml = standaloneHtml.replace(navCloseTarget, navButtons + "\n    " + navCloseTarget);

  assert.ok(standaloneHtml.includes(`</main>`), "standalone must contain </main>");
  standaloneHtml = standaloneHtml.replace(`</main>`, gateAndT1ContentSnippet + "\n\n    </main>");

  const standaloneModalTarget = `<!-- MODAL: ADD / EDIT PACKAGE -->`;
  assert.ok(standaloneHtml.includes(standaloneModalTarget), "standalone must contain package modal");
  standaloneHtml = standaloneHtml.replace(standaloneModalTarget, gateAndT1ModalsSnippet + "\n\n  " + standaloneModalTarget);

  const lanLogicSnippet = `
    // Standalone LAN Live Link handler
    function checkLanLiveConnection() {
      const lanUrl = localStorage.getItem('kapi_wms_lan_url');
      const label = document.getElementById('lan-ip-label');
      if (lanUrl && label) {
        label.innerText = 'LAN: ' + lanUrl.replace(/^https?:\\/\\//, '');
      }

      const base = getEffectiveApiBase();
      if (!base && !window.location.protocol.startsWith('http')) {
        return Promise.resolve(false);
      }

      return fetch((base ? base : '') + '/api/status', { method: 'GET', headers: { 'Accept': 'application/json' } })
        .then(r => r.json())
        .then(st => {
          if (st && st.status === 'OK') {
            setConnectionStatus('LAN', 'Serwer LAN (Live)');
            fetchFromHttpServer(false);
            if (typeof window.refreshGateAndT1Data === 'function') window.refreshGateAndT1Data(true);
            return true;
          }
          return false;
        })
        .catch(() => false);
    }

    const lanBtn = document.getElementById('lan-config-btn');
    if (lanBtn) {
      lanBtn.addEventListener('click', () => {
        const cur = localStorage.getItem('kapi_wms_lan_url') || 'http://192.168.1.100:8080';
        const res = prompt('Wpisz adres IP telefonu z portem 8080 (np. http://192.168.1.123:8080):', cur);
        if (res !== null) {
          if (res.trim()) {
            localStorage.setItem('kapi_wms_lan_url', res.trim());
            showToast('Ustawiono adres LAN: ' + res.trim(), 'success');
            checkLanLiveConnection();
          } else {
            localStorage.removeItem('kapi_wms_lan_url');
            showToast('Usunięto połączenie LAN. Przełączono na Firebase / lokalny bufor.', 'info');
            initFirebaseCompat();
          }
        }
      });
    }
`;

  const statusFuncTarget = `function setConnectionStatus(status, label) {`;
  const statusLanCase = `function setConnectionStatus(status, label) {
      if (status === 'LAN') {
        const dot = document.getElementById('net-status-dot');
        const text = document.getElementById('net-status-text');
        if (dot) dot.className = "w-2 h-2 rounded-full bg-emerald-400 live-pulse shadow-[0_0_8px_#10b981]";
        if (text) {
          text.innerText = label || "Serwer LAN (Live)";
          text.className = "text-emerald-400 font-bold uppercase tracking-wider text-[11px]";
        }
        connectionType = status;
        return;
      }`;
  standaloneHtml = standaloneHtml.replace(statusFuncTarget, statusLanCase);

  const standaloneScriptTarget = `  </script>\n</body>`;
  assert.ok(standaloneHtml.includes(standaloneScriptTarget), "standalone must contain closing script tag");

  const standaloneJsInjection = `\n    // Gate CFS & T1 Engine\n` + clientJs + `\n\n` + lanLogicSnippet + `\n\n    // Bootstrap Gate & T1 Engine in Standalone\n    window.addEventListener('load', () => {\n      checkLanLiveConnection();\n      setInterval(checkLanLiveConnection, 5000);\n      setTimeout(() => {\n        if (typeof window.initGateAndT1Engine === 'function') window.initGateAndT1Engine();\n      }, 300);\n    });\n`;
  standaloneHtml = standaloneHtml.replace(standaloneScriptTarget, standaloneJsInjection + "\n" + standaloneScriptTarget);

  fs.writeFileSync(standalonePanelPath, standaloneHtml, "utf8");
  console.log("KapiKluska_Web_Admin_Standalone.html successfully patched!");
} else {
  console.log("KapiKluska_Web_Admin_Standalone.html already has Gate & T1 elements.");
}

console.log("ALL PATCHES APPLIED SUCCESSFULLY!");
