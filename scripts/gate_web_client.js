// Gate CFS and T1 Customs Client-Side Engine for Control Tower
(function() {
  window.gateState = null;
  window.t1State = null;
  window.currentGateSubTab = 'deliveries';

  function getApiBase() {
    if (window.AndroidBridge) return '';
    const lanConfig = localStorage.getItem('kapi_wms_lan_url');
    if (lanConfig && lanConfig.trim().length > 0) {
      return lanConfig.trim().replace(/\/+$/, '');
    }
    if (window.location.protocol.startsWith('http')) {
      return window.location.origin;
    }
    return '';
  }
  window.getEffectiveApiBase = getApiBase;

  // Safe string escape
  function esc(s) {
    if (s === null || s === undefined) return '';
    return String(s)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#039;');
  }
  window.safeEsc = esc;

  // Global modal opener/closer
  window.openModal = function(id) {
    const el = document.getElementById(id);
    if (el) {
      el.classList.remove('hidden');
      if (typeof window.safeCreateIcons === 'function') window.safeCreateIcons();
    }
  };
  window.closeModal = function(id) {
    const el = document.getElementById(id);
    if (el) el.classList.add('hidden');
  };

  // Resolve photo URL (AndroidBridge data URL vs HTTP binary)
  window.resolveGatePhotoSrc = function(photoId) {
    if (!photoId) return '';
    if (window.AndroidBridge && typeof window.AndroidBridge.getGatePhotoDataUrl === 'function') {
      try {
        const dUrl = window.AndroidBridge.getGatePhotoDataUrl(photoId);
        if (dUrl && dUrl.startsWith('data:image')) return dUrl;
      } catch (e) {
        console.warn('Bridge photo fetch warning:', e);
      }
    }
    const base = getApiBase();
    return (base ? base : '') + '/api/gate/photo?id=' + encodeURIComponent(photoId);
  };

  // Perform Gate Action
  window.callGateAction = function(action, payload) {
    const p = payload || {};
    if (window.AndroidBridge && typeof window.AndroidBridge.performGateAction === 'function') {
      try {
        const resStr = window.AndroidBridge.performGateAction(action, JSON.stringify(p));
        const res = JSON.parse(resStr || '{}');
        if (!res.ok) {
          if (window.AudioEngine && window.AudioEngine.playError) window.AudioEngine.playError();
          if (typeof window.showToast === 'function') window.showToast(res.message || 'Błąd operacji Gate', 'error');
          return Promise.reject(new Error(res.message));
        }
        if (window.AudioEngine && window.AudioEngine.playSuccess) window.AudioEngine.playSuccess();
        if (typeof window.showToast === 'function') window.showToast(res.message || 'Operacja Gate wykonana', 'success');
        window.refreshGateAndT1Data(true);
        return Promise.resolve(res);
      } catch (err) {
        if (window.AudioEngine && window.AudioEngine.playError) window.AudioEngine.playError();
        if (typeof window.showToast === 'function') window.showToast('Błąd AndroidBridge Gate: ' + err.message, 'error');
        return Promise.reject(err);
      }
    }

    const base = getApiBase();
    return fetch((base ? base : '') + '/api/gate/action', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ action: action, ...p })
    })
    .then(r => r.json())
    .then(res => {
      if (!res.ok) {
        if (window.AudioEngine && window.AudioEngine.playError) window.AudioEngine.playError();
        if (typeof window.showToast === 'function') window.showToast(res.message || 'Błąd operacji Gate', 'error');
        throw new Error(res.message);
      }
      if (window.AudioEngine && window.AudioEngine.playSuccess) window.AudioEngine.playSuccess();
      if (typeof window.showToast === 'function') window.showToast(res.message || 'Operacja Gate wykonana', 'success');
      window.refreshGateAndT1Data(true);
      return res;
    })
    .catch(err => {
      if (window.AudioEngine && window.AudioEngine.playError) window.AudioEngine.playError();
      if (typeof window.showToast === 'function') window.showToast('Błąd serwera Gate: ' + err.message, 'error');
      throw err;
    });
  };

  // Perform T1 Action
  window.callT1Action = function(action, payload) {
    const p = payload || {};
    if (window.AndroidBridge && typeof window.AndroidBridge.performT1Action === 'function') {
      try {
        const resStr = window.AndroidBridge.performT1Action(action, JSON.stringify(p));
        const res = JSON.parse(resStr || '{}');
        if (!res.ok) {
          if (window.AudioEngine && window.AudioEngine.playError) window.AudioEngine.playError();
          if (typeof window.showToast === 'function') window.showToast(res.message || 'Błąd operacji T1', 'error');
          return Promise.reject(new Error(res.message));
        }
        if (window.AudioEngine && window.AudioEngine.playSuccess) window.AudioEngine.playSuccess();
        if (typeof window.showToast === 'function') window.showToast(res.message || 'Operacja T1 wykonana', 'success');
        window.refreshGateAndT1Data(true);
        return Promise.resolve(res);
      } catch (err) {
        if (window.AudioEngine && window.AudioEngine.playError) window.AudioEngine.playError();
        if (typeof window.showToast === 'function') window.showToast('Błąd AndroidBridge T1: ' + err.message, 'error');
        return Promise.reject(err);
      }
    }

    const base = getApiBase();
    return fetch((base ? base : '') + '/api/t1/action', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ action: action, ...p })
    })
    .then(r => r.json())
    .then(res => {
      if (!res.ok) {
        if (window.AudioEngine && window.AudioEngine.playError) window.AudioEngine.playError();
        if (typeof window.showToast === 'function') window.showToast(res.message || 'Błąd operacji T1', 'error');
        throw new Error(res.message);
      }
      if (window.AudioEngine && window.AudioEngine.playSuccess) window.AudioEngine.playSuccess();
      if (typeof window.showToast === 'function') window.showToast(res.message || 'Operacja T1 wykonana', 'success');
      window.refreshGateAndT1Data(true);
      return res;
    })
    .catch(err => {
      if (window.AudioEngine && window.AudioEngine.playError) window.AudioEngine.playError();
      if (typeof window.showToast === 'function') window.showToast('Błąd serwera T1: ' + err.message, 'error');
      throw err;
    });
  };

  // Preset dimension handler
  window.setUnitDimensionsPreset = function(l, w, h, type) {
    const lenInput = document.getElementById('gate-unit-len');
    const widInput = document.getElementById('gate-unit-wid');
    const hgtInput = document.getElementById('gate-unit-hgt');
    if (lenInput) lenInput.value = l;
    if (widInput) widInput.value = w;
    if (hgtInput) hgtInput.value = h;
  };

  // Refresh Gate and T1 Data
  window.refreshGateAndT1Data = function(silent) {
    let gatePromise = null;
    if (window.AndroidBridge && typeof window.AndroidBridge.getGateStateJson === 'function') {
      try {
        const json = window.AndroidBridge.getGateStateJson();
        window.gateState = JSON.parse(json || '{}');
        gatePromise = Promise.resolve(window.gateState);
      } catch (e) {
        console.warn('Bridge Gate parse error:', e);
      }
    }
    if (!gatePromise) {
      const base = getApiBase();
      if (base || window.location.protocol.startsWith('http')) {
        gatePromise = fetch((base ? base : '') + '/api/gate/state')
          .then(r => r.json())
          .then(data => { window.gateState = data; return data; })
          .catch(e => { console.warn('HTTP Gate state fetch error:', e); return null; });
      }
    }

    let t1Promise = null;
    if (window.AndroidBridge && typeof window.AndroidBridge.getT1StateJson === 'function') {
      try {
        const json = window.AndroidBridge.getT1StateJson();
        window.t1State = JSON.parse(json || '{}');
        t1Promise = Promise.resolve(window.t1State);
      } catch (e) {
        console.warn('Bridge T1 parse error:', e);
      }
    }
    if (!t1Promise) {
      const base = getApiBase();
      if (base || window.location.protocol.startsWith('http')) {
        t1Promise = fetch((base ? base : '') + '/api/t1')
          .then(r => r.json())
          .then(data => { window.t1State = data; return data; })
          .catch(e => { console.warn('HTTP T1 state fetch error:', e); return null; });
      }
    }

    Promise.all([gatePromise, t1Promise]).then(([g, t]) => {
      if (window.gateState) {
        renderGateView();
      }
      if (window.t1State) {
        renderT1View();
      }
      if (!silent && typeof window.showToast === 'function') {
        window.showToast('Odświeżono dane Gate & T1', 'info');
      }
    });
  };

  function renderGateView() {
    const s = window.gateState;
    if (!s) return;

    // Update Nav Badge
    const alertCount = (s.stats ? (s.stats.agingAlertUnits || 0) + (s.stats.blockedUnits || 0) + (s.stats.delayedDeliveries || 0) : 0);
    const navBadge = document.getElementById('nav-gate-badge');
    if (navBadge) {
      if (alertCount > 0) {
        navBadge.innerText = alertCount;
        navBadge.classList.remove('hidden');
      } else {
        navBadge.classList.add('hidden');
      }
    }

    // Sub-counts
    const delCount = (s.deliveries || []).length;
    const dispCount = (s.dispatches || []).length;
    const unitsCount = (s.units || []).length;
    const driversCount = (s.drivers || []).length;
    const photosCount = (s.photos || []).length;

    const elSubDel = document.getElementById('sub-del-count');
    const elSubDisp = document.getElementById('sub-disp-count');
    const elSubUnits = document.getElementById('sub-units-count');
    const elSubDrivers = document.getElementById('sub-drivers-count');
    const elSubPhotos = document.getElementById('sub-photos-count');

    if (elSubDel) elSubDel.innerText = delCount;
    if (elSubDisp) elSubDisp.innerText = dispCount;
    if (elSubUnits) elSubUnits.innerText = unitsCount;
    if (elSubDrivers) elSubDrivers.innerText = driversCount;
    if (elSubPhotos) elSubPhotos.innerText = photosCount;

    // Render KPI Strip
    if (s.stats) {
      const openDelEl = document.getElementById('gate-kpi-open-del');
      const closedDelEl = document.getElementById('gate-kpi-closed-del');
      const slaBadgeEl = document.getElementById('gate-kpi-sla-badge');
      if (openDelEl) openDelEl.innerText = s.stats.openDeliveries || 0;
      if (closedDelEl) closedDelEl.innerText = '/ ' + (s.stats.closedDeliveries || 0) + ' zamkn.';
      if (slaBadgeEl && s.kpi) {
        slaBadgeEl.innerText = 'SLA ' + (s.kpi.onTimePercent || 100) + '% na czas';
        slaBadgeEl.className = (s.kpi.onTimePercent || 100) >= 90
          ? 'text-[10px] font-bold text-emerald-400 mt-0.5 block'
          : 'text-[10px] font-bold text-rose-400 mt-0.5 block';
      }

      const stagingEl = document.getElementById('gate-kpi-staging-units');
      const blockedEl = document.getElementById('gate-kpi-blocked-units');
      if (stagingEl) stagingEl.innerText = s.stats.stagingUnits || 0;
      if (blockedEl) {
        const blk = s.stats.blockedUnits || 0;
        blockedEl.innerText = blk + ' kwarantanna';
        blockedEl.className = blk > 0 ? 'text-[10px] font-bold text-rose-400 mt-0.5 block' : 'text-[10px] font-bold text-slate-500 mt-0.5 block';
      }

      const openDispEl = document.getElementById('gate-kpi-open-disp');
      if (openDispEl) openDispEl.innerText = s.stats.openDispatches || 0;

      const activeDrvEl = document.getElementById('gate-kpi-active-drivers');
      const avgDwellEl = document.getElementById('gate-kpi-avg-dwell');
      if (activeDrvEl) activeDrvEl.innerText = s.stats.activeDrivers || 0;
      if (avgDwellEl && s.kpi) avgDwellEl.innerText = 'Śr. dwell: ' + (s.kpi.avgDriverDwellMinutes || 0) + ' min';

      const devPctEl = document.getElementById('gate-kpi-devanning-pct');
      const devRatioEl = document.getElementById('gate-kpi-devanning-ratio');
      if (s.dashboardSummary) {
        if (devPctEl) devPctEl.innerText = (s.dashboardSummary.devanningPercent || 0) + '%';
        if (devRatioEl) devRatioEl.innerText = (s.dashboardSummary.devanningCompletedCount || 0) + ' / ' + (s.dashboardSummary.devanningTotalCount || 0) + ' rozładowano';
      }

      const photosCountEl = document.getElementById('gate-kpi-photos-count');
      const syncPendingEl = document.getElementById('gate-kpi-sync-pending');
      if (photosCountEl) photosCountEl.innerText = s.stats.totalPhotos || 0;
      if (syncPendingEl) syncPendingEl.innerText = (s.stats.pendingSyncCount || 0) + ' do wysłania';
    }

    // Render Alert Banners
    renderGateAlertBanners(s.dashboardSummary);

    // Render current active subview
    if (window.currentGateSubTab === 'deliveries') renderDeliveriesSubView();
    else if (window.currentGateSubTab === 'dispatches') renderDispatchesSubView();
    else if (window.currentGateSubTab === 'units') renderUnitsSubView();
    else if (window.currentGateSubTab === 'drivers') renderDriversSubView();
    else if (window.currentGateSubTab === 'photos') renderPhotosSubView();

    if (typeof window.safeCreateIcons === 'function') window.safeCreateIcons();
  }

  function renderGateAlertBanners(sum) {
    const c = document.getElementById('gate-alert-banners');
    if (!c) return;
    if (!sum) { c.classList.add('hidden'); c.innerHTML = ''; return; }

    const dupes = sum.duplicateBookingAlerts || [];
    const unrep = sum.unreportedExportAlerts || [];
    if (dupes.length === 0 && unrep.length === 0) {
      c.classList.add('hidden');
      c.innerHTML = '';
      return;
    }

    c.classList.remove('hidden');
    let html = '';
    dupes.forEach(d => {
      html += `<div class="p-3 rounded-xl bg-amber-500/15 border border-amber-500/40 text-amber-200 text-xs flex items-center justify-between gap-3 shadow-lg">
        <div class="flex items-center gap-2">
          <i data-lucide="alert-triangle" class="w-4 h-4 text-amber-400 shrink-0"></i>
          <span><strong>Uwaga Duplikat:</strong> Booking <code>${esc(d.bookingRef)}</code> (${esc(d.principalOrSupplier)}) występuje <strong>${d.occurrences} razy</strong> w otwartych dostawach.</span>
        </div>
        <button onclick="filterDeliveriesBySearch('${esc(d.bookingRef)}')" class="px-2.5 py-1 rounded-lg bg-amber-500/30 hover:bg-amber-500/50 text-white font-bold text-[11px] shrink-0">Pokaż dostawy</button>
      </div>`;
    });
    unrep.forEach(u => {
      html += `<div class="p-3 rounded-xl bg-rose-500/15 border border-rose-500/40 text-rose-200 text-xs flex items-center justify-between gap-3 shadow-lg">
        <div class="flex items-center gap-2">
          <i data-lucide="alert-circle" class="w-4 h-4 text-rose-400 shrink-0"></i>
          <span><strong>Brak Raportu 100%:</strong> Dostawa <strong>${esc(u.reference)}</strong> (${esc(u.bookingRef || 'Brak bookingu')}) zakończona, lecz nie przekazano raportu do administracji.</span>
        </div>
        <button onclick="openDeliveryDossierModal('${esc(u.deliveryId)}')" class="px-2.5 py-1 rounded-lg bg-rose-600 hover:bg-rose-500 text-white font-bold text-[11px] shrink-0">Raportuj</button>
      </div>`;
    });
    c.innerHTML = html;
  }

  window.filterDeliveriesBySearch = function(txt) {
    const input = document.getElementById('gate-del-search');
    if (input) input.value = txt;
    switchGateSubTab('deliveries');
    renderDeliveriesSubView();
  };

  // Subview 1: Deliveries
  function renderDeliveriesSubView() {
    const c = document.getElementById('gate-deliveries-list');
    if (!c || !window.gateState) return;

    const query = (document.getElementById('gate-del-search') ? document.getElementById('gate-del-search').value : '').toLowerCase().trim();
    const kindFilter = document.getElementById('gate-del-filter-kind') ? document.getElementById('gate-del-filter-kind').value : 'ALL';
    const statusFilter = document.getElementById('gate-del-filter-status') ? document.getElementById('gate-del-filter-status').value : 'OPEN';

    let list = (window.gateState.deliveries || []).slice();
    if (kindFilter !== 'ALL') {
      list = list.filter(d => d.kind === kindFilter);
    }
    if (statusFilter === 'OPEN') {
      list = list.filter(d => !d.closedAt);
    } else if (statusFilter === 'CLOSED') {
      list = list.filter(d => !!d.closedAt);
    }

    if (query) {
      list = list.filter(d => {
        return (d.reference || '').toLowerCase().includes(query) ||
               (d.bookingRef || '').toLowerCase().includes(query) ||
               (d.fileHbl || '').toLowerCase().includes(query) ||
               (d.supplier || '').toLowerCase().includes(query) ||
               (d.principal || '').toLowerCase().includes(query) ||
               (d.alley || '').toLowerCase().includes(query);
      });
    }

    const matchEl = document.getElementById('gate-del-match-count');
    if (matchEl) matchEl.innerText = list.length;

    if (list.length === 0) {
      c.innerHTML = `<div class="col-span-full py-12 text-center text-slate-500 text-xs font-mono">Brak dostaw spełniających wybrane kryteria wyszukiwania.</div>`;
      return;
    }

    let html = '';
    list.forEach(d => {
      const isClosed = !!d.closedAt;
      const isDelayed = d.slaStatus === 'DELAYED';
      const isWarning = d.slaStatus === 'WARNING';
      const slaColor = isDelayed ? 'bg-rose-500/20 text-rose-300 border-rose-500/40' : (isWarning ? 'bg-amber-500/20 text-amber-300 border-amber-500/40' : 'bg-emerald-500/20 text-emerald-300 border-emerald-500/40');

      html += `<div class="glass-card rounded-2xl p-4 border ${isClosed ? 'border-white/5 opacity-80' : 'border-white/10'} space-y-3 shadow-lg flex flex-col justify-between">
        <div>
          <!-- Header: Ref & Kind -->
          <div class="flex items-start justify-between gap-2">
            <div>
              <div class="flex items-center gap-2">
                <span class="font-extrabold text-sm text-white font-mono">${esc(d.reference)}</span>
                <span class="px-2 py-0.5 rounded-full text-[10px] font-bold ${d.kind === 'EXPORT' ? 'bg-blue-500/20 text-blue-300 border border-blue-500/30' : 'bg-purple-500/20 text-purple-300 border border-purple-500/30'}">${esc(d.kind)}</span>
              </div>
              <p class="text-xs text-slate-400 mt-0.5 font-medium">${esc(d.supplier || 'Dostawca nieznany')}</p>
            </div>
            <span class="px-2 py-0.5 rounded-full text-[10px] font-bold border ${slaColor}">${esc(d.slaLabel || 'Na czas')}</span>
          </div>

          <!-- Metadata Tags -->
          <div class="grid grid-cols-2 gap-2 text-[11px] font-mono pt-1 text-slate-300">
            <div>Booking: <strong class="text-cyan-400">${esc(d.bookingRef || '—')}</strong></div>
            <div>HBL / File: <strong class="text-slate-200">${esc(d.fileHbl || '—')}</strong></div>
            <div>Zleceniodawca: <span class="text-slate-300">${esc(d.principal || '—')}</span></div>
            <div>Jednostki: <strong class="text-amber-400">${d.actualUnits || 0}</strong> / ${d.plannedUnits || 0}</div>
            <div>Rampa: <strong class="text-white">${esc(d.ramp || 'Nieprzypisana')}</strong></div>
            <div>Alejka: <strong class="text-cyan-300">${esc(d.alley || '—')}</strong></div>
          </div>

          <!-- ADR and CIR Badges -->
          <div class="flex flex-wrap gap-1.5 pt-1">
            ${d.hasAdr ? `<span class="px-2 py-0.5 rounded-md text-[10px] font-extrabold bg-amber-500/30 text-amber-200 border border-amber-500/40">ADR: ${esc(d.adrBadge || 'KOD')}</span>` : ''}
            ${d.cirStatus ? `<span class="px-2 py-0.5 rounded-md text-[10px] font-bold bg-cyan-500/20 text-cyan-300 border border-cyan-500/30">CIR: ${esc(d.cirStatus)}</span>` : ''}
            ${d.reportSentAt ? `<span class="px-2 py-0.5 rounded-md text-[10px] font-bold bg-emerald-500/20 text-emerald-300 border border-emerald-500/30">Raport 100% Wysłany</span>` : ''}
            ${d.photosCount > 0 ? `<span class="px-2 py-0.5 rounded-md text-[10px] font-semibold bg-white/10 text-slate-300 flex items-center gap-1"><i data-lucide="camera" class="w-3 h-3 text-pink-400"></i>${d.photosCount} zdjęć</span>` : ''}
          </div>
        </div>

        <!-- Action Buttons -->
        <div class="pt-3 border-t border-white/10 flex flex-wrap items-center justify-between gap-1.5 text-xs">
          <div class="flex items-center gap-1">
            <button onclick="openDeliveryDossierModal('${esc(d.id)}')" class="px-2.5 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-200 border border-white/10 font-bold transition flex items-center gap-1" title="Kartoteka i edycja">
              <i data-lucide="edit-3" class="w-3 h-3 text-amber-400"></i>
              <span>Dossier</span>
            </button>
            <button onclick="openAddUnitModal('${esc(d.id)}', '${esc(d.reference)}')" class="px-2.5 py-1.5 rounded-lg bg-amber-600/30 hover:bg-amber-600/50 text-amber-300 border border-amber-500/30 font-bold transition flex items-center gap-1" title="Dodaj paletę">
              <i data-lucide="plus" class="w-3 h-3"></i>
              <span>+ Jednostka</span>
            </button>
          </div>
          <div class="flex items-center gap-1">
            ${!d.reportSentAt && !isClosed ? `
              <button onclick="sendDeliveryReportDirect('${esc(d.id)}')" class="px-2 py-1.5 rounded-lg bg-cyan-600/30 hover:bg-cyan-600/50 text-cyan-300 border border-cyan-500/30 font-semibold" title="Wyślij raport 100%">100%</button>
            ` : ''}
            ${!isClosed ? `
              <button onclick="closeDeliveryDirect('${esc(d.id)}')" class="px-2 py-1.5 rounded-lg bg-emerald-600/30 hover:bg-emerald-600/50 text-emerald-300 border border-emerald-500/30 font-semibold" title="Zamknij dostawę">Zamknij</button>
            ` : `<span class="text-[10px] text-slate-500 font-mono">ZAMKNIĘTA</span>`}
          </div>
        </div>
      </div>`;
    });
    c.innerHTML = html;
  }

  // Delivery Dossier Modal
  window.openDeliveryDossierModal = function(id) {
    if (!window.gateState) return;
    const d = (window.gateState.deliveries || []).find(x => x.id === id);
    if (!d) return;

    document.getElementById('gate-del-id').value = d.id;
    document.getElementById('gate-del-ref').value = d.reference || '';
    document.getElementById('gate-del-kind').value = d.kind || 'EXPORT';
    document.getElementById('gate-del-supplier').value = d.supplier || '';
    document.getElementById('gate-del-principal').value = d.principal || '';
    document.getElementById('gate-del-booking').value = d.bookingRef || '';
    document.getElementById('gate-del-hbl').value = d.fileHbl || '';
    document.getElementById('gate-del-shipper').value = d.shipper || '';
    document.getElementById('gate-del-consignee').value = d.consignee || '';
    document.getElementById('gate-del-planned-units').value = d.plannedUnits || 0;
    document.getElementById('gate-del-weight').value = d.grossWeightKg || '';
    document.getElementById('gate-del-alley').value = d.alley || '';
    document.getElementById('gate-del-ramp').value = d.ramp || '';
    document.getElementById('gate-del-adr-un').value = d.adrUnCode || '';
    document.getElementById('gate-del-adr-class').value = d.adrClass || '';
    document.getElementById('gate-del-adr-pg').value = d.adrPackingGroup || '';
    document.getElementById('gate-del-adr-notes').value = d.adrNotes || '';
    document.getElementById('gate-del-seals').value = d.sealNumbers || '';
    document.getElementById('gate-del-cir-status').value = d.cirStatus || '';
    document.getElementById('gate-del-notes').value = d.notes || '';

    const btnReport = document.getElementById('gate-del-btn-report');
    if (btnReport) {
      btnReport.onclick = function() {
        sendDeliveryReportDirect(d.id);
        closeModal('gate-delivery-modal');
      };
    }
    const btnClose = document.getElementById('gate-del-btn-close');
    if (btnClose) {
      btnClose.onclick = function() {
        closeDeliveryDirect(d.id);
        closeModal('gate-delivery-modal');
      };
    }

    openModal('gate-delivery-modal');
  };

  window.sendDeliveryReportDirect = function(delId) {
    if (!confirm('Czy na pewno chcesz przekazać raport 100% rozładunku do administracji?')) return;
    callGateAction('send_delivery_report', { deliveryId: delId, reportNote: 'Raport 100% zatwierdzony z Control Tower Web' });
  };

  window.closeDeliveryDirect = function(delId) {
    if (!confirm('Zamknąć definitywnie tę dostawę?')) return;
    callGateAction('close_delivery', { deliveryId: delId });
  };

  // Add Staging Unit Modal
  window.openAddUnitModal = function(delId, delRef) {
    document.getElementById('gate-unit-del-id').value = delId;
    document.getElementById('gate-unit-del-ref-label').innerText = delRef || delId;
    document.getElementById('gate-unit-code').value = 'PLT-' + Math.floor(100000 + Math.random() * 900000);
    document.getElementById('gate-unit-len').value = '120';
    document.getElementById('gate-unit-wid').value = '80';
    document.getElementById('gate-unit-hgt').value = '144';
    document.getElementById('gate-unit-weight').value = '';
    document.getElementById('gate-unit-colli').value = '1';
    document.getElementById('gate-unit-loc').value = '';
    document.getElementById('gate-unit-seal').value = '';
    openModal('gate-add-unit-modal');
  };

  // Subview 2: Dispatches
  function renderDispatchesSubView() {
    const c = document.getElementById('gate-dispatches-list');
    if (!c || !window.gateState) return;

    const list = window.gateState.dispatches || [];
    if (list.length === 0) {
      c.innerHTML = `<div class="py-12 text-center text-slate-500 text-xs font-mono">Brak zarejestrowanych wydań TIR. Utwórz nowe wydanie przyciskiem powyżej.</div>`;
      return;
    }

    let html = '';
    list.forEach(disp => {
      const isCompleted = !!disp.completedAt;
      const loadedPct = disp.unitCount > 0 ? Math.round((disp.loadedCount / disp.unitCount) * 100) : 0;

      html += `<div class="glass-card rounded-2xl p-4 sm:p-5 border ${isCompleted ? 'border-white/5 opacity-80' : 'border-purple-500/20'} space-y-3 shadow-xl">
        <div class="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div class="flex items-center gap-3">
            <div class="w-10 h-10 rounded-xl bg-purple-600/20 border border-purple-500/30 flex items-center justify-center">
              <i data-lucide="truck" class="w-5 h-5 text-purple-400"></i>
            </div>
            <div>
              <div class="flex items-center gap-2">
                <span class="font-extrabold text-white text-base font-mono">${esc(disp.reference)}</span>
                <span class="px-2 py-0.5 rounded-full text-[10px] font-bold ${isCompleted ? 'bg-emerald-500/20 text-emerald-300' : 'bg-purple-500/20 text-purple-300'}">${isCompleted ? 'ZAKOŃCZONE' : 'W TOKU'}</span>
              </div>
              <p class="text-xs text-slate-400 font-mono mt-0.5">Pojazd: <strong class="text-white">${esc(disp.vehicle)}</strong> • Kierowca: ${esc(disp.driver)}</p>
            </div>
          </div>

          <div class="flex items-center gap-3">
            <div class="text-right font-mono">
              <span class="text-xs text-slate-400 block">Załadunek jednostek:</span>
              <strong class="text-sm ${loadedPct === 100 ? 'text-emerald-400' : 'text-purple-400'}">${disp.loadedCount} / ${disp.unitCount} (${loadedPct}%)</strong>
            </div>
            <button onclick="openDispatchLoadModal('${esc(disp.id)}')" class="px-3.5 py-2 rounded-xl bg-purple-600 hover:bg-purple-500 text-white font-bold text-xs transition flex items-center gap-1.5 shadow-md shadow-purple-600/30">
              <i data-lucide="scan" class="w-4 h-4"></i>
              <span>Załadunek TIR</span>
            </button>
          </div>
        </div>

        <div class="w-full h-2 rounded-full bg-slate-800 overflow-hidden">
          <div class="h-full bg-gradient-to-r from-purple-500 to-pink-500 transition-all duration-300" style="width: ${loadedPct}%"></div>
        </div>

        <div class="flex flex-wrap gap-1.5 max-h-24 overflow-y-auto">
          ${(disp.units || []).map(u => {
            const isL = !!u.loadedAt;
            return `<span class="px-2 py-0.5 rounded-md text-[10px] font-mono font-bold flex items-center gap-1 ${isL ? 'bg-emerald-500/20 text-emerald-300 border border-emerald-500/30' : 'bg-slate-800 text-slate-400 border border-white/5'}">
              <i data-lucide="${isL ? 'check' : 'clock'}" class="w-2.5 h-2.5"></i>
              <span>${esc(u.externalCode)}</span>
            </span>`;
          }).join('')}
        </div>
      </div>`;
    });
    c.innerHTML = html;
  }

  // Dispatch Load / Scan Modal
  window.openDispatchLoadModal = function(dispId) {
    if (!window.gateState) return;
    const disp = (window.gateState.dispatches || []).find(x => x.id === dispId);
    if (!disp) return;

    document.getElementById('gate-load-dispatch-id').value = disp.id;
    document.getElementById('gate-load-modal-title').innerHTML = `<i data-lucide="check-circle-2" class="w-4 h-4 text-purple-400"></i><span>Załadunek TIR: ${esc(disp.reference)} (${esc(disp.vehicle)})</span>`;

    const total = disp.unitCount || 0;
    const loaded = disp.loadedCount || 0;
    const pct = total > 0 ? Math.round((loaded / total) * 100) : 0;

    document.getElementById('gate-load-progress-label').innerText = `${loaded} / ${total} jednostek (${pct}%)`;
    document.getElementById('gate-load-progress-bar').style.width = pct + '%';
    document.getElementById('gate-load-weight-label').innerText = (disp.loadedWeightKg || 0) + ' kg';

    const isDone = !!disp.completedAt;
    const badge = document.getElementById('gate-load-status-badge');
    if (badge) {
      badge.innerText = isDone ? 'ZAMKNIĘTE' : 'W TOKU';
      badge.className = isDone ? 'px-2 py-0.5 rounded-full font-bold bg-emerald-500/20 text-emerald-300' : 'px-2 py-0.5 rounded-full font-bold bg-purple-500/20 text-purple-300';
    }

    const checklist = document.getElementById('gate-load-units-checklist');
    if (checklist) {
      let chHtml = '';
      (disp.units || []).forEach(u => {
        const isL = !!u.loadedAt;
        chHtml += `<div class="p-2.5 rounded-xl border flex items-center justify-between font-mono text-xs ${isL ? 'bg-emerald-500/10 border-emerald-500/30 text-emerald-200' : 'bg-obsidian-900 border-white/10 text-slate-300'}">
          <div class="flex items-center gap-2">
            <i data-lucide="${isL ? 'check-circle' : 'circle'}" class="w-4 h-4 ${isL ? 'text-emerald-400' : 'text-slate-500'}"></i>
            <div>
              <strong class="text-white">${esc(u.externalCode)}</strong>
              <span class="text-[10px] text-slate-400 block">${esc(u.unitType || 'PALETA')} • ${u.grossWeightKg || 0} kg • Lokacja: ${esc(u.location || '—')}</span>
            </div>
          </div>
          ${!isL && !isDone ? `
            <button onclick="scanUnitDirect('${esc(disp.id)}', '${esc(u.externalCode)}')" class="px-2.5 py-1 rounded-lg bg-purple-600 hover:bg-purple-500 text-white font-bold text-[11px] transition">Załaduj</button>
          ` : `<span class="text-[10px] text-emerald-400 font-bold">${isL ? 'ZAŁADOWANA' : '—'}</span>`}
        </div>`;
      });
      checklist.innerHTML = chHtml;
    }

    const scanBtn = document.getElementById('gate-load-scan-btn');
    if (scanBtn) {
      scanBtn.onclick = function() {
        const inp = document.getElementById('gate-load-scan-input');
        if (inp && inp.value.trim()) {
          scanUnitDirect(disp.id, inp.value.trim());
          inp.value = '';
        }
      };
    }

    const completeBtn = document.getElementById('gate-load-complete-btn');
    if (completeBtn) {
      completeBtn.onclick = function() {
        if (!confirm('Zamknąć wydanie TIR i zatwierdzić wyjazd?')) return;
        callGateAction('complete_dispatch', { dispatchId: disp.id })
          .then(() => closeModal('gate-dispatch-load-modal'));
      };
    }

    const reopenBtn = document.getElementById('gate-load-reopen-btn');
    if (reopenBtn) {
      reopenBtn.onclick = function() {
        const reason = prompt('Podaj powód ponownego otwarcia wydania (min. 8 znaków):', 'Korekta dokumentacji załadunku');
        if (!reason || reason.trim().length < 8) {
          alert('Wymagany jest powód zawierający co najmniej 8 znaków!');
          return;
        }
        callGateAction('reopen_dispatch', { dispatchId: disp.id, reason: reason.trim() })
          .then(() => closeModal('gate-dispatch-load-modal'));
      };
    }

    openModal('gate-dispatch-load-modal');
  };

  window.scanUnitDirect = function(dispId, code) {
    callGateAction('scan_dispatch_unit', { dispatchId: dispId, externalCode: code })
      .then(() => {
        setTimeout(() => openDispatchLoadModal(dispId), 300);
      });
  };

  // Subview 3: E-Brama Units
  function renderUnitsSubView() {
    const tbody = document.getElementById('gate-units-table-body');
    if (!tbody || !window.gateState) return;

    const alleySelect = document.getElementById('gate-unit-filter-alley');
    if (alleySelect && alleySelect.options.length <= 1) {
      const alleys = window.gateState.alleys || [];
      alleys.forEach(a => {
        const opt = document.createElement('option');
        opt.value = a.code;
        opt.innerText = a.code + ' — ' + a.title;
        alleySelect.appendChild(opt);
      });
    }

    const query = (document.getElementById('gate-unit-search') ? document.getElementById('gate-unit-search').value : '').toLowerCase().trim();
    const alleyFilter = alleySelect ? alleySelect.value : 'ALL';
    const stateFilter = document.getElementById('gate-unit-filter-state') ? document.getElementById('gate-unit-filter-state').value : 'ALL';

    let list = (window.gateState.units || []).slice();
    if (alleyFilter !== 'ALL') {
      list = list.filter(u => (u.location || '').startsWith(alleyFilter));
    }
    if (stateFilter !== 'ALL') {
      list = list.filter(u => u.state === stateFilter);
    }
    if (query) {
      list = list.filter(u => (u.externalCode || '').toLowerCase().includes(query) || (u.sealNumber || '').toLowerCase().includes(query));
    }

    const matchEl = document.getElementById('gate-unit-match-count');
    if (matchEl) matchEl.innerText = list.length;

    if (list.length === 0) {
      tbody.innerHTML = `<tr><td colspan="8" class="p-8 text-center text-slate-500 font-mono">Brak jednostek buforowych spełniających filtr.</td></tr>`;
      return;
    }

    let html = '';
    list.forEach(u => {
      const isBlocked = u.state === 'BLOCKED';
      const isLoaded = u.state === 'LOADED';
      const ageSeverity = u.ageSeverity || 'NORMAL';
      const ageColor = ageSeverity === 'CRITICAL' ? 'text-rose-400' : (ageSeverity === 'WARNING' ? 'text-amber-400' : 'text-slate-400');

      html += `<tr class="hover:bg-white/5 transition">
        <td class="p-3 font-bold text-white">${esc(u.externalCode)}</td>
        <td class="p-3 text-slate-300">
          <div>${esc(u.unitType || 'PALETA')}</div>
          <div class="text-[10px] text-slate-500">${esc(u.dimensionsLabel || '—')}</div>
        </td>
        <td class="p-3 text-slate-300">
          <div>${esc(u.deliveryRef || '—')}</div>
          ${u.dispatchRef ? `<div class="text-[10px] text-purple-400">TIR: ${esc(u.dispatchRef)}</div>` : ''}
        </td>
        <td class="p-3 text-cyan-300 font-semibold">${esc(u.location || '—')}</td>
        <td class="p-3 text-slate-300">${u.grossWeightKg || 0} kg / ${u.packageCount || 1} szt.</td>
        <td class="p-3 text-slate-400">${esc(u.sealNumber || '—')}</td>
        <td class="p-3">
          <span class="px-2 py-0.5 rounded-full text-[10px] font-bold ${isBlocked ? 'bg-rose-500/20 text-rose-300 border border-rose-500/30' : (isLoaded ? 'bg-purple-500/20 text-purple-300 border border-purple-500/30' : 'bg-emerald-500/20 text-emerald-300 border border-emerald-500/30')}">${esc(u.state)}</span>
          <span class="text-[10px] ${ageColor} block mt-0.5 font-semibold">${esc(u.ageLabel || '—')}</span>
        </td>
        <td class="p-3 text-right">
          <div class="flex items-center justify-end gap-1.5">
            <button onclick="openUnitModal('${esc(u.id)}')" class="p-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-300" title="Edytuj parametry">
              <i data-lucide="edit-3" class="w-3.5 h-3.5 text-blue-400"></i>
            </button>
            <button onclick="openUnitTraceModal('${esc(u.id)}')" class="p-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-300" title="Śledź Trace">
              <i data-lucide="git-branch" class="w-3.5 h-3.5 text-cyan-400"></i>
            </button>
          </div>
        </td>
      </tr>`;
    });
    tbody.innerHTML = html;
  }

  // Unit Edit / Quarantine Modal
  window.openUnitModal = function(unitId) {
    if (!window.gateState) return;
    const u = (window.gateState.units || []).find(x => x.id === unitId);
    if (!u) return;

    document.getElementById('edit-unit-id').value = u.id;
    document.getElementById('edit-unit-code-label').innerText = u.externalCode;
    const pill = document.getElementById('edit-unit-state-pill');
    if (pill) {
      pill.innerText = u.state;
      pill.className = u.state === 'BLOCKED' ? 'px-2 py-0.5 rounded-full text-[10px] font-bold bg-rose-500/20 text-rose-300' : 'px-2 py-0.5 rounded-full text-[10px] font-bold bg-emerald-500/20 text-emerald-300';
    }

    document.getElementById('edit-unit-location').value = u.location || '';
    document.getElementById('edit-unit-seal').value = u.sealNumber || '';
    document.getElementById('edit-unit-weight').value = u.grossWeightKg || '';
    document.getElementById('edit-unit-colli').value = u.packageCount || 1;

    const blockInfo = document.getElementById('edit-unit-block-info');
    if (blockInfo) {
      blockInfo.innerText = u.blockedReason ? `ZABLOKOWANA: ${u.blockedReason}` : 'Brak blokady.';
    }

    const btnBlock = document.getElementById('edit-unit-btn-block');
    if (btnBlock) {
      btnBlock.onclick = function() {
        const reason = prompt('Podaj powód kwarantanny / blokady palety:', 'Podejrzenie uszkodzenia mechanicznego');
        if (!reason || !reason.trim()) return;
        callGateAction('block_unit', { unitId: u.id, reason: reason.trim() })
          .then(() => closeModal('gate-unit-modal'));
      };
    }

    const btnUnblock = document.getElementById('edit-unit-btn-unblock');
    if (btnUnblock) {
      btnUnblock.onclick = function() {
        callGateAction('unblock_unit', { unitId: u.id, note: 'Odblokowano z Control Tower Web' })
          .then(() => closeModal('gate-unit-modal'));
      };
    }

    const btnRemove = document.getElementById('edit-unit-btn-remove');
    if (btnRemove) {
      btnRemove.onclick = function() {
        if (!confirm('Usunąć jednostkę ze strefy buforowej?')) return;
        callGateAction('remove_staging_unit', { unitId: u.id })
          .then(() => closeModal('gate-unit-modal'));
      };
    }

    const btnTrace = document.getElementById('edit-unit-btn-trace');
    if (btnTrace) {
      btnTrace.onclick = function() {
        closeModal('gate-unit-modal');
        openUnitTraceModal(u.id);
      };
    }

    const btnSave = document.getElementById('edit-unit-btn-save');
    if (btnSave) {
      btnSave.onclick = function() {
        callGateAction('update_unit', {
          unitId: u.id,
          location: document.getElementById('edit-unit-location').value.trim(),
          sealNumber: document.getElementById('edit-unit-seal').value.trim(),
          grossWeightKg: parseFloat(document.getElementById('edit-unit-weight').value) || null,
          packageCount: parseInt(document.getElementById('edit-unit-colli').value, 10) || 1
        }).then(() => closeModal('gate-unit-modal'));
      };
    }

    openModal('gate-unit-modal');
  };

  // Unit Trace Modal
  window.openUnitTraceModal = function(unitId) {
    const c = document.getElementById('gate-trace-content');
    if (!c) return;
    c.innerHTML = '<div class="py-8 text-center text-slate-400 font-mono">Pobieranie historii śledzenia...</div>';
    openModal('gate-trace-modal');

    const base = getApiBase();
    const actionPromise = window.AndroidBridge && typeof window.AndroidBridge.performGateAction === 'function'
      ? Promise.resolve(JSON.parse(window.AndroidBridge.performGateAction('unit_trace', JSON.stringify({ unitId }))))
      : fetch((base ? base : '') + '/api/gate/action', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ action: 'unit_trace', unitId })
        }).then(r => r.json());

    actionPromise.then(res => {
      if (!res || !res.ok || !res.data) {
        c.innerHTML = `<div class="p-4 rounded-xl bg-rose-500/10 text-rose-300">${esc(res.message || 'Nie znaleziono śladu jednostki.')}</div>`;
        return;
      }
      const t = res.data;
      let html = `<div class="p-3 rounded-xl bg-obsidian-900 border border-white/10 space-y-1 font-mono">
        <div class="flex items-center justify-between">
          <span class="text-white font-extrabold text-base">${esc(t.externalCode)}</span>
          <span class="px-2 py-0.5 rounded-full text-[10px] font-bold bg-cyan-500/20 text-cyan-300">${esc(t.state)}</span>
        </div>
        <div class="text-slate-400 text-xs">Typ: ${esc(t.unitType)} • Wymiary: ${esc(t.dimensions)}</div>
        <div class="text-slate-300 text-xs">Dostawa: <strong>${esc(t.deliveryReference)}</strong> (${esc(t.deliveryKind)}) • ${esc(t.supplier)}</div>
        ${t.dispatchReference ? `<div class="text-purple-400 text-xs font-bold">Załadunek TIR: ${esc(t.dispatchReference)} (${esc(t.vehicle || '')})</div>` : ''}
      </div>`;

      html += `<div class="space-y-2 pt-2"><h4 class="text-xs font-bold text-white uppercase font-mono">Oś Czasu Operacji:</h4>`;
      (t.history || []).forEach(h => {
        const dt = new Date(h.createdAt).toLocaleString('pl-PL');
        html += `<div class="p-2.5 rounded-xl bg-white/5 border border-white/5 font-mono text-xs">
          <div class="flex items-center justify-between text-slate-400 text-[10px]">
            <span>${dt}</span>
            <span class="font-bold text-amber-400">${esc(h.action)}</span>
          </div>
          <div class="text-white mt-1">${esc(h.details)}</div>
        </div>`;
      });
      html += `</div>`;
      c.innerHTML = html;
      if (typeof window.safeCreateIcons === 'function') window.safeCreateIcons();
    }).catch(err => {
      c.innerHTML = `<div class="p-4 rounded-xl bg-rose-500/10 text-rose-300">Błąd: ${esc(err.message)}</div>`;
    });
  };

  // Subview 4: Drivers & Audit
  function renderDriversSubView() {
    const listC = document.getElementById('gate-drivers-list');
    if (!listC || !window.gateState) return;

    const drivers = window.gateState.drivers || [];
    if (drivers.length === 0) {
      listC.innerHTML = `<div class="col-span-full py-12 text-center text-slate-500 text-xs font-mono">Brak kierowców zarejestrowanych na bramie.</div>`;
    } else {
      let dHtml = '';
      drivers.forEach(drv => {
        const isOnSite = drv.onSite;
        const dwell = drv.dwellMinutes || 0;
        dHtml += `<div class="glass-card rounded-2xl p-4 border ${isOnSite ? 'border-emerald-500/20' : 'border-white/5 opacity-70'} space-y-3">
          <div class="flex items-start justify-between">
            <div>
              <span class="font-extrabold text-white text-sm">${esc(drv.name)}</span>
              <p class="text-xs text-slate-400 font-mono">${esc(drv.company || 'Spedycja nieznana')}</p>
            </div>
            <span class="px-2 py-0.5 rounded-full text-[10px] font-bold ${isOnSite ? 'bg-emerald-500/20 text-emerald-300' : 'bg-slate-800 text-slate-500'}">${esc(drv.status)}</span>
          </div>

          <div class="space-y-1 font-mono text-xs text-slate-300">
            <div>Nr rej.: <strong class="text-cyan-400">${esc(drv.licensePlate)}</strong></div>
            <div>Przepustka: <strong>${esc(drv.badgeNumber || '—')}</strong></div>
            <div>Czas Dwell: <strong class="${dwell > 90 ? 'text-rose-400' : 'text-emerald-400'}">${dwell} min</strong></div>
            ${drv.deliveryRef ? `<div>Dostawa: <span class="text-amber-400">${esc(drv.deliveryRef)}</span></div>` : ''}
          </div>

          ${isOnSite ? `
            <div class="pt-3 border-t border-white/10 flex items-center justify-between gap-1 text-xs">
              <button onclick="assignDriverRampDirect('${esc(drv.id)}')" class="px-2.5 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-200 border border-white/10 font-bold transition">Rampa</button>
              <button onclick="blockDriverDirect('${esc(drv.id)}')" class="px-2.5 py-1.5 rounded-lg bg-rose-600/30 hover:bg-rose-600/50 text-rose-300 border border-rose-500/30 font-bold transition">Zablokuj</button>
              <button onclick="checkoutDriverDirect('${esc(drv.id)}')" class="px-3 py-1.5 rounded-lg bg-emerald-600 hover:bg-emerald-500 text-white font-bold transition">Wyjazd</button>
            </div>
          ` : ''}
        </div>`;
      });
      listC.innerHTML = dHtml;
    }

    // Reopen History
    const reopenC = document.getElementById('gate-reopen-history-list');
    if (reopenC) {
      const history = window.gateState.reopenHistory || [];
      if (history.length === 0) {
        reopenC.innerHTML = `<div class="py-6 text-center text-slate-500">Brak historii ponownych otwarć wydań.</div>`;
      } else {
        reopenC.innerHTML = history.map(r => {
          const dt = new Date(r.reopenedAt).toLocaleString('pl-PL');
          return `<div class="p-2.5 rounded-xl bg-white/5 border border-rose-500/20 text-xs">
            <div class="flex items-center justify-between text-slate-400 text-[10px]">
              <span>${dt} • ${esc(r.reopenedBy)}</span>
              <strong class="text-rose-400">${esc(r.dispatchRef)}</strong>
            </div>
            <div class="text-white mt-1">Powód: <em>${esc(r.reason)}</em></div>
          </div>`;
        }).join('');
      }
    }

    // Gate Audit Events
    const auditC = document.getElementById('gate-audit-events-list');
    if (auditC) {
      const evs = window.gateState.audit || [];
      if (evs.length === 0) {
        auditC.innerHTML = `<div class="py-6 text-center text-slate-500">Brak zdarzeń audytowych Gate.</div>`;
      } else {
        auditC.innerHTML = evs.slice(0, 50).map(ev => {
          const dt = new Date(ev.createdAt).toLocaleTimeString('pl-PL');
          return `<div class="p-2 rounded-lg bg-white/5 border border-white/5 flex items-start justify-between gap-2 text-xs">
            <div>
              <span class="text-cyan-400 font-bold font-mono text-[11px]">${esc(ev.action)}</span>
              <span class="text-slate-300 ml-1.5">${esc(ev.details)}</span>
            </div>
            <span class="text-[10px] text-slate-500 font-mono shrink-0">${dt}</span>
          </div>`;
        }).join('');
      }
    }
  }

  window.assignDriverRampDirect = function(drvId) {
    const ramp = prompt('Podaj numer rampy dla kierowcy:', 'Rampa 1');
    if (!ramp || !ramp.trim()) return;
    callGateAction('assign_driver_ramp', { driverId: drvId, ramp: ramp.trim() });
  };
  window.blockDriverDirect = function(drvId) {
    const reason = prompt('Podaj powód blokady kierowcy na bramie:', 'Brak wymaganych dokumentów CMR');
    if (!reason || !reason.trim()) return;
    callGateAction('block_driver', { driverId: drvId, reason: reason.trim() });
  };
  window.checkoutDriverDirect = function(drvId) {
    if (!confirm('Zarejestrować wyjazd kierowcy z magazynu?')) return;
    callGateAction('checkout_driver', { driverId: drvId });
  };

  // Subview 5: Gate Photos
  function renderPhotosSubView() {
    const c = document.getElementById('gate-photos-gallery');
    if (!c || !window.gateState) return;

    const cat = document.getElementById('gate-photo-filter-category') ? document.getElementById('gate-photo-filter-category').value : 'ALL';
    const query = (document.getElementById('gate-photo-search') ? document.getElementById('gate-photo-search').value : '').toLowerCase().trim();

    let list = (window.gateState.photos || []).slice();
    if (cat !== 'ALL') {
      list = list.filter(p => p.category === cat);
    }
    if (query) {
      list = list.filter(p => (p.deliveryRef || '').toLowerCase().includes(query) || (p.displayName || '').toLowerCase().includes(query));
    }

    const matchEl = document.getElementById('gate-photo-match-count');
    if (matchEl) matchEl.innerText = list.length;

    if (list.length === 0) {
      c.innerHTML = `<div class="col-span-full py-12 text-center text-slate-500 text-xs font-mono">Brak zdjęć dowodowych spełniających filtr.</div>`;
      return;
    }

    let html = '';
    list.forEach(p => {
      const src = resolveGatePhotoSrc(p.id);
      const dt = new Date(p.createdAt).toLocaleDateString('pl-PL');
      html += `<div onclick="openPhotoLightbox('${esc(p.id)}')" class="glass-card rounded-xl overflow-hidden border border-white/10 group cursor-pointer hover:border-pink-500/40 transition">
        <div class="aspect-video bg-black/60 relative overflow-hidden flex items-center justify-center">
          <img src="${src}" alt="${esc(p.displayName)}" class="w-full h-full object-cover group-hover:scale-105 transition duration-300" loading="lazy" onerror="this.onerror=null;this.src='';this.alt='Brak podglądu pliku';">
          <span class="absolute top-2 left-2 px-1.5 py-0.5 rounded text-[9px] font-bold bg-obsidian-950/80 text-pink-300 border border-pink-500/30">${esc(p.categoryLabel || p.category)}</span>
        </div>
        <div class="p-2 space-y-0.5 font-mono text-[11px]">
          <div class="font-bold text-white truncate">${esc(p.deliveryRef || p.displayName)}</div>
          <div class="text-[10px] text-slate-400 flex items-center justify-between">
            <span>${dt}</span>
            <span class="text-pink-400 font-semibold">${esc(p.syncStatus)}</span>
          </div>
        </div>
      </div>`;
    });
    c.innerHTML = html;
  }

  // Lightbox Modal
  window.openPhotoLightbox = function(photoId) {
    if (!window.gateState) return;
    const p = (window.gateState.photos || []).find(x => x.id === photoId);
    if (!p) return;

    document.getElementById('gate-photo-lightbox-title').innerText = p.displayName || 'Zdjęcie dowodowe';
    document.getElementById('gate-photo-lightbox-meta').innerText = `${p.deliveryRef || ''} • Kategoria: ${p.categoryLabel || p.category} • ${new Date(p.createdAt).toLocaleString('pl-PL')}`;
    document.getElementById('gate-photo-lightbox-img').src = resolveGatePhotoSrc(p.id);

    const badge = document.getElementById('gate-photo-lightbox-badge');
    if (badge) {
      badge.innerText = p.syncStatus;
      badge.className = p.syncStatus === 'SYNCED' ? 'px-2.5 py-0.5 rounded-full text-xs font-bold font-mono bg-emerald-500/20 text-emerald-300 border border-emerald-500/30' : 'px-2.5 py-0.5 rounded-full text-xs font-bold font-mono bg-amber-500/20 text-amber-300 border border-amber-500/30';
    }

    const delBtn = document.getElementById('gate-photo-delete-btn');
    if (delBtn) {
      delBtn.onclick = function() {
        if (!confirm('Usunąć to zdjęcie dowodowe z bazy Gate?')) return;
        callGateAction('delete_photo', { photoId: p.id })
          .then(() => closeModal('gate-photo-lightbox-modal'));
      };
    }

    openModal('gate-photo-lightbox-modal');
  };

  // Subtab switching
  window.switchGateSubTab = function(sub) {
    window.currentGateSubTab = sub;
    document.querySelectorAll('.gate-sub-btn').forEach(btn => {
      const match = btn.getAttribute('data-gate-sub') === sub;
      btn.className = match
        ? 'gate-sub-btn active px-3.5 py-1.5 rounded-lg text-xs font-bold bg-amber-500/20 text-amber-300 border border-amber-500/30 flex items-center gap-1.5 shrink-0'
        : 'gate-sub-btn px-3.5 py-1.5 rounded-lg text-xs font-bold text-slate-400 hover:text-slate-200 hover:bg-white/5 flex items-center gap-1.5 shrink-0';
    });
    document.querySelectorAll('.gate-subview').forEach(v => v.classList.add('hidden'));
    const target = document.getElementById('gate-subview-' + sub);
    if (target) target.classList.remove('hidden');

    if (window.gateState) {
      if (sub === 'deliveries') renderDeliveriesSubView();
      else if (sub === 'dispatches') renderDispatchesSubView();
      else if (sub === 'units') renderUnitsSubView();
      else if (sub === 'drivers') renderDriversSubView();
      else if (sub === 'photos') renderPhotosSubView();
    }
    if (typeof window.safeCreateIcons === 'function') window.safeCreateIcons();
  };

  // Render T1 / Customs View
  function renderT1View() {
    const s = window.t1State;
    if (!s) return;

    const records = s.records || [];
    let inStockCount = 0;
    let releasedCount = 0;

    const groupsMap = {};
    records.forEach(r => {
      if (r.status === 'W MAGAZYNIE') inStockCount++;
      else if (r.status === 'WYDANA') releasedCount++;

      const gId = r.documentGroupId || ('G_' + r.documentNumber);
      if (!groupsMap[gId]) {
        groupsMap[gId] = {
          groupId: gId,
          documentNumber: r.documentNumber,
          documentType: r.documentType,
          carrierSide: r.carrierSide,
          notes: r.notes,
          createdAt: r.createdAt,
          createdBy: r.createdBy,
          items: []
        };
      }
      groupsMap[gId].items.push(r);
    });

    const groups = Object.values(groupsMap);

    // Update Nav Badge
    const navT1 = document.getElementById('nav-t1-badge');
    if (navT1) {
      if (inStockCount > 0) {
        navT1.innerText = inStockCount;
        navT1.classList.remove('hidden');
      } else {
        navT1.classList.add('hidden');
      }
    }

    // Stats Strip
    const statDoc = document.getElementById('t1-stat-doc-count');
    const statStock = document.getElementById('t1-stat-in-stock');
    const statRel = document.getElementById('t1-stat-released');
    const statSync = document.getElementById('t1-stat-sync');
    const statPend = document.getElementById('t1-stat-pending');

    if (statDoc) statDoc.innerText = groups.length;
    if (statStock) statStock.innerText = inStockCount;
    if (statRel) statRel.innerText = releasedCount;
    if (statSync) statSync.innerText = s.syncState || 'LOKALNY';
    if (statPend) statPend.innerText = (s.pendingCount || 0) + ' oczekujących zmian';

    // Filter
    const query = (document.getElementById('t1-search') ? document.getElementById('t1-search').value : '').toLowerCase().trim();
    const typeFilter = document.getElementById('t1-filter-type') ? document.getElementById('t1-filter-type').value : 'ALL';

    let filtered = groups;
    if (typeFilter !== 'ALL') {
      filtered = filtered.filter(g => g.documentType === typeFilter);
    }
    if (query) {
      filtered = filtered.filter(g => {
        return (g.documentNumber || '').toLowerCase().includes(query) ||
               (g.carrierSide || '').toLowerCase().includes(query) ||
               (g.notes || '').toLowerCase().includes(query);
      });
    }

    const matchEl = document.getElementById('t1-match-count');
    if (matchEl) matchEl.innerText = filtered.length;

    const container = document.getElementById('t1-documents-container');
    if (!container) return;

    if (filtered.length === 0) {
      container.innerHTML = `<div class="py-12 text-center text-slate-500 text-xs font-mono">Brak dokumentów celnych T1/MRN w rejestrze. Dodaj nowe zgłoszenie przyciskiem powyżej.</div>`;
      return;
    }

    let html = '';
    filtered.forEach(g => {
      const gStock = g.items.filter(x => x.status === 'W MAGAZYNIE').length;
      const gRel = g.items.filter(x => x.status === 'WYDANA').length;
      const total = g.items.length;
      const isAllRel = total > 0 && gRel === total;

      html += `<div class="glass-card rounded-2xl p-4 sm:p-5 border ${isAllRel ? 'border-white/5 opacity-70' : 'border-cyan-500/20'} space-y-3 shadow-xl">
        <div class="flex flex-col sm:flex-row sm:items-center justify-between gap-2 border-b border-white/10 pb-3">
          <div class="flex items-center gap-3">
            <div class="w-10 h-10 rounded-xl bg-cyan-600/20 border border-cyan-500/30 flex items-center justify-center">
              <i data-lucide="file-check-2" class="w-5 h-5 text-cyan-400"></i>
            </div>
            <div>
              <div class="flex items-center gap-2">
                <span class="font-extrabold text-white text-base font-mono">${esc(g.documentNumber)}</span>
                <span class="px-2 py-0.5 rounded-full text-[10px] font-bold bg-cyan-500/20 text-cyan-300 border border-cyan-500/30">${esc(g.documentType)}</span>
                <span class="text-xs text-slate-400 font-semibold">• Przewoźnik: <strong class="text-white">${esc(g.carrierSide)}</strong></span>
              </div>
              <p class="text-xs text-slate-400 mt-0.5">${esc(g.notes || 'Brak dodatkowych uwag celnych')}</p>
            </div>
          </div>

          <div class="flex items-center gap-2">
            <div class="text-right font-mono text-xs pr-2">
              <span class="text-emerald-400 font-bold">${gStock} w mag.</span> / <span class="text-blue-400 font-semibold">${gRel} wydane</span>
            </div>
            <button onclick="openT1GroupModal('${esc(g.groupId)}')" class="px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-200 border border-white/10 text-xs font-bold transition flex items-center gap-1">
              <i data-lucide="edit-3" class="w-3.5 h-3.5 text-cyan-400"></i>
              <span>Opcje</span>
            </button>
          </div>
        </div>

        <div>
          <span class="text-[11px] text-slate-400 font-mono block mb-1.5">PACZKI W ZGŁOSZENIU (Kliknij paczkę aby zmienić status):</span>
          <div class="flex flex-wrap gap-2">
            ${g.items.map(r => {
              const inStock = r.status === 'W MAGAZYNIE';
              const nextStatus = inStock ? 'WYDANA' : 'W MAGAZYNIE';
              return `<button onclick="toggleT1StatusDirect('${esc(r.id)}', '${nextStatus}')" class="px-3 py-1.5 rounded-xl text-xs font-mono font-bold transition flex items-center gap-1.5 shadow-sm ${inStock ? 'bg-emerald-500/20 text-emerald-300 border border-emerald-500/40 hover:bg-emerald-500/30' : 'bg-slate-800 text-slate-400 border border-white/10 hover:bg-slate-700 hover:text-slate-200'}">
                <i data-lucide="${inStock ? 'box' : 'check'}" class="w-3.5 h-3.5"></i>
                <span>Paczka ${r.packageIndex}/${r.packageTotal}: ${r.status}</span>
              </button>`;
            }).join('')}
          </div>
        </div>
      </div>`;
    });
    container.innerHTML = html;
    if (typeof window.safeCreateIcons === 'function') window.safeCreateIcons();
  }

  window.toggleT1StatusDirect = function(recordId, newStatus) {
    callT1Action('t1_update_status', { recordId: recordId, status: newStatus });
  };

  // T1 Group Edit Modal
  window.openT1GroupModal = function(groupId) {
    if (!window.t1State) return;
    const records = window.t1State.records || [];
    const groupItems = records.filter(r => r.documentGroupId === groupId || ('G_' + r.documentNumber) === groupId);
    if (groupItems.length === 0) return;
    const first = groupItems[0];

    document.getElementById('t1-edit-group-id').value = groupId;
    document.getElementById('t1-edit-doc-num').value = first.documentNumber || '';
    document.getElementById('t1-edit-doc-type').value = first.documentType || 'T1';
    document.getElementById('t1-edit-carrier').value = first.carrierSide || 'DHL';
    document.getElementById('t1-edit-notes').value = first.notes || '';

    const btnBulkStock = document.getElementById('t1-btn-bulk-stock');
    if (btnBulkStock) {
      btnBulkStock.onclick = function() {
        callT1Action('t1_bulk_group_status', { groupId: groupId, status: 'W MAGAZYNIE' })
          .then(() => closeModal('t1-group-modal'));
      };
    }

    const btnBulkRel = document.getElementById('t1-btn-bulk-release');
    if (btnBulkRel) {
      btnBulkRel.onclick = function() {
        callT1Action('t1_bulk_group_status', { groupId: groupId, status: 'WYDANA' })
          .then(() => closeModal('t1-group-modal'));
      };
    }

    const btnDelGroup = document.getElementById('t1-btn-delete-group');
    if (btnDelGroup) {
      btnDelGroup.onclick = function() {
        if (!confirm('Usunąć całe zgłoszenie celne i wszystkie jego paczki?')) return;
        callT1Action('t1_delete_group', { groupId: groupId })
          .then(() => closeModal('t1-group-modal'));
      };
    }

    const btnSaveGroup = document.getElementById('t1-btn-save-group');
    if (btnSaveGroup) {
      btnSaveGroup.onclick = function() {
        callT1Action('t1_update_group', {
          groupId: groupId,
          documentNumber: document.getElementById('t1-edit-doc-num').value.trim(),
          documentType: document.getElementById('t1-edit-doc-type').value,
          carrierSide: document.getElementById('t1-edit-carrier').value.trim(),
          notes: document.getElementById('t1-edit-notes').value.trim()
        }).then(() => closeModal('t1-group-modal'));
      };
    }

    openModal('t1-group-modal');
  };

  // Wire event listeners on DOM Ready
  window.initGateAndT1Engine = function() {
    // Sub-tab buttons
    document.querySelectorAll('.gate-sub-btn').forEach(btn => {
      btn.addEventListener('click', () => {
        const sub = btn.getAttribute('data-gate-sub');
        if (sub) switchGateSubTab(sub);
      });
    });

    // Gate top action buttons
    const btnNewDel = document.getElementById('gate-open-new-delivery-btn');
    if (btnNewDel) {
      btnNewDel.addEventListener('click', () => {
        document.getElementById('gate-del-id').value = '';
        document.getElementById('gate-del-ref').value = 'DEL-' + new Date().getFullYear() + '-' + Math.floor(1000 + Math.random() * 9000);
        document.getElementById('gate-del-kind').value = 'EXPORT';
        document.getElementById('gate-del-supplier').value = '';
        document.getElementById('gate-del-principal').value = '';
        document.getElementById('gate-del-booking').value = '';
        document.getElementById('gate-del-hbl').value = '';
        document.getElementById('gate-del-shipper').value = '';
        document.getElementById('gate-del-consignee').value = '';
        document.getElementById('gate-del-planned-units').value = '0';
        document.getElementById('gate-del-weight').value = '';
        document.getElementById('gate-del-alley').value = '';
        document.getElementById('gate-del-ramp').value = '';
        document.getElementById('gate-del-adr-un').value = '';
        document.getElementById('gate-del-adr-class').value = '';
        document.getElementById('gate-del-adr-pg').value = '';
        document.getElementById('gate-del-adr-notes').value = '';
        document.getElementById('gate-del-seals').value = '';
        document.getElementById('gate-del-cir-status').value = '';
        document.getElementById('gate-del-notes').value = '';
        openModal('gate-delivery-modal');
      });
    }

    const btnNewDisp = document.getElementById('gate-open-new-dispatch-btn');
    const btnSubNewDisp = document.getElementById('gate-sub-new-dispatch-btn');
    const onOpenDisp = () => {
      document.getElementById('gate-disp-ref').value = 'TIR-' + new Date().getFullYear() + '-' + Math.floor(1000 + Math.random() * 9000);
      document.getElementById('gate-disp-vehicle').value = '';
      document.getElementById('gate-disp-driver').value = '';
      document.getElementById('gate-disp-ramp').value = 'Rampa 1';
      document.getElementById('gate-disp-codes-text').value = '';
      const picker = document.getElementById('gate-disp-staging-picker');
      if (picker && window.gateState) {
        const stag = (window.gateState.units || []).filter(u => u.state === 'STAGING');
        picker.innerHTML = stag.map(u => {
          return `<button type="button" onclick="appendDispatchUnitCode('${esc(u.externalCode)}')" class="px-2 py-1 rounded bg-white/10 hover:bg-purple-600/40 text-slate-200 text-[10px] font-mono font-bold">+ ${esc(u.externalCode)}</button>`;
        }).join('') || '<span class="text-slate-500 text-[10px]">Brak jednostek w strefie buforowej.</span>';
      }
      openModal('gate-dispatch-create-modal');
    };
    if (btnNewDisp) btnNewDisp.addEventListener('click', onOpenDisp);
    if (btnSubNewDisp) btnSubNewDisp.addEventListener('click', onOpenDisp);

    const btnNewDrv = document.getElementById('gate-open-new-driver-btn');
    const btnSubNewDrv = document.getElementById('gate-sub-new-driver-btn');
    const onOpenDrv = () => {
      document.getElementById('gate-driver-id').value = '';
      document.getElementById('gate-driver-name').value = '';
      document.getElementById('gate-driver-company').value = '';
      document.getElementById('gate-driver-plate').value = '';
      document.getElementById('gate-driver-phone').value = '';
      document.getElementById('gate-driver-badge').value = 'B-' + Math.floor(10 + Math.random() * 90);
      document.getElementById('gate-driver-notes').value = '';
      const delSel = document.getElementById('gate-driver-delivery-select');
      if (delSel && window.gateState) {
        delSel.innerHTML = '<option value="">Brak powiązania</option>' + (window.gateState.deliveries || []).map(d => {
          return `<option value="${esc(d.id)}">${esc(d.reference)} (${esc(d.supplier || '')})</option>`;
        }).join('');
      }
      openModal('gate-driver-modal');
    };
    if (btnNewDrv) btnNewDrv.addEventListener('click', onOpenDrv);
    if (btnSubNewDrv) btnSubNewDrv.addEventListener('click', onOpenDrv);

    const btnCsv = document.getElementById('gate-export-csv-btn');
    if (btnCsv) {
      btnCsv.addEventListener('click', () => {
        if (window.AndroidBridge && typeof window.AndroidBridge.exportGateCsv === 'function') {
          window.AndroidBridge.exportGateCsv();
        } else {
          const base = getApiBase();
          window.open((base ? base : '') + '/api/gate/export.csv', '_blank');
        }
      });
    }

    const btnSync = document.getElementById('gate-sync-btn');
    if (btnSync) {
      btnSync.addEventListener('click', () => {
        callGateAction('sync_cloud', {});
      });
    }

    const btnT1Add = document.getElementById('t1-open-add-btn');
    if (btnT1Add) {
      btnT1Add.addEventListener('click', () => {
        document.getElementById('t1-form-num').value = '26PL30' + Math.floor(10000000 + Math.random() * 90000000);
        document.getElementById('t1-form-type').value = 'T1';
        document.getElementById('t1-form-carrier').value = 'DHL';
        document.getElementById('t1-form-count').value = '1';
        document.getElementById('t1-form-notes').value = '';
        openModal('t1-add-modal');
      });
    }

    const btnT1Ref = document.getElementById('t1-refresh-btn');
    if (btnT1Ref) {
      btnT1Ref.addEventListener('click', () => {
        refreshGateAndT1Data(false);
      });
    }

    // Form Submissions
    const delForm = document.getElementById('gate-del-form');
    if (delForm) {
      delForm.addEventListener('submit', (e) => {
        e.preventDefault();
        const delId = document.getElementById('gate-del-id').value;
        const payload = {
          deliveryId: delId,
          reference: document.getElementById('gate-del-ref').value.trim(),
          kind: document.getElementById('gate-del-kind').value,
          supplier: document.getElementById('gate-del-supplier').value.trim(),
          principal: document.getElementById('gate-del-principal').value.trim(),
          bookingRef: document.getElementById('gate-del-booking').value.trim(),
          fileHbl: document.getElementById('gate-del-hbl').value.trim(),
          shipper: document.getElementById('gate-del-shipper').value.trim(),
          consignee: document.getElementById('gate-del-consignee').value.trim(),
          plannedUnits: parseInt(document.getElementById('gate-del-planned-units').value, 10) || 0,
          grossWeightKg: parseFloat(document.getElementById('gate-del-weight').value) || null,
          alley: document.getElementById('gate-del-alley').value.trim(),
          ramp: document.getElementById('gate-del-ramp').value.trim(),
          unCode: document.getElementById('gate-del-adr-un').value.trim() || null,
          adrClass: document.getElementById('gate-del-adr-class').value.trim() || null,
          packingGroup: document.getElementById('gate-del-adr-pg').value.trim() || null,
          adrNotes: document.getElementById('gate-del-adr-notes').value.trim(),
          sealNumbers: document.getElementById('gate-del-seals').value.trim(),
          cirStatus: document.getElementById('gate-del-cir-status').value.trim() || null,
          notes: document.getElementById('gate-del-notes').value.trim()
        };

        const action = delId ? 'update_delivery_dossier' : 'create_delivery';
        callGateAction(action, payload).then(() => {
          closeModal('gate-delivery-modal');
        });
      });
    }

    const addUnitForm = document.getElementById('gate-add-unit-form');
    if (addUnitForm) {
      addUnitForm.addEventListener('submit', (e) => {
        e.preventDefault();
        const payload = {
          deliveryId: document.getElementById('gate-unit-del-id').value,
          externalCode: document.getElementById('gate-unit-code').value.trim(),
          lengthCm: parseFloat(document.getElementById('gate-unit-len').value) || null,
          widthCm: parseFloat(document.getElementById('gate-unit-wid').value) || null,
          heightCm: parseFloat(document.getElementById('gate-unit-hgt').value) || null,
          grossWeightKg: parseFloat(document.getElementById('gate-unit-weight').value) || null,
          packageCount: parseInt(document.getElementById('gate-unit-colli').value, 10) || 1,
          location: document.getElementById('gate-unit-loc').value.trim(),
          sealNumber: document.getElementById('gate-unit-seal').value.trim() || null,
          unitType: 'PALETA'
        };
        callGateAction('add_unit', payload).then(() => {
          closeModal('gate-add-unit-modal');
        });
      });
    }

    const dispCreateForm = document.getElementById('gate-dispatch-create-form');
    if (dispCreateForm) {
      dispCreateForm.addEventListener('submit', (e) => {
        e.preventDefault();
        const payload = {
          reference: document.getElementById('gate-disp-ref').value.trim(),
          vehicle: document.getElementById('gate-disp-vehicle').value.trim(),
          driver: document.getElementById('gate-disp-driver').value.trim(),
          ramp: document.getElementById('gate-disp-ramp').value.trim(),
          codesText: document.getElementById('gate-disp-codes-text').value.trim(),
          startHour: parseInt(document.getElementById('gate-disp-slot-hour').value, 10) || 8
        };
        callGateAction('create_dispatch', payload).then(() => {
          closeModal('gate-dispatch-create-modal');
        });
      });
    }

    const drvForm = document.getElementById('gate-driver-form');
    if (drvForm) {
      drvForm.addEventListener('submit', (e) => {
        e.preventDefault();
        const payload = {
          name: document.getElementById('gate-driver-name').value.trim(),
          company: document.getElementById('gate-driver-company').value.trim(),
          licensePlate: document.getElementById('gate-driver-plate').value.trim(),
          phone: document.getElementById('gate-driver-phone').value.trim(),
          badgeNumber: document.getElementById('gate-driver-badge').value.trim(),
          deliveryId: document.getElementById('gate-driver-delivery-select').value || null,
          notes: document.getElementById('gate-driver-notes').value.trim()
        };
        callGateAction('checkin_driver', payload).then(() => {
          closeModal('gate-driver-modal');
        });
      });
    }

    const t1Form = document.getElementById('t1-add-form');
    if (t1Form) {
      t1Form.addEventListener('submit', (e) => {
        e.preventDefault();
        const payload = {
          documentNumber: document.getElementById('t1-form-num').value.trim(),
          documentType: document.getElementById('t1-form-type').value,
          carrierSide: document.getElementById('t1-form-carrier').value,
          packageCount: parseInt(document.getElementById('t1-form-count').value, 10) || 1,
          notes: document.getElementById('t1-form-notes').value.trim()
        };
        callT1Action('t1_add', payload).then(() => {
          closeModal('t1-add-modal');
        });
      });
    }

    // Filter event listeners
    const searchDel = document.getElementById('gate-del-search');
    const filterDelKind = document.getElementById('gate-del-filter-kind');
    const filterDelStatus = document.getElementById('gate-del-filter-status');
    if (searchDel) searchDel.addEventListener('input', renderDeliveriesSubView);
    if (filterDelKind) filterDelKind.addEventListener('change', renderDeliveriesSubView);
    if (filterDelStatus) filterDelStatus.addEventListener('change', renderDeliveriesSubView);

    const searchUnit = document.getElementById('gate-unit-search');
    const filterUnitAlley = document.getElementById('gate-unit-filter-alley');
    const filterUnitState = document.getElementById('gate-unit-filter-state');
    if (searchUnit) searchUnit.addEventListener('input', renderUnitsSubView);
    if (filterUnitAlley) filterUnitAlley.addEventListener('change', renderUnitsSubView);
    if (filterUnitState) filterUnitState.addEventListener('change', renderUnitsSubView);

    const filterPhotoCat = document.getElementById('gate-photo-filter-category');
    const searchPhoto = document.getElementById('gate-photo-search');
    if (filterPhotoCat) filterPhotoCat.addEventListener('change', renderPhotosSubView);
    if (searchPhoto) searchPhoto.addEventListener('input', renderPhotosSubView);

    const searchT1 = document.getElementById('t1-search');
    const filterT1Type = document.getElementById('t1-filter-type');
    if (searchT1) searchT1.addEventListener('input', renderT1View);
    if (filterT1Type) filterT1Type.addEventListener('change', renderT1View);

    refreshGateAndT1Data(true);
  };

  window.appendDispatchUnitCode = function(code) {
    const area = document.getElementById('gate-disp-codes-text');
    if (!area) return;
    const cur = area.value.trim();
    if (!cur) area.value = code;
    else if (!cur.includes(code)) area.value = cur + '\n' + code;
  };

})();
