const fs = require('fs');

let code = fs.readFileSync('./app/build_glass_wms.js', 'utf8');

// 1. Insert button in Top Glass Navigation Bar
const oldBtnTag = '<button id="open-staging-btn"';
const newBtnCode = `<button id="open-cms-btn" class="px-2.5 py-1.5 rounded-lg bg-cyan-500/10 hover:bg-cyan-500/20 text-cyan-300 border border-cyan-500/30 text-xs font-semibold transition flex items-center gap-1.5" title="Otwórz zewnętrzny Panel CMS / Admin">
            <i data-lucide="globe" class="w-3.5 h-3.5 text-cyan-400"></i>
            <span class="hidden md:inline" id="cms-btn-label">Panel CMS</span>
            <i data-lucide="external-link" class="w-3 h-3 text-cyan-400/70"></i>
          </button>
          <button id="open-staging-btn"`;

if (!code.includes('id="open-cms-btn"')) {
  code = code.replace(oldBtnTag, newBtnCode);
}

// 2. Insert CMS Modal before end of Modals section
const modalMarker = '<!-- 4. SMART STAGING / BULK IMPORT MODAL -->';
const cmsModalCode = `<!-- 5. EXTERNAL CMS & ADMIN LINK MODAL -->
  <div id="cms-modal" class="hidden fixed inset-0 bg-black/80 backdrop-blur-md flex items-center justify-center p-3 sm:p-5 z-50 overflow-y-auto">
    <div class="glass-panel rounded-2xl p-5 max-w-2xl w-full border border-white/10 shadow-2xl my-6">
      
      <div class="flex items-center justify-between border-b border-white/10 pb-3 mb-4">
        <div class="flex items-center gap-2.5">
          <div class="p-2 rounded-xl bg-cyan-500/20 text-cyan-300 border border-cyan-500/30">
            <i data-lucide="globe" class="w-5 h-5"></i>
          </div>
          <div>
            <h3 class="text-sm sm:text-base font-bold text-white">Centrum Połączeń CMS & Panel Zewnętrzny</h3>
            <p class="text-[10px] text-slate-400">Dynamiczny odnośnik do Twojego zewnętrznego panelu administracyjnego</p>
          </div>
        </div>
        <button id="close-cms-modal-btn" class="text-slate-400 hover:text-white"><i data-lucide="x" class="w-5 h-5"></i></button>
      </div>

      <!-- Quick Launch Card -->
      <div class="p-4 rounded-xl bg-gradient-to-r from-cyan-950/60 via-slate-900/80 to-blue-950/60 border border-cyan-500/30 mb-4 flex flex-col sm:flex-row items-start sm:items-center justify-between gap-3 shadow-lg">
        <div>
          <div class="flex items-center gap-2">
            <span class="w-2 h-2 rounded-full bg-emerald-400 live-pulse"></span>
            <span id="cms-active-name" class="text-xs font-extrabold text-white uppercase tracking-wider">Główny Panel Administracyjny CMS</span>
          </div>
          <p id="cms-active-url-display" class="text-[11px] font-mono text-cyan-300/80 mt-1 truncate max-w-md">https://admin.twojadomena.pl</p>
        </div>
        <div class="flex items-center gap-2 w-full sm:w-auto">
          <button id="launch-cms-direct-btn" class="w-full sm:w-auto px-4 py-2 rounded-xl bg-gradient-to-r from-cyan-600 to-blue-600 hover:from-cyan-500 hover:to-blue-500 text-white font-bold text-xs shadow-[0_0_15px_rgba(6,182,212,0.4)] transition flex items-center justify-center gap-2">
            <span>Przejdź do Panelu</span>
            <i data-lucide="external-link" class="w-4 h-4"></i>
          </button>
        </div>
      </div>

      <!-- Configurator Form -->
      <div class="space-y-3 border-t border-white/10 pt-4 text-xs">
        <h4 class="font-bold text-slate-200 uppercase tracking-wider text-[11px] flex items-center gap-1.5">
          <i data-lucide="sliders" class="w-3.5 h-3.5 text-blue-400"></i> Konfiguracja Odnośnika (Synchronizacja w Czasie Rzeczywistym)
        </h4>

        <div class="grid grid-cols-1 sm:grid-cols-2 gap-2">
          <div>
            <label class="block text-[10px] font-bold text-slate-400 uppercase mb-1">Nazwa Odnośnika w Nagłówku</label>
            <input type="text" id="cms-name-input" value="Panel CMS" placeholder="np. Sklep CMS / WordPress / Strapi" class="glass-input w-full rounded-lg p-2.5 font-bold">
          </div>
          <div>
            <label class="block text-[10px] font-bold text-slate-400 uppercase mb-1">Adres URL Panelu Admina</label>
            <input type="url" id="cms-url-input" value="https://admin.twojadomena.pl" placeholder="https://twojadomena.pl/wp-admin" class="glass-input w-full rounded-lg p-2.5 font-mono">
          </div>
        </div>

        <!-- Presets Buttons -->
        <div>
          <label class="block text-[10px] font-bold text-slate-400 uppercase mb-1.5">Szybkie Szablony (Presets)</label>
          <div class="flex flex-wrap gap-1.5">
            <button type="button" id="preset-wp" class="px-2.5 py-1 rounded bg-slate-800 hover:bg-slate-700 text-slate-300 border border-white/10 text-[10px] font-semibold transition">WordPress (/wp-admin)</button>
            <button type="button" id="preset-strapi" class="px-2.5 py-1 rounded bg-slate-800 hover:bg-slate-700 text-slate-300 border border-white/10 text-[10px] font-semibold transition">Strapi Panel</button>
            <button type="button" id="preset-supabase" class="px-2.5 py-1 rounded bg-slate-800 hover:bg-slate-700 text-slate-300 border border-white/10 text-[10px] font-semibold transition">Supabase Console</button>
            <button type="button" id="preset-shopify" class="px-2.5 py-1 rounded bg-slate-800 hover:bg-slate-700 text-slate-300 border border-white/10 text-[10px] font-semibold transition">Shopify Admin</button>
          </div>
        </div>

        <!-- Embedded iFrame Preview Option -->
        <div class="pt-2">
          <button id="toggle-cms-iframe-btn" class="w-full py-2 rounded-xl bg-slate-900 hover:bg-slate-800 text-cyan-300 border border-cyan-500/20 text-xs font-bold transition flex items-center justify-center gap-2">
            <i data-lucide="layout" class="w-4 h-4"></i>
            <span>Pokaż / Ukryj Wbudowany Podgląd w Aplikacji (iFrame Window)</span>
          </button>
        </div>

        <div id="cms-iframe-container" class="hidden mt-3 border border-white/10 rounded-xl overflow-hidden bg-black/50 h-80 relative">
          <iframe id="cms-iframe" src="" class="w-full h-full border-none"></iframe>
          <div class="absolute top-2 right-2 bg-black/70 backdrop-blur text-[9px] font-mono text-slate-300 px-2 py-1 rounded border border-white/10">
            Wbudowany Podgląd CMS
          </div>
        </div>

        <div class="pt-3 border-t border-white/10 flex items-center justify-between">
          <span class="text-[10px] text-slate-400">Zmiana adresu zsynchronizuje się na wszystkich stanowiskach.</span>
          <button id="save-cms-config-btn" class="px-5 py-2 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white font-bold text-xs shadow-[0_0_15px_rgba(6,182,212,0.4)] transition">
            Zapisz Odnośnik
          </button>
        </div>

      </div>

    </div>
  </div>

  ` + modalMarker;

