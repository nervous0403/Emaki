/* Folio · 画廊杂志风原型 —— 图标 / 封面插画 / 基础原语 */
(function (global) {
  const ICONS = {
    menu: '<path d="M4 7h16M4 12h16M4 17h10"/>',
    search: '<circle cx="11" cy="11" r="6.6"/><path d="M15.9 15.9L20.5 20.5"/>',
    filter: '<path d="M4 7h9M17.5 7H20M4 17h2.5M11 17h9"/><circle cx="15.2" cy="7" r="2.2"/><circle cx="8.8" cy="17" r="2.2"/>',
    refresh: '<path d="M20 12a8 8 0 1 1-2.35-5.65"/><path d="M20 4.6V10h-5.4"/>',
    more: '<circle cx="12" cy="5.4" r="1.7" fill="currentColor" stroke="none"/><circle cx="12" cy="12" r="1.7" fill="currentColor" stroke="none"/><circle cx="12" cy="18.6" r="1.7" fill="currentColor" stroke="none"/>',
    moreH: '<circle cx="5.4" cy="12" r="1.7" fill="currentColor" stroke="none"/><circle cx="12" cy="12" r="1.7" fill="currentColor" stroke="none"/><circle cx="18.6" cy="12" r="1.7" fill="currentColor" stroke="none"/>',
    back: '<path d="M14.5 5.5L8 12l6.5 6.5"/>',
    chevR: '<path d="M9.5 6l6 6-6 6"/>',
    chevD: '<path d="M6 9.5l6 6 6-6"/>',
    close: '<path d="M6 6l12 12M18 6L6 18"/>',
    plus: '<path d="M12 5v14M5 12h14"/>',
    heart: '<path d="M12 20.2s-7.2-4.5-7.2-9.8A4.3 4.3 0 0 1 12 7.4a4.3 4.3 0 0 1 7.2 3c0 5.3-7.2 9.8-7.2 9.8z" fill="currentColor" stroke="none"/>',
    heartLine: '<path d="M12 20.2s-7.2-4.5-7.2-9.8A4.3 4.3 0 0 1 12 7.4a4.3 4.3 0 0 1 7.2 3c0 5.3-7.2 9.8-7.2 9.8z"/>',
    download: '<path d="M12 4v10.5"/><path d="M7.8 11l4.2 4.2 4.2-4.2"/><path d="M5 19.5h14"/>',
    star: '<path d="M12 3.6l2.55 5.2 5.75.84-4.16 4.05.98 5.72L12 16.7l-5.12 2.7.98-5.72L3.7 9.64l5.75-.84L12 3.6z" fill="currentColor" stroke="none"/>',
    pause: '<rect x="8" y="6" width="3" height="12" rx="1.4" fill="currentColor" stroke="none"/><rect x="13" y="6" width="3" height="12" rx="1.4" fill="currentColor" stroke="none"/>',
    play: '<path d="M8 5.6v12.8L19 12L8 5.6z" fill="currentColor" stroke="none"/>',
    stop: '<rect x="7" y="7" width="10" height="10" rx="2" fill="currentColor" stroke="none"/>',
    check: '<path d="M5 12.6l4.4 4.4L19 7.4"/>',
    checkSq: '<rect x="4" y="4" width="16" height="16" rx="4.5"/><path d="M8.4 12.3l2.5 2.5 4.8-5"/>',
    share: '<path d="M12 15V4.5"/><path d="M8 8.2l4-3.9 4 3.9"/><path d="M5.5 12.5V18a2 2 0 0 0 2 2h9a2 2 0 0 0 2-2v-5.5"/>',
    sort: '<path d="M6.5 19V5M3.5 8l3-3 3 3M17.5 5v14M14.5 16l3 3 3-3"/>',
    trash: '<path d="M4.5 7h15M9.5 7V4.8h5V7M6.5 7l.9 12.2a1.6 1.6 0 0 0 1.6 1.5h6a1.6 1.6 0 0 0 1.6-1.5L17.5 7"/><path d="M10 11v5.5M14 11v5.5"/>',
    folder: '<path d="M4 7.5A2 2 0 0 1 6 5.5h4l2 2.4h6a2 2 0 0 1 2 2V17a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7.5z"/>',
    shuffle: '<path d="M4 7h3.2c4.2 0 5.6 10 9.8 10H20M4 17h3.2c1.7 0 2.9-1.7 4-3.7M20 7h-3c-1.7 0-2.9 1.7-4 3.7M17 4l3 3-3 3M17 14l3 3-3 3"/>',
    jump: '<path d="M5.5 6.2L12 12l-6.5 5.8V6.2z"/><path d="M13 6.2L19.5 12 13 17.8V6.2z"/>',
    list: '<path d="M8.5 6.5h11M8.5 12h11M8.5 17.5h11"/><circle cx="4.8" cy="6.5" r="1.2" fill="currentColor" stroke="none"/><circle cx="4.8" cy="12" r="1.2" fill="currentColor" stroke="none"/><circle cx="4.8" cy="17.5" r="1.2" fill="currentColor" stroke="none"/>',
    grid: '<rect x="4" y="4" width="7" height="7" rx="1.8"/><rect x="13" y="4" width="7" height="7" rx="1.8"/><rect x="4" y="13" width="7" height="7" rx="1.8"/><rect x="13" y="13" width="7" height="7" rx="1.8"/>',
    bookmark: '<path d="M7 4h10a1 1 0 0 1 1 1v15l-6-3.6L6 20V5a1 1 0 0 1 1-1z"/>',
    clock: '<circle cx="12" cy="12" r="8"/><path d="M12 7.6V12l3 2"/>',
    trending: '<path d="M4 16.5l5.2-5.2 3.6 3.2L19.5 7M14.5 7h5v5"/>',
    trophy: '<path d="M7 4h10v5.5a5 5 0 0 1-10 0V4z"/><path d="M7 5.5H4.5v1.8A3.2 3.2 0 0 0 7.3 10M17 5.5h2.5v1.8a3.2 3.2 0 0 1-2.8 2.7M12 14.5V18M8.5 20h7"/>',
    gear: '<circle cx="12" cy="12" r="3.1"/><path d="M12 3v2.8M12 18.2V21M3 12h2.8M18.2 12H21M5.6 5.6l2 2M16.4 16.4l2 2M18.4 5.6l-2 2M7.6 16.4l-2 2"/>',
    user: '<circle cx="12" cy="8.2" r="3.8"/><path d="M4.8 20c.8-3.7 3.6-5.6 7.2-5.6s6.4 1.9 7.2 5.6"/>',
    sun: '<circle cx="12" cy="12" r="4"/><path d="M12 3v2.2M12 18.8V21M3 12h2.2M18.8 12H21M5.6 5.6l1.6 1.6M16.8 16.8l1.6 1.6M18.4 5.6l-1.6 1.6M7.2 16.8l-1.6 1.6"/>',
    moon: '<path d="M19.5 14.5A8 8 0 0 1 9.5 4.5a8.2 8.2 0 1 0 10 10z"/>',
    edit: '<path d="M14.5 5.5l4 4L8 20H4v-4L14.5 5.5z"/><path d="M12.5 7.5l4 4"/>',
    eye: '<path d="M3 12s3.4-6 9-6 9 6 9 6-3.4 6-9 6-9-6-9-6z"/><circle cx="12" cy="12" r="2.6"/>',
    image: '<rect x="4" y="5" width="16" height="14" rx="2.4"/><circle cx="9" cy="10" r="1.6"/><path d="M4.5 16.5l4.6-4.2 3.6 3.2 2.8-2.3 4 3.6"/>',
    info: '<circle cx="12" cy="12" r="8.4"/><path d="M12 11v5"/><circle cx="12" cy="7.9" r="1.1" fill="currentColor" stroke="none"/>',
    comment: '<path d="M4.5 6.5a2 2 0 0 1 2-2h11a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H10l-4.5 3.5v-3.5h-1a1 1 0 0 1-1-1v-9z"/>',
    lock: '<rect x="5" y="10.5" width="14" height="9.5" rx="2.2"/><path d="M8 10.5V8a4 4 0 0 1 8 0v2.5"/>',
    wifi: '<path d="M3.5 9.5a12.5 12.5 0 0 1 17 0M6.2 13a8.6 8.6 0 0 1 11.6 0M9 16.4a4.4 4.4 0 0 1 6 0"/><circle cx="12" cy="19.4" r="1.2" fill="currentColor" stroke="none"/>',
    glob: '<circle cx="12" cy="12" r="8.4"/><path d="M3.6 12h16.8M12 3.6c2.6 2.4 3.8 5.3 3.8 8.4s-1.2 6-3.8 8.4c-2.6-2.4-3.8-5.3-3.8-8.4s1.2-6 3.8-8.4z"/>',
    rss: '<path d="M5.5 18.5h.01M5.5 12.5a6 6 0 0 1 6 6M5.5 6.5a12 12 0 0 1 12 12"/>',
    tag: '<path d="M4 11.2V5.2A1.2 1.2 0 0 1 5.2 4h6l8.8 8.8-7.2 7.2L4 11.2z"/><circle cx="8.4" cy="8.4" r="1.3" fill="currentColor" stroke="none"/>',
    book: '<path d="M5 4.5h10.5a3 3 0 0 1 3 3V20H8a3 3 0 0 1-3-3V4.5z"/><path d="M5 17a3 3 0 0 1 3-3h10.5"/>',
    bright: '<circle cx="12" cy="12" r="3.6"/><path d="M12 3.4v2M12 18.6v2M3.4 12h2M18.6 12h2M6 6l1.4 1.4M16.6 16.6L18 18M18 6l-1.4 1.4M7.4 16.6L6 18"/>',
    sliders: '<path d="M4 7h10M18 7h2M4 17h2M10 17h10"/><circle cx="16" cy="7" r="2"/><circle cx="8" cy="17" r="2"/>',
    drag: '<circle cx="9" cy="7" r="1.4" fill="currentColor" stroke="none"/><circle cx="15" cy="7" r="1.4" fill="currentColor" stroke="none"/><circle cx="9" cy="12" r="1.4" fill="currentColor" stroke="none"/><circle cx="15" cy="12" r="1.4" fill="currentColor" stroke="none"/><circle cx="9" cy="17" r="1.4" fill="currentColor" stroke="none"/><circle cx="15" cy="17" r="1.4" fill="currentColor" stroke="none"/>',
    like: '<path d="M7.5 11.2v8.3H4.6v-8.3h2.9z" fill="currentColor" stroke="none"/><path d="M7.5 11.2l3.6-6.2a1.8 1.8 0 0 1 2.9 1.6v3.4h3.7a1.8 1.8 0 0 1 1.8 2.1l-1 5.6a1.8 1.8 0 0 1-1.8 1.5H7.5"/>',
    upload: '<path d="M12 15V4.5"/><path d="M8 8.2l4-3.9 4 3.9"/><path d="M5 19.5h14"/>',
    external: '<path d="M13 5h6v6M19 5l-8 8M9 6H6a1.5 1.5 0 0 0-1.5 1.5v10.5A1.5 1.5 0 0 0 6 19.5h10.5A1.5 1.5 0 0 0 18 18v-3"/>',
    arrowL: '<path d="M19 12H5M11 6l-6 6 6 6"/>',
    arrowR: '<path d="M5 12h14M13 6l6 6-6 6"/>',
    thumb: '<path d="M7.5 11.2v8.3H4.6v-8.3h2.9z"/><path d="M7.5 11.2l3.6-6.2a1.8 1.8 0 0 1 2.9 1.6v3.4h3.7a1.8 1.8 0 0 1 1.8 2.1l-1 5.6a1.8 1.8 0 0 1-1.8 1.5H7.5"/>'
  };

  const ic = (name, size, cls) =>
    '<svg class="ic' + (cls ? ' ' + cls : '') + '" width="' + (size || 20) + '" height="' + (size || 20) +
    '" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">' +
    ICONS[name] + '</svg>';

  const statusbar = () => '' +
    '<div class="statusbar">' +
      '<span class="sb-time">9:41</span>' +
      '<span class="sb-icons">' +
        '<svg width="17" height="12" viewBox="0 0 17 12"><rect x="0.5" y="8" width="2.6" height="4" rx="0.8" fill="currentColor"/><rect x="4.8" y="6" width="2.6" height="6" rx="0.8" fill="currentColor"/><rect x="9.1" y="3.5" width="2.6" height="8.5" rx="0.8" fill="currentColor"/><rect x="13.4" y="1" width="2.6" height="11" rx="0.8" fill="currentColor"/></svg>' +
        '<svg width="16" height="12" viewBox="0 0 16 12" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round"><path d="M1.5 4.2a9.2 9.2 0 0 1 13 0"/><path d="M4 6.9a5.6 5.6 0 0 1 8 0"/><circle cx="8" cy="10" r="1.1" fill="currentColor" stroke="none"/></svg>' +
        '<svg width="25" height="12" viewBox="0 0 25 12"><rect x="0.6" y="0.6" width="21" height="10.8" rx="3.2" fill="none" stroke="currentColor" stroke-opacity="0.45" stroke-width="1.2"/><rect x="2.4" y="2.4" width="15" height="7.2" rx="1.8" fill="currentColor"/><path d="M23 4.2v3.6a1.6 1.6 0 0 0 0-3.6z" fill="currentColor" fill-opacity="0.5"/></svg>' +
      '</span>' +
    '</div>';

  const gesture = () => '<div class="gesture"></div>';

  const kicker = (text, extra) =>
    '<span class="kicker' + (extra ? ' ' + extra : '') + '"><i></i>' + text + '</span>';

  const stars = (value, size) => {
    const s = size || 12;
    let out = '<span class="stars">';
    for (let i = 0; i < 5; i++) {
      const frac = Math.max(0, Math.min(1, value - i));
      out += '<span class="st" style="width:' + s + 'px;height:' + s + 'px">' +
        '<i class="off">' + ic('star', s) + '</i>' +
        '<i class="on" style="width:' + Math.round(frac * 100) + '%">' + ic('star', s) + '</i>' +
        '</span>';
    }
    return out + '</span>';
  };

  const avatar = (ch, size) =>
    '<span class="ava" style="width:' + (size || 22) + 'px;height:' + (size || 22) + 'px;font-size:' + Math.round((size || 22) * 0.42) + 'px">' + ch + '</span>';

  /* ---------------- covers (3:4) ---------------- */

  const coverMoon = (id) => '' +
    '<svg viewBox="0 0 300 400" preserveAspectRatio="xMidYMid slice">' +
      '<defs>' +
        '<linearGradient id="fm_' + id + '" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#1D2158"/><stop offset="0.55" stop-color="#3A3072"/><stop offset="1" stop-color="#0F0E28"/></linearGradient>' +
        '<linearGradient id="fmw_' + id + '" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFE2A6"/><stop offset="1" stop-color="#F29A4C"/></linearGradient>' +
      '</defs>' +
      '<rect width="300" height="400" fill="url(#fm_' + id + ')"/>' +
      '<g fill="#FFFFFF" opacity="0.75"><circle cx="38" cy="46" r="2"/><circle cx="86" cy="24" r="1.6"/><circle cx="236" cy="38" r="2.2"/><circle cx="262" cy="92" r="1.6"/><circle cx="56" cy="112" r="1.5"/><circle cx="150" cy="58" r="1.4"/><circle cx="206" cy="120" r="1.6"/></g>' +
      '<circle cx="212" cy="98" r="74" fill="#FFF2CE" opacity="0.12"/>' +
      '<circle cx="212" cy="98" r="44" fill="#FCEDC6"/>' +
      '<circle cx="198" cy="86" r="7" fill="#E9D39B" opacity="0.6"/><circle cx="226" cy="110" r="5" fill="#E9D39B" opacity="0.55"/><circle cx="214" cy="78" r="3" fill="#E9D39B" opacity="0.5"/>' +
      '<g fill="#0D0F2A"><rect x="0" y="252" width="300" height="148"/><path d="M0 252V206Q40 172 82 206V252Z"/><path d="M92 252V184Q150 140 208 184V252Z"/><path d="M224 252V204Q262 176 300 204V252Z"/></g>' +
      '<g fill="url(#fmw_' + id + ')" opacity="0.94"><path d="M26 224V210Q40 198 54 210V224Z"/><path d="M120 226V196Q150 172 180 196V226Z"/><path d="M196 226V196Q222 174 248 196V226Z"/><path d="M250 216V204Q264 192 278 204V216Z"/></g>' +
      '<g fill="#090B20"><rect x="0" y="272" width="300" height="10"/><rect x="18" y="282" width="8" height="60"/><rect x="98" y="282" width="8" height="60"/><rect x="184" y="282" width="8" height="60"/><rect x="272" y="282" width="8" height="60"/></g>' +
      '<g stroke="#0A0C22" stroke-width="5" stroke-linecap="round" fill="none"><path d="M214 400L246 318"/><path d="M246 400L266 330"/><path d="M226 380L246 386"/><path d="M234 360L251 366"/><path d="M242 340L256 346"/></g>' +
      '<g fill="#0A0C22" opacity="0.9"><path d="M62 200 q10-3 10 6 v8 h-14 v-8 q0-7 4-6z"/><path d="M70 200 q12 0 11-9 q-.6-4-4-2.6" fill="none" stroke="#0A0C22" stroke-width="4" stroke-linecap="round"/></g>' +
      '<g fill="#FDE8A8" opacity="0.85"><circle cx="60" cy="292" r="2.4"/><circle cx="112" cy="304" r="2"/><circle cx="160" cy="286" r="2.2"/><circle cx="270" cy="296" r="1.8"/></g>' +
    '</svg>';

  const coverRain = (id) => '' +
    '<svg viewBox="0 0 300 400" preserveAspectRatio="xMidYMid slice">' +
      '<defs>' +
        '<linearGradient id="fr_' + id + '" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#1E4F5E"/><stop offset="0.55" stop-color="#17404E"/><stop offset="1" stop-color="#0A1B26"/></linearGradient>' +
      '</defs>' +
      '<rect width="300" height="400" fill="url(#fr_' + id + ')"/>' +
      '<circle cx="74" cy="84" r="60" fill="#C9EEF2" opacity="0.10"/><circle cx="74" cy="84" r="26" fill="#DDF5F7" opacity="0.55"/>' +
      '<g fill="#0C2433"><rect x="0" y="200" width="66" height="140"/><rect x="52" y="158" width="58" height="182"/><rect x="132" y="210" width="46" height="130"/><rect x="190" y="140" width="60" height="200"/><rect x="248" y="186" width="52" height="154"/></g>' +
      '<g fill="#123449"><rect x="68" y="140" width="20" height="28"/><rect x="204" y="118" width="24" height="32"/><rect x="258" y="164" width="20" height="26"/></g>' +
      '<g fill="#FFD27A"><rect x="14" y="224" width="10" height="14" rx="2"/><rect x="36" y="224" width="10" height="14" rx="2"/><rect x="14" y="256" width="10" height="14" rx="2"/><rect x="80" y="186" width="10" height="14" rx="2"/><rect x="102" y="186" width="10" height="14" rx="2"/><rect x="80" y="218" width="10" height="14" rx="2"/><rect x="102" y="250" width="10" height="14" rx="2"/><rect x="212" y="164" width="10" height="14" rx="2"/><rect x="234" y="164" width="10" height="14" rx="2"/><rect x="212" y="206" width="10" height="14" rx="2"/><rect x="234" y="248" width="10" height="14" rx="2"/><rect x="264" y="214" width="10" height="14" rx="2"/><rect x="282" y="254" width="10" height="14" rx="2"/></g>' +
      '<rect y="326" width="300" height="74" fill="#081722"/>' +
      '<g fill="#FFD27A" opacity="0.35"><rect x="80" y="342" width="34" height="4" rx="2"/><rect x="204" y="356" width="46" height="4" rx="2"/><rect x="140" y="374" width="26" height="4" rx="2"/></g>' +
      '<g stroke="#CFEFF5" stroke-width="2" stroke-linecap="round" opacity="0.35"><path d="M30 20L16 66"/><path d="M84 10L70 56"/><path d="M140 30L126 76"/><path d="M196 14L182 60"/><path d="M250 34L236 80"/><path d="M282 108L268 154"/><path d="M42 134L28 180"/><path d="M112 122L98 168"/><path d="M164 138L150 184"/><path d="M224 128L210 174"/><path d="M60 246L46 292"/><path d="M262 262L248 308"/></g>' +
      '<g fill="#050F17"><path d="M128 326v-26q0-14 12-14t12 14v26z"/><path d="M137 288l-4-12 8 4z"/><path d="M143 288l4-12-8 4z"/><path d="M151 308q14 0 13-12-.7-5-5-3.4" fill="none" stroke="#050F17" stroke-width="5" stroke-linecap="round"/></g>' +
    '</svg>';

  const coverLetter = (id) => '' +
    '<svg viewBox="0 0 300 400" preserveAspectRatio="xMidYMid slice">' +
      '<defs>' +
        '<linearGradient id="fl_' + id + '" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#8FD3EC"/><stop offset="0.52" stop-color="#FFD9B8"/><stop offset="1" stop-color="#F9AE84"/></linearGradient>' +
        '<linearGradient id="fle_' + id + '" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#FFFFFF"/><stop offset="1" stop-color="#FBE3CF"/></linearGradient>' +
      '</defs>' +
      '<rect width="300" height="400" fill="url(#fl_' + id + ')"/>' +
      '<circle cx="222" cy="88" r="66" fill="#FFF3D0" opacity="0.5"/><circle cx="222" cy="88" r="34" fill="#FFF7E2"/>' +
      '<g fill="#FFFFFF" opacity="0.85"><ellipse cx="70" cy="90" rx="44" ry="15"/><ellipse cx="100" cy="78" rx="26" ry="13"/><ellipse cx="56" cy="190" rx="36" ry="11" opacity="0.7"/><ellipse cx="250" cy="204" rx="40" ry="13" opacity="0.7"/></g>' +
      '<rect y="286" width="300" height="114" fill="#4FA8C9" opacity="0.5"/>' +
      '<g fill="#FFFFFF" opacity="0.5"><rect x="18" y="304" width="58" height="4" rx="2"/><rect x="128" y="326" width="76" height="4" rx="2"/><rect x="56" y="348" width="48" height="4" rx="2"/><rect x="200" y="366" width="62" height="4" rx="2"/></g>' +
      '<g transform="translate(66 192) rotate(-7)"><rect x="0" y="0" width="168" height="112" rx="14" fill="url(#fle_' + id + ')"/><path d="M5 10L84 70L163 10" fill="none" stroke="#E9C3A6" stroke-width="5" stroke-linejoin="round"/><circle cx="84" cy="62" r="15" fill="#E4572E"/><path d="M77 62l5 5 9-10" fill="none" stroke="#FFF" stroke-width="4" stroke-linecap="round" stroke-linejoin="round"/></g>' +
      '<g stroke="#7C5A4A" stroke-width="3.5" fill="none" stroke-linecap="round" opacity="0.65"><path d="M44 58q9-9 18 0q9-9 18 0"/><path d="M144 40q7-7 14 0q7-7 14 0"/></g>' +
      '<g fill="#FFFFFF" opacity="0.8"><circle cx="36" cy="142" r="3"/><circle cx="272" cy="148" r="2.6"/><circle cx="186" cy="70" r="2.4"/></g>' +
    '</svg>';

  const coverStars = (id) => '' +
    '<svg viewBox="0 0 300 400" preserveAspectRatio="xMidYMid slice">' +
      '<defs>' +
        '<linearGradient id="fs_' + id + '" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#10143A"/><stop offset="0.55" stop-color="#2A2F6B"/><stop offset="1" stop-color="#0B0E26"/></linearGradient>' +
      '</defs>' +
      '<rect width="300" height="400" fill="url(#fs_' + id + ')"/>' +
      '<g fill="#FFFFFF"><circle cx="34" cy="44" r="2.2"/><circle cx="104" cy="74" r="1.8"/><circle cx="164" cy="34" r="2.4"/><circle cx="236" cy="66" r="2"/><circle cx="276" cy="130" r="2.2"/><circle cx="50" cy="146" r="2"/><circle cx="132" cy="128" r="1.8"/><circle cx="208" cy="162" r="2.2"/><circle cx="68" cy="222" r="1.8"/><circle cx="262" cy="224" r="2"/></g>' +
      '<path d="M150 82l9 27 27 9-27 9-9 27-9-27-27-9 27-9z" fill="#FDE8A8"/>' +
      '<path d="M86 192l5.4 16 16 5.4-16 5.4-5.4 16-5.4-16-16-5.4 16-5.4z" fill="#9BF3E4" opacity="0.92"/>' +
      '<path d="M226 236l4 12 12 4-12 4-4 12-4-12-12-4 12-4z" fill="#C4B5FD" opacity="0.92"/>' +
      '<path d="M0 400V330Q70 278 150 324Q222 280 300 318V400Z" fill="#070A1E"/>' +
      '<path d="M0 400V356Q90 322 190 350Q250 334 300 346V400Z" fill="#050714"/>' +
      '<g stroke="#FFD9A0" stroke-width="3" stroke-linecap="round" opacity="0.55"><path d="M40 100l12 12"/><path d="M246 186l-11 10"/></g>' +
    '</svg>';

  const coverSea = (id) => '' +
    '<svg viewBox="0 0 300 400" preserveAspectRatio="xMidYMid slice">' +
      '<defs>' +
        '<linearGradient id="fse_' + id + '" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#F7E9CD"/><stop offset="1" stop-color="#F3C99C"/></linearGradient>' +
        '<linearGradient id="fseS_' + id + '" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#4E9DB5"/><stop offset="1" stop-color="#2A6B86"/></linearGradient>' +
      '</defs>' +
      '<rect width="300" height="400" fill="url(#fse_' + id + ')"/>' +
      '<rect x="62" y="64" width="176" height="206" rx="8" fill="url(#fseS_' + id + ')"/>' +
      '<circle cx="186" cy="120" r="26" fill="#FFF4D6" opacity="0.9"/>' +
      '<g fill="#FFFFFF" opacity="0.35"><rect x="62" y="188" width="176" height="5"/><rect x="62" y="212" width="176" height="5"/><rect x="62" y="238" width="176" height="5"/></g>' +
      '<g fill="#F7E9CD"><rect x="62" y="64" width="176" height="12"/><rect x="62" y="258" width="176" height="12"/><rect x="62" y="64" width="14" height="206"/><rect x="224" y="64" width="14" height="206"/><rect x="140" y="64" width="8" height="206"/><rect x="62" y="160" width="176" height="8"/></g>' +
      '<path d="M40 74 Q78 140 40 268 L58 268 Q96 140 58 74 Z" fill="#E7B68C"/>' +
      '<path d="M262 74 Q224 140 262 268 L244 268 Q206 140 244 74 Z" fill="#E7B68C"/>' +
      '<rect y="320" width="300" height="80" fill="#D9A676" opacity="0.55"/>' +
      '<g transform="translate(52 286)"><rect x="0" y="0" width="66" height="14" rx="5" fill="#2E5B46"/><rect x="6" y="16" width="6" height="52" fill="#2E5B46"/><rect x="54" y="16" width="6" height="52" fill="#2E5B46"/><rect x="12" y="-64" width="5" height="64" fill="#3C7057"/><g fill="#3C7057"><ellipse cx="14" cy="-74" rx="18" ry="8" transform="rotate(-28 14 -74)"/><ellipse cx="14" cy="-54" rx="20" ry="8" transform="rotate(24 14 -54)"/><ellipse cx="14" cy="-40" rx="16" ry="7" transform="rotate(-18 14 -40)"/></g></g>' +
      '<g fill="#B9835A" opacity="0.6"><ellipse cx="236" cy="362" rx="30" ry="5"/><ellipse cx="150" cy="374" rx="20" ry="4"/></g>' +
    '</svg>';

  const coverForest = (id) => '' +
    '<svg viewBox="0 0 300 400" preserveAspectRatio="xMidYMid slice">' +
      '<defs>' +
        '<linearGradient id="ff_' + id + '" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#DDEBC9"/><stop offset="1" stop-color="#7FB58B"/></linearGradient>' +
      '</defs>' +
      '<rect width="300" height="400" fill="url(#ff_' + id + ')"/>' +
      '<circle cx="214" cy="86" r="56" fill="#FFF6D8" opacity="0.65"/><circle cx="214" cy="86" r="28" fill="#FFF9E8"/>' +
      '<g fill="#FFF9E0" opacity="0.4"><path d="M214 86L24 400h70z"/><path d="M214 86L150 400h80z"/><path d="M214 86L256 400h60z"/></g>' +
      '<g fill="#2C6B52"><path d="M50 330V196l26-40 26 40v134z"/><path d="M6 330V232l20-30 20 30v98z"/></g>' +
      '<g fill="#3C8263"><path d="M250 330V210l24-36 24 36v120z"/><path d="M208 330V250l18-26 18 26v80z"/></g>' +
      '<g fill="#1D4C3A"><path d="M100 340V170l30-46 30 46v170z"/><path d="M160 340V214l24-36 24 36v126z"/></g>' +
      '<rect y="330" width="300" height="70" fill="#1B4636"/>' +
      '<g fill="#2B5F4B"><ellipse cx="70" cy="342" rx="40" ry="10"/><ellipse cx="220" cy="350" rx="50" ry="11"/></g>' +
      '<g fill="#FDE8A8" opacity="0.85"><circle cx="96" cy="146" r="3"/><circle cx="146" cy="196" r="2.6"/><circle cx="182" cy="132" r="2.4"/><circle cx="122" cy="252" r="2.4"/><circle cx="244" cy="186" r="2.6"/></g>' +
      '<g fill="#143A2C"><path d="M136 330v-30q0-8 7-8t7 8v30z"/><path d="M142 292l-3 8h6z" fill="none"/><path d="M148 290q10-14 16-2M140 290q-10-14-16-2" fill="none" stroke="#143A2C" stroke-width="3" stroke-linecap="round"/></g>' +
      '<g stroke="#FFFFFF" stroke-width="2.4" stroke-linecap="round" opacity="0.7"><path d="M60 60q8-8 16 0q8-8 16 0"/><path d="M120 36q6-6 12 0q6-6 12 0"/></g>' +
    '</svg>';

  const covers = { moon: coverMoon, rain: coverRain, letter: coverLetter, stars: coverStars, sea: coverSea, forest: coverForest };

  const cover = (name, id) => (covers[name] || coverMoon)(id || ('c' + Math.random().toString(36).slice(2, 7)));

  /* ---------------- reader page art (2:3 manga page placeholder) ---------------- */
  const pageArt = (id, variant) => {
    const v = variant || 0;
    if (v === 0) {
      return '' +
        '<svg viewBox="0 0 300 450" preserveAspectRatio="xMidYMid slice">' +
          '<rect width="300" height="450" fill="#ECE6D8"/>' +
          '<defs><linearGradient id="pg_' + id + '" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#1D2158"/><stop offset="1" stop-color="#3A3072"/></linearGradient></defs>' +
          '<rect x="16" y="16" width="268" height="232" fill="#111" />' +
          '<rect x="19" y="19" width="262" height="226" fill="url(#pg_' + id + ')"/>' +
          '<circle cx="206" cy="86" r="40" fill="#FCEFCB"/><circle cx="220" cy="74" r="60" fill="#FFF2CE" opacity="0.14"/>' +
          '<g fill="#FFFFFF" opacity="0.8"><circle cx="48" cy="44" r="2.4"/><circle cx="96" cy="60" r="2"/><circle cx="140" cy="38" r="2.2"/><circle cx="262" cy="48" r="2"/><circle cx="72" cy="104" r="1.8"/></g>' +
          '<g fill="#0C0E26"><rect x="19" y="168" width="262" height="77"/><path d="M19 168V140q36-26 72 0v28z"/><path d="M100 168V128q46-34 92 0v40z"/><path d="M206 168V142q34-22 66 0v26z"/></g>' +
          '<g fill="#FFD58C"><rect x="44" y="150" width="8" height="12" rx="1.6"/><rect x="62" y="150" width="8" height="12" rx="1.6"/><rect x="132" y="140" width="10" height="14" rx="1.6"/><rect x="158" y="140" width="10" height="14" rx="1.6"/><rect x="230" y="152" width="8" height="12" rx="1.6"/></g>' +
          '<rect x="16" y="264" width="128" height="170" fill="#111"/><rect x="19" y="267" width="122" height="164" fill="#F4EFE2"/>' +
          '<g fill="#22201C"><path d="M40 386v-58q0-26 20-26t20 26v58z"/><circle cx="60" cy="290" r="16"/><path d="M46 286q14-18 28 0" fill="none" stroke="#22201C" stroke-width="6"/></g>' +
          '<rect x="156" y="264" width="128" height="170" fill="#111"/><rect x="159" y="267" width="122" height="164" fill="#E7E1D2"/>' +
          '<g stroke="#22201C" stroke-width="2.2" fill="none" opacity="0.8"><path d="M170 300h44M170 314h70M170 328h58M170 342h74M170 356h40"/></g>' +
          '<ellipse cx="214" cy="398" rx="34" ry="16" fill="#FFFFFF" stroke="#111" stroke-width="2"/><path d="M196 398h36" stroke="#111" stroke-width="2"/><path d="M206 386l-6 12h12z" fill="#111"/>' +
        '</svg>';
    }
    if (v === 1) {
      return '' +
        '<svg viewBox="0 0 300 450" preserveAspectRatio="xMidYMid slice">' +
          '<rect width="300" height="450" fill="#ECE6D8"/>' +
          '<rect x="16" y="16" width="268" height="140" fill="#111"/><rect x="19" y="19" width="262" height="134" fill="#EDE3CF"/>' +
          '<g stroke="#22201C" stroke-width="2.2" fill="none" opacity="0.8"><path d="M36 48h64M36 64h92M36 80h50M36 96h80"/></g>' +
          '<ellipse cx="204" cy="78" rx="44" ry="24" fill="#FFF" stroke="#111" stroke-width="2"/><path d="M186 74h36M186 86h26" stroke="#111" stroke-width="2"/>' +
          '<rect x="16" y="172" width="268" height="262" fill="#111"/><rect x="19" y="175" width="262" height="256" fill="#1E4A55"/>' +
          '<g fill="#0B2430"><rect x="19" y="300" width="70" height="131"/><rect x="86" y="262" width="64" height="169"/><rect x="160" y="310" width="52" height="121"/><rect x="210" y="252" width="71" height="179"/></g>' +
          '<g fill="#FFD27A"><rect x="34" y="322" width="10" height="14"/><rect x="56" y="322" width="10" height="14"/><rect x="102" y="286" width="10" height="14"/><rect x="126" y="286" width="10" height="14"/><rect x="228" y="278" width="10" height="14"/><rect x="252" y="278" width="10" height="14"/><rect x="102" y="326" width="10" height="14"/><rect x="240" y="330" width="10" height="14"/></g>' +
          '<g stroke="#CFEFF5" stroke-width="2" stroke-linecap="round" opacity="0.4"><path d="M50 200L38 244"/><path d="M120 192L108 236"/><path d="M196 204L184 248"/><path d="M256 196L244 240"/></g>' +
          '<g fill="#08151C"><path d="M150 434v-30q0-14 13-14t13 14v30z"/><path d="M160 394l-4-13 8 4z"/><path d="M166 394l4-13-8 4z"/><path d="M176 412q14 0 13-12-.7-5-5-3.4" fill="none" stroke="#08151C" stroke-width="5" stroke-linecap="round"/></g>' +
        '</svg>';
    }
    return '' +
      '<svg viewBox="0 0 300 450" preserveAspectRatio="xMidYMid slice">' +
        '<rect width="300" height="450" fill="#ECE6D8"/>' +
        '<rect x="16" y="16" width="130" height="196" fill="#111"/><rect x="19" y="19" width="124" height="190" fill="#1D2158"/>' +
        '<g fill="#FFFFFF" opacity="0.8"><circle cx="42" cy="44" r="2"/><circle cx="108" cy="60" r="1.8"/><circle cx="66" cy="96" r="1.6"/></g>' +
        '<circle cx="88" cy="82" r="34" fill="#FCEFCB"/><circle cx="100" cy="72" r="48" fill="#FFF2CE" opacity="0.12"/>' +
        '<g fill="#0C0E26"><path d="M19 209v-34q20-16 40 0v34z"/><path d="M56 209v-46q26-20 52 0v46z"/><path d="M104 209v-30q20-14 39 0v30z"/></g>' +
        '<g fill="#FFD58C"><rect x="36" y="186" width="6" height="8" rx="1"/><rect x="50" y="186" width="6" height="8" rx="1"/><rect x="80" y="174" width="6" height="8" rx="1"/><rect x="94" y="174" width="6" height="8" rx="1"/></g>' +
        '<rect x="154" y="16" width="130" height="196" fill="#111"/><rect x="157" y="19" width="124" height="190" fill="#E7E1D2"/>' +
        '<g stroke="#22201C" stroke-width="2.2" fill="none" opacity="0.8"><path d="M170 52h72M170 68h90M170 84h60M170 100h82"/></g>' +
        '<ellipse cx="216" cy="164" rx="44" ry="22" fill="#FFF" stroke="#111" stroke-width="2"/><path d="M196 160h40M196 170h28" stroke="#111" stroke-width="2"/>' +
        '<rect x="16" y="228" width="268" height="206" fill="#111"/><rect x="19" y="231" width="262" height="200" fill="#2F6B52"/>' +
        '<g fill="#1C4634"><path d="M50 431V300l32-46 32 46v131z"/><path d="M170 431V320l26-38 26 38v111z"/></g>' +
        '<g fill="#FDE8A8" opacity="0.9"><circle cx="90" cy="286" r="3"/><circle cx="212" cy="292" r="2.6"/><circle cx="140" cy="340" r="2.4"/><circle cx="240" cy="356" r="2.4"/></g>' +
        '<g stroke="#FFFFFF" stroke-width="2.2" opacity="0.6"><path d="M120 264q8-8 16 0q8-8 16 0"/></g>' +
      '</svg>';
  };

  global.Folio = { ic, statusbar, gesture, kicker, stars, avatar, cover, pageArt };
})(window);
