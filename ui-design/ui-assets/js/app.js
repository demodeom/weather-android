/* 云境天气 · 交互控制层（状态 / 渲染 / 事件） */
(function () {
  'use strict';
  const WD = window.WeatherData;
  const R = window.AppRender;
  const $ = function (sel, root) { return (root || document).querySelector(sel); };
  const $$ = function (sel, root) { return Array.prototype.slice.call((root || document).querySelectorAll(sel)); };
  const pad2 = function (n) { return n < 10 ? '0' + n : '' + n; };

  const app = $('#app');
  const homePage = $('#page-home');
  const homeInner = $('#homeInner');
  const homeContent = $('#homeContent');
  const citiesPage = $('#page-cities');
  const aboutPage = $('#page-about');
  const loadbar = $('#loadbar');
  const ptr = $('#ptr');
  const ptrText = $('#ptrText');
  const viewport = $('#viewport');
  const searchBtn = $('#searchBtn');
  const homeBadge = $('#homeBadge');
  const locationBadge = $('#locationBadge');
  const locationNotice = $('#locationNotice');
  const searchBackdrop = $('#searchBackdrop');
  const searchPanel = $('#searchPanel');
  const searchField = $('#searchField');
  const searchInput = $('#searchInput');
  const searchClear = $('#searchClear');
  const searchBody = $('#searchBody');
  const sheetBackdrop = $('#sheetBackdrop');
  const daySheet = $('#daySheet');
  const daySheetBody = $('#daySheetBody');
  const toast = $('#toast');
  const toastText = $('#toastText');
  const toastAction = $('#toastAction');
  const cityList = $('#cityList');
  const editCitiesBtn = $('#editCitiesBtn');
  const addCityBtn = $('#addCityBtn');
  const aboutContent = $('#aboutContent');

  const STORAGE_KEY = 'yunjing-weather-ui-v1';
  const DEFAULT_SAVED = ['guangzhou', 'shenzhen', 'shanghai', 'beijing', 'chengdu', 'harbin'];
  const LOCATION_DEMO = { device: 'guangzhou', denied: 'shenzhen', off: 'shenzhen' };
  let locationScenario = 'device';

  function defaultState() {
    return {
      unit: 'c', night: false, auto: true, saved: DEFAULT_SAVED.slice(), cityId: null,
      defaultCityId: null, lastCityId: null, locationPromptShown: false,
      recent: ['shanghai', 'beijing'], edit: false, hourIdx: 0, sheetDay: 0, refreshing: false, updated: '14:28 更新'
    };
  }
  let state = defaultState();

  function loadState() {
    try {
      const raw = window.localStorage.getItem(STORAGE_KEY);
      if (!raw) return;
      const p = JSON.parse(raw);
      if (p.unit === 'f' || p.unit === 'c') state.unit = p.unit;
      if (typeof p.night === 'boolean') state.night = p.night;
      if (typeof p.auto === 'boolean') state.auto = p.auto;
      if (Array.isArray(p.saved)) {
        const ids = [];
        p.saved.forEach(function (id) { if (WD.cities[id] && ids.indexOf(id) === -1) ids.push(id); });
        if (ids.length) state.saved = ids;
      }
      if (cityPages().includes(p.defaultCityId)) state.defaultCityId = p.defaultCityId;
      const lastCityId = p.lastCityId || p.cityId;
      if (cityPages().includes(lastCityId)) state.lastCityId = lastCityId;
      state.locationPromptShown = p.locationPromptShown === true;
      if (Array.isArray(p.recent)) {
        state.recent = [];
        p.recent.forEach(function (id) { if (WD.cities[id] && state.recent.indexOf(id) === -1) state.recent.push(id); });
        state.recent = state.recent.slice(0, 4);
      }
    } catch (e) { /* 忽略本地存储异常 */ }
  }
  function persist() {
    try {
      window.localStorage.setItem(STORAGE_KEY, JSON.stringify({
        unit: state.unit, night: state.night, auto: state.auto, saved: state.saved, recent: state.recent,
        defaultCityId: state.defaultCityId, lastCityId: state.lastCityId, locationPromptShown: state.locationPromptShown
      }));
    } catch (e) { /* 忽略本地存储异常 */ }
  }

  function city() { return WD.cities[state.cityId]; }
  function locationCityId() { return LOCATION_DEMO[locationScenario]; }
  function cityPages() { return [locationCityId()].concat(state.saved.filter(function (id) { return id !== locationCityId(); })); }
  function isDeviceCity(id) { return locationScenario === 'device' && id === locationCityId(); }
  function startupCityId() { return state.defaultCityId || state.lastCityId || locationCityId(); }
  function useIcon(id, cls) { return '<svg class="ico' + (cls ? ' ' + cls : '') + '" aria-hidden="true"><use href="#' + id + '"/></svg>'; }
  function fmt(v) { const n = Math.round(state.unit === 'f' ? v * 9 / 5 + 32 : v); return String(n === 0 ? 0 : n); }
  function temp(v) { return fmt(v) + '°'; }

  R.init({ state: function () { return state; }, t: temp, fmt: fmt, icon: WD.iconPath, use: useIcon, isDeviceCity: isDeviceCity });

  /* ---------------- 渲染 ---------------- */
  function applyTheme() {
    const c = city();
    app.dataset.theme = c.theme;
    app.classList.toggle('is-night', !!state.night);
    const meta = document.querySelector('meta[name="theme-color"]');
    if (meta) meta.setAttribute('content', state.night ? '#0b1430' : '#164fc4');
  }

  function renderHome(withEnter) {
    const c = city();
    $('#cityName').textContent = c.name;
    $('#citySub').textContent = c.id === locationCityId() && locationScenario !== 'device' ? c.sub + ' · MSN 估算' : c.sub;
    locationBadge.hidden = !isDeviceCity(c.id);
    if (c.id !== locationCityId()) locationNotice.hidden = true;
    homeBadge.hidden = c.id !== state.defaultCityId;
    state.hourIdx = Math.max(0, Math.min(state.hourIdx, c.hourly.length - 1));
    homeContent.innerHTML = R.hero(c) + R.hourlyCard(c) + R.dailyCard(c) + R.aqiCard(c) + R.tilesCard(c) + R.lifeCard(c) + R.foot();
    homeContent.classList.remove('enter');
    if (withEnter) { void homeContent.offsetWidth; homeContent.classList.add('enter'); }
  }

  function renderCities() {
    $('#citiesSub').textContent = '共 ' + cityPages().length + ' 个城市 · 当前：' + city().name;
    editCitiesBtn.textContent = state.edit ? '完成' : '编辑';
    editCitiesBtn.classList.toggle('is-on', state.edit);
    editCitiesBtn.setAttribute('aria-pressed', state.edit ? 'true' : 'false');
    cityList.classList.toggle('is-editing', state.edit);
    cityList.innerHTML = cityPages().map(function (id) { return R.cityCard(WD.cities[id], id === locationCityId()); }).join('');
  }

  function renderAbout() { aboutContent.innerHTML = R.about(); }

  function renderPager() {
    const pages = cityPages();
    const index = pages.indexOf(state.cityId);
    const next = WD.cities[pages[index + 1]];
    const previous = WD.cities[pages[index - 1]];
    const guide = '<span>左右滑动切换城市</span><span>' + (index + 1) + ' / ' + pages.length + '</span>';
    $('#weatherGuide').innerHTML = pagerButton(-1, previous?.name) + guide + pagerButton(1, next ? next.name : '关于');
    $('#aboutGuide').innerHTML = pagerButton(-1, WD.cities[pages[pages.length - 1]].name) + '<span>关于 · 最后一页</span>' + pagerButton(1);
  }

  function pagerButton(direction, label) {
    return '<button class="pager-guide__arrow" type="button" data-step="' + direction + '"' +
      (label ? ' aria-label="查看' + label + '" title="' + label + '"' : ' disabled') + '>' +
      useIcon(direction < 0 ? 'i-back' : 'i-chev-right') + '</button>';
  }

  function maybeShowLocationNotice() {
    if (locationScenario === 'device' || state.locationPromptShown || state.defaultCityId || state.lastCityId || city().id !== locationCityId()) return;
    const serviceOff = locationScenario === 'off';
    $('#locationNoticeTitle').textContent = serviceOff ? '手机定位尚未开启' : '允许访问手机位置？';
    $('#enableLocation').textContent = serviceOff ? '打开定位' : '授权定位';
    locationNotice.hidden = false;
    state.locationPromptShown = true;
    persist();
  }

  /* ---------------- 搜索 ---------------- */
  let searchTimer = null, focusTimer = null, searchQuery = '', searchLoading = false, searchResults = [];
  const HOT = ['beijing', 'shanghai', 'guangzhou', 'shenzhen', 'chengdu', 'hangzhou', 'harbin', 'tokyo', 'london'];

  function syncSearchField() { searchField.classList.toggle('has-value', !!searchInput.value); }

  function runSearchNow(q) {
    const needle = q.toLowerCase();
    searchResults = WD.cityIds.map(function (id) { return WD.cities[id]; }).filter(function (c) {
      const hay = (c.name + ' ' + c.region + ' ' + c.sub + ' ' + c.py + ' ' + c.id).toLowerCase();
      return hay.indexOf(needle) !== -1;
    });
  }

  function renderSearch() {
    const q = searchQuery.trim();
    if (!q) {
      let html = '';
      const mine = state.saved.filter(function (id) { return id !== state.cityId; }).map(function (id) { return WD.cities[id]; });
      if (mine.length) html += '<div class="sec-title"><span>我的城市</span><span>' + mine.length + ' 个</span></div><div>' + mine.map(R.searchResult).join('') + '</div>';
      html += '<div class="sec-title"><span>热门城市</span><span>点击直接切换</span></div><div class="chips">' +
        HOT.map(function (id) { return '<button class="chip" type="button" data-pick="' + id + '">' + WD.cities[id].name + '</button>'; }).join('') + '</div>';
      const rec = state.recent.filter(function (id) { return !!WD.cities[id]; });
      if (rec.length) html += '<div class="sec-title"><span>最近搜索</span></div><div class="chips">' +
        rec.map(function (id) { return '<button class="chip" type="button" data-pick="' + id + '">' + useIcon('i-clock') + WD.cities[id].name + '</button>'; }).join('') + '</div>';
      html += '<p class="search-tip">支持按城市名、区县或拼音搜索，例如「hangzhou」「杭州」<br>天气数据为演示数据 · 来源 MSN 天气</p>';
      searchBody.innerHTML = html;
      return;
    }
    if (searchLoading) { searchBody.innerHTML = R.searchSkeleton(q); return; }
    if (!searchResults.length) { searchBody.innerHTML = R.searchEmpty(q); return; }
    searchBody.innerHTML = '<div class="sec-title"><span>搜索结果</span><span>' + searchResults.length + ' 条</span></div><div>' + searchResults.map(R.searchResult).join('') + '</div><p class="search-tip">点击结果即可添加并切换天气</p>';
  }

  function openSearch(prefill) {
    clearTimeout(searchTimer);
    closeSheet();
    searchQuery = typeof prefill === 'string' ? prefill : '';
    searchInput.value = searchQuery;
    searchLoading = false;
    if (searchQuery.trim()) runSearchNow(searchQuery.trim()); else searchResults = [];
    syncSearchField();
    renderSearch();
    searchBackdrop.classList.add('is-open');
    searchPanel.classList.add('is-open');
    searchPanel.inert = false;
    viewport.inert = true;
    searchBody.scrollTop = 0;
    clearTimeout(focusTimer);
    focusTimer = setTimeout(function () {
      if (!searchPanel.classList.contains('is-open')) return;
      try { searchInput.focus({ preventScroll: true }); } catch (e) { try { searchInput.focus(); } catch (e2) { } }
    }, 420);
  }

  function closeSearch() {
    if (!searchPanel.classList.contains('is-open')) return;
    clearTimeout(searchTimer); clearTimeout(focusTimer);
    searchLoading = false;
    searchPanel.classList.remove('is-open');
    searchBackdrop.classList.remove('is-open');
    searchPanel.inert = true;
    viewport.inert = false;
    try { searchInput.blur(); } catch (e) { }
    (currentTab === 'cities' ? addCityBtn : searchBtn).focus({ preventScroll: true });
  }

  function pickCity(id) {
    const c = WD.cities[id];
    if (!c) return;
    const wasSaved = state.saved.indexOf(id) !== -1;
    if (!wasSaved) state.saved.push(id);
    state.recent = [id].concat(state.recent.filter(function (x) { return x !== id; })).slice(0, 4);
    closeSearch();
    selectCity(id, true);
    showToast((wasSaved ? '已切换到 ' : '已添加并切换到 ') + c.name);
  }

  /* ---------------- 导航 / 城市切换 ---------------- */
  let currentTab = 'home';

  function setTab(name) {
    if (name !== 'cities' && name !== 'about') name = 'home';
    closeSearch(); closeSheet();
    currentTab = name;
    $$('.page').forEach(function (p) { p.classList.toggle('is-active', p.id === 'page-' + name); });
    if (name === 'cities') renderCities();
    if (name === 'about') { renderAbout(); aboutPage.scrollTop = 0; }
    renderPager();
    try { window.history.replaceState(null, '', '#' + name); } catch (e) { }
  }

  function selectCity(id, animate) {
    const c = WD.cities[id];
    if (!c) return;
    if (!cityPages().includes(id)) state.saved.push(id);
    const changed = state.cityId !== id;
    state.cityId = id;
    state.lastCityId = id;
    state.hourIdx = 0;
    state.sheetDay = 0;
    state.edit = false;
    persist();
    applyTheme();
    renderHome(animate !== false && changed);
    setTab('home');
    homePage.scrollTop = 0;
    resetPtrInstant();
  }

  function stepPage(direction) {
    if (currentTab === 'cities' || searchPanel.classList.contains('is-open') || daySheet.classList.contains('is-open')) return;
    const pages = cityPages().concat('about');
    const index = pages.indexOf(currentTab === 'about' ? 'about' : state.cityId);
    const next = pages[index + direction];
    if (!next) return;
    if (next === 'about') setTab('about'); else selectCity(next, false);
    const page = next === 'about' ? aboutPage : homePage;
    if (!window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
      page.animate([{ transform: 'translateX(' + direction * 44 + 'px)', opacity: .45 }, { transform: 'translateX(0)', opacity: 1 }], { duration: 240, easing: 'ease-out' });
    }
  }

  function toggleDefaultCity(id) {
    const isDefault = state.defaultCityId === id;
    state.defaultCityId = isDefault ? null : id;
    persist();
    homeBadge.hidden = state.cityId !== state.defaultCityId;
    renderCities();
    $('[data-default-city="' + id + '"]', cityList).focus({ preventScroll: true });
    showToast(isDefault ? '已取消默认首页' : '已将' + WD.cities[id].name + '设为首页');
  }

  function chooseCity(id) {
    const c = WD.cities[id];
    if (!c) return;
    if (id === state.cityId) { setTab('home'); homePage.scrollTop = 0; return; }
    selectCity(id, true);
    showToast('已切换至 ' + c.name);
  }

  function removeCity(id) {
    const idx = state.saved.indexOf(id);
    if (idx === -1 || id === locationCityId()) return;
    const name = WD.cities[id].name;
    const wasDefault = state.defaultCityId === id;
    state.saved.splice(idx, 1);
    if (wasDefault) state.defaultCityId = null;
    if (state.lastCityId === id) state.lastCityId = null;
    state.recent = state.recent.filter(function (x) { return x !== id; });
    if (state.cityId === id) {
      state.cityId = startupCityId(); state.hourIdx = 0; state.sheetDay = 0;
      homePage.scrollTop = 0;
      applyTheme(); renderHome(false);
    }
    persist();
    renderCities();
    renderPager();
    showToast('已移除 ' + name, {
      actionLabel: '撤销', duration: 4600,
      onAction: function () {
        if (state.saved.indexOf(id) !== -1) return;
        state.saved.splice(Math.min(idx, state.saved.length), 0, id);
        if (wasDefault && !state.defaultCityId) state.defaultCityId = id;
        persist(); renderCities(); renderHome(false); renderPager();
        showToast('已恢复 ' + name);
      }
    });
  }

  /* ---------------- 每日详情弹层 ---------------- */
  function openSheet(index) {
    const c = city();
    const d = c.daily[index];
    if (!d) return;
    state.sheetDay = index;
    closeSearch();
    daySheetBody.innerHTML = R.daySheet(c, d);
    sheetBackdrop.classList.add('is-open');
    daySheet.classList.add('is-open');
    daySheet.scrollTop = 0;
  }
  function closeSheet() {
    if (!daySheet.classList.contains('is-open')) return;
    daySheet.classList.remove('is-open');
    sheetBackdrop.classList.remove('is-open');
  }

  /* ---------------- 逐小时 ---------------- */
  function selectHour(idx) {
    const c = city();
    if (!c.hourly[idx]) return;
    state.hourIdx = idx;
    $$('.hour', homeContent).forEach(function (b) {
      const on = Number(b.dataset.idx) === idx;
      b.classList.toggle('is-active', on);
      b.setAttribute('aria-pressed', on ? 'true' : 'false');
    });
    const d = $('#hourlyDetail');
    if (d) d.innerHTML = R.hourDetail(c, idx);
  }

  /* ---------------- 刷新 ---------------- */
  let refreshTimer = null;
  function refreshWeather(source) {
    if (state.refreshing) return;
    state.refreshing = true;
    loadbar.classList.add('is-loading');
    const eb = $('#heroEyebrow');
    if (eb) { eb.classList.add('is-loading'); eb.innerHTML = '<span class="hero__dot"></span>正在更新天气…'; }
    clearTimeout(refreshTimer);
    refreshTimer = setTimeout(function () {
      state.refreshing = false;
      state.updated = '刚刚更新';
      loadbar.classList.remove('is-loading');
      const cur = $('#heroEyebrow');
      if (cur) { cur.classList.remove('is-loading'); cur.innerHTML = '<span class="hero__dot"></span>实况 · 刚刚更新'; }
      showToast(source === 'pull' ? '下拉刷新完成 · 天气数据已更新' : '天气数据已更新');
    }, 950);
  }

  /* ---------------- 设置 ---------------- */
  function setUnit(u) {
    if ((u !== 'c' && u !== 'f') || state.unit === u) return;
    state.unit = u;
    persist();
    renderHome(false);
    renderCities();
    renderAbout();
    if (searchPanel.classList.contains('is-open')) {
      if (searchQuery.trim() && !searchLoading) runSearchNow(searchQuery.trim());
      renderSearch();
    }
    if (daySheet.classList.contains('is-open')) {
      const c = city();
      if (c.daily[state.sheetDay]) daySheetBody.innerHTML = R.daySheet(c, c.daily[state.sheetDay]);
    }
    showToast('温度单位已切换为' + (u === 'c' ? '摄氏度 °C' : '华氏度 °F'));
  }
  function setNight(on) {
    state.night = !!on;
    persist();
    applyTheme();
    showToast(state.night ? '夜间模式已开启' : '夜间模式已关闭');
  }
  function setAuto(on) {
    state.auto = !!on;
    persist();
    showToast(state.auto ? '已开启自动刷新 · 每 30 分钟' : '已关闭自动刷新');
  }
  function resetAll() {
    clearTimeout(refreshTimer);
    closeSearch(); closeSheet();
    try { window.localStorage.removeItem(STORAGE_KEY); } catch (e) { }
    state = defaultState();
    state.cityId = startupCityId();
    locationNotice.hidden = true;
    loadbar.classList.remove('is-loading');
    resetPtrInstant();
    applyTheme();
    renderHome(false);
    setTab('home');
    homePage.scrollTop = 0;
    maybeShowLocationNotice();
    showToast('已清除本地数据并恢复默认设置');
  }

  /* ---------------- 轻提示 ---------------- */
  let toastTimer = null;
  function hideToast() { toast.classList.remove('is-visible'); clearTimeout(toastTimer); }
  function showToast(text, opts) {
    opts = opts || {};
    toastText.textContent = text;
    if (opts.actionLabel && typeof opts.onAction === 'function') {
      toastAction.hidden = false;
      toastAction.textContent = opts.actionLabel;
      toastAction.onclick = function () { hideToast(); opts.onAction(); };
    } else {
      toastAction.hidden = true;
      toastAction.onclick = null;
    }
    toast.classList.add('is-visible');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(hideToast, opts.duration || (opts.actionLabel ? 4200 : 2200));
  }

  /* ---------------- 氛围粒子 ---------------- */
  function buildFx() {
    let html = '';
    for (let i = 0; i < 28; i++) {
      const size = (2 + Math.random() * 3.2).toFixed(1);
      const left = (Math.random() * 100).toFixed(1);
      const dur = (6 + Math.random() * 7).toFixed(1);
      const delay = (-Math.random() * 10).toFixed(1);
      const dx = (Math.round(Math.random() * 60) - 30) + 'px';
      html += '<i style="left:' + left + '%;width:' + size + 'px;height:' + size + 'px;animation-duration:' + dur + 's;animation-delay:' + delay + 's;--dx:' + dx + ';opacity:' + (0.45 + Math.random() * 0.5).toFixed(2) + '"></i>';
    }
    $('#snowLayer').innerHTML = html;
    html = '';
    for (let i = 0; i < 38; i++) {
      const size = (1 + Math.random() * 1.8).toFixed(1);
      const left = (Math.random() * 100).toFixed(1);
      const top = (Math.random() * 60).toFixed(1);
      const dur = (2.4 + Math.random() * 3).toFixed(1);
      const delay = (-Math.random() * 4).toFixed(1);
      html += '<i style="left:' + left + '%;top:' + top + '%;width:' + size + 'px;height:' + size + 'px;animation-duration:' + dur + 's;animation-delay:' + delay + 's"></i>';
    }
    $('#starLayer').innerHTML = html;
  }

  function tickClock() {
    const d = new Date();
    $('#statusTime').textContent = pad2(d.getHours()) + ':' + pad2(d.getMinutes());
  }

  /* ---------------- 下拉刷新（触摸） ---------------- */
  let ptrStart = null, ptrStartX = 0, ptrDist = 0, ptrActive = false, ptrResetTimer = null;
  const PTR_TRIGGER = 54;

  function resetPtrInstant() {
    ptrActive = false; ptrStart = null; ptrDist = 0;
    clearTimeout(ptrResetTimer);
    homeInner.style.transition = ''; homeInner.style.transform = '';
    ptr.style.transition = ''; ptr.style.opacity = '0'; ptr.style.transform = '';
    ptr.classList.remove('is-spinning'); ptrText.textContent = '下拉刷新';
  }
  function endPtr() {
    if (!ptrActive) return;
    ptrActive = false; ptrStart = null;
    const ready = ptrDist >= PTR_TRIGGER;
    homeInner.style.transition = 'transform .32s cubic-bezier(.2,.8,.2,1)';
    homeInner.style.transform = 'translateY(0)';
    ptr.style.transition = 'opacity .25s ease, transform .3s ease';
    ptr.style.opacity = '0';
    ptr.style.transform = 'translateY(-8px)';
    ptr.classList.remove('is-spinning');
    ptrText.textContent = '下拉刷新';
    ptrDist = 0;
    clearTimeout(ptrResetTimer);
    ptrResetTimer = setTimeout(function () {
      homeInner.style.transition = ''; homeInner.style.transform = '';
      ptr.style.transition = ''; ptr.style.transform = '';
    }, 380);
    if (ready) refreshWeather('pull');
  }

  /* ---------------- 事件绑定 ---------------- */
  function bindEvents() {
    searchBtn.addEventListener('click', function () { openSearch(); });
    $('#backToAbout').addEventListener('click', function () { setTab('about'); });
    $('#skipLocation').addEventListener('click', function () { locationNotice.hidden = true; });
    $('#enableLocation').addEventListener('click', function () {
      locationNotice.hidden = true;
      locationScenario = 'device';
      selectCity(locationCityId(), true);
      showToast('已切换至手机定位 · 演示');
    });

    viewport.addEventListener('click', function (e) {
      const arrow = e.target.closest('[data-step]');
      if (arrow) {
        stepPage(Number(arrow.dataset.step));
        const guide = currentTab === 'about' ? '#aboutGuide' : '#weatherGuide';
        const focusTarget = $(guide + ' [data-step="' + arrow.dataset.step + '"]:enabled') || $(guide + ' [data-step]:enabled');
        focusTarget?.focus({ preventScroll: true });
      }
    });

    // 首页内容（事件委托）
    homeContent.addEventListener('click', function (e) {
      if (hsMoved) { e.stopPropagation(); e.preventDefault(); hsMoved = false; return; }
      const hourBtn = e.target.closest('.hour');
      if (hourBtn) { selectHour(Number(hourBtn.dataset.idx)); return; }
      const dayBtn = e.target.closest('.day-row');
      if (dayBtn) { openSheet(Number(dayBtn.dataset.day)); return; }
      const go = e.target.closest('[data-goto]');
      if (go) setTab(go.dataset.goto);
    });

    // 逐小时：鼠标拖拽横向滚动
    homeContent.addEventListener('pointerdown', function (e) {
      if (e.pointerType !== 'mouse' || e.button !== 0) return;
      const sc = e.target.closest('.hourly__scroller');
      if (!sc) return;
      hsDrag = { el: sc, x: e.clientX, left: sc.scrollLeft, moved: false };
    });
    window.addEventListener('pointermove', function (e) {
      if (!hsDrag) return;
      const dx = e.clientX - hsDrag.x;
      if (!hsDrag.moved && Math.abs(dx) > 5) { hsDrag.moved = true; hsDrag.el.classList.add('is-dragging'); }
      if (hsDrag.moved) hsDrag.el.scrollLeft = hsDrag.left - dx;
    });
    window.addEventListener('pointerup', endHsDrag);
    window.addEventListener('pointercancel', endHsDrag);

    // 城市页
    editCitiesBtn.addEventListener('click', function () {
      state.edit = !state.edit;
      renderCities();
    });
    addCityBtn.addEventListener('click', function () { openSearch(); });
    cityList.addEventListener('click', function (e) {
      const homeAction = e.target.closest('[data-default-city]');
      if (homeAction) { toggleDefaultCity(homeAction.dataset.defaultCity); return; }
      const del = e.target.closest('[data-del]');
      if (del) { e.stopPropagation(); removeCity(del.dataset.del); return; }
      const card = e.target.closest('[data-city]');
      if (card) chooseCity(card.dataset.city);
    });
    cityList.addEventListener('keydown', function (e) {
      if (e.key !== 'Enter' && e.key !== ' ') return;
      const card = e.target.closest('[data-city]');
      if (!card) return;
      e.preventDefault();
      chooseCity(card.dataset.city);
    });

    // 搜索面板
    searchBackdrop.addEventListener('click', closeSearch);
    $('#searchBack').addEventListener('click', closeSearch);
    searchClear.addEventListener('click', function () {
      searchInput.value = '';
      searchQuery = '';
      syncSearchField();
      clearTimeout(searchTimer);
      searchLoading = false;
      searchResults = [];
      renderSearch();
      try { searchInput.focus(); } catch (e) { }
    });
    searchInput.addEventListener('input', function () {
      searchQuery = searchInput.value;
      syncSearchField();
      clearTimeout(searchTimer);
      const q = searchQuery.trim();
      if (!q) { searchLoading = false; searchResults = []; renderSearch(); return; }
      searchLoading = true;
      renderSearch();
      searchTimer = setTimeout(function () {
        runSearchNow(q);
        searchLoading = false;
        if (searchQuery.trim() === q) renderSearch();
      }, 240);
    });
    searchInput.addEventListener('keydown', function (e) {
      if (e.key !== 'Enter') return;
      e.preventDefault();
      const q = searchQuery.trim();
      if (!q) return;
      clearTimeout(searchTimer);
      runSearchNow(q);
      searchLoading = false;
      if (searchResults.length) pickCity(searchResults[0].id); else renderSearch();
    });
    searchBody.addEventListener('click', function (e) {
      const el = e.target.closest('[data-pick]');
      if (el) pickCity(el.dataset.pick);
    });

    // 每日详情弹层
    sheetBackdrop.addEventListener('click', closeSheet);
    daySheet.addEventListener('click', function (e) {
      if (e.target.closest('[data-close-sheet]')) closeSheet();
    });

    // 关于页（设置）
    aboutContent.addEventListener('click', function (e) {
      const unitBtn = e.target.closest('[data-unit]');
      if (unitBtn) { setUnit(unitBtn.dataset.unit); return; }
      if (e.target.closest('[data-goto="cities"]')) setTab('cities');
      if (e.target.closest('#clearDataBtn')) resetAll();
    });
    aboutContent.addEventListener('change', function (e) {
      if (e.target.id === 'nightSwitch') setNight(e.target.checked);
      if (e.target.id === 'autoSwitch') setAuto(e.target.checked);
    });

    // 键盘：Esc 关闭浮层，方向键切换城市
    document.addEventListener('keydown', function (e) {
      if (e.key === 'Escape') {
        if (daySheet.classList.contains('is-open')) closeSheet();
        else if (searchPanel.classList.contains('is-open')) closeSearch();
        else if (currentTab === 'cities') setTab('about');
        return;
      }
      if (e.altKey || e.ctrlKey || e.metaKey || e.target.closest('input, textarea, select, .hourly__scroller')) return;
      if (e.key === 'ArrowLeft' || e.key === 'ArrowRight') stepPage(e.key === 'ArrowLeft' ? -1 : 1);
    });

    // 城市滑动和下拉刷新共享方向判断，逐小时预报保留原生横向滚动。
    let swipe = null, swipeConsumed = false;
    viewport.addEventListener('pointerdown', function (e) {
      if (!e.isPrimary || e.button !== 0 || currentTab === 'cities') return;
      if (e.target.closest('input, label, .hourly__scroller, .topbar__actions, .location-notice')) return;
      if (!e.target.closest('.page--home.is-active, .page--about.is-active')) return;
      swipe = { id: e.pointerId, x: e.clientX, y: e.clientY, axis: null };
    });
    window.addEventListener('pointermove', function (e) {
      if (!swipe || swipe.id !== e.pointerId || swipe.axis) return;
      const dx = Math.abs(e.clientX - swipe.x), dy = Math.abs(e.clientY - swipe.y);
      if (Math.max(dx, dy) < 12) return;
      swipe.axis = dx > dy ? 'x' : 'y';
      if (swipe.axis === 'x') resetPtrInstant();
    });
    window.addEventListener('pointerup', function (e) {
      if (!swipe || swipe.id !== e.pointerId) return;
      const dx = e.clientX - swipe.x;
      if (swipe.axis === 'x' && Math.abs(dx) >= 48) {
        swipeConsumed = true;
        stepPage(dx < 0 ? 1 : -1);
        setTimeout(function () { swipeConsumed = false; }, 80);
      }
      swipe = null;
    });
    window.addEventListener('pointercancel', function (e) { if (swipe?.id === e.pointerId) swipe = null; });
    viewport.addEventListener('click', function (e) {
      if (swipeConsumed) { e.preventDefault(); e.stopPropagation(); }
    }, true);

    // 下拉刷新：触摸（移动端）与鼠标拖拽（桌面预览）
    function applyPtr(dy) {
      ptrDist = Math.min(Math.max(dy, 0) * 0.45, 76);
      homeInner.style.transform = 'translateY(' + ptrDist + 'px)';
      ptr.style.opacity = String(Math.min(1, ptrDist / 36));
      ptr.style.transform = 'translateY(' + (-10 + ptrDist * 0.55) + 'px)';
      const ready = ptrDist >= PTR_TRIGGER;
      ptr.classList.toggle('is-spinning', ready);
      ptrText.textContent = ready ? '松开立即刷新' : '下拉刷新';
    }
    homePage.addEventListener('touchstart', function (e) {
      if (state.refreshing || homePage.scrollTop > 0 || e.touches.length !== 1 || e.target.closest('button, .hourly__scroller')) return;
      clearTimeout(ptrResetTimer);
      ptrStart = e.touches[0].clientY;
      ptrStartX = e.touches[0].clientX;
      ptrDist = 0; ptrActive = true;
      homeInner.style.transition = 'none';
      ptr.style.transition = 'none';
    }, { passive: true });
    homePage.addEventListener('touchmove', function (e) {
      if (!ptrActive || ptrStart == null) return;
      const dy = e.touches[0].clientY - ptrStart;
      if (Math.abs(e.touches[0].clientX - ptrStartX) > Math.abs(dy)) { resetPtrInstant(); return; }
      if (dy <= 0 || homePage.scrollTop > 0) {
        if (dy <= 0) endPtr();
        return;
      }
      if (e.cancelable) e.preventDefault();
      applyPtr(dy);
    }, { passive: false });
    homePage.addEventListener('touchend', endPtr);
    homePage.addEventListener('touchcancel', resetPtrInstant);

    homePage.addEventListener('pointerdown', function (e) {
      if (e.pointerType !== 'mouse' || e.button !== 0) return;
      if (state.refreshing || homePage.scrollTop > 0) return;
      if (e.target.closest('button, .hourly__scroller')) return;
      clearTimeout(ptrResetTimer);
      ptrStart = e.clientY;
      ptrDist = 0; ptrActive = true;
      homeInner.style.transition = 'none';
      ptr.style.transition = 'none';
    });
    window.addEventListener('pointermove', function (e) {
      if (!ptrActive || e.pointerType !== 'mouse' || ptrStart == null || swipe?.axis !== 'y') return;
      const dy = e.clientY - ptrStart;
      if (dy <= 0) {
        if (ptrDist > 0) {
          ptrDist = 0; clearTimeout(ptrResetTimer);
          homeInner.style.transition = 'none'; homeInner.style.transform = '';
          ptr.style.transition = 'none'; ptr.style.opacity = '0'; ptr.style.transform = '';
          ptr.classList.remove('is-spinning'); ptrText.textContent = '下拉刷新';
        }
        return;
      }
      applyPtr(dy);
    });
    window.addEventListener('pointerup', function (e) { if (e.pointerType === 'mouse') endPtr(); });
    window.addEventListener('pointercancel', function (e) { if (e.pointerType === 'mouse') resetPtrInstant(); });
  }

  let hsDrag = null, hsMoved = false;
  function endHsDrag() {
    if (!hsDrag) return;
    if (hsDrag.moved) {
      hsMoved = true;
      setTimeout(function () { hsMoved = false; }, 80);
    }
    hsDrag.el.classList.remove('is-dragging');
    hsDrag = null;
  }

  /* ---------------- 初始化 ---------------- */
  function init() {
    const params = new URLSearchParams(window.location.search);
    const scenario = params.get('location');
    if (Object.hasOwn(LOCATION_DEMO, scenario)) locationScenario = scenario;
    loadState();
    buildFx();
    const previewCity = params.get('city');
    state.cityId = Object.hasOwn(WD.cities, previewCity) ? previewCity : startupCityId();
    if (!cityPages().includes(state.cityId)) state.saved.push(state.cityId);
    if (params.get('unit') === 'f') state.unit = 'f';
    if (params.get('night') === '1') state.night = true;

    const hash = (window.location.hash || '').replace('#', '');
    applyTheme();
    renderHome(false);
    renderCities();
    if (hash === 'cities' || hash === 'about') setTab(hash); else setTab('home');
    bindEvents();
    if (currentTab === 'home') {
      if (!previewCity) maybeShowLocationNotice();
      state.lastCityId = state.cityId;
      persist();
    }

    if (hash === 'search' || params.get('search')) {
      const prefill = params.get('search') || '';
      setTimeout(function () { openSearch(prefill); }, 140);
    }
    if (params.get('sheet') !== null && params.get('sheet') !== undefined && params.get('sheet') !== '') {
      const idx = Number(params.get('sheet')) || 0;
      setTimeout(function () { openSheet(idx); }, 220);
    }
    tickClock();
    setInterval(tickClock, 20000);
    // 自动刷新：开启后每 30 分钟更新一次（原型中仅演示状态与提示）
    setInterval(function () {
      if (state.auto && !state.refreshing) refreshWeather('auto');
    }, 30 * 60 * 1000);

    window.__ui = {
      selectCity: function (id) { selectCity(id, true); },
      pickCity: pickCity, chooseCity: chooseCity, removeCity: removeCity,
      setTab: setTab, openSearch: openSearch, closeSearch: closeSearch,
      openSheet: openSheet, closeSheet: closeSheet, setUnit: setUnit, setNight: setNight, setAuto: setAuto,
      refreshWeather: refreshWeather, resetAll: resetAll, showToast: showToast,
      getState: function () { return state; }, getCity: city
    };
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init);
  else init();
})();
