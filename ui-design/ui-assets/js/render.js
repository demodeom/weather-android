/* 云境天气 · 视图模板层（纯函数：数据 -> HTML 字符串） */
(function () {
  'use strict';
  const WD = window.WeatherData;
  let ctx = null;

  const ESC = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' };
  function esc(s) { return String(s == null ? '' : s).replace(/[&<>"']/g, function (m) { return ESC[m]; }); }
  function uvTip(uv) { return uv <= 2 ? '无需特别防护' : uv <= 4 ? '外出可适当防护' : uv <= 6 ? '外出注意防晒' : uv <= 9 ? '涂抹防晒霜并遮阳' : '避免午间外出'; }
  function visTip(v) { return v >= 25 ? '视野极佳' : v >= 15 ? '能见度良好' : v >= 10 ? '能见度一般' : v >= 5 ? '能见度较低' : '能见度差，注意安全'; }
  function baroTip(v) { return v >= 1025 ? '气压偏高' : v >= 1010 ? '接近标准气压' : '气压偏低'; }
  function cloudTip(v) { return v <= 15 ? '晴朗少云' : v <= 45 ? '云量较少' : v <= 75 ? '多云' : '云层较厚'; }
  function init(context) { ctx = context; }

  /* ---------------- 首页 ---------------- */
  function hero(c) {
    const S = ctx.state();
    const cur = c.current, today = c.daily[0];
    return `<section class="hero" aria-label="当前天气">
      <div class="hero__status">
        <div class="hero__eyebrow${S.refreshing ? ' is-loading' : ''}" id="heroEyebrow"><span class="hero__dot"></span>${S.refreshing ? '正在更新天气…' : '实况 · ' + esc(S.updated)}</div>
        <span class="hero__pull-hint">下拉刷新</span>
      </div>
      <div class="hero__row">
        <div class="hero__temp"><span>${ctx.fmt(cur.temp)}</span><sup>°</sup></div>
        <div class="hero__art"><img src="${ctx.icon(c.icon)}" alt="${esc(cur.cap)}" draggable="false"></div>
      </div>
      <div class="hero__cond">${esc(cur.cap)}</div>
      <div class="hero__meta"><span>体感 <b>${ctx.t(cur.feels)}</b></span><span class="sep"></span><span>最高 <b>${ctx.t(today.hi)}</b> 最低 <b>${ctx.t(today.lo)}</b></span></div>
      <div class="hero__nowcast"><span class="pill-ico">${ctx.use('i-drop')}</span><span>${esc(c.nowcast)}</span></div>
    </section>`;
  }

  function hourDetail(c, idx) {
    const h = c.hourly[idx] || c.hourly[0];
    return `<b>${h.fullLabel}</b><i></i><span>${esc(h.cap)}</span><i></i><span>降水 ${h.precip}%</span><i></i><span>湿度 ${h.rh}%</span><i></i><span>风 ${h.windSpd} km/h</span>`;
  }

  function hourlyCard(c) {
    const S = ctx.state();
    const active = Math.max(0, Math.min(S.hourIdx, c.hourly.length - 1));
    const items = c.hourly.map(function (h, i) {
      return `<button class="hour${i === active ? ' is-active' : ''}" type="button" data-idx="${i}" aria-pressed="${i === active}" aria-label="${h.timeLabel} ${esc(h.cap)} ${ctx.t(h.temp)} 降水概率 ${h.precip}%">
        <span class="hour__time">${h.timeLabel}</span>
        <img src="${ctx.icon(h.icon)}" alt="" draggable="false">
        <span class="hour__temp">${ctx.t(h.temp)}</span>
        <span class="hour__pop${h.precip === 0 ? ' is-zero' : ''}">${ctx.use('i-drop')}${h.precip}%</span>
      </button>`;
    }).join('');
    return `<section class="card hourly" aria-label="逐小时预报">
      <div class="card__head"><div class="card__title">${ctx.use('i-clock')}逐小时预报</div><span class="card__hint">未来 24 小时 · 左右滑动</span></div>
      <div class="hourly__scroller" id="hourlyScroller">${items}</div>
      <div class="hourly__detail" id="hourlyDetail" aria-live="polite">${hourDetail(c, active)}</div>
    </section>`;
  }

  function dailyCard(c) {
    const days = c.daily;
    const wMin = Math.min.apply(null, days.map(function (d) { return d.lo; }));
    const wMax = Math.max.apply(null, days.map(function (d) { return d.hi; }));
    const span = Math.max(1, wMax - wMin);
    const rows = days.map(function (d, i) {
      let left = (d.lo - wMin) / span * 100;
      let width = Math.max((d.hi - d.lo) / span * 100, 9);
      if (left + width > 100) left = 100 - width;
      return `<button class="day-row${i === 0 ? ' is-today' : ''}" type="button" data-day="${i}" aria-label="${d.label} ${d.mdLabel} ${esc(d.cap)}，最低 ${ctx.t(d.lo)}，最高 ${ctx.t(d.hi)}，点击查看详情">
        <span class="day-row__label"><span class="day-row__name">${d.label}</span><span class="day-row__date">${d.dateLabel}</span></span>
        <img src="${ctx.icon(d.icon)}" alt="" draggable="false">
        <span class="day-row__lo">${ctx.t(d.lo)}</span>
        <span class="range" aria-hidden="true"><span class="range__fill" style="left:${left.toFixed(1)}%;width:${width.toFixed(1)}%"></span></span>
        <span class="day-row__hi">${ctx.t(d.hi)}</span>
      </button>`;
    }).join('');
    return `<section class="card daily" aria-label="10 日预报">
      <div class="card__head"><div class="card__title">${ctx.use('i-thermo')}10 日预报</div><span class="card__hint">点击任意一天查看详情</span></div>
      <div class="day-list">${rows}</div>
    </section>`;
  }

  function aqiCard(c) {
    const cur = c.current;
    const tone = WD.aqiTone(cur.aqi);
    const pos = Math.min(98.5, Math.max(1.5, cur.aqi / 300 * 100));
    const ticks = [0, 50, 100, 150, 200, 300];
    return `<section class="card aqi" aria-label="空气质量">
      <div class="card__head"><div class="card__title">${ctx.use('i-leaf')}空气质量</div><span class="card__hint">AQI 指数 · 实时</span></div>
      <div class="aqi__top">
        <span class="aqi__value num">${cur.aqi}</span>
        <span class="aqi__badge" style="background:${tone.bg};border-color:${tone.bd};color:${tone.fg}">${esc(cur.aqiLevel)}</span>
        <span class="aqi__side"><span class="aqi__side-label">首要污染物</span><b>${esc(cur.pollutant)}</b></span>
      </div>
      <div class="aqi__scale" role="img" aria-label="空气质量指数 ${cur.aqi}，${esc(cur.aqiLevel)}"><span class="aqi__marker" style="left:${pos.toFixed(1)}%"></span></div>
      <div class="aqi__ticks" aria-hidden="true">${ticks.map(function (v) { return `<span style="left:${(v / 300 * 100)}%">${v}</span>`; }).join('')}</div>
      <div class="aqi__foot">${esc(cur.aqiDesc || '')}</div>
    </section>`;
  }

  function tilesCard(c) {
    const cur = c.current;
    const tiles = [
      { ico: 'drop', label: '湿度', value: cur.rh, unit: '%', sub: '露点 ' + ctx.t(cur.dew) },
      { ico: 'wind', label: '风速', value: cur.windSpd, unit: 'km/h', sub: cur.windLabel + ' · 阵风 ' + cur.windGust + ' km/h', dir: cur.windDir },
      { ico: 'sun', label: '紫外线', value: cur.uv, unit: cur.uvDesc, sub: uvTip(cur.uv) },
      { ico: 'eye', label: '能见度', value: cur.vis, unit: 'km', sub: visTip(cur.vis) },
      { ico: 'gauge', label: '气压', value: cur.baro, unit: 'hPa', sub: baroTip(cur.baro) },
      { ico: 'cloud', label: '云量', value: cur.cloud, unit: '%', sub: cloudTip(cur.cloud) }
    ];
    const compass = x => `<svg class="compass" viewBox="0 0 24 24" aria-hidden="true" style="transform:rotate(${x.dir}deg)"><circle cx="12" cy="12" r="10.5" fill="rgba(255,255,255,.12)"/><path d="M12 3.8 15.2 12h-6.4z" fill="#fff"/><path d="M12 20.2 8.8 12h6.4z" fill="rgba(255,255,255,.35)"/></svg>`;
    return `<section class="card details" aria-label="当前详情">
      <div class="card__head"><div class="card__title">${ctx.use('i-sliders')}当前详情</div><span class="card__hint">实时观测 · ${esc(cur.cap)}</span></div>
      <div class="life-grid">${tiles.map(x => summaryTile(x.ico, x.label, `${x.value}${x.unit === '%' ? '' : ' '}${x.unit}`, x.sub, x.dir != null ? compass(x) : '')).join('')}</div>
    </section>`;
  }

  function summaryTile(icon, name, value, detail, indicator = '') {
    return `<div class="life"><span class="life__ico">${ctx.use('i-' + icon)}</span><span class="life__txt"><span class="life__name"><span>${esc(name)}</span>${indicator}</span><span class="life__level">${esc(value)}</span><span class="life__desc" title="${esc(detail)}">${esc(detail)}</span></span></div>`;
  }

  function lifeCard(c) {
    return `<section class="card life-card" aria-label="生活指数">
      <div class="card__head"><div class="card__title">${ctx.use('i-heart')}生活指数</div><span class="card__hint">今日建议</span></div>
      <div class="life-grid">${c.life.map(x => summaryTile(x.icon, x.name, x.level, x.desc)).join('')}</div>
    </section>`;
  }

  function foot() {
    return `<footer class="home-foot">数据来源：MSN 天气（Microsoft）· 演示数据<br><button class="link-btn" type="button" data-goto="about">本应用仅供学习交流 · 查看免责声明 ›</button></footer>`;
  }

  /* ---------------- 城市 ---------------- */
  function cityCard(c, isAutomatic) {
    const S = ctx.state();
    const cur = c.current, today = c.daily[0];
    const active = c.id === S.cityId;
    const isDefault = c.id === S.defaultCityId;
    const defaultAction = isDefault ? '取消首页' : '设为首页';
    return `<article class="city-card card${active ? ' is-active' : ''}">
      <div class="city-card__summary" role="button" tabindex="0" data-city="${c.id}" aria-label="${c.name}，${c.sub}，${esc(cur.cap)}，${ctx.t(cur.temp)}，最高 ${ctx.t(today.hi)}，最低 ${ctx.t(today.lo)}${active ? '，当前城市' : ''}">
      <div class="city-card__left">
        <div class="city-card__name">${c.name}<span class="city-card__badges">${ctx.isDeviceCity(c.id) ? '<span class="badge badge--loc">手机定位</span>' : isAutomatic ? '<span class="badge">MSN 估算</span>' : ''}${isDefault ? '<span class="badge badge--home">首页</span>' : ''}${active ? '<span class="badge">当前</span>' : ''}</span></div>
        <div class="city-card__sub">${c.sub}</div>
        <div class="city-card__meta">${esc(cur.cap)} · 最高 <b>${ctx.t(today.hi)}</b> / 最低 <b>${ctx.t(today.lo)}</b></div>
      </div>
      <div class="city-card__right">
        <img class="city-card__icon" src="${ctx.icon(c.icon)}" alt="" draggable="false">
        <div class="city-card__temps"><div class="city-card__temp num">${ctx.t(cur.temp)}</div><div class="city-card__range">${ctx.t(today.lo)} / ${ctx.t(today.hi)}</div></div>
      </div>
      </div>
      <button class="text-btn city-card__home${isDefault ? ' is-on' : ''}" type="button" data-default-city="${c.id}" aria-label="${c.name}：${defaultAction}">${ctx.use('i-home')}${defaultAction}</button>
      ${!isAutomatic && S.edit ? `<button class="city-card__del" type="button" data-del="${c.id}" aria-label="移除 ${c.name}">${ctx.use('i-x')}</button>` : ''}
    </article>`;
  }

  /* ---------------- 搜索 ---------------- */
  function searchResult(c) {
    const S = ctx.state();
    const added = S.saved.indexOf(c.id) !== -1;
    return `<button class="result" type="button" data-pick="${c.id}">
      <span class="result__pin">${ctx.use('i-pin')}</span>
      <span class="result__main"><span class="result__name">${c.name}${added ? '<span class="tag-added">已添加</span>' : ''}</span><span class="result__sub" style="display:block">${c.region}</span></span>
      <span class="result__right"><img src="${ctx.icon(c.icon)}" alt="" draggable="false"><span class="result__temp">${ctx.t(c.current.temp)}</span><span class="result__state${added ? ' is-added' : ''}">${ctx.use(added ? 'i-check' : 'i-plus')}</span></span>
    </button>`;
  }

  function searchSkeleton(q) {
    const row = `<div class="sk-row"><span class="sk sk--pin"></span><span class="sk--lines"><span class="sk sk--line sk--long"></span><span class="sk sk--line sk--short"></span></span><span class="sk sk--right"></span></div>`;
    return `<div class="sec-title"><span>正在搜索「${esc(q)}」…</span></div>${row}${row}${row}`;
  }

  function searchEmpty(q) {
    return `<div class="search-empty"><div class="search-empty__ico">${ctx.use('i-search-x')}</div><h3>未找到「${esc(q)}」</h3><p>试试搜索城市名、区县或拼音，例如 hangzhou、杭州<br>本原型收录了 10 个演示城市</p></div>`;
  }

  /* ---------------- 每日详情底部弹层 ---------------- */
  function daySheet(c, d) {
    const item = function (x) { return `<div class="sheet-metric"><div class="sheet-metric__label">${ctx.use('i-' + x.ico)}${x.label}</div><div class="sheet-metric__value">${x.value}</div></div>`; };
    const metrics = [
      { ico: 'umbrella', label: '降水概率', value: d.precip + '<small>%</small>' },
      { ico: 'drop', label: '降水量', value: d.rainAmount + '<small>mm</small>' },
      { ico: 'wind', label: '最大风速', value: d.windMax + '<small>km/h</small>' },
      { ico: 'sliders', label: '相对湿度', value: d.rh + '<small>%</small>' },
      { ico: 'sun', label: '紫外线', value: d.uv + '<small>' + esc(d.uvDesc) + '</small>' },
      { ico: 'eye', label: '能见度', value: d.vis + '<small>km</small>' }
    ];
    return `
      <div class="sheet__head">
        <div class="sheet__title">${d.mdLabel} · ${d.weekday}<small>${d.label === '今天' ? '今天' : ''}</small></div>
        <button class="icon-btn icon-btn--sm" type="button" data-close-sheet aria-label="关闭详情">${ctx.use('i-x')}</button>
      </div>
      <div class="sheet__hero">
        <img src="${ctx.icon(d.icon)}" alt="" draggable="false">
        <div class="sheet__hero-main">
          <div class="sheet__hero-cap">${esc(d.dayCap)}</div>
          <div class="sheet__hero-sum">${esc(d.daySummary)}</div>
        </div>
        <div class="sheet__hero-temp"><strong>${ctx.t(d.hi)}</strong><span>最低 ${ctx.t(d.lo)}</span></div>
      </div>
      <div class="sheet__grid">${metrics.map(item).join('')}</div>
      <div class="sheet__parts">
        <div class="sheet-part">
          <div class="sheet-part__label">${ctx.use('i-sun')}白天<b>降水 ${d.precipDay}%</b></div>
          <div class="sheet-part__cap">${esc(d.dayCap)}</div>
          <div class="sheet-part__sum">${esc(d.daySummary)}</div>
        </div>
        <div class="sheet-part">
          <div class="sheet-part__label">${ctx.use('i-moon')}夜间<b>降水 ${d.precipNight}%</b></div>
          <div class="sheet-part__cap">${esc(d.nightCap)}</div>
          <div class="sheet-part__sum">${esc(d.nightSummary)}</div>
        </div>
      </div>
      <p class="sheet__note">${d.label === '今天' ? '当日概况与预报字段对齐 MSN 天气 overview 接口' : '逐日预报字段对齐 MSN 天气 overview 接口'} · 演示数据仅供参考</p>`;
  }

  /* ---------------- 关于 / 免责声明 / 设置 ---------------- */
  const LOGO = `<svg viewBox="0 0 64 64" fill="none" aria-hidden="true">
    <circle cx="41" cy="21" r="9.5" fill="#FFD36B"/>
    <g stroke="#FFD36B" stroke-width="3" stroke-linecap="round">
      <path d="M41 5.5V9M41 33v3.5M25.5 21H29M53 21h3.5M30.2 10.2l2.5 2.5M49.3 29.3l2.5 2.5M51.8 10.2l-2.5 2.5M32.7 29.3l-2.5 2.5"/>
    </g>
    <path d="M19 50.5a9.5 9.5 0 0 1-1.7-18.85A11.5 11.5 0 0 1 40.6 28.6 9.2 9.2 0 0 1 41 47H19Z" fill="#fff" fill-opacity=".97"/>
    <path d="M22 43.5h17" stroke="#9CC8FF" stroke-width="2.4" stroke-linecap="round" opacity=".8"/>
  </svg>`;

  function about() {
    const S = ctx.state();
    return `
    <div class="about-hero">
      <div class="app-logo" aria-hidden="true">${LOGO}</div>
      <h2>云境天气</h2>
      <p>简洁、克制的天气体验 · v1.0.0（HTML 原型）</p>
    </div>
    <div class="about-stack">
      <section class="card disclaimer" aria-label="免责声明">
        <div class="disclaimer__head">
          <span class="disclaimer__ico">${ctx.use('i-alert')}</span>
          <h3>免责声明</h3>
          <span class="disclaimer__tag">仅供学习</span>
        </div>
        <p>本应用为<strong>个人学习与技术研究项目</strong>，并非 MSN / Microsoft 官方应用，与 Microsoft 及其关联公司无任何关联，也未获得其认可或授权。</p>
        <p>应用内天气数据来自 MSN 天气公开接口，仅用于功能演示与技术学习，<strong>不构成任何专业气象建议</strong>；实际天气请以当地气象部门发布的权威信息为准。</p>
        <p>请勿将本应用用于任何商业用途。</p>
      </section>

      <section class="card" aria-label="数据来源">
        <div class="card__head"><div class="card__title">${ctx.use('i-db')}数据来源</div><span class="card__hint">Data Source</span></div>
        <div class="src-list">
          <div class="src-item"><span class="src-item__ico">${ctx.use('i-cloud')}</span><div><h4>MSN 天气（Microsoft）</h4><p>实时天气、逐小时与 10 日预报、空气质量、生活指数、分钟级降水，访问 www.msn.cn/zh-cn/weather。</p></div></div>
          <div class="src-item"><span class="src-item__ico">${ctx.use('i-search')}</span><div><h4>MSN 地点联想 AutoSuggest</h4><p>城市与区县搜索联想，支持中文名称与拼音检索。</p></div></div>
          <div class="src-item"><span class="src-item__ico">${ctx.use('i-weather')}</span><div><h4>MSN 天气图标库</h4><p>天气图标资源，版权归 Microsoft 所有。</p></div></div>
        </div>
        <div class="src-note">以上数据与商标归 Microsoft 及其关联公司所有。本原型内置与接口字段一致的演示数据；Android 版本将通过 Resolver 配置接口动态获取参数，再调用天气总览（overview）、地点搜索（AutoSuggest）、月度趋势（weathertrends）等接口。</div>
      </section>

      <section class="card" aria-label="偏好设置">
        <div class="card__head"><div class="card__title">${ctx.use('i-sliders')}偏好设置</div><span class="card__hint">Settings</span></div>
        <button class="set-row" type="button" data-goto="cities">
          <span class="set-row__ico">${ctx.use('i-buildings')}</span>
          <span class="set-row__txt"><span class="set-row__label" style="display:block">城市管理</span><span class="set-row__sub" style="display:block">查看、添加或移除城市</span></span>
          ${ctx.use('i-chev-right', 'set-row__chev')}
        </button>
        <div class="set-row">
          <span class="set-row__ico">${ctx.use('i-thermo')}</span>
          <span class="set-row__txt"><span class="set-row__label" style="display:block">温度单位</span><span class="set-row__sub" style="display:block">同时影响所有页面的温度显示</span></span>
          <span class="segment" role="group" aria-label="温度单位">
            <button type="button" data-unit="c" class="${S.unit === 'c' ? 'is-active' : ''}" aria-pressed="${S.unit === 'c'}">°C</button>
            <button type="button" data-unit="f" class="${S.unit === 'f' ? 'is-active' : ''}" aria-pressed="${S.unit === 'f'}">°F</button>
          </span>
        </div>
        <div class="set-row">
          <span class="set-row__ico">${ctx.use('i-moon')}</span>
          <span class="set-row__txt"><span class="set-row__label" style="display:block">夜间模式</span><span class="set-row__sub" style="display:block">深色夜空背景与星光装饰</span></span>
          <label class="switch"><input type="checkbox" id="nightSwitch" role="switch" aria-label="夜间模式"${S.night ? ' checked' : ''}><span></span></label>
        </div>
        <div class="set-row">
          <span class="set-row__ico">${ctx.use('i-clock')}</span>
          <span class="set-row__txt"><span class="set-row__label" style="display:block">自动刷新</span><span class="set-row__sub" style="display:block">每 30 分钟更新一次天气</span></span>
          <label class="switch"><input type="checkbox" id="autoSwitch" role="switch" aria-label="自动刷新"${S.auto ? ' checked' : ''}><span></span></label>
        </div>
        <button class="set-row" id="clearDataBtn" type="button">
          <span class="set-row__ico">${ctx.use('i-trash')}</span>
          <span class="set-row__txt"><span class="set-row__label" style="display:block">清除本地数据</span><span class="set-row__sub" style="display:block">重置城市列表与偏好设置</span></span>
          ${ctx.use('i-chev-right', 'set-row__chev')}
        </button>
      </section>

      <div class="about-foot">云境天气 · 学习项目 v1.0.0（HTML 原型）<br>MSN、Microsoft 等名称与商标归其各自权利人所有</div>
    </div>`;
  }

  window.AppRender = {
    init: init, esc: esc, hero: hero, hourDetail: hourDetail, hourlyCard: hourlyCard, dailyCard: dailyCard,
    aqiCard: aqiCard, tilesCard: tilesCard, lifeCard: lifeCard, foot: foot, cityCard: cityCard,
    searchResult: searchResult, searchSkeleton: searchSkeleton, searchEmpty: searchEmpty, daySheet: daySheet, about: about
  };
})();