if (!code.includes('id="cms-modal"')) {
  code = code.replace(modalMarker, cmsModalCode);
}

// 3. Add JS state and listeners for CMS link
const jsStart = 'let stagingParsedAwbs = [];';
const cmsJsState = `let stagingParsedAwbs = [];
    let cmsConfig = {
      name: localStorage.getItem('kapi_cms_name') || 'Panel CMS',
      url: localStorage.getItem('kapi_cms_url') || 'https://admin.twojadomena.pl'
    };`;

if (!code.includes('kapi_cms_name')) {
  code = code.replace(jsStart, cmsJsState);
}

// 4. In JS, update UI and add click handlers
const jsSetupMarker = "document.getElementById('open-staging-btn').addEventListener('click'";
const cmsJsLogic = `
    // CMS External Link Logic
    function applyCmsConfig(cfg) {
      if (cfg.name) {
        cmsConfig.name = cfg.name;
        localStorage.setItem('kapi_cms_name', cfg.name);
        const btnLabel = document.getElementById('cms-btn-label');
        if (btnLabel) btnLabel.innerText = cfg.name;
        const activeName = document.getElementById('cms-active-name');
        if (activeName) activeName.innerText = cfg.name;
      }
      if (cfg.url) {
        cmsConfig.url = cfg.url;
        localStorage.setItem('kapi_cms_url', cfg.url);
        const activeUrl = document.getElementById('cms-active-url-display');
        if (activeUrl) activeUrl.innerText = cfg.url;
      }
    }

    document.getElementById('open-cms-btn').addEventListener('click', () => {
      AudioEngine.playSuccess();
      document.getElementById('cms-name-input').value = cmsConfig.name;
      document.getElementById('cms-url-input').value = cmsConfig.url;
      document.getElementById('cms-modal').classList.remove('hidden');
      applyCmsConfig(cmsConfig);
    });

    document.getElementById('close-cms-modal-btn').addEventListener('click', () => {
      document.getElementById('cms-modal').classList.add('hidden');
    });

    document.getElementById('launch-cms-direct-btn').addEventListener('click', () => {
      AudioEngine.playSuccess();
      let targetUrl = cmsConfig.url;
      if (!targetUrl.startsWith('http://') && !targetUrl.startsWith('https://')) {
        targetUrl = 'https://' + targetUrl;
      }
      window.open(targetUrl, '_blank', 'noopener,noreferrer');
      showToast('Otwarto panel CMS w nowej karcie', 'info');
    });

    document.getElementById('save-cms-config-btn').addEventListener('click', () => {
      AudioEngine.playSuccess();
      const newName = document.getElementById('cms-name-input').value.trim() || 'Panel CMS';
      const newUrl = document.getElementById('cms-url-input').value.trim() || 'https://admin.twojadomena.pl';
      applyCmsConfig({ name: newName, url: newUrl });
      showToast('Zapisano i zsynchronizowano odnośnik do panelu CMS!', 'success');
      document.getElementById('cms-modal').classList.add('hidden');
    });

    document.getElementById('preset-wp').addEventListener('click', () => {
      document.getElementById('cms-name-input').value = 'WordPress Admin';
      document.getElementById('cms-url-input').value = 'https://twojadomena.pl/wp-admin';
    });
    document.getElementById('preset-strapi').addEventListener('click', () => {
      document.getElementById('cms-name-input').value = 'Strapi CMS';
      document.getElementById('cms-url-input').value = 'https://admin.twojadomena.pl';
    });
    document.getElementById('preset-supabase').addEventListener('click', () => {
      document.getElementById('cms-name-input').value = 'Supabase Console';
      document.getElementById('cms-url-input').value = 'https://supabase.com/dashboard';
    });
    document.getElementById('preset-shopify').addEventListener('click', () => {
      document.getElementById('cms-name-input').value = 'Shopify Admin';
      document.getElementById('cms-url-input').value = 'https://admin.shopify.com';
    });

    document.getElementById('toggle-cms-iframe-btn').addEventListener('click', () => {
      const container = document.getElementById('cms-iframe-container');
      const iframe = document.getElementById('cms-iframe');
      if (container.classList.contains('hidden')) {
        let targetUrl = cmsConfig.url;
        if (!targetUrl.startsWith('http://') && !targetUrl.startsWith('https://')) {
          targetUrl = 'https://' + targetUrl;
        }
        iframe.src = targetUrl;
        container.classList.remove('hidden');
      } else {
        container.classList.add('hidden');
        iframe.src = '';
      }
    });

    setTimeout(() => { applyCmsConfig(cmsConfig); }, 300);

    ` + jsSetupMarker;

if (!code.includes('open-cms-btn')) {
  code = code.replace(jsSetupMarker, cmsJsLogic);
}

fs.writeFileSync('./app/build_glass_wms.js', code, 'utf8');
console.log('Successfully updated build_glass_wms.js with CMS feature!');
