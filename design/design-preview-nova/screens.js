/* Folio · 原型屏幕帧构建（手机 / 平板双视口） */
(function (global) {
  const F = global.Folio;
  const ic = F.ic;

  const CAT = {
    doujin: { label: 'DOUJINSHI', color: '#F44336' },
    manga: { label: 'MANGA', color: '#FF9800' },
    art: { label: 'ARTIST CG', color: '#FBC02D' },
    nonh: { label: 'NON-H', color: '#2196F3' },
    game: { label: 'GAME CG', color: '#4CAF50' }
  };
  const TAG_COLOR = { '已下载': 'pine', '已收藏': 'plum', '中文': 'slate', '已读完': 'slate', '已读': 'slate' };

  const cat = (k) => '<span class="cat" style="--c:' + CAT[k].color + '">' + CAT[k].label + '</span>';
  const mtag = (t) => '<span class="mtag" style="--c:var(--' + (TAG_COLOR[t] || 'primary') + ')"><i></i>' + t + '</span>';
  const mtags = (arr) => arr.map(mtag).join('');

  const ITEMS = {
    moon: { cover: 'moon', cat: 'doujin', title: '月下的图书馆', up: '@aoi', upCh: 'A', pages: 24, rating: 4.6, tags: ['已下载', '中文', '已收藏'], date: '2026-12-21 22:10', day: '12-21' },
    rain: { cover: 'rain', cat: 'manga', title: '雨后的城市与猫和她常去的旧书店', up: '@kaze', upCh: 'K', pages: 18, rating: 4.8, tags: ['中文'], date: '2026-12-20 18:40', day: '12-20' },
    letter: { cover: 'letter', cat: 'art', title: '夏日的信', up: '@momo', upCh: 'M', pages: 32, rating: 4.5, tags: ['已收藏'], date: '2026-12-19 09:12', day: '12-19' },
    stars: { cover: 'stars', cat: 'nonh', title: '星屑收集册', up: '@sora', upCh: 'S', pages: 16, rating: 4.9, tags: ['中文'], date: '2026-12-18 21:05', day: '12-18' },
    sea: { cover: 'sea', cat: 'doujin', title: '海边的房间', up: '@nami', upCh: 'N', pages: 28, rating: 4.7, tags: ['已下载'], date: '2026-12-17 20:30', day: '12-17' },
    forest: { cover: 'forest', cat: 'manga', title: '午后森林', up: '@mori', upCh: 'O', pages: 20, rating: 4.4, tags: [], date: '2026-12-16 15:22', day: '12-16' }
  };

  /* ---------------- shared bits ---------------- */

  const bnav = (active) => {
    const items = [['book', '画廊', 'home'], ['rss', '订阅', 'sub'], ['heartLine', '收藏', 'fav'], ['download', '下载', 'dl'], ['moreH', '更多', 'more']];
    return '<nav class="bnav">' + items.map(function (x) {
      const on = x[2] === active;
      return '<span class="ni' + (on ? ' active' : '') + '">' + ic(x[0], 20, on ? 'bt' : '') + x[1] + '</span>';
    }).join('') + '</nav>';
  };

  const rail = (active) => {
    const items = [['book', '画廊', 'gallery'], ['rss', '订阅', 'sub'], ['trending', '热门', 'hot'], ['trophy', '排行', 'top'], ['heartLine', '收藏', 'fav'], ['clock', '历史', 'hist'], ['download', '下载', 'dl']];
    return '<aside class="rail">' +
      '<div class="logo">E.</div>' +
      items.map(function (x) {
        const on = x[2] === active;
        return '<span class="ri' + (on ? ' active' : '') + '">' + ic(x[0], 20, on ? 'bt' : '') + x[1] + '</span>';
      }).join('') +
      '<div class="spacer"></div>' +
      '<div class="rfoot">' +
        '<span class="ri' + (active === 'set' ? ' active' : '') + '" style="height:46px">' + ic('gear', 20, active === 'set' ? 'bt' : '') + '设置</span>' +
        F.avatar('L', 30) +
      '</div>' +
    '</aside>';
  };

  const gcard = (it, extra) => '' +
    '<div class="gcard">' +
      '<div class="gcover">' + F.cover(it.cover) + '<span class="grent"></span></div>' +
      '<div class="gbody">' +
        '<div class="gtitle">' + it.title + '</div>' +
        '<div class="gsub"><span>' + it.up + ' · ' + it.pages + ' 页</span>' + F.stars(it.rating, 11) + '</div>' +
        '<div class="gfoot">' + cat(it.cat) + mtags(it.tags.slice(0, 2)) + (extra || '') + '</div>' +
      '</div>' +
    '</div>';

  const lcard = (it, active) => '' +
    '<div class="lcard' + (active ? ' active' : '') + '">' +
      '<div class="lcover">' + F.cover(it.cover) + '</div>' +
      '<div class="lbody">' +
        '<div class="ltop">' + cat(it.cat) + '<span class="mono">' + it.day + '</span></div>' +
        '<div class="ltitle">' + it.title + '</div>' +
        '<div class="lsub">' + it.up + ' · ' + it.pages + ' 页</div>' +
        '<div class="lfoot">' + F.stars(it.rating, 10) + mtags(it.tags.slice(0, 2)) + '</div>' +
      '</div>' +
    '</div>';

  /* ---------------- 01 · phone gallery list ---------------- */

  const galleryPhone = (theme) => '' +
    '<div class="phone f-' + (theme || 'paper') + '">' +
      F.statusbar() +
      '<div class="pbody">' +
        '<div class="pheader">' +
          '<div class="ph-main">' +
            F.kicker('EHVIEWER · FOLIO NO.12') +
            '<div class="display">画廊</div>' +
          '</div>' +
          '<div class="ph-actions">' +
            '<button class="iconbtn plain">' + ic('refresh', 19) + '</button>' +
            '<button class="iconbtn plain">' + ic('more', 20) + '</button>' +
          '</div>' +
        '</div>' +
        '<div class="psearch" style="display:flex;gap:8px;padding:12px 20px 0">' +
          '<div class="field">' + ic('search', 17) + '<span>搜索标题、标签、作者</span></div>' +
          '<button class="field-btn">' + ic('filter', 18) + '<span class="fdot">2</span></button>' +
        '</div>' +
        '<div class="utabs" style="margin-top:12px">' +
          '<span class="utab active">首页</span><span class="utab">订阅</span><span class="utab">热门</span><span class="utab">排行榜</span>' +
        '</div>' +
        '<div class="sechead"><h2 class="serif">最新更新</h2><span class="mono">共 1,284 条</span></div>' +
        '<div class="ggrid">' +
          gcard(ITEMS.moon) + gcard(ITEMS.rain) + gcard(ITEMS.letter) + gcard(ITEMS.stars) +
        '</div>' +
      '</div>' +
      '<button class="fab">' + ic('plus', 22) + '</button>' +
      bnav('home') +
      F.gesture() +
    '</div>';

  /* ---------------- 02 · phone detail ---------------- */

  const detailPhone = (theme) => {
    const it = ITEMS.moon;
    return '' +
      '<div class="phone f-' + (theme || 'paper') + '">' +
        F.statusbar() +
        '<div class="pbody">' +
          '<div class="pdetail-head">' +
            '<button class="iconbtn plain">' + ic('back', 20) + '</button>' +
            '<div class="sp"></div>' +
            '<button class="iconbtn plain">' + ic('share', 18) + '</button>' +
            '<button class="iconbtn plain">' + ic('more', 20) + '</button>' +
          '</div>' +
          '<div class="phero">' +
            '<div class="pcover">' + F.cover(it.cover) + '</div>' +
            '<div class="pinfo">' +
              cat(it.cat) +
              '<div class="title">' + it.title + '</div>' +
              '<div class="dsub"><span class="ava" style="width:19px;height:19px;font-size:9px">' + it.upCh + '</span><span>' + it.up + '</span><span class="sep">/</span><span class="mono" style="font-size:9.5px">' + it.day + '</span></div>' +
              '<div class="drating">' + F.stars(it.rating, 13) + '<b>4.60</b><span class="cnt">(128)</span></div>' +
            '</div>' +
          '</div>' +
          '<div class="pactions">' +
            '<button class="btn btn-primary grow">' + ic('eye', 17) + '阅读</button>' +
            '<button class="btn btn-tonal grow">' + ic('download', 17) + '下载</button>' +
            '<button class="btn btn-tonal grow">' + ic('heartLine', 17) + '收藏</button>' +
            '<button class="btn btn-icon">' + ic('star', 17) + '</button>' +
          '</div>' +
          '<div class="pmeta">' + mtags(it.tags) + '</div>' +
          '<div class="prule"></div>' +
          '<div class="pscroll">' +
            '<div class="dsec"><div class="dsec-h"><h3>标签</h3><span class="more">全部 ' + ic('chevR', 10) + '</span></div>' +
              '<div class="tagcloud"><span class="tg">校园</span><span class="tg">奇幻</span><span class="tg">全彩</span><span class="tg">中文</span><span class="tg">短篇</span><span class="tg">全年龄</span></div></div>' +
            '<div class="dsec"><div class="dsec-h"><h3>简介</h3></div>' +
              '<div class="para">梅雨季的夜晚，旧图书馆的闭馆钟声之后，书架之间出现了一道通往月下的门。</div></div>' +
            '<div class="dsec"><div class="dsec-h"><h3>预览</h3><span class="more">4 页 ' + ic('chevR', 10) + '</span></div>' +
              '<div class="pv-grid" style="grid-template-columns:repeat(4,minmax(0,1fr))">' +
                '<div class="pv">' + F.pageArt('p1', 0) + '</div><div class="pv">' + F.pageArt('p2', 1) + '</div><div class="pv">' + F.pageArt('p3', 2) + '</div><div class="pv">' + F.pageArt('p4', 1) + '</div>' +
              '</div></div>' +
            '<div class="dsec"><div class="dsec-h"><h3>评论 · 128</h3><span class="more">全部评论 ' + ic('chevR', 10) + '</span></div>' +
              '<div class="cblock" style="padding-top:2px">' +
                '<div class="c-head"><span class="ava" style="width:22px;height:22px;font-size:9px">K</span><span class="c-name">kaze</span><span class="c-time">2 小时前</span></div>' +
                '<div class="c-body">分镜和光影都很干净，氛围感拉满，期待作者下一部作品。</div>' +
                '<div class="c-foot">' + ic('thumb', 12) + '24</div>' +
              '</div>' +
            '</div>' +
          '</div>' +
        '</div>' +
        F.gesture() +
      '</div>';
  };

  const detailBlocks = (it) => '' +
    '<div class="dp-head">' +
      F.kicker('画廊详情 · GALLERY') +
      '<div class="dp-actions">' +
        '<button class="iconbtn plain">' + ic('share', 18) + '</button>' +
        '<button class="iconbtn plain">' + ic('more', 20) + '</button>' +
      '</div>' +
    '</div>' +
    '<div class="dhero">' +
      '<div class="dcover">' + F.cover(it.cover) + '</div>' +
      '<div class="dinfo">' +
        cat(it.cat) +
        '<h1 class="title dtitle" style="font-size:26px;line-height:34px">' + it.title + '</h1>' +
        '<div class="dsub"><span class="ava" style="width:20px;height:20px;font-size:9px">' + it.upCh + '</span><span>' + it.up + '</span><span class="sep">/</span><span class="mono" style="font-size:10px">' + it.date + '</span></div>' +
        '<div class="drating">' + F.stars(it.rating, 14) + '<b>4.60</b><span class="cnt">(128)</span></div>' +
        '<div class="mtags">' + mtags(it.tags) + '</div>' +
        '<div class="dactions">' +
          '<button class="btn btn-primary">' + ic('eye', 17) + '阅读</button>' +
          '<button class="btn btn-tonal">' + ic('download', 17) + '下载</button>' +
          '<button class="btn btn-tonal">' + ic('heartLine', 17) + '收藏</button>' +
          '<button class="btn btn-icon">' + ic('star', 16) + '</button>' +
        '</div>' +
      '</div>' +
    '</div>' +
    '<div class="rule"></div>' +
    '<div class="dgrid">' +
      '<div>' +
        '<div class="dsec"><div class="dsec-h"><h3>标签</h3><span class="more">全部 ' + ic('chevR', 10) + '</span></div>' +
          '<div class="tagcloud"><span class="tg">校园</span><span class="tg">奇幻</span><span class="tg">全彩</span><span class="tg">中文</span><span class="tg">短篇</span><span class="tg">全年龄</span><span class="tg">已完结</span></div></div>' +
        '<div class="dsec"><div class="dsec-h"><h3>简介</h3></div>' +
          '<div class="para">梅雨季的夜晚，旧图书馆的闭馆钟声之后，书架之间出现了一道通往月下的门。一部安静的奇幻短篇，收录全彩插图与作者后记。</div></div>' +
        '<div class="dsec"><div class="dsec-h"><h3>预览</h3><span class="more">全部 4 页 ' + ic('chevR', 10) + '</span></div>' +
          '<div class="pv-grid">' +
            '<div class="pv">' + F.pageArt('d1', 0) + '</div><div class="pv">' + F.pageArt('d2', 1) + '</div><div class="pv">' + F.pageArt('d3', 2) + '</div><div class="pv">' + F.pageArt('d4', 1) + '</div>' +
          '</div></div>' +
        '<div class="dsec"><div class="dsec-h"><h3>评论 · 128</h3><span class="more">全部评论 ' + ic('chevR', 10) + '</span></div>' +
          '<div class="cblock" style="padding-top:4px">' +
            '<div class="c-head"><span class="ava" style="width:24px;height:24px;font-size:10px">K</span><span class="c-name">kaze</span><span class="c-time">2 小时前</span></div>' +
            '<div class="c-body">分镜和光影都很干净，氛围感拉满，期待作者下一部作品。</div>' +
            '<div class="c-foot"><span>' + ic('thumb', 12) + '</span><span>24</span><span class="lk">回复</span></div>' +
          '</div>' +
          '<div class="cblock">' +
            '<div class="c-head"><span class="ava" style="width:24px;height:24px;font-size:10px">M</span><span class="c-name">momo</span><span class="c-time">昨天 23:18</span></div>' +
            '<div class="c-body">最后一页的留白处理太妙了，建议收进收藏夹慢慢看。</div>' +
            '<div class="c-foot"><span>' + ic('thumb', 12) + '</span><span>11</span><span class="lk">回复</span></div>' +
          '</div></div>' +
      '</div>' +
      '<div>' +
        '<div class="sidecard"><div class="dsec-h" style="margin-bottom:4px"><h3 class="serif" style="font-size:14px">信息</h3></div>' +
          '<div class="kv">' +
            '<div class="r"><span>页数</span><span class="mono">24 页</span></div>' +
            '<div class="r"><span>大小</span><span class="mono">38.2 MB</span></div>' +
            '<div class="r"><span>语言</span><span>中文</span></div>' +
            '<div class="r"><span>分类</span><span>同人志</span></div>' +
            '<div class="r"><span>发布时间</span><span class="mono" style="font-size:10.5px">2026-12-21 22:10</span></div>' +
            '<div class="r"><span>收藏数</span><span class="mono">1,204</span></div>' +
          '</div></div>' +
        '<div class="sidecard"><div class="dsec-h" style="margin-bottom:8px"><h3 class="serif" style="font-size:14px">上传者</h3></div>' +
          '<div class="uprow"><span class="ava" style="width:30px;height:30px;font-size:12px">' + it.upCh + '</span><div><div class="nm">' + it.up + '</div><div class="sb">12 部作品 · 平均 4.7 分</div></div></div></div>' +
        '<div class="sidecard"><div class="dsec-h" style="margin-bottom:2px"><h3 class="serif" style="font-size:14px">更多操作</h3></div>' +
          '<div class="kv">' +
            '<div class="r"><span>Torrent 种子</span>' + ic('chevR', 14) + '</div>' +
            '<div class="r"><span>归档下载</span>' + ic('chevR', 14) + '</div>' +
            '<div class="r"><span>加入书签</span>' + ic('chevR', 14) + '</div>' +
            '<div class="r"><span>屏蔽上传者</span>' + ic('chevR', 14) + '</div>' +
          '</div></div>' +
      '</div>' +
    '</div>';

  /* ---------------- 01/02 · tablet gallery (master–detail) ---------------- */

  const galleryTablet = (theme, activeKey) => '' +
    '<div class="tablet f-' + (theme || 'paper') + '">' +
      F.statusbar() +
      '<div class="trow">' +
        rail(activeKey || 'gallery') +
        '<section class="listpane">' +
          '<div class="lp-head">' +
            '<div class="ph-main">' +
              F.kicker('EHVIEWER · FOLIO NO.12') +
              '<div class="display sm">画廊</div>' +
            '</div>' +
            '<div class="ph-actions">' +
              '<button class="iconbtn plain">' + ic('refresh', 18) + '</button>' +
              '<button class="iconbtn plain">' + ic('more', 20) + '</button>' +
            '</div>' +
          '</div>' +
          '<div class="lp-search">' +
            '<div class="field">' + ic('search', 17) + '<span>搜索标题、标签、作者</span></div>' +
            '<button class="field-btn">' + ic('filter', 18) + '<span class="fdot">2</span></button>' +
          '</div>' +
          '<div class="lp-tabs"><div class="utabs" style="padding:0;margin-top:6px">' +
            '<span class="utab active">首页</span><span class="utab">订阅</span><span class="utab">热门</span><span class="utab">排行榜</span>' +
          '</div></div>' +
          '<div class="lp-scroll">' +
            lcard(ITEMS.moon, true) + lcard(ITEMS.rain) + lcard(ITEMS.letter) + lcard(ITEMS.stars) + lcard(ITEMS.sea) +
          '</div>' +
        '</section>' +
        '<section class="detailpane">' +
          '<div class="dp-scroll"><div class="dp-inner">' + detailBlocks(ITEMS.moon) + '</div></div>' +
        '</section>' +
      '</div>' +
    '</div>';

  const detailTablet = (theme) => '' +
    '<div class="tablet f-' + (theme || 'ink') + '">' +
      F.statusbar() +
      '<div class="trow">' +
        rail('gallery') +
        '<section class="detailpane">' +
          '<div class="dp-scroll"><div class="dp-inner">' + detailBlocks(ITEMS.moon) + '</div></div>' +
        '</section>' +
      '</div>' +
    '</div>';

  /* ---------------- 03 · reader ---------------- */

  const readerPhone = () => '' +
    '<div class="phone f-night reader-phone">' +
      F.statusbar() +
      '<div class="rstage"><div class="rpage">' + F.pageArt('rp1', 0) + '</div></div>' +
      '<div class="hud-top">' +
        '<div class="hud-circle">' + ic('back', 19) + '</div>' +
        '<div class="hud-capsule"><span class="t">月下的图书馆</span><span class="mono">12 / 24</span></div>' +
        '<div class="hud-circle">' + ic('bookmark', 18) + '</div>' +
      '</div>' +
      '<div class="hud-bottom">' +
        '<div class="hud-slider">' +
          '<span class="mono">01</span>' +
          '<div class="hud-track"><i style="width:46%"></i><b style="left:46%"></b></div>' +
          '<span class="mono">24</span>' +
        '</div>' +
        '<div class="hud-tools">' +
          '<span class="hud-tool">' + ic('list', 14) + '目录</span>' +
          '<span class="hud-tool on">' + ic('sliders', 14) + '阅读设置</span>' +
          '<span class="hud-tool">' + ic('bright', 14) + '亮度</span>' +
          '<span class="sp"></span>' +
          '<span class="hud-tool">' + ic('arrowR', 14) + '下一页</span>' +
        '</div>' +
      '</div>' +
      F.gesture() +
    '</div>';

  const readerSheetPhone = () => '' +
    '<div class="phone f-night reader-phone">' +
      F.statusbar() +
      '<div class="rstage"><div class="rpage">' + F.pageArt('rp2', 0) + '</div></div>' +
      '<div class="hud-top">' +
        '<div class="hud-circle">' + ic('back', 19) + '</div>' +
        '<div class="hud-capsule"><span class="t">月下的图书馆</span><span class="mono">12 / 24</span></div>' +
        '<div class="hud-circle">' + ic('bookmark', 18) + '</div>' +
      '</div>' +
      '<div class="sheet-mask"></div>' +
      '<div class="sheet">' +
        '<div class="handle"></div>' +
        '<div class="sheet-h"><div class="title">阅读设置</div><button class="iconbtn sm plain">' + ic('close', 18) + '</button></div>' +
        '<div class="srow"><div class="stext"><div class="stitle">翻页方式</div></div><div class="seg" style="flex:0 0 190px"><span>左右</span><span>上下</span><span class="on">双页</span></div></div>' +
        '<div class="srow"><div class="stext"><div class="stitle">缩放</div></div><div class="seg" style="flex:0 0 190px"><span class="on">适宽</span><span>适高</span><span>原图</span></div></div>' +
        '<div class="srow slider"><div class="stext"><div class="stitle">亮度</div></div><span class="sval">60%</span><div class="sld"><i style="width:60%"></i><b style="left:60%"></b></div></div>' +
        '<div class="srow"><div class="stext"><div class="stitle">保持屏幕常亮</div><div class="ssub">阅读时不息屏</div></div><span class="sw on"></span></div>' +
        '<div class="srow"><div class="stext"><div class="stitle">显示状态栏</div></div><span class="sw on"></span></div>' +
        '<div class="srow"><div class="stext"><div class="stitle">音量键翻页</div></div><span class="sw"></span></div>' +
      '</div>' +
    '</div>';

  const readerTablet = () => '' +
    '<div class="tablet f-night reader-tablet">' +
      F.statusbar() +
      '<div class="rt-stage">' +
        '<div class="rt-page">' + F.pageArt('rt1', 0) + '</div>' +
        '<div class="rt-gutter"></div>' +
        '<div class="rt-page">' + F.pageArt('rt2', 2) + '</div>' +
      '</div>' +
      '<div class="hud-top tab">' +
        '<div class="hud-circle">' + ic('back', 19) + '</div>' +
        '<div class="hud-capsule" style="flex:0 1 auto;min-width:280px"><span class="t">月下的图书馆</span><span class="mono">12–13 / 24</span></div>' +
        '<div style="flex:1"></div>' +
        '<div class="hud-circle">' + ic('bookmark', 18) + '</div>' +
        '<div class="hud-circle">' + ic('more', 20) + '</div>' +
      '</div>' +
      '<div class="hud-bottom tab">' +
        '<div class="hud-thumbs">' +
          '<div class="th on">' + F.pageArt('th1', 0) + '</div><div class="th">' + F.pageArt('th2', 2) + '</div><div class="th">' + F.pageArt('th3', 1) + '</div><div class="th">' + F.pageArt('th4', 0) + '</div>' +
        '</div>' +
        '<div class="hud-slider">' +
          '<span class="mono">01</span>' +
          '<div class="hud-track"><i style="width:46%"></i><b style="left:46%"></b></div>' +
          '<span class="mono">24</span>' +
        '</div>' +
        '<span class="hud-tool">' + ic('list', 16) + '</span>' +
        '<span class="hud-tool">' + ic('bright', 16) + '</span>' +
        '<span class="hud-tool on">' + ic('sliders', 16) + '</span>' +
      '</div>' +
    '</div>';

  /* ---------------- 04 · downloads ---------------- */

  const dcard = (o) => {
    const action = o.done ? '<div class="dact done">' + ic('check', 16) + '</div>' : '<div class="dact">' + ic('pause', 14) + '</div>';
    return '' +
      '<div class="dcard' + (o.checked ? ' checked' : '') + (o.active ? ' active' : '') + '">' +
        (o.selectable ? '<span class="sel">' + ic('check', 12) + '</span>' : '') +
        '<div class="dcover2">' + F.cover(o.item.cover) + '</div>' +
        '<div class="dinfo2">' +
          '<div class="dhead2">' +
            '<div><div class="dtitle2">' + o.item.title + '</div><div class="dmeta2">' + o.meta + '</div></div>' +
            action +
          '</div>' +
          '<div class="dbar' + (o.done ? ' done' : '') + '"><i style="width:' + o.pct + '%"></i></div>' +
          '<div class="dfoot"><span>' + o.left + '</span><span' + (o.done ? '' : ' class="pct"') + '>' + o.right + '</span></div>' +
        '</div>' +
      '</div>';
  };

  const dlPhone = (theme, opts) => {
    opts = opts || {};
    const sel = !!opts.selection;
    const cards = '' +
      dcard({ item: ITEMS.moon, meta: '同人志 · 24 页 · 默认', pct: 45, left: '18.4 / 42.6 MB · 2.1 MB/s', right: '剩余 12 秒', selectable: sel, checked: sel }) +
      dcard({ item: ITEMS.rain, meta: '漫画 · 18 页 · fav', pct: 78, left: '31.2 / 40.0 MB · 1.8 MB/s', right: '剩余 5 秒', selectable: sel, checked: sel }) +
      dcard({ item: ITEMS.letter, meta: '画集 · 32 页 · 默认', pct: 100, done: true, left: '已完成 · 38.2 MB', right: '昨天 18:02', selectable: sel }) +
      dcard({ item: ITEMS.stars, meta: '原创 · 16 页 · 默认', pct: 100, done: true, left: '已完成 · 22.6 MB', right: '12-20', selectable: sel });
    const header = sel
      ? '<div class="pheader">' +
          '<div class="ph-main">' + F.kicker('SELECTION · 批量操作') + '<div class="display sm" style="font-size:26px">已选 2 项</div></div>' +
          '<div class="ph-actions"><button class="pill">全选</button><button class="iconbtn plain">' + ic('close', 20) + '</button></div>' +
        '</div>'
      : '<div class="pheader">' +
          '<div class="ph-main">' + F.kicker('LIBRARY · DOWNLOADS') + '<div class="display">下载</div></div>' +
          '<div class="ph-actions"><button class="iconbtn plain">' + ic('sort', 19) + '</button><button class="iconbtn plain">' + ic('more', 20) + '</button></div>' +
        '</div>';
    const dock = sel
      ? '<div class="dock">' +
          '<div class="dock-top"><span>已选 2 项</span><span class="mono">全选 · 取消</span></div>' +
          '<div class="dock-acts">' +
            '<span><i class="ac">' + ic('play', 19) + '</i>开始</span>' +
            '<span><i class="ac">' + ic('pause', 19) + '</i>暂停</span>' +
            '<span class="danger"><i class="ac">' + ic('trash', 19) + '</i>删除</span>' +
            '<span><i class="ac">' + ic('folder', 19) + '</i>移动</span>' +
            '<span><i class="ac">' + ic('shuffle', 19) + '</i>随机</span>' +
            '<span><i class="ac">' + ic('drag', 19) + '</i>排序</span>' +
          '</div>' +
        '</div>'
      : '';
    return '' +
      '<div class="phone f-' + (theme || 'paper') + '">' +
        F.statusbar() +
        '<div class="pbody">' +
          header +
          (sel ? '' :
            '<div class="dl-stats">' +
              '<div class="dl-stat"><span class="num acc">2</span><span class="lb">进行中</span></div>' +
              '<div class="dl-stat"><span class="num">36</span><span class="lb">已完成</span></div>' +
              '<div class="dl-stat"><span class="num">4.2 GB</span><span class="lb">占用空间</span></div>' +
            '</div>' +
            '<div class="utabs" style="margin-top:12px">' +
              '<span class="utab active">全部 <span class="n">38</span></span><span class="utab">下载中 <span class="n">2</span></span><span class="utab">已完成 <span class="n">34</span></span><span class="utab">失败 <span class="n">2</span></span>' +
            '</div>' +
            '<div class="dl-labels"><span class="lb">标签</span><span class="pill on">默认 <span class="n">21</span></span><span class="pill">画集 <span class="n">8</span></span><span class="pill">fav <span class="n">6</span></span><span class="pill">+ 管理</span></div>') +
          '<div class="dl-list">' + cards + '</div>' +
        '</div>' +
        (sel ? dock : '<button class="fab" style="bottom:84px">' + ic('plus', 22) + '</button>' + bnav('dl')) +
        F.gesture() +
      '</div>';
  };

  const downloadsTablet = (theme) => '' +
    '<div class="tablet f-' + (theme || 'paper') + '">' +
      F.statusbar() +
      '<div class="trow">' +
        rail('dl') +
        '<section class="listpane">' +
          '<div class="lp-head">' +
            '<div class="ph-main">' + F.kicker('LIBRARY · DOWNLOADS') + '<div class="display sm">下载</div></div>' +
            '<div class="ph-actions"><button class="iconbtn plain">' + ic('sort', 18) + '</button><button class="iconbtn plain">' + ic('more', 20) + '</button></div>' +
          '</div>' +
          '<div class="dl-stats" style="padding:0 24px;margin:10px 24px 0">' +
            '<div class="dl-stat" style="padding-left:0"><span class="num acc" style="font-size:19px">2</span><span class="lb">进行中</span></div>' +
            '<div class="dl-stat"><span class="num" style="font-size:19px">36</span><span class="lb">已完成</span></div>' +
            '<div class="dl-stat"><span class="num" style="font-size:19px">4.2 GB</span><span class="lb">占用</span></div>' +
          '</div>' +
          '<div class="lp-tabs"><div class="utabs" style="padding:0;margin-top:8px">' +
            '<span class="utab active">全部 <span class="n">38</span></span><span class="utab">下载中 <span class="n">2</span></span><span class="utab">已完成</span>' +
          '</div></div>' +
          '<div class="tdl-list">' +
            dcard({ item: ITEMS.moon, meta: '同人志 · 24 页 · 默认', pct: 45, left: '18.4 / 42.6 MB · 2.1 MB/s', right: '剩余 12 秒', active: true }) +
            dcard({ item: ITEMS.rain, meta: '漫画 · 18 页 · fav', pct: 78, left: '31.2 / 40.0 MB · 1.8 MB/s', right: '剩余 5 秒' }) +
            dcard({ item: ITEMS.letter, meta: '画集 · 32 页 · 默认', pct: 100, done: true, left: '已完成 · 38.2 MB', right: '昨天 18:02' }) +
            dcard({ item: ITEMS.stars, meta: '原创 · 16 页 · 默认', pct: 100, done: true, left: '已完成 · 22.6 MB', right: '12-20' }) +
            dcard({ item: ITEMS.sea, meta: '同人志 · 28 页 · 默认', pct: 100, done: true, left: '已完成 · 44.1 MB', right: '12-19' }) +
          '</div>' +
        '</section>' +
        '<section class="detailpane">' +
          '<div class="dp-scroll"><div class="dp-inner">' +
            '<div class="dp-head" style="padding-top:8px">' + F.kicker('下载详情 · DOWNLOAD') + '<div class="dp-actions"><button class="iconbtn plain">' + ic('more', 20) + '</button></div></div>' +
            '<div class="tdl-hero">' +
              '<div class="tdl-cover">' + F.cover('moon') + '</div>' +
              '<div style="flex:1;min-width:0">' +
                cat('doujin') +
                '<h1 class="title" style="font-size:24px;line-height:32px;margin-top:6px">月下的图书馆</h1>' +
                '<div class="dsub" style="margin-top:6px"><span class="ava" style="width:19px;height:19px;font-size:9px">A</span><span>@aoi</span><span class="sep">/</span><span>24 页</span><span class="sep">/</span><span>默认标签</span></div>' +
                '<div class="tdl-progress"><span class="big">45%</span><span class="mono">18.4 / 42.6 MB · 2.1 MB/s · 剩余 12 秒</span></div>' +
                '<div class="tdl-bar"><i style="width:45%"></i></div>' +
                '<div class="dactions" style="margin-top:14px">' +
                  '<button class="btn btn-primary">' + ic('pause', 16) + '暂停</button>' +
                  '<button class="btn btn-tonal">' + ic('stop', 15) + '停止</button>' +
                  '<button class="btn btn-icon">' + ic('folder', 17) + '</button>' +
                  '<button class="btn btn-icon">' + ic('trash', 17) + '</button>' +
                '</div>' +
              '</div>' +
            '</div>' +
            '<div class="rule"></div>' +
            '<div class="dgrid">' +
              '<div>' +
                '<div class="dsec"><div class="dsec-h"><h3>已下载页</h3><span class="more">第 12 / 24 页 ' + ic('chevR', 10) + '</span></div>' +
                  '<div class="tdl-pages">' +
                    '<div class="pv">' + F.pageArt('dp1', 0) + '</div><div class="pv">' + F.pageArt('dp2', 1) + '</div><div class="pv">' + F.pageArt('dp3', 2) + '</div><div class="pv">' + F.pageArt('dp4', 0) + '</div>' +
                    '<div class="pv">' + F.pageArt('dp5', 1) + '</div><div class="pv">' + F.pageArt('dp6', 2) + '</div><div class="pv">' + F.pageArt('dp7', 0) + '</div><div class="pv" style="opacity:.35">' + F.pageArt('dp8', 1) + '</div>' +
                  '</div></div>' +
                '<div class="dsec"><div class="dsec-h"><h3>下载标签</h3><span class="more">管理 ' + ic('chevR', 10) + '</span></div>' +
                  '<div class="tagcloud"><span class="pill on">默认</span><span class="pill">画集</span><span class="pill">fav</span><span class="pill">+ 新建标签</span></div></div>' +
              '</div>' +
              '<div>' +
                '<div class="sidecard"><div class="dsec-h" style="margin-bottom:4px"><h3 class="serif" style="font-size:14px">任务信息</h3></div>' +
                  '<div class="kv">' +
                    '<div class="r"><span>状态</span><span style="color:var(--primary)">下载中</span></div>' +
                    '<div class="r"><span>已完成页</span><span class="mono">12 / 24</span></div>' +
                    '<div class="r"><span>速度</span><span class="mono">2.1 MB/s</span></div>' +
                    '<div class="r"><span>已用时</span><span class="mono">00:08</span></div>' +
                    '<div class="r"><span>保存位置</span><span class="mono" style="font-size:10px">…/EhViewer/download</span></div>' +
                    '<div class="r"><span>添加时间</span><span class="mono" style="font-size:10px">2026-12-23 10:58</span></div>' +
                  '</div></div>' +
              '</div>' +
            '</div>' +
          '</div></div>' +
        '</section>' +
      '</div>' +
    '</div>';

  /* ---------------- 05 · favorites / history / library ---------------- */

  const libraryTabs = (active, pad) => {
    const st = 'padding:' + pad + ';margin-top:10px';
    return '<div class="utabs" style="' + st + '">' +
      '<span class="utab' + (active === 'fav' ? ' active' : '') + '">收藏 <span class="n">36</span></span>' +
      '<span class="utab' + (active === 'hist' ? ' active' : '') + '">历史 <span class="n">128</span></span>' +
      '<span class="utab">书签 <span class="n">12</span></span>' +
    '</div>';
  };

  const favoritesPhone = (theme) => '' +
    '<div class="phone f-' + (theme || 'paper') + '">' +
      F.statusbar() +
      '<div class="pbody">' +
        '<div class="pheader">' +
          '<div class="ph-main">' + F.kicker('LIBRARY · FAVORITES') + '<div class="display">收藏</div></div>' +
          '<div class="ph-actions"><button class="iconbtn plain">' + ic('checkSq', 19) + '</button><button class="iconbtn plain">' + ic('more', 20) + '</button></div>' +
        '</div>' +
        libraryTabs('fav', '0 20px') +
        '<div class="fav-bar" style="padding-top:12px">' +
          '<span class="pill on">默认 <span class="n">36</span></span><span class="pill">画集 <span class="n">12</span></span><span class="pill">待读 <span class="n">8</span></span>' +
          '<span class="sp"></span><button class="iconbtn sm plain">' + ic('plus', 18) + '</button>' +
        '</div>' +
        '<div class="sechead"><h2 class="serif">默认收藏夹</h2><span class="mono">更新于 12-23</span></div>' +
        '<div class="ggrid">' +
          gcard(ITEMS.moon) + gcard(ITEMS.letter) + gcard(ITEMS.sea) + gcard(ITEMS.stars) +
        '</div>' +
      '</div>' +
      bnav('fav') +
      F.gesture() +
    '</div>';

  const historyPhone = (theme) => {
    const row = (it, progress, total, tag) => '' +
      '<div class="hrow">' +
        '<div class="hcover">' + F.cover(it.cover) + '</div>' +
        '<div class="hbody">' +
          '<div class="htitle">' + it.title + '</div>' +
          '<div class="hsub">' + cat(it.cat) + '<span>' + it.up + ' · ' + it.pages + ' 页</span></div>' +
        '</div>' +
        '<div class="hprog">' +
          '<span class="mono">' + progress + ' / ' + total + '</span>' +
          '<div class="bar"><i style="width:' + Math.round(progress / total * 100) + '%"></i></div>' +
        '</div>' +
      '</div>';
    return '' +
      '<div class="phone f-' + (theme || 'paper') + '">' +
        F.statusbar() +
        '<div class="pbody">' +
          '<div class="pheader">' +
            '<div class="ph-main">' + F.kicker('LIBRARY · HISTORY') + '<div class="display">历史</div></div>' +
            '<div class="ph-actions"><button class="iconbtn plain">' + ic('trash', 19) + '</button><button class="iconbtn plain">' + ic('more', 20) + '</button></div>' +
          '</div>' +
          libraryTabs('hist', '0 20px') +
          '<div class="hgroup"><span class="kicker"><i></i>今天 · 2026-12-23</span>' +
            row(ITEMS.moon, 12, 24) + row(ITEMS.rain, 18, 18) + row(ITEMS.letter, 3, 32) +
          '</div>' +
          '<div class="hgroup"><span class="kicker"><i></i>昨天 · 2026-12-22</span>' +
            row(ITEMS.stars, 16, 16) + row(ITEMS.sea, 8, 28) +
          '</div>' +
        '</div>' +
        bnav('fav') +
        F.gesture() +
      '</div>';
  };

  const libraryTablet = (theme) => '' +
    '<div class="tablet f-' + (theme || 'ink') + '">' +
      F.statusbar() +
      '<div class="trow">' +
        rail('fav') +
        '<div style="flex:1;min-width:0;display:flex;flex-direction:column;min-height:0">' +
          '<div class="tlib-head">' +
            '<div class="ph-main">' + F.kicker('LIBRARY · FAVORITES') + '<div class="display sm">收藏</div></div>' +
            '<div class="ph-actions">' +
              '<span class="pill on">默认 <span class="n">36</span></span><span class="pill">画集 <span class="n">12</span></span><span class="pill">待读 <span class="n">8</span></span>' +
              '<button class="iconbtn plain" style="margin-left:6px">' + ic('checkSq', 19) + '</button><button class="iconbtn plain">' + ic('more', 20) + '</button>' +
            '</div>' +
          '</div>' +
          '<div class="tlib-utabs" style="margin-left:28px;margin-right:28px">' +
            '<span class="utab active">收藏 <span class="n">36</span></span><span class="utab">历史 <span class="n">128</span></span><span class="utab">书签 <span class="n">12</span></span>' +
          '</div>' +
          '<div class="tlib-body">' +
            '<div class="ggrid" style="--cols:5">' +
              gcard(ITEMS.moon) + gcard(ITEMS.rain) + gcard(ITEMS.letter) + gcard(ITEMS.stars) + gcard(ITEMS.sea) +
              gcard(ITEMS.forest) + gcard(ITEMS.moon) + gcard(ITEMS.rain) + gcard(ITEMS.letter) + gcard(ITEMS.stars) +
            '</div>' +
          '</div>' +
        '</div>' +
      '</div>' +
    '</div>';

  /* ---------------- 06 · settings ---------------- */

  const srow = (icon, title, sub, right, opts) => {
    opts = opts || {};
    return '<div class="srow">' +
      '<span class="sico' + (opts.acc ? ' acc' : '') + '">' + ic(icon, 17) + '</span>' +
      '<div class="stext"><div class="stitle">' + title + '</div>' + (sub ? '<div class="ssub">' + sub + '</div>' : '') + '</div>' +
      (right || '') +
      (opts.chev ? '<span class="chev">' + ic('chevR', 15) + '</span>' : '') +
    '</div>';
  };

  const settingsPhone = (theme) => '' +
    '<div class="phone f-' + (theme || 'paper') + '">' +
      F.statusbar() +
      '<div class="pbody">' +
        '<div class="pheader">' +
          '<div class="ph-main">' + F.kicker('EHVIEWER · SETTINGS') + '<div class="display">设置</div></div>' +
          '<div class="ph-actions"><button class="iconbtn plain">' + ic('search', 19) + '</button></div>' +
        '</div>' +
        '<div class="profile">' +
          F.avatar('L', 38) +
          '<div><div class="nm">已登录 · @reader</div><div class="sb">E-Hentai · 收藏与标签已同步</div></div>' +
          '<span class="chev">' + ic('chevR', 16) + '</span>' +
        '</div>' +
        '<div class="sgroup"><span class="kicker"><i></i>通用</span>' +
          srow('moon', '外观', '跟随系统 · 纸 / 墨 / 纯黑', '<span class="sval">跟随系统</span>', { chev: true }) +
          srow('book', '阅读设置', '翻页、缩放与阅读时行为', '', { chev: true }) +
          srow('download', '下载设置', '并发数、存储位置与命名', '', { chev: true }) +
        '</div>' +
        '<div class="sgroup"><span class="kicker"><i></i>站点与网络</span>' +
          srow('glob', '站点选择', 'E-Hentai / ExHentai', '<span class="sval">E-Hentai</span>', { chev: true }) +
          srow('wifi', '网络与主机', '代理、Hosts 与图片源', '', { chev: true }) +
          srow('user', '账号与登录', 'Cookie 与网页登录', '<span class="sval">已登录</span>', { chev: true, acc: true }) +
        '</div>' +
        '<div class="sgroup"><span class="kicker"><i></i>高级</span>' +
          srow('sliders', '高级设置', '导出、清理与实验项', '', { chev: true }) +
          srow('info', '关于 EhViewer', 'Nova R2 · Folio 原型', '<span class="sval">2.0.2.11</span>', { chev: true }) +
        '</div>' +
      '</div>' +
      bnav('more') +
      F.gesture() +
    '</div>';

  const readingSettingsPhone = (theme) => '' +
    '<div class="phone f-' + (theme || 'ink') + '">' +
      F.statusbar() +
      '<div class="pbody">' +
        '<div class="pdetail-head">' +
          '<button class="iconbtn plain">' + ic('back', 20) + '</button>' +
          '<div class="ph-main" style="gap:2px"><span class="kicker" style="margin-left:4px">SETTINGS · READING</span></div>' +
          '<div class="sp"></div>' +
          '<button class="iconbtn plain">' + ic('refresh', 18) + '</button>' +
        '</div>' +
        '<div style="padding:4px 20px 0">' +
          F.kicker('READING') +
          '<div class="display" style="margin-top:4px">阅读设置</div>' +
        '</div>' +
        '<div class="pscroll">' +
          '<div class="sgroup" style="padding:16px 0 0"><span class="kicker"><i></i>翻页与缩放</span>' +
            '<div class="srow"><div class="stext"><div class="stitle">翻页方式</div></div><div class="seg" style="flex:0 0 190px"><span>左右</span><span>上下</span><span class="on">双页</span></div></div>' +
            '<div class="srow"><div class="stext"><div class="stitle">缩放</div></div><div class="seg" style="flex:0 0 190px"><span class="on">适宽</span><span>适高</span><span>原图</span></div></div>' +
            '<div class="srow"><div class="stext"><div class="stitle">阅读方向</div><div class="ssub">日式漫画从右向左</div></div><div class="seg" style="flex:0 0 150px"><span>左→右</span><span class="on">右→左</span></div></div>' +
          '</div>' +
          '<div class="sgroup" style="padding:16px 0 0"><span class="kicker"><i></i>屏幕与亮度</span>' +
            '<div class="srow slider"><div class="stext"><div class="stitle">亮度</div></div><span class="sval">60%</span><div class="sld"><i style="width:60%"></i><b style="left:60%"></b></div></div>' +
            '<div class="srow"><div class="stext"><div class="stitle">保持屏幕常亮</div></div><span class="sw on"></span></div>' +
            '<div class="srow"><div class="stext"><div class="stitle">显示状态栏</div></div><span class="sw on"></span></div>' +
          '</div>' +
          '<div class="sgroup" style="padding:16px 0 0"><span class="kicker"><i></i>交互</span>' +
            '<div class="srow"><div class="stext"><div class="stitle">音量键翻页</div></div><span class="sw"></span></div>' +
            '<div class="srow"><div class="stext"><div class="stitle">预加载下一页</div><div class="ssub">提前缓存相邻页</div></div><span class="sw on"></span></div>' +
          '</div>' +
        '</div>' +
      '</div>' +
      F.gesture() +
    '</div>';

  const settingsTablet = (theme) => {
    const item = (icon, title, sub, active) =>
      '<div class="tset-item' + (active ? ' active' : '') + '">' +
        '<span class="sico' + (active ? ' acc' : '') + '">' + ic(icon, 17) + '</span>' +
        '<div class="stext"><div class="stitle">' + title + '</div><div class="ssub">' + sub + '</div></div>' +
        (active ? '<span class="chev">' + ic('chevR', 15) + '</span>' : '') +
      '</div>';
    return '' +
      '<div class="tablet f-' + (theme || 'paper') + '">' +
        F.statusbar() +
        '<div class="trow">' +
          rail('set') +
          '<section class="tset-list">' +
            '<div class="lp-head" style="padding:6px 6px 0"><div class="ph-main">' + F.kicker('EHVIEWER · SETTINGS') + '<div class="display sm">设置</div></div></div>' +
            '<div class="profile" style="margin:12px 0 10px;padding:10px 12px">' +
              F.avatar('L', 34) +
              '<div><div class="nm">已登录 · @reader</div><div class="sb">E-Hentai · 已同步</div></div>' +
              '<span class="chev">' + ic('chevR', 15) + '</span>' +
            '</div>' +
            item('sun', '通用', '外观 · 语言 · 通知', false) +
            item('book', '阅读设置', '翻页 · 缩放 · 屏幕行为', true) +
            item('download', '下载设置', '并发 · 存储 · 命名', false) +
            item('glob', '站点与网络', '站点 · 代理 · 主机', false) +
            item('sliders', '高级设置', '导出 · 清理 · 实验项', false) +
            item('info', '关于 EhViewer', 'Nova R2 · Folio', false) +
          '</section>' +
          '<section class="tset-content">' +
            '<div class="tset-inner" style="margin-top:6px">' +
              F.kicker('SETTINGS · READING') +
              '<div class="display sm" style="margin-top:4px">阅读设置</div>' +
              '<div class="para" style="margin-top:4px">翻页、缩放与阅读时的屏幕行为，修改后立即生效。</div>' +
              '<div class="sgroup" style="padding:18px 0 0"><span class="kicker"><i></i>翻页与缩放</span>' +
                '<div class="srow"><div class="stext"><div class="stitle">翻页方式</div></div><div class="seg" style="flex:0 0 230px"><span>左右</span><span>上下</span><span class="on">双页</span></div></div>' +
                '<div class="srow"><div class="stext"><div class="stitle">缩放</div></div><div class="seg" style="flex:0 0 230px"><span class="on">适宽</span><span>适高</span><span>原图</span></div></div>' +
                '<div class="srow"><div class="stext"><div class="stitle">阅读方向</div></div><div class="seg" style="flex:0 0 170px"><span>左→右</span><span class="on">右→左</span></div></div>' +
              '</div>' +
              '<div class="sgroup" style="padding:16px 0 0"><span class="kicker"><i></i>屏幕与交互</span>' +
                '<div class="srow slider"><div class="stext"><div class="stitle">亮度</div></div><span class="sval">60%</span><div class="sld"><i style="width:60%"></i><b style="left:60%"></b></div></div>' +
                '<div class="srow"><div class="stext"><div class="stitle">保持屏幕常亮</div></div><span class="sw on"></span></div>' +
                '<div class="srow"><div class="stext"><div class="stitle">显示状态栏</div></div><span class="sw on"></span></div>' +
                '<div class="srow"><div class="stext"><div class="stitle">音量键翻页</div></div><span class="sw"></span></div>' +
                '<div class="srow"><div class="stext"><div class="stitle">预加载下一页</div><div class="ssub">提前缓存相邻页</div></div><span class="sw on"></span></div>' +
              '</div>' +
            '</div>' +
          '</section>' +
        '</div>' +
      '</div>';
  };

  /* ---------------- 07 · left drawer navigation (replaces bottom nav) ---------------- */

  const ditem = (icon, label, active, cnt) => '' +
    '<div class="ditem' + (active ? ' active' : '') + '">' +
      ic(icon, 20) +
      '<span>' + label + '</span>' +
      (cnt ? '<span class="cnt">' + cnt + '</span>' : '') +
    '</div>';

  const drawerPanel = (active) => '' +
    '<div class="dmask"></div>' +
    '<aside class="drawer">' +
      '<div class="dhead">' +
        '<span class="dlogo">E.</span>' +
        '<div>' +
          '<div class="nm">Emaki</div>' +
          '<div class="sb"><i></i><span>E-Hentai · @reader</span></div>' +
        '</div>' +
      '</div>' +
      '<div class="dbody">' +
        '<div class="dgroup"><span class="kicker"><i></i>浏览</span>' +
          ditem('book', '画廊', active === 'gallery') +
          ditem('rss', '订阅', active === 'sub') +
          ditem('trending', '热门', active === 'hot') +
          ditem('trophy', '排行榜', active === 'top') +
        '</div>' +
        '<div class="dgroup"><span class="kicker"><i></i>书库</span>' +
          ditem('heartLine', '收藏', active === 'fav', '36') +
          ditem('clock', '历史', active === 'hist') +
          ditem('bookmark', '书签', active === 'bm') +
          ditem('download', '下载', active === 'dl', '2') +
        '</div>' +
        '<div class="dgroup"><span class="kicker"><i></i>账户</span>' +
          ditem('gear', '设置', active === 'set') +
          ditem('user', '账号', active === 'acc') +
        '</div>' +
      '</div>' +
      '<div class="dfoot"><span class="mono">EMAKI · FOLIO NO.12</span><span class="mono">v2.0.2.11</span></div>' +
    '</aside>';

  const drawerPhone = (theme, opts) => {
    opts = opts || {};
    return '' +
      '<div class="phone f-' + (theme || 'paper') + '">' +
        F.statusbar() +
        '<div class="pbody">' +
          '<div style="padding:8px 20px 0">' +
            F.kicker('EMAKI · FOLIO NO.12') +
            '<div style="display:flex;align-items:center;gap:2px;margin-top:4px">' +
              '<span class="iconbtn plain" style="width:40px;height:40px;margin-left:-10px">' + ic('menu', 20) + '</span>' +
              '<div class="display">画廊</div>' +
              '<span style="flex:1"></span>' +
              '<button class="iconbtn plain">' + ic('refresh', 19) + '</button>' +
              '<button class="iconbtn plain">' + ic('more', 20) + '</button>' +
            '</div>' +
          '</div>' +
          '<div class="psearch" style="display:flex;gap:8px;padding:12px 20px 0">' +
            '<div class="field">' + ic('search', 17) + '<span>搜索标题、标签、作者</span></div>' +
            '<button class="field-btn">' + ic('filter', 18) + '<span class="fdot">2</span></button>' +
          '</div>' +
          '<div class="utabs" style="margin-top:12px">' +
            '<span class="utab active">首页</span><span class="utab">订阅</span><span class="utab">热门</span><span class="utab">排行榜</span>' +
          '</div>' +
          '<div class="sechead"><h2 class="serif">最新更新</h2><span class="mono">共 1,284 条</span></div>' +
          '<div class="ggrid">' +
            gcard(ITEMS.moon) + gcard(ITEMS.rain) + gcard(ITEMS.letter) + gcard(ITEMS.stars) +
            gcard(ITEMS.sea) + gcard(ITEMS.forest) +
          '</div>' +
        '</div>' +
        '<button class="fab" style="bottom:26px">' + ic('plus', 22) + '</button>' +
        (opts.open ? drawerPanel(opts.active || 'gallery') : '') +
        F.gesture() +
      '</div>';
  };

  const drawerWideShort = (theme, opts) => {
    opts = opts || {};
    return '' +
      '<div class="landphone f-' + (theme || 'paper') + '">' +
        F.statusbar() +
        '<div class="trow">' +
          '<section class="listpane">' +
            '<div class="lp-head" style="align-items:flex-end">' +
              '<div class="ph-main">' + F.kicker('EMAKI · FOLIO NO.12') +
                '<div style="display:flex;align-items:center;gap:2px;margin-top:2px">' +
                  '<button class="iconbtn plain" style="margin-left:-8px">' + ic('menu', 19) + '</button>' +
                  '<div class="display sm" style="font-size:24px;line-height:30px">画廊</div>' +
                '</div>' +
              '</div>' +
              '<div class="ph-actions"><button class="iconbtn plain">' + ic('refresh', 18) + '</button><button class="iconbtn plain">' + ic('more', 20) + '</button></div>' +
            '</div>' +
            '<div class="lp-search">' +
              '<div class="field">' + ic('search', 17) + '<span>搜索标题、标签、作者</span></div>' +
              '<button class="field-btn">' + ic('filter', 18) + '<span class="fdot">2</span></button>' +
            '</div>' +
            '<div class="lp-tabs"><div class="utabs" style="padding:0;margin-top:6px">' +
              '<span class="utab active">首页</span><span class="utab">订阅</span><span class="utab">热门</span><span class="utab">排行榜</span>' +
            '</div></div>' +
            '<div class="lp-scroll">' +
              lcard(ITEMS.moon, true) + lcard(ITEMS.rain) + lcard(ITEMS.letter) +
            '</div>' +
          '</section>' +
          '<section class="detailpane">' +
            '<div class="dp-scroll" style="padding:0 24px"><div class="dp-inner">' + detailBlocks(ITEMS.moon) + '</div></div>' +
          '</section>' +
        '</div>' +
        (opts.open ? drawerPanel(opts.active || 'gallery') : '') +
      '</div>';
  };

  global.Screens = {
    galleryPhone, detailPhone, galleryTablet, detailTablet,
    readerPhone, readerSheetPhone, readerTablet,
    dlPhone, downloadsTablet,
    favoritesPhone, historyPhone, libraryTablet,
    settingsPhone, readingSettingsPhone, settingsTablet,
    drawerPhone, drawerWideShort
  };
})(window);
