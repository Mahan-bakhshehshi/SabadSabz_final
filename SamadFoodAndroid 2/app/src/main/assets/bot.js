(function () {
if (window.SB) return;

const nstr = s => (s || '').replace(/\s+/g, ' ').trim();
const toAscii = s => (s || '').replace(/[۰-۹]/g, d => '۰۱۲۳۴۵۶۷۸۹'.indexOf(d)).replace(/[٠-٩]/g, d => '٠١٢٣٤٥٦٧٨٩'.indexOf(d));
const rectOf = e => e.getBoundingClientRect();
const vis = e => { const r = rectOf(e); return r.width > 0 && r.height > 0; };
const MEALS = ['صبحانه', 'ناهار', 'شام'];
const DATE_RE = /(\d{4})\s*\/\s*(\d{1,2})\s*\/\s*(\d{1,2})/;
const DATE_ANY = /[0-9۰-۹٠-٩]{4}\s*\/\s*[0-9۰-۹٠-٩]{1,2}\s*\/\s*[0-9۰-۹٠-٩]{1,2}/;

function findHeader() {
  for (const tr of document.querySelectorAll('tr')) {
    const cells = [...tr.children].filter(c => c.tagName === 'TD' || c.tagName === 'TH');
    if (cells.length < 3) continue;
    const hdr = {};
    for (const m of MEALS) {
      const c = cells.find(c => { const t = nstr(c.textContent); return t.startsWith(m) && t.length <= m.length + 8; });
      if (c) hdr[m] = c;
    }
    if (Object.keys(hdr).length === 3) return {tr, hdr};
  }
  return null;
}

function dayRows(h) {
  const table = h.tr.closest('table');
  const out = [];
  for (const row of table.rows) {
    if (row.rowIndex <= h.tr.rowIndex) continue;
    for (const c of row.cells) {
      const raw = nstr(c.textContent);
      const m = toAscii(raw).match(DATE_RE);
      if (m && raw.length < 40) {
        const key = m[1] + '/' + m[2].padStart(2, '0') + '/' + m[3].padStart(2, '0');
        out.push({row, key, weekday: nstr(raw.replace(DATE_ANY, ''))});
        break;
      }
    }
  }
  return out;
}

function mealCell(row, headerCell) {
  const hr = rectOf(headerCell), hx = hr.left + hr.width / 2;
  let best = null, bd = 1e9;
  for (const c of row.cells) {
    const r = rectOf(c);
    if (r.width === 0) continue;
    const d = (hx >= r.left && hx <= r.right) ? 0 : Math.min(Math.abs(hx - r.left), Math.abs(hx - r.right));
    if (d < bd) { bd = d; best = c; }
  }
  return best;
}

function boxesByAnchor(cell, sel) {
  const anchors = [...cell.querySelectorAll(sel)];
  const boxes = [];
  for (const a of anchors) {
    let box = a;
    while (box.parentElement && box.parentElement !== cell &&
           anchors.filter(o => box.parentElement.contains(o)).length === 1) box = box.parentElement;
    if (!boxes.includes(box)) boxes.push(box);
  }
  return boxes;
}

// هر غذا یک کادر دارد (چک‌باکس + متن + تعداد). غذاها را «از روی موقعیت روی صفحه» پیدا می‌کنیم:
// هر چک‌باکس/انتخاب‌گری که وسطش داخل ستونِ آن وعده و داخل ردیفِ آن روز باشد، متعلق به همان خانه است
// (مستقل از اینکه جدول تو‌در‌تو باشد یا نه، و مستقل از اسکرول).
function colBoxes(row, hc) {
  const hr = rectOf(hc), x0 = hr.left - 3, x1 = hr.right + 3;
  const rr = rectOf(row);
  const inCol = e => {
    let r = rectOf(e);
    if (r.width === 0 && e.parentElement) r = rectOf(e.parentElement);
    const cx = r.left + r.width / 2;
    return r.width > 0 && cx >= x0 && cx <= x1;
  };
  const climb = (anchors) => {
    const boxes = [];
    for (const a of anchors) {
      let box = a;
      while (box.parentElement && box.parentElement !== row &&
             anchors.filter(o => box.parentElement.contains(o)).length === 1) box = box.parentElement;
      if (box === a && a.parentElement && a.parentElement !== row) box = a.parentElement;
      if (!boxes.includes(box)) boxes.push(box);
    }
    return boxes;
  };
  let best = [];
  for (const sel of ['input[type=checkbox]', 'select']) {
    const b = climb([...row.querySelectorAll(sel)].filter(inCol));
    if (b.length > best.length) best = b;
  }
  if (best.length) return best;
  // پشتیبان: اگر چک‌باکسی دیده نشد، بچه‌های دارای متنِ همان خانه
  let cell = mealCell(row, hc);
  if (!cell) return [];
  while (cell.children.length === 1 && nstr(cell.children[0].textContent)) cell = cell.children[0];
  const kids = [...cell.children].filter(c => nstr(c.textContent));
  if (kids.length) return kids;
  return nstr(cell.textContent) ? [cell] : [];
}

// جایگزین مبتنی بر مختصات: هر چک‌باکس/انتخابی که وسطش داخل «ردیف روز × ستون وعده» بیفتد (حتی اگر جدول تودرتو باشد)
function geoBoxes(row, hdrCell) {
  const rr = rectOf(row), hr = rectOf(hdrCell);
  const inside = e => { const r = rectOf(e), cx = r.left + r.width / 2, cy = r.top + r.height / 2;
    return r.width > 0 && cx >= hr.left - 2 && cx <= hr.right + 2 && cy >= rr.top - 2 && cy <= rr.bottom + 2; };
  let best = [];
  for (const sel of ['input[type=checkbox]', 'select']) {
    const anchors = [...document.querySelectorAll(sel)].filter(inside);
    const boxes = [];
    for (const a of anchors) {
      let box = a;
      while (box.parentElement) {
        const p = box.parentElement, pr = rectOf(p);
        if (pr.width > hr.width + 12 || pr.height > rr.height + 4) break;
        if (anchors.filter(o => p.contains(o)).length !== 1) break;
        box = p;
      }
      if (!boxes.includes(box)) boxes.push(box);
    }
    if (boxes.length > best.length) best = boxes;
  }
  return best;
}

function foodsFor(row, hdrCell) {
  const cell = mealCell(row, hdrCell);
  let boxes = colBoxes(row, hdrCell);
  if (!boxes.length) boxes = geoBoxes(row, hdrCell);
  return {cell: cell || row, boxes};
}

function boxName(box) {
  const c = box.cloneNode(true);
  c.querySelectorAll('select, option, script, style, svg, img, input, button, textarea').forEach(e => e.remove());
  c.querySelectorAll('i').forEach(e => { if (!nstr(e.textContent)) e.remove(); });
  return nstr(c.textContent).replace(/^[|\s]+|[|\s]+$/g, '');
}

// نام‌های یکتا (اگر دو غذا متن یکسان داشتند، شماره می‌خورند؛ نام خالی هم «غذا n» می‌شود)
function uniqueNames(boxes) {
  const seen = {};
  return boxes.map((box, i) => {
    let n = boxName(box) || ('غذا ' + (i + 1));
    seen[n] = (seen[n] || 0) + 1;
    return seen[n] > 1 ? n + ' (' + seen[n] + ')' : n;
  });
}

function iconsIn(box, cell) {
  cell = cell.closest('tr') || cell;
  const all = [...cell.querySelectorAll('img, svg, i, input[type=image]')].filter(e => !e.closest('select') && vis(e));
  const br = rectOf(box);
  return all.filter(e => {
    if (box.contains(e)) return true;
    const r = rectOf(e), cx = r.left + r.width / 2, cy = r.top + r.height / 2;
    return cx >= br.left - 4 && cx <= br.right + 4 && cy >= br.top - 4 && cy <= br.bottom + 4;
  });
}

const SIG = /cart|basket|shop|buy|purchase|trolley|سبد|خرید/i;
function sigOf(e) {
  const a = e.closest('a,button') || e;
  const parts = [];
  for (const x of [e, a]) for (const k of ['src', 'class', 'id', 'title', 'alt', 'name', 'onclick', 'href', 'value']) parts.push((x.getAttribute && x.getAttribute(k)) || '');
  return SIG.test(parts.join(' '));
}

function classify(r, g, b) {
  const mx = Math.max(r, g, b), mn = Math.min(r, g, b), d = mx - mn;
  if (mx < 60 || d / (mx || 1) < 0.22) return null;
  let h;
  if (mx === r) h = 60 * (((g - b) / d) % 6); else if (mx === g) h = 60 * ((b - r) / d + 2); else h = 60 * ((r - g) / d + 4);
  if (h < 0) h += 360;
  if (h >= 180 && h <= 265) return 'blue';
  if (h >= 70 && h < 170) return 'green';
  return 'other';
}

function iconColor(el) {
  const cnt = {blue: 0, green: 0, other: 0};
  const add = c => { if (c) cnt[c]++; };
  const parseRgb = s => { const m = (s || '').match(/rgba?\((\d+),\s*(\d+),\s*(\d+)(?:,\s*([\d.]+))?/); return m && (m[4] === undefined || +m[4] > 0.5) ? [+m[1], +m[2], +m[3]] : null; };
  if (el.tagName === 'IMG' || (el.tagName === 'INPUT' && el.type === 'image')) {
    try {
      const w = 24, h = 24, cv = document.createElement('canvas');
      cv.width = w; cv.height = h;
      const cx = cv.getContext('2d');
      cx.drawImage(el, 0, 0, w, h);
      const d = cx.getImageData(0, 0, w, h).data;
      for (let i = 0; i < d.length; i += 4) if (d[i + 3] > 128) add(classify(d[i], d[i + 1], d[i + 2]));
    } catch (e) { return 'unknown'; }
  } else {
    for (const n of [el, ...el.querySelectorAll('*')]) {
      const cs = getComputedStyle(n);
      for (const p of [cs.color, cs.fill, cs.stroke, cs.backgroundColor]) { const c = parseRgb(p); if (c) add(classify(c[0], c[1], c[2])); }
    }
  }
  if (cnt.blue + cnt.green === 0) return 'unknown';
  return cnt.blue >= cnt.green ? 'blue' : 'green';
}

// نسخه قدیمی: سبد سبز = خرید. سبد سبز (روی غذای رزروشده) = فروش؛ هرگز کلیک نمی‌شود.
function pickAction(icons) {
  let pool = icons.filter(sigOf);
  if (!pool.length) pool = icons.filter(e => iconColor(e) === 'green');
  for (const ic of pool) { if (iconColor(ic) !== 'blue') return ic; }
  return null;
}

const SB = {};
const MONTHS = ["فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور", "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"];
const fa = n => String(n).replace(/[0-9]/g, d => '۰۱۲۳۴۵۶۷۸۹'[d]);
const isVis = e => { const r = e.getBoundingClientRect(); return r.width > 0 && r.height > 0; };

function fire(el) {
  try { el.scrollIntoView({block: 'center'}); } catch (e) {}
  for (const t of ['pointerdown', 'mousedown', 'pointerup', 'mouseup', 'click']) {
    try { el.dispatchEvent(new MouseEvent(t, {bubbles: true, cancelable: true, view: window})); } catch (e) {}
  }
}

function findByText(re) {
  let best = null, bs = 1e18;
  for (const e of document.querySelectorAll('a,button,input[type=submit],input[type=button],li,span,div,td,p,label,h1,h2,h3,h4,h5')) {
    const tc = e.textContent;
    if (e.tagName !== 'INPUT' && (!tc || tc.length > 400)) continue;     // پیش‌فیلتر ارزان: عنصرهای پرمتن را نخوان (innerText گران است)
    if (!isVis(e)) continue;
    const t = nstr(e.value || e.innerText || e.textContent);
    if (!t || t.length > 80 || !re.test(t)) continue;
    const r = e.getBoundingClientRect(), a = r.width * r.height;
    if (a < bs) { bs = a; best = e; }
  }
  return best;
}

function setVal(el, v) {
  const proto = el.tagName === 'SELECT' ? HTMLSelectElement.prototype : HTMLInputElement.prototype;
  const d = Object.getOwnPropertyDescriptor(proto, 'value');
  el.focus();
  if (d && d.set) d.set.call(el, v); else el.value = v;
  el.dispatchEvent(new Event('input', {bubbles: true}));
  el.dispatchEvent(new Event('change', {bubbles: true}));
}

// ───────────── عمومی ─────────────
SB.ready = () => document.readyState === 'complete';
// آدرس مستقیم «ورود به نسخه قدیمی» (حتی اگر منو بسته باشد)؛ اگر لینک ساده نبود رشته‌ی خالی
SB.oldHref = () => {
  const e = findByText(/ورود به نسخه قدیمی/);
  if (!e) return '';
  const a = e.closest('a[href]');
  const h = a ? (a.href || '') : '';
  return /^https?:\/\//i.test(h) && !/#$/.test(h) && !/^javascript/i.test(h) ? h : '';
};
SB.isOld = () => location.hostname.indexOf('samad.app') < 0;
SB.hasText = s => (document.body && (document.body.innerText || '').indexOf(s) >= 0 && !!findByText(new RegExp(s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'))));
SB.clickText = (src, flags) => { const e = findByText(new RegExp(src, flags || '')); if (!e) return false; fire(e.closest('a,button,[role=button]') || e); return true; };
SB.bodyHas = words => { const b = (document.body && document.body.innerText || '').slice(0, 6000); return words.some(w => b.indexOf(w) >= 0); };
SB.scrollTo = y => { window.scrollTo(0, y); return {total: document.documentElement.scrollHeight, h: innerHeight}; };

// ───────────── ورود (سامانه جدید) ─────────────
SB.hasLoginFields = () => [...document.querySelectorAll('input[type=text],input:not([type]),input[type=tel],input[type=number]')].some(isVis);
SB.hasPassField = () => [...document.querySelectorAll('input[type=password]')].some(isVis);

SB.setUser = id => {
  const sels = ['input[name="username"]', 'input[name="studentId"]', 'input[placeholder*="دانشجویی"]', 'input[placeholder*="کاربری"]',
                'input[type="text"]', 'input:not([type])', 'input[type=tel]', 'input[type=number]'];
  for (const s of sels) {
    for (const el of [...document.querySelectorAll(s)].slice(0, 6)) {
      if (!isVis(el) || el.type === 'password') continue;
      const cur = (el.value || '').trim();
      if (cur === id) return true;
      if (cur === '') { setVal(el, id); return true; }
    }
  }
  return false;
};
SB.setPass = pw => {
  const sels = ['input[name="password"]', 'input[placeholder*="رمز"]', 'input[type="password"]'];
  for (const s of sels) {
    const el = [...document.querySelectorAll(s)].find(isVis);
    if (el) { setVal(el, pw); return true; }
  }
  return false;
};

// انتخاب «دانشگاه گیلان»: done | opened | scrolling
let uniOpened = false;
SB.pickUniversity = () => {
  const NAME = 'دانشگاه گیلان';
  for (const s of document.querySelectorAll('select')) {
    if (!isVis(s)) continue;
    const j = [...s.options].findIndex(o => (o.textContent || '').indexOf(NAME) >= 0);
    if (j >= 0) { s.selectedIndex = j; s.dispatchEvent(new Event('input', {bubbles: true})); s.dispatchEvent(new Event('change', {bubbles: true})); return 'done'; }
  }
  const items = [...document.querySelectorAll('li,div,span,a,button,option,p,td,label')].filter(e => {
    if ((e.textContent || '').indexOf(NAME) < 0) return false;          // پیش‌فیلتر ارزان
    if (!isVis(e)) return false;
    const t = nstr(e.innerText || e.textContent);
    return t.indexOf(NAME) >= 0 && t.length < 60 && ![...e.children].some(c => nstr(c.innerText || c.textContent).indexOf(NAME) >= 0);
  });
  if (items.length) { fire(items[0]); return 'done'; }
  if (!uniOpened) {
    uniOpened = true;
    for (const s of ['[role="combobox"]', 'input[placeholder*="دانشگاه"]', '[class*="select"]', '[class*="dropdown"]']) {
      const el = [...document.querySelectorAll(s)].find(isVis);
      if (el) { fire(el); return 'opened'; }
    }
  }
  for (const e of document.querySelectorAll('*')) {
    if (e.scrollHeight > e.clientHeight + 50 && /(auto|scroll)/.test(getComputedStyle(e).overflowY)) e.scrollTop += 300;
  }
  window.scrollBy(0, 300);
  return 'scrolling';
};

SB.clickLogin = () => {
  const cands = [...document.querySelectorAll('button,input[type=submit],input[type=button],a,[role=button]')]
    .filter(e => isVis(e) && !e.disabled && /ورود/.test(nstr(e.value || e.innerText)) && !/رابط|نسخه/.test(nstr(e.value || e.innerText)));
  const pick = cands.find(e => e.type === 'submit') || cands[cands.length - 1];
  if (pick) { fire(pick); return true; }
  const pw = [...document.querySelectorAll('input[type=password]')].find(isVis);
  if (pw) {
    pw.focus();
    for (const t of ['keydown', 'keypress', 'keyup']) pw.dispatchEvent(new KeyboardEvent(t, {key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true}));
    if (pw.form) { try { pw.form.requestSubmit(); } catch (e) {} }
    return true;
  }
  return false;
};
SB.loginError = () => SB.bodyHas(['اشتباه', 'نادرست', 'نامعتبر', 'رمز عبور صحیح', 'ناموفق', 'معتبر نیست', 'صحیح نیست']);

// ───────────── منوی جدید ← نسخه قدیمی ─────────────
SB.clickProfile = () => {
  const W = innerWidth, out = [];
  const norm = e => nstr(e.innerText);
  for (const e of document.querySelectorAll('body *')) {
    const r = e.getBoundingClientRect();
    if (r.width < 20 || r.height < 12 || r.top > 110 || r.bottom < 0 || r.left > W * 0.6) continue;
    const t = norm(e);
    if (t.length < 5 || t.length > 40 || !/[؀-ۿ]/.test(t)) continue;
    if (/کیف\s*پول|اعتبار|موجودی|ریال|تومان|[0-9۰-۹]|ورود|خروج|منو|پیام|خوش\s*آمد|سماد|تغذیه|خوابگاه|شناسا|دانشگاه/.test(t)) continue;
    if ([...e.children].some(c => norm(c) === t)) continue;
    out.push({e, left: r.left, words: t.split(' ').length});
  }
  // اولویت با «نام + نام‌خانوادگی» (حداقل دو کلمه)؛ بعد چپ‌ترین
  out.sort((a, b) => ((b.words >= 2) - (a.words >= 2)) || (a.left - b.left));
  if (!out.length) return false;
  SB.lastName = norm(out[0].e);
  fire(out[0].e);
  return true;
};

// ───────────── نسخه قدیمی ─────────────
// تایل «رزرو غذا» در سایت قدیمی یک پنجره‌ی ajax باز می‌کند: onclick="openGeneralAjaxDialog('.../selectSelf.rose', …)"
SB.clickSelectSelf = () => {
  const e = document.querySelector('[onclick*="selectSelf"]');
  if (!e) return false;
  fire(e);
  return true;
};
SB.clickReserveTile = () => {
  const norm = e => nstr(e.innerText);
  let best = null;
  for (const e of document.querySelectorAll('body *')) {
    if (norm(e) !== 'رزرو غذا') continue;
    if ([...e.children].some(c => norm(c) === 'رزرو غذا')) continue;
    const r = e.getBoundingClientRect();
    if (r.width < 5 || r.height < 5) continue;
    const tile = e.closest('a,button,li,td,div[onclick],div') || e;
    const tr = tile.getBoundingClientRect();
    const score = (r.top > 250 ? 1000 : 0) + Math.min(tr.width * tr.height, 40000) / 100;
    if (!best || score > best.score) best = {score, el: e};
  }
  if (!best) return false;
  fire(best.el);
  return true;
};

let selIdx = 0, selOpts = [];
SB.selves = () => {
  let best = null;
  [...document.querySelectorAll('select')].forEach((s, idx) => {
    const opts = [...s.options].map((o, j) => ({j, value: o.value, text: nstr(o.textContent)}))
      .filter(o => o.text && o.value !== '' && !/^[-\s]*(انتخاب|لطفا)/.test(o.text) && !/^[-_\s]+$/.test(o.text));
    if (!opts.length) return;
    const score = opts.some(o => /سلف/.test(o.text)) ? 2 : 1;
    if (!best || score > best.score) best = {index: idx, score, options: opts};
  });
  if (!best) return [];
  selIdx = best.index; selOpts = best.options;
  return best.options.map(o => o.text);
};
SB.selectSelf = i => {
  const s = document.querySelectorAll('select')[selIdx];
  if (!s || !selOpts[i]) return false;
  s.selectedIndex = selOpts[i].j;
  s.dispatchEvent(new Event('input', {bubbles: true}));
  s.dispatchEvent(new Event('change', {bubbles: true}));
  return true;
};
SB.clickConfirmContinue = () => SB.clickText('ت[اأئ]{1,2}[یي]{1,2}د\\s*و\\s*ادامه');

SB.today = () => {
  const p = new Intl.DateTimeFormat('en-u-ca-persian-nu-latn', {year: 'numeric', month: 'numeric', day: 'numeric'}).formatToParts(new Date());
  const g = t => parseInt(p.find(x => x.type === t).value, 10);
  return [g('year'), g('month'), g('day')];
};

SB.dayList = () => {
  const h = findHeader();
  if (!h) return [];
  const t = SB.today(), seen = new Set(), out = [];
  for (const d of dayRows(h)) {
    if (seen.has(d.key)) continue;
    seen.add(d.key);
    const [y, m, dd] = d.key.split('/').map(Number);
    if (m < 1 || m > 12) continue;
    if (y < t[0] || (y === t[0] && (m < t[1] || (m === t[1] && dd < t[2])))) continue;
    let label = fa(dd) + ' ' + MONTHS[m - 1] + ' ' + fa(y);
    if (d.weekday) label = d.weekday + '، ' + label;
    out.push({key: d.key, label, today: y === t[0] && m === t[1] && dd === t[2]});
  }
  return out;
};
SB.hasTable = () => !!findHeader() && dayRows(findHeader()).length > 0;

SB.snapshot = () => {
  const h = findHeader();
  if (!h) return null;
  const out = {};
  for (const d of dayRows(h)) {
    const o = {};
    for (const m of MEALS) o[m] = uniqueNames(foodsFor(d.row, h.hdr[m]).boxes);
    out[d.key] = o;
  }
  return out;
};

// وضع رزرو هر غذا: ۱ = تیک‌خورده (آبی یا خاکستری)، ۰ = تیک‌نخورده؛ هم‌ترتیب با SB.snapshot
SB.reserved = () => {
  const h = findHeader();
  if (!h) return null;
  const out = {};
  for (const d of dayRows(h)) {
    const o = {};
    for (const m of MEALS) {
      o[m] = foodsFor(d.row, h.hdr[m]).boxes.map(b => { const cb = b.querySelector('input[type=checkbox]'); return cb && cb.checked ? 1 : 0; });
    }
    out[d.key] = o;
  }
  return out;
};
SB.firstDay = () => { const h = findHeader(); if (!h) return ''; const r = dayRows(h); return r.length ? r[0].key : ''; };
SB.hasDay = key => { const h = findHeader(); return !!h && dayRows(h).some(d => d.key === key); };

SB.scan = (dayKey, meal, foodName, mark, foodIdx, expected) => {
  document.querySelectorAll('[data-sfb-act]').forEach(e => e.removeAttribute('data-sfb-act'));
  const h = findHeader();
  if (!h) return {headerFound: false, cards: []};
  const d = dayRows(h).find(x => x.key === dayKey);
  if (!d) return {headerFound: true, dayFound: false, cards: []};
  const boxes = foodsFor(d.row, h.hdr[meal]).boxes, cell = d.row;
  const names = uniqueNames(boxes);
  const cards = boxes.map((box, i) => {
    const cb = box.querySelector('input[type=checkbox]');
    let state = 'none', act = null;
    if (cb && cb.checked) state = 'reserved';
    else { act = pickAction(iconsIn(box, cell)); if (act) state = 'basket'; }
    return {name: names[i], state, act};
  });
  let tgt = cards.findIndex(c => c.name === foodName);
  if (tgt < 0 && expected && cards.length === expected && foodIdx >= 0 && foodIdx < cards.length) tgt = foodIdx;
  cards.forEach((c, i) => { c.target = i === tgt; });
  if (mark && tgt >= 0 && cards[tgt].act) { cards[tgt].act.setAttribute('data-sfb-act', '1'); window.__sfbCb = boxes[tgt].querySelector('input[type=checkbox]'); }
  return {headerFound: true, dayFound: true, cellFound: true, cards: cards.map(c => ({name: c.name, state: c.state, target: c.target}))};
};

SB.cbChecked = () => !!(window.__sfbCb && window.__sfbCb.checked);
SB.clickAct = () => { const e = document.querySelector('[data-sfb-act="1"]'); if (!e) return false; window.__sfb = 1; fire(e); return true; };

SB.confirmModal = () => {
  const btns = [...document.querySelectorAll('button,input[type=button],input[type=submit],a.btn,a[role=button]')].filter(isVis);
  let b = btns.find(e => /^\s*بله\s*$/.test(nstr(e.value || e.innerText)));
  if (!b) {
    const scopes = document.querySelectorAll('[role="dialog"],.modal,.swal2-container,.ui-dialog,.bootbox');
    for (const sc of scopes) {
      if (!isVis(sc)) continue;
      b = [...sc.querySelectorAll('button,input[type=button],input[type=submit]')].filter(isVis)
        .find(e => /^\s*(ت[اأئ]{1,2}[یي]{1,2}د|OK|باشه|ثبت)\s*$/i.test(nstr(e.value || e.innerText)));
      if (b) break;
    }
  }
  if (!b) return false;
  fire(b);
  return true;
};

const NOFREE = /(آزاد|ازاد).{0,25}کافی.{0,60}یافت\s*نشد|یافت\s*نشد.{0,40}اصلاح/;
const normFa = t => (t || '').replace(/ي/g, 'ی').replace(/ك/g, 'ک').replace(/[‌‎‏]/g, ' ').replace(/\s+/g, ' ');
SB.noFreeText = t => NOFREE.test(normFa(t));
SB.noFoodMsg = () => NOFREE.test(normFa(document.body ? document.body.innerText : ''));

// دکمه‌ی سبز «تایید» بالای جدول: همه‌ی عنصرهای شبیه دکمه بررسی می‌شوند و بهترین (سبز، بیرون از جدول) زده می‌شود
SB.pressSubmit = () => {
  const re = /^ت[اأئ]{1,2}[یي]{1,2}د$/;
  const green = e => { const c = rgbOf(getComputedStyle(e).backgroundColor); return !!c && c[1] > c[0] + 25 && c[1] > c[2] + 25; };
  const cands = [];
  for (const e of document.querySelectorAll('input[type=submit],input[type=button],button,a,[role=button],[onclick],span,div')) {
    if (e.children.length > 3) continue;
    const t = nstr(normFa(e.value || e.innerText || e.getAttribute('title') || ''));
    if (!re.test(t) || !isVis(e)) continue;
    let score = 0;
    if (green(e)) score += 4;
    if (!e.closest('table')) score += 2;
    if (!e.closest('[role=dialog],.modal')) score += 1;
    if (/^(input|button|a)$/i.test(e.tagName)) score += 1;
    cands.push({e, score});
  }
  if (!cands.length) return false;
  cands.sort((a, b) => b.score - a.score);
  fire(cands[0].e);
  return true;
};

// راه جایگزینِ «تایید»: فرمِ همان کادرِ تیک‌خورده را مستقیم ارسال می‌کند
SB.submitFallback = () => {
  const cb = window.__sfbCb;
  const form = cb && cb.form || document.querySelector('form');
  if (!form) return false;
  const b = [...form.querySelectorAll('input[type=submit],button[type=submit],button:not([type])')].find(isVis);
  if (b) { fire(b); return true; }
  try { form.requestSubmit(); return true; } catch (e) { return false; }
};
// هفته‌ی نمایش‌داده‌شده نسبت به امروز: -۱ گذشته (کمرنگ)، ۰ هفته‌ی جاری (شامل امروز)، ۱ هفته‌ی بعد؛ null = جدولی نیست
SB.weekRel = () => {
  const h = findHeader();
  if (!h) return null;
  const rows = dayRows(h);
  if (!rows.length) return null;
  const t = SB.today();
  const cmp = k => { const [y, m, d] = k.split('/').map(Number); return y !== t[0] ? y - t[0] : m !== t[1] ? m - t[1] : d - t[2]; };
  const cs = rows.map(r => cmp(r.key));
  if (cs.some(c => c === 0)) return 0;
  if (cs.every(c => c < 0)) return -1;
  if (cs.every(c => c > 0)) return 1;
  return 0;   // هفته‌ی شامل امروز (تاریخ امروز ممکن است ردیف نداشته باشد)
};
SB.pageReady = () => document.readyState !== 'loading';
SB.noProgram = () => /هیچ\s*برنامه/.test(normFa(document.body ? document.body.innerText : ''));
SB.clickCurrentWeek = () => {
  const lab = [...document.querySelectorAll('a,button,input,span,div')].reverse()
    .find(e => nstr((e.innerText || '') + (e.value || '')) === 'هفته جاری' && isVis(e));
  if (!lab) return false;
  fire(lab.closest('a,button') || lab);
  return true;
};

SB.nextWeek = () => {
  let target = null;
  for (const e of document.querySelectorAll('[title],[alt]')) {
    const t = (e.getAttribute('title') || '') + (e.getAttribute('alt') || '');
    if (/هفته\s*(بعد|آینده)/.test(t) && isVis(e)) { target = e; break; }
  }
  if (!target) {
    const lab = [...document.querySelectorAll('a,button,input,span,div')].find(e => nstr((e.innerText || '') + (e.value || '')) === 'هفته جاری' && isVis(e));
    if (!lab) return false;
    const lr = lab.getBoundingClientRect(), ly = lr.top + lr.height / 2;
    let bd = 1e9;
    for (const e of document.querySelectorAll('a, img, button, input[type=image]')) {
      const r = e.getBoundingClientRect();
      if (r.width === 0 || e === lab || lab.contains(e)) continue;
      const cx = r.left + r.width / 2, cy = r.top + r.height / 2;
      if (Math.abs(cy - ly) > 30 || cx >= lr.left) continue;
      if (lr.left - cx < bd) { bd = lr.left - cx; target = e; }
    }
  }
  if (!target) return false;
  fire(target.closest('a,button') || target);
  return true;
};

// فلش سبزِ سمت چپِ «هفته جاری» = هفته‌ی بعد؛ همه‌ی نامزدهای قابل‌کلیک (تصویر/لینک/عنصر با عکس پس‌زمینه) از نزدیک به دور
SB.nextWeekCands = () => {
  const lab = [...document.querySelectorAll('a,button,input,span,div')].filter(e => nstr((e.innerText || '') + (e.value || '')) === 'هفته جاری' && isVis(e)).pop();
  const out = [];
  if (lab) {
    const lr = lab.getBoundingClientRect(), ly = lr.top + lr.height / 2, dpr = window.devicePixelRatio || 1;
    for (const e of document.querySelectorAll('a,img,button,input,span,div,td,i')) {
      if (e === lab || lab.contains(e) || e.contains(lab)) continue;
      const r = e.getBoundingClientRect();
      if (r.width < 10 || r.height < 10 || r.width > 140 || r.height > 100) continue;
      const cx = r.left + r.width / 2, cy = r.top + r.height / 2;
      if (Math.abs(cy - ly) > 40 || cx >= lr.left) continue;
      const cs = getComputedStyle(e);
      const ok = /^(img|a|button|input)$/i.test(e.tagName) || cs.cursor === 'pointer' || (cs.backgroundImage && cs.backgroundImage !== 'none') || e.hasAttribute('onclick') || !!e.querySelector('img');
      if (!ok) continue;
      out.push({e, d: lr.left - cx, x: cx * dpr, y: cy * dpr});
    }
    out.sort((p, q) => p.d - q.d);
  }
  const keep = [];
  for (const o of out) { if (!keep.some(k => k.e.contains(o.e) || o.e.contains(k.e))) keep.push(o); if (keep.length >= 3) break; }
  window.__sbNw = keep.map(o => o.e.closest('a,button') || o.e);
  return JSON.stringify(keep.map(o => ({x: o.x, y: o.y})));
};
SB.nextWeekFire = i => { const e = window.__sbNw && window.__sbNw[i]; if (!e) return false; fire(e); return true; };
SB.credit = () => {
  const t = (document.body && document.body.innerText || '').replace(/\s+/g, ' ');
  const fmt = n => String(n).replace(/\B(?=(\d{3})+(?!\d))/g, ',');
  const num = x => parseInt(toAscii(x).replace(/[^0-9]/g, ''), 10);
  if (location.hostname.indexOf('samad.app') >= 0) {
    // سامانه‌ی جدید: «اعتبار شما ۸,۲۰۰ تومان» (واحد حتماً باید کنار عدد باشد)
    const m = t.match(/اعتبار\s*شما\s*([0-9۰-۹][0-9۰-۹٫,٬.]*)\s*(تومان|ریال)/);
    if (!m || isNaN(num(m[1]))) return '';
    let v = num(m[1]); if (m[2] === 'ریال') v = Math.round(v / 10);
    return v < 10 ? '' : fmt(v) + ' تومان';          // مقدار خیلی کوچک = هنوز بارگذاری نشده
  }
  // سامانه‌ی قدیمی: «موجودی: ۸۲۰۰۰ ریال»
  const m = t.match(/موجودی[^0-9۰-۹]{0,6}([0-9۰-۹][0-9۰-۹٫,٬.]*)\s*(ریال|تومان)?/);
  if (!m || isNaN(num(m[1]))) return '';
  let v = num(m[1]); if (m[2] !== 'تومان') v = Math.round(v / 10);
  return fmt(v) + ' تومان';
};
// نام و کد دانشجویی در سربرگ صفحه (چیدمان موبایل: نام با کد زیرش، بدون نیاز به کلیک)
const NAME_SKIP = /کیف|پیام|تغییر|گزارش|تنظیمات|ورود|خروج|اعتبار|تومان|خوش\s*آمد|سماد|تغذیه|خوابگاه|شناسا/;
SB.headerInfo = () => {
  const okName = l => /[؀-ۿ]/.test(l) && !/[0-9۰-۹]/.test(l) && l.split(' ').length >= 2 && l.length < 40 && !NAME_SKIP.test(l);
  const leaves = [];
  for (const e of document.querySelectorAll('body *')) {
    const r = e.getBoundingClientRect();
    if (r.width < 5 || r.height < 5 || r.top > 260 || r.bottom < 0) continue;
    const t = nstr(e.innerText || e.textContent);
    if (t.length > 70) continue;
    // «نام خانوادگی ۱۴۰۳…» در یک عنصر
    const m = t.match(/^([^0-9۰-۹]{4,40}?)\s*([0-9۰-۹]{7,})$/);
    if (m && okName(nstr(m[1]))) return {name: nstr(m[1]), code: m[2]};
    if (!e.children.length && /^[0-9۰-۹]{7,}$/.test(t)) leaves.push({e, t});
  }
  for (const c of leaves) {
    let box = c.e.parentElement;
    for (let i = 0; i < 3 && box; i++, box = box.parentElement) {
      const lines = (box.innerText || '').split('\n').map(nstr).filter(Boolean);
      const name = lines.find(okName);
      if (name) return {name, code: c.t};
    }
  }
  return null;
};

// آیکون منوی (سه‌خط) بالا-چپ در چیدمان موبایل
SB.clickMenuIcon = () => {
  const W = innerWidth, out = [];
  for (const e of document.querySelectorAll('button,a,[role=button],div,span,svg,i')) {
    const r = e.getBoundingClientRect();
    if (r.width < 16 || r.height < 16 || r.width > 80 || r.height > 80 || r.top > 120 || r.bottom < 0 || r.left > W * 0.4) continue;
    if (nstr(e.innerText)) continue;
    const clickable = e.matches('button,a,[role=button]') || getComputedStyle(e).cursor === 'pointer';
    if (!clickable) continue;
    out.push({e, left: r.left});
  }
  out.sort((a, b) => a.left - b.left);
  if (!out.length) return false;
  fire(out[0].e);
  return true;
};

// «اعتبار شما کم است» در هر جای صفحه
SB.lowCredit = () => /اعتبار[^.]{0,25}(کم|کافی\s*نیست|ناکافی)|موجودی[^.]{0,20}(کم|ناکافی|کافی\s*نیست)/.test(normFa((document.body && document.body.innerText) || ''));
// منوی کاربر (بعد از کلیک روی نام): نام و کد دانشجویی
SB.menuInfo = () => {
  const e = findByText(/ورود به نسخه قدیمی/);
  if (!e) return null;
  let box = e;
  for (let i = 0; i < 8 && box.parentElement; i++) {
    box = box.parentElement;
    if (/خروج/.test(box.innerText || '') && (box.innerText || '').split('\n').length >= 5) break;
  }
  const lines = (box.innerText || '').split('\n').map(x => nstr(x)).filter(Boolean);
  const SKIP = /کیف\s*پول|پیام|تغییر|گزارش|تنظیمات|سوال|ورود|خروج|اعتبار|تومان/;
  let name = '', code = '';
  for (const l of lines) {
    if (!code && /^[0-9۰-۹]{6,}$/.test(l)) code = l;
    else if (!name && /[؀-ۿ]/.test(l) && !/[0-9۰-۹]/.test(l) && !SKIP.test(l) && l.split(' ').length >= 2) name = l;
  }
  return {name, code};
};
SB.studentCode = () => {
  const t = (document.body && document.body.innerText || '').replace(/\s+/g, ' ');
  let m = t.match(/(?:کد|شماره)\s*دانشجویی[^0-9۰-۹]{0,15}([0-9۰-۹]{5,})/);
  if (!m) m = t.match(/([0-9۰-۹]{5,})[^0-9۰-۹]{0,15}(?:کد|شماره)\s*دانشجویی/);
  return m ? m[1] : '';
};

// متن پیام خطا/هشدار سایت (مثلاً «اعتبار شما کم است» در نوار زرد بالای جدول)
const ERR_KW = /اعتبار[^.]{0,25}(کم|کافی\s*نیست|ناکافی)|موجودی[^.]{0,20}(کم|ناکافی|کافی\s*نیست)|ناموفق|مجاز\s*نیست|امکان[^.]{0,15}(نیست|ندارد)|مسدود/;
SB.errorText = () => {
  const rgb = s => { const m = (s || '').match(/rgba?\((\d+),\s*(\d+),\s*(\d+)(?:,\s*([\d.]+))?/); return m && (m[4] === undefined || +m[4] > 0.5) ? [+m[1], +m[2], +m[3]] : null; };
  let best = '';
  for (const e of document.querySelectorAll('div,span,p,td,li,label,strong,b,font,h3,h4')) {
    if (!isVis(e)) continue;
    const t = nstr(e.innerText);
    if (t.length < 4 || t.length > 200) continue;
    const n = normFa(t);
    if (NOFREE.test(n)) continue;
    const bg = rgb(getComputedStyle(e).backgroundColor);
    const yellow = bg && bg[0] > 220 && bg[1] > 200 && bg[2] < 170;
    if (!(yellow || ERR_KW.test(n))) continue;
    if (!best || t.length < best.length) best = t;
  }
  return best;
};

// ───────────── QR غذا (سامانه‌ی جدید: تغذیه ← وضعیت رزروها) ─────────────
const nw = t => normFa(t).replace(/\s+/g, '');
const leafMatch = (pred, minTop) => {
  let best = null;
  for (const e of document.querySelectorAll('body *')) {
    const tc = e.textContent;
    if (!tc || tc.length > 60 || !vis(e)) continue;
    if (!pred(nstr(e.textContent))) continue;
    if ([...e.children].some(c => pred(nstr(c.textContent)))) continue;
    const r = rectOf(e);
    if (minTop !== undefined && r.top < minTop) continue;
    if (!best || r.top < best.r.top) best = {e, r};
  }
  return best;
};
SB.qrHasGrid = () => {
  const pageLab = !!leafMatch(t => /^صفحه\s*[0-9۰-۹]+\s*از\s*[0-9۰-۹]+$/.test(t));
  const onUrl = /\/reserves?/i.test(location.pathname);
  if (!(pageLab || onUrl)) return false;      // صفحه‌ی منوی اصلی هم «صبحانه/ناهار» دارد؛ فقط با نشانه‌ی صفحه‌ی جدول قبول کن
  return !!leafMatch(t => nw(t) === 'صبحانه') && !!leafMatch(t => nw(t) === 'ناهار') && !!SB.qrRange();
};
// کاشی «وضعیت رزروها» در صفحه‌ی اصلی سماد (با رفتن به نزدیک‌ترین عنصر قابل‌کلیک)
SB.qrOpenTile = () => {
  const h = leafMatch(t => nw(t) === 'وضعیترزروها');
  if (!h) return false;
  let el = h.e;
  for (let i = 0; i < 6 && el; i++, el = el.parentElement) {
    if (el.matches('a,button,[role=button],[onclick]') || getComputedStyle(el).cursor === 'pointer') break;
  }
  const t = (el && el.matches && el.matches('a,button,[role=button],[onclick]')) || (el && getComputedStyle(el).cursor === 'pointer') ? el : h.e;
  fire(t);
  return true;
};
SB.qrRange = () => {
  const norm = x => { const p = toAscii(x).split('/').map(v => v.trim()); return p[0] + '/' + p[1].padStart(2, '0') + '/' + p[2].padStart(2, '0'); };
  const ks = [];
  for (const e of document.querySelectorAll('body *')) {
    const tc = e.textContent;
    if (!tc || tc.length > 14 || !vis(e)) continue;
    const t = toAscii(nstr(tc));
    if (/^\d{4}\s*\/\s*\d{1,2}\s*\/\s*\d{1,2}$/.test(t) && ![...e.children].some(c => nstr(c.textContent) === nstr(tc))) ks.push(norm(t));
  }
  let k = [...new Set(ks)].sort();
  if (k.length < 2) {
    const m = toAscii(document.body ? document.body.innerText : '').match(/\d{4}\s*\/\s*\d{1,2}\s*\/\s*\d{1,2}/g);
    if (!m) return null;
    k = m.map(norm).sort();
  }
  return [k[0], k[k.length - 1]];
};
SB.qrPage = side => {
  const lab = leafMatch(t => /^صفحه\s*[0-9۰-۹]+\s*از\s*[0-9۰-۹]+$/.test(t));
  if (!lab) return false;
  const cy = lab.r.top + lab.r.height / 2, cx = lab.r.left + lab.r.width / 2;
  let best = null, bd = 1e9;
  for (const e of document.querySelectorAll('svg,i,button,a,[role=button],span,div')) {
    if (!vis(e) || e === lab.e || lab.e.contains(e)) continue;
    const r = rectOf(e);
    if (r.width > 60 || r.height > 60 || r.width < 8) continue;
    const ex = r.left + r.width / 2, ey = r.top + r.height / 2;
    if (Math.abs(ey - cy) > 28) continue;
    if (side === 'left' ? ex >= cx - 10 : ex <= cx + 10) continue;
    const d = Math.abs(ex - cx);
    if (d < bd) { bd = d; best = e; }
  }
  if (!best) return false;
  fire(best.closest('button,a,[role=button]') || best);
  return true;
};
// فلش‌های صفحه‌ی بعد/قبل در نوار «صفحه x از y»: چند نامزدِ قابل‌کلیک (نزدیک‌ترین اول)؛ عنصرهای خالیِ بین برچسب و فلش حساب نمی‌شوند
SB.qrPageCands = side => {
  const lab = leafMatch(t => /^صفحه\s*[0-9۰-۹]+\s*از\s*[0-9۰-۹]+$/.test(t));
  if (!lab) return '[]';
  const cy = lab.r.top + lab.r.height / 2, cx = lab.r.left + lab.r.width / 2, dpr = window.devicePixelRatio || 1;
  const out = [];
  for (const e of document.querySelectorAll('svg,i,img,button,a,[role=button],[onclick],span,div')) {
    if (!vis(e) || e === lab.e || lab.e.contains(e) || e.contains(lab.e)) continue;
    const r = rectOf(e);
    if (r.width > 70 || r.height > 70 || r.width < 8 || r.height < 8) continue;
    const ex = r.left + r.width / 2, ey = r.top + r.height / 2;
    if (Math.abs(ey - cy) > 34) continue;
    if (side === 'left' ? ex >= cx - 10 : ex <= cx + 10) continue;
    const ok = e.matches('button,a,[role=button],[onclick]') || getComputedStyle(e).cursor === 'pointer' || /^(svg|i|img)$/i.test(e.tagName) || !!e.querySelector('svg,img,i');
    if (!ok) continue;
    out.push({e, d: Math.abs(ex - cx), x: ex * dpr, y: ey * dpr});
  }
  out.sort((a, b) => a.d - b.d);
  const keep = [];
  for (const o of out) { if (!keep.some(k => k.e.contains(o.e) || o.e.contains(k.e))) keep.push(o); if (keep.length >= 3) break; }
  window.__sbPg = keep.map(o => o.e.closest('button,a,[role=button]') || o.e);
  return JSON.stringify(keep.map(o => ({x: o.x, y: o.y})));
};
SB.qrPageFire = i => { const e = window.__sbPg && window.__sbPg[i]; if (!e) return false; fire(e); return true; };
const rgbOf = s => { const m = (s || '').match(/rgba?\((\d+)[, ]+(\d+)[, ]+(\d+)/); return m ? [+m[1], +m[2], +m[3]] : null; };
const iconKind = el => {
  for (const e of [el, ...el.querySelectorAll('*')].slice(0, 12)) {
    const cs = getComputedStyle(e);
    for (const v of [cs.fill, cs.color, cs.backgroundColor, cs.stroke]) {
      const c = rgbOf(v); if (!c) continue;
      const mx = Math.max(...c), mn = Math.min(...c);
      if (mx - mn < 25) continue;
      if (c[0] > 200 && c[1] > 120 && c[1] < 205 && c[2] < 130) return 'orange';
      if (c[1] > c[0] && c[1] >= c[2]) return 'green';
    }
  }
  const nm = [el, ...el.querySelectorAll('*')].slice(0, 12).map(e => (e.getAttribute('class') || '') + ' ' + (e.getAttribute('src') || '') + ' ' + (e.getAttribute('alt') || '')).join(' ').toLowerCase();
  if (/warn|orange|yellow|eaten|used|taken/.test(nm)) return 'orange';
  if (/success|green|check|done|reserved|qr/.test(nm)) return 'green';
  return 'none';
};
// آیکون (تیک/خط) تقاطع «روز هفته» و «وعده» را پیدا می‌کند و می‌زند
const shown = e => { for (let a = e, i = 0; a && a !== document.documentElement && i < 8; a = a.parentElement, i++) { const cs = getComputedStyle(a); if (cs.display === 'none' || cs.visibility === 'hidden' || parseFloat(cs.opacity) < 0.1) return false; } return true; };
const qrOk = e => { const r = rectOf(e); return r.width >= 90 && r.height >= 90 && r.width <= 900 && r.width / r.height > 0.75 && r.width / r.height < 1.33 && shown(e); };
// فقط تصویرهای بزرگِ همین لحظه را «قدیمی» علامت می‌زنیم (تصویر پنهانِ پنجره‌ی QR که بعداً نشان داده می‌شود نباید حذف شود)
const markOldImages = () => document.querySelectorAll('canvas,img,svg').forEach(e => { try { if (qrOk(e)) e.setAttribute('data-sb-old', '1'); else e.removeAttribute('data-sb-old'); } catch (x) {} });     // عنصر پنهانِ دوباره‌استفاده‌شده بعداً باید قابل قبول باشد
const iconLike = e => {
  if (!vis(e)) return false;
  const r = rectOf(e);
  return r.width >= 12 && r.height >= 12 && r.width <= 64 && r.height <= 64;
};
// برچسب ردیف روز: یا نام روز هفته (توکن کامل؛ «شنبه» داخل «پنجشنبه» حساب نمی‌شود)، یا تاریخ، یا «امروز»
const dayPred = (weekday, dayKey, today) => {
  const canon = x => normFa(x).replace(/(سه|چهار|یک|دو|پنج)\s*شنبه/g, '$1شنبه').trim();
  const wd = canon(weekday).replace(/\s+/g, '');
  return t => {
    const toks = canon(t).split(/[^\u0600-\u06FFa-zA-Z0-9]+/).filter(Boolean);
    if (wd) return toks.includes(wd);
    return !!today && toks.includes('امروز');
  };
};
// خانه‌ی «ردیف روز × ستون وعده» از روی ساختار DOM (ایندکس ستون سربرگ = ایندکس خانه در ردیف)؛ به چیدمان/فاصله‌ها وابسته نیست
const structCell = (mh, wl) => {
  let hc = null, hrow = null;
  for (let a = mh.e; a && a.parentElement && a !== document.body; a = a.parentElement) {
    const p = a.parentElement, t = nw(p.textContent || '');
    if (p.children.length >= 3 && MEALS.every(m => t.includes(nw(m)))) { hc = a; hrow = p; break; }
  }
  if (!hrow) return null;
  const idx = [...hrow.children].indexOf(hc), hn = hrow.children.length;
  for (let a = wl.e; a && a.parentElement && a !== document.body; a = a.parentElement) {
    const p = a.parentElement;
    if (p.contains(mh.e)) break;
    if (p.children.length === hn && rectOf(p).height < Math.max(160, rectOf(wl.e).height * 3.5)) return p.children[idx] || null;
  }
  return null;
};
SB.qrRowDump = (weekday, meal, dayKey, today) => {
  const mh = leafMatch(t => nw(t) === nw(meal)); if (!mh) return 'nomeal';
  const wl = leafMatch(dayPred(weekday, dayKey, today), mh.r.bottom - 6); if (!wl) return 'noday';
  const cy = wl.r.top + wl.r.height / 2;
  const ic = [...document.querySelectorAll('svg,img,i,button,[role=button],span,div')].filter(e => iconLike(e) && Math.abs(rectOf(e).top + rectOf(e).height / 2 - cy) < Math.max(30, wl.r.height * 0.7)).slice(0, 8)
    .map(e => e.tagName[0] + Math.round(rectOf(e).left + rectOf(e).width / 2) + ':' + iconKind(e)).join(',');
  return 'hx=' + Math.round(mh.r.left + mh.r.width / 2) + ' struct=' + (structCell(mh, wl) ? 1 : 0) + ' row=' + ic;
};
SB.qrClick = (weekday, meal, dayKey, today) => {
  markOldImages();
  const mh = leafMatch(t => nw(t) === nw(meal));
  if (!mh) return JSON.stringify({found: false, why: 'meal'});
  // ردیف روز باید زیر سربرگ وعده‌ها باشد (نه جای دیگر صفحه)
  const wl = leafMatch(dayPred(weekday, dayKey, today), mh.r.bottom - 6);
  if (!wl) return JSON.stringify({found: false, why: 'day'});
  const hx = mh.r.left + mh.r.width / 2, ry = wl.r.top + wl.r.height / 2;
  const sel = 'svg,img,i,button,[role=button],span,div';
  let best = null, how = '';
  // روش ۰: ساختار DOM (خانه‌ی هم‌ایندکس با سربرگ)
  const sc = structCell(mh, wl);
  if (sc) {
    const ic = [...sc.querySelectorAll('svg,img,i,button,[role=button],span,div')].filter(iconLike);
    best = ic.find(e => iconKind(e) !== 'none') || ic[0] || (iconLike(sc) ? sc : null);
    how = 'cell';
    if (!best) return JSON.stringify({found: true, kind: 'none', how: 'cellempty'});
  }
  // روش ۱: نزدیک‌ترین آیکون به تقاطع (ستون وعده × ردیف روز)
  const tolY = Math.max(30, wl.r.height * 0.7), tolX = Math.max(40, mh.r.width * 0.8);
  let bd = 1e9;
  if (!best) for (const e of document.querySelectorAll(sel)) {
    if (e === wl.e || e === mh.e || !iconLike(e) || wl.e.contains(e) || e.contains(wl.e)) continue;
    const r = rectOf(e), ex = r.left + r.width / 2, ey = r.top + r.height / 2;
    if (Math.abs(ex - hx) > tolX || Math.abs(ey - ry) > tolY) continue;
    const d = Math.hypot(ex - hx, ey - ry) + (/^(svg|img|i)$/i.test(e.tagName) ? 0 : 6);
    if (d < bd) { bd = d; best = e; how = 'geo'; }
  }
  // روش ۲: ردیف روز را به‌عنوان یک «ظرف» بگیر و آیکونِ هم‌ستون با وعده را در آن بجوی
  if (!best) {
    let row = wl.e;
    for (let i = 0; i < 7 && row.parentElement; i++) {
      if (rectOf(row.parentElement).height > Math.max(120, wl.r.height * 2.5)) break;   // وارد ظرفِ چند ردیف نشو
      row = row.parentElement;
      const icons = [...row.querySelectorAll(sel)].filter(e => iconLike(e) && !e.contains(wl.e) && e !== wl.e);
      if (icons.length >= 3) break;
    }
    const rr = rectOf(row);
    let dx0 = 1e9;
    for (const e of row.querySelectorAll(sel)) {
      if (!iconLike(e) || e.contains(wl.e) || e === wl.e) continue;
      const r = rectOf(e), ex = r.left + r.width / 2, ey = r.top + r.height / 2;
      if (ey < rr.top - 4 || ey > rr.bottom + 4) continue;
      const d = Math.abs(ex - hx);
      if (d < dx0) { dx0 = d; best = e; how = 'row'; }
    }
    if (best && dx0 > Math.min(Math.max(45, mh.r.width * 0.6), 56)) best = null;
  }
  if (!best) return JSON.stringify({found: false, why: 'icon'});
  const kind = iconKind(best);
  fire(best.closest('button,[role=button],a') || best);
  return JSON.stringify({found: true, kind, how});
};
const DLG_SEL = '[role=dialog],.modal,[class*=dialog],[class*=modal],[class*=popup],[class*=overlay]';
const qrCands = (allowOld) => {
  let c = [...document.querySelectorAll('canvas,img,svg')].filter(e => (allowOld || !e.hasAttribute('data-sb-old')) && qrOk(e));
  if (!c.length) {      // QR کوچک‌تر/غیرمربعی داخل پنجره‌ی باز
    for (const d of document.querySelectorAll(DLG_SEL)) {
      if (!vis(d) || !shown(d)) continue;
      c = [...d.querySelectorAll('canvas,img,svg')].filter(e => (allowOld || !e.hasAttribute('data-sb-old')) && rectOf(e).width >= 60 && rectOf(e).height >= 60 && rectOf(e).width / rectOf(e).height < 1.6 && rectOf(e).width / rectOf(e).height > 0.6 && shown(e));
      if (c.length) break;
    }
  }
  const fixedUp = e => { for (let a = e; a && a !== document.body; a = a.parentElement) { const p = getComputedStyle(a).position; if (p === 'fixed' || p === 'absolute') return 1; } return 0; };
  const area = e => rectOf(e).width * rectOf(e).height;
  return c.sort((a, b) => (fixedUp(b) - fixedUp(a)) * 1e8 + area(b) - area(a));
};
SB.qrFind = a => qrCands(!!a).length > 0;
// «علامت پنجره»: تعداد پنجره‌های باز + تصویرهای بزرگ؛ اگر بعد از کلیک زیاد شود یعنی پنجره (یا لودینگ آن) باز شده
SB.dlgSig = () => [...document.querySelectorAll(DLG_SEL)].filter(d => vis(d) && shown(d)).length + qrCands(true).length;
SB.qrStart = (allowOld) => {
  window.__sbQr = '';
  const c = qrCands(!!allowOld);
  if (!c.length) { window.__sbQr = JSON.stringify({err: 'none'}); return false; }
  const el = c[0];
  let text = '';
  const DIG = /[0-9\u06F0-\u06F9]{4,}(?:[ \-][0-9\u06F0-\u06F9]{2,})*/g;
  const pickCode = t => { const m = (t || '').match(DIG); return m ? m.sort((a, b) => b.length - a.length)[0].trim() : ''; };
  const box = el.closest('[role=dialog],.modal,[class*=dialog],[class*=modal],[class*=popup]');
  if (box) text = nstr(box.innerText).slice(0, 160);
  // شماره‌ی زیر QR: نزدیک‌ترین والدی که عدد بلند دارد
  let code = pickCode(text);
  for (let a = el.parentElement, i = 0; !code && a && i < 6; a = a.parentElement, i++) code = pickCode(nstr(a.innerText).slice(0, 300));
  if (code) text = code;
  const S = 520, pad = 28;
  const cv = document.createElement('canvas'); cv.width = cv.height = S;
  const x = cv.getContext('2d'); x.fillStyle = '#fff'; x.fillRect(0, 0, S, S); x.imageSmoothingEnabled = false;
  const done = () => { try { window.__sbQr = JSON.stringify({img: cv.toDataURL('image/png'), text}); } catch (e) { window.__sbQr = JSON.stringify({err: 'taint', url: el.src || '', text}); } };
  const fromImg = (im) => { try { x.drawImage(im, pad, pad, S - 2 * pad, S - 2 * pad); } catch (e) {} done(); };
  const load = src => { const im = new Image(); im.onload = () => fromImg(im); im.onerror = () => { window.__sbQr = JSON.stringify({err: 'load', url: src, text}); }; im.src = src; };
  if (el.tagName === 'CANVAS') { fromImg(el); }
  else if (el.tagName === 'IMG') { if (el.complete && el.naturalWidth) fromImg(el); else load(el.src); }
  else {
    let xml = new XMLSerializer().serializeToString(el);
    if (!/xmlns=/.test(xml.slice(0, 200))) xml = xml.replace('<svg', '<svg xmlns="http://www.w3.org/2000/svg"');
    const r = rectOf(el);
    if (!/width=/.test(xml.slice(0, 200))) xml = xml.replace('<svg', '<svg width="' + Math.round(r.width) + '" height="' + Math.round(r.height) + '"');
    load('data:image/svg+xml;charset=utf-8,' + encodeURIComponent(xml));
  }
  return true;
};
SB.markOld = () => { markOldImages(); return true; };
const escKey = t => {
  for (const type of ['keydown', 'keyup']) {
    const e = new KeyboardEvent(type, {key: 'Escape', code: 'Escape', bubbles: true, cancelable: true});
    try { Object.defineProperty(e, 'keyCode', {get: () => 27}); Object.defineProperty(e, 'which', {get: () => 27}); } catch (x) {}
    try { t.dispatchEvent(e); } catch (x) {}
  }
};
// بستن پنجره‌ی QR؛ level بالاتر = روش تهاجمی‌تر (۰ دکمه‌ی بستن، ۱ کلید Esc، ۲ پرده‌ی پشت پنجره، ۳ لمس گوشه)
SB.qrClose = (level) => {
  level = level | 0;
  const scopes = [...document.querySelectorAll(DLG_SEL)].filter(d => vis(d) && shown(d));
  const holder = qrCands()[0];
  if (level === 0) {
    const named = e => /^(بستن|بازگشت|انصراف|✕|×|x|close)$/i.test(nstr(e.innerText || e.getAttribute('aria-label') || e.getAttribute('title') || '')) || /close|dismiss|cancel/i.test((e.getAttribute('class') || '') + ' ' + (e.getAttribute('aria-label') || '') + ' ' + (e.getAttribute('data-dismiss') || ''));
    for (const sc of scopes) {
      const b = [...sc.querySelectorAll('button,[role=button],a,span,i,svg,div')].filter(e => vis(e) && rectOf(e).width < 120).find(named);
      if (b) { fire(b.closest('button,[role=button],a') || b); return true; }
    }
    // «×» معمولاً کوچک و در گوشه‌ی بالای پنجره است
    for (const sc of scopes) {
      const r = rectOf(sc);
      const xs = [...sc.querySelectorAll('button,[role=button],a,svg,i')].filter(e => { const q = rectOf(e); return vis(e) && q.width >= 14 && q.width <= 56 && q.height <= 56 && q.top < r.top + r.height * 0.28 && (q.left < r.left + r.width * 0.28 || q.right > r.right - r.width * 0.28) && !(holder && (e === holder || e.contains(holder))); });
      xs.sort((u, v) => Math.min(rectOf(u).left - r.left, r.right - rectOf(u).right) - Math.min(rectOf(v).left - r.left, r.right - rectOf(v).right));
      if (xs.length) { fire(xs[0].closest('button,[role=button],a') || xs[0]); return true; }
    }
    return scopes.length > 0;
  }
  if (level === 1) {
    for (const t of [document.activeElement, document.body, document, window]) if (t) escKey(t);
    return true;
  }
  if (level === 2) {
    const vw = window.innerWidth, vh = window.innerHeight;
    const scr = [...document.querySelectorAll('[class*=backdrop],[class*=scrim],[class*=mask],[class*=overlay],[class*=modal],[class*=dialog]')]
      .filter(e => { const r = rectOf(e); return vis(e) && r.width >= vw * 0.8 && r.height >= vh * 0.6 && !(holder && e.contains(holder) && e.children.length > 3); });
    for (const e of scr) fire(e);
    return scr.length > 0;
  }
  // level 3: لمس نقطه‌ی خالی گوشه‌ی صفحه (بیرون از پنجره)
  const t = document.elementFromPoint(4, Math.max(4, window.innerHeight - 4)) || document.body;
  fire(t);
  return true;
};
// راه دوم: کارت وعده‌ی امروز در صفحه‌ی اصلی سماد (دکمه‌ی «کد تحویل»)؛ با نام وعده و غذا تطبیق می‌دهد
SB.qrCardClick = (meal, food) => {
  markOldImages();
  const key = 'کدتحویل';
  const btns = [];
  for (const e of document.querySelectorAll('body *')) {
    const tc = e.textContent;
    if (!tc || tc.length > 24 || !vis(e) || nw(tc) !== key) continue;
    if ([...e.children].some(c => nw(c.textContent) === key)) continue;
    btns.push(e);
  }
  const fw = nw(food || '').slice(0, 10), mw = nw(meal);
  for (const b of btns) {
    let card = b;
    for (let i = 0; i < 8 && card.parentElement; i++) {
      card = card.parentElement;
      const t = nw(card.innerText || '');
      if ((t.split(key).length - 1) !== 1) break;          // وارد ظرف چند کارت شدیم
      if (t.includes(mw) && (!fw || t.includes(fw))) { fire(b.closest('a,button,[role=button]') || b); return true; }
    }
  }
  return false;
};
// برای عیب‌یابی: آدرس و متن دکمه‌های دیده‌شده
SB.btnDump = () => {
  const t = new Set(), inp = [];
  for (const d of allDocs()) {
    for (const e of d.querySelectorAll('input[type=submit],input[type=button],button,a,[role=button]')) {
      if (!isVis(e)) continue;
      const x = nstr(e.value || e.innerText || '');
      if (x && x.length <= 24) t.add(x + (isDis(e) ? '(غیرفعال)' : ''));
      if (t.size >= 14) break;
    }
    for (const e of d.querySelectorAll('input,textarea')) if (isVis(e) && inp.length < 5) inp.push((e.type || 'text') + ':' + (e.name || e.id || e.placeholder || ''));
  }
  return location.pathname + ' | ' + [...t].join(' / ') + ' | ورودی‌ها: ' + inp.join(', ') + (document.querySelectorAll('iframe').length ? ' | iframe=' + document.querySelectorAll('iframe').length : '');
};
SB.qrDialogOpen = () => {
  if (qrCands().length > 0) return true;
  for (const d of document.querySelectorAll(DLG_SEL)) {
    if (!vis(d) || !shown(d)) continue;
    if ([...d.querySelectorAll('canvas,img,svg')].some(e => rectOf(e).width >= 90 && shown(e))) return true;
  }
  return false;
};
SB.qrDiag = () => 'dlg=' + (SB.qrDialogOpen() ? 1 : 0) + ' cand=' + qrCands().length + ' old=' + document.querySelectorAll('[data-sb-old]').length + ' grid=' + (SB.qrHasGrid() ? 1 : 0) + ' icons=' + document.querySelectorAll('svg,img').length;


// ───────────── افزایش اعتبار (سامانه‌ی جدید) ─────────────
// دکمه/متنی که دقیقاً همین عبارت را دارد (نه فقط شامل آن) پیدا و می‌زند؛ bottom=true یعنی پایین‌ترین را بزن
const allDocs = () => { const ds = [document]; for (const f of document.querySelectorAll('iframe,frame')) { try { if (f.contentDocument && f.contentDocument.body) ds.push(f.contentDocument); } catch (e) {} } return ds; };
const isDis = e => !!(e.disabled || e.getAttribute('aria-disabled') === 'true' || /(^|\s)disabled(\s|$)/.test(e.getAttribute('class') || ''));
const BTN = 'a,button,[role=button],[onclick],input[type=submit],input[type=button],input[type=image]';
SB.tapText = (txt, bottom, loose) => {
  const want = nw(txt);
  let leaves = [];
  for (const d of allDocs()) {
    for (const e of d.querySelectorAll('body *')) {
      if (!isVis(e)) continue;
      const isBtn = e.tagName === 'INPUT' && /^(button|submit)$/i.test(e.type || '');
      const tc = isBtn ? e.value : e.textContent;
      if (!tc || tc.length > 40 || nw(tc) !== want) continue;
      if (!isBtn && [...e.children].some(c => nw(c.textContent) === want)) continue;
      leaves.push(e);
    }
  }
  if (!leaves.length && loose) {      // نام دکمه کمی فرق دارد (مثلاً «پرداخت ✓» یا «پرداخت آنلاین»)
    for (const d of allDocs()) for (const e of d.querySelectorAll(BTN)) {
      if (!isVis(e)) continue;
      const tc = nw(e.value || e.textContent || '');
      if (!(tc && tc.length <= 30 && tc.includes(want) && (/انتقال|رفتن/.test(want) || !/انتقال|رفتن|بازگشت|انصراف/.test(tc)))) continue;
      if (window.__sbAmt && e.ownerDocument === window.__sbAmt.ownerDocument && rectOf(e).top < rectOf(window.__sbAmt).top - 10) continue;   // منوی بالای صفحه نه؛ فقط زیر کادر مبلغ
      leaves.push(e);
    }
  }
  if (!leaves.length) return false;
  const clickable = e => { for (let a = e, i = 0; a && a.tagName !== 'BODY' && i < 6; a = a.parentElement, i++) { if ((a.matches && a.matches(BTN)) || getComputedStyle(a).cursor === 'pointer') return a; } return null; };
  let all = leaves.map(e => ({e, c: clickable(e) || (e.matches && e.matches(BTN) ? e : null)}));
  const enabled = all.filter(x => !isDis(x.c || x.e));
  if (!enabled.length) return false;          // دکمه هست ولی هنوز غیرفعال است (مبلغ هنوز تأیید نشده)
  all = enabled;
  const withC = all.filter(x => x.c), use = withC.length ? withC : all;
  use.sort((a, b) => bottom ? rectOf(b.e).top - rectOf(a.e).top : rectOf(a.e).top - rectOf(b.e).top);
  fire(use[0].c || use[0].e);
  return true;
};
SB.hasBtn = txt => {
  const want = nw(txt);
  for (const d of allDocs()) for (const e of d.querySelectorAll('body *')) {
    if (!isVis(e)) continue;
    const isBtn = e.tagName === 'INPUT' && /^(button|submit)$/i.test(e.type || '');
    const tc = isBtn ? e.value : e.textContent;
    if (tc && tc.length <= 40 && nw(tc).includes(want) && !([...e.children].some(c => nw(c.textContent).includes(want)))) return true;
  }
  return false;
};
// مبلغ را در کادر «ریال» می‌نویسد (طوری که فریم‌ورک سایت هم متوجه شود)؛ ارقام ثبت‌شده را برمی‌گرداند
SB.setAmount = rial => {
  const inputs = [];
  for (const d of allDocs()) for (const e of d.querySelectorAll('input,textarea')) if (isVis(e) && !/^(hidden|password|checkbox|radio|submit|button|file|image)$/i.test(e.type || '')) inputs.push(e);
  if (!inputs.length) return '';
  const score = e => {
    const box = e.closest('div,label,td,form') || e.ownerDocument.body;
    const c = normFa((box.innerText || '').slice(0, 200) + ' ' + (e.placeholder || '') + ' ' + (e.name || '') + ' ' + (e.id || ''));
    return (/ریال/.test(c) ? 4 : 0) + (/مبلغ|amount|price|credit|مقدار/i.test(c) ? 2 : 0) + ((!e.type || /^(tel|number|text)$/i.test(e.type)) ? 1 : 0);
  };
  inputs.sort((a, b) => score(b) - score(a));
  const e = inputs[0];
  if (score(e) < 2) return '';          // کادری که به مبلغ/ریال ربط ندارد (مثلاً کپچا) را پر نکن
  window.__sbAmt = e;
  const w = e.ownerDocument.defaultView || window;
  const proto = e.tagName === 'TEXTAREA' ? w.HTMLTextAreaElement.prototype : w.HTMLInputElement.prototype;
  const setter = Object.getOwnPropertyDescriptor(proto, 'value').set;
  const ev = n => e.dispatchEvent(new Event(n, {bubbles: true}));
  const key = (n, ch) => { try { e.dispatchEvent(new KeyboardEvent(n, {key: ch, bubbles: true, cancelable: true})); } catch (x) {} };
  e.focus(); setter.call(e, ''); ev('input');
  const str = String(rial);
  setter.call(e, str); key('keydown', str.slice(-1)); key('keypress', str.slice(-1)); ev('input'); key('keyup', str.slice(-1)); ev('change');
  ev('blur'); try { e.blur(); } catch (x) {}
  return toAscii(e.value || '').replace(/[^0-9]/g, '');
};
// اگر کلیک «پرداخت» اثر نکرد: Enter و ارسال خود فرم
SB.submitAmount = () => {
  const e = window.__sbAmt; if (!e) return false;
  for (const t of ['keydown', 'keypress', 'keyup']) {
    const k = new KeyboardEvent(t, {key: 'Enter', code: 'Enter', bubbles: true, cancelable: true});
    try { Object.defineProperty(k, 'keyCode', {get: () => 13}); Object.defineProperty(k, 'which', {get: () => 13}); } catch (x) {}
    try { e.dispatchEvent(k); } catch (x) {}
  }
  const f = e.form;
  if (f) { try { if (f.requestSubmit) f.requestSubmit(); else f.submit(); } catch (x) {} }
  return true;
};
// مرکز یک عنصر به پیکسل واقعی WebView (برای لمس واقعی با MotionEvent؛ رویداد «معتبر» که سایت‌ها فرم‌هایشان را به آن وابسته می‌کنند)
const centerOf = e => {
  try { e.scrollIntoView({block: 'center'}); } catch (x) {}
  const r = rectOf(e), d = window.devicePixelRatio || 1;
  return {x: (r.left + r.width / 2) * d, y: (r.top + r.height / 2) * d, dis: isDis(e) ? 1 : 0, cls: String(e.getAttribute('class') || '').slice(0, 40)};
};
SB.amtRect = () => { const e = window.__sbAmt; return e && isVis(e) ? JSON.stringify(centerOf(e)) : ''; };
SB.amtClear = () => {
  const e = window.__sbAmt; if (!e) return false;
  const w = e.ownerDocument.defaultView || window;
  const setter = Object.getOwnPropertyDescriptor(w.HTMLInputElement.prototype, 'value').set;
  setter.call(e, ''); e.dispatchEvent(new Event('input', {bubbles: true}));
  return true;
};
SB.amtValue = () => { const e = window.__sbAmt; return e ? toAscii(e.value || '').replace(/[^0-9]/g, '') : ''; };
// دکمه‌ی «پرداخت» (پایین‌ترین دکمه‌ی دقیقاً با همین نام، زیر کادر مبلغ)
SB.payRect = () => {
  const want = nw('پرداخت');
  const amt = window.__sbAmt;
  let best = null;
  for (const d of allDocs()) for (const e of d.querySelectorAll('body *')) {
    if (!isVis(e)) continue;
    const isBtn = e.tagName === 'INPUT' && /^(button|submit)$/i.test(e.type || '');
    const tc = isBtn ? e.value : e.textContent;
    if (!tc || tc.length > 30 || nw(tc) !== want) continue;
    if (!isBtn && [...e.children].some(c => nw(c.textContent) === want)) continue;
    if (amt && e.ownerDocument === amt.ownerDocument && rectOf(e).top < rectOf(amt).top - 10) continue;
    let c = e;
    for (let a = e, i = 0; a && a.tagName !== 'BODY' && i < 5; a = a.parentElement, i++) { if (a.matches && a.matches(BTN)) { c = a; break; } }
    if (!best || rectOf(c).top > rectOf(best).top) best = c;
  }
  return best ? JSON.stringify(centerOf(best)) : '';
};
// دکمه‌ی مبلغ آماده (مثلاً «500,000») که دقیقاً برابر مبلغ است
SB.presetRect = rial => {
  const want = String(rial);
  let best = null;
  for (const e of document.querySelectorAll('body *')) {
    if (!isVis(e) || e.tagName === 'INPUT') continue;
    const tc = e.textContent || '';
    if (!tc || tc.length > 14 || [...e.children].some(c => (c.textContent || '').trim())) continue;
    if (toAscii(nstr(tc)).replace(/[^0-9]/g, '') !== want) continue;
    let c = e;
    for (let a = e, i = 0; a && a.tagName !== 'BODY' && i < 4; a = a.parentElement, i++) { if (a.matches(BTN) || getComputedStyle(a).cursor === 'pointer') { c = a; break; } }
    best = c; break;
  }
  return best ? JSON.stringify(centerOf(best)) : '';
};
// برای عیب‌یابی: فیلدهای فرمِ کادر مبلغ
SB.formDump = () => {
  const e = window.__sbAmt; const f = e && e.form;
  if (!f) return 'form:none';
  return 'form ' + (f.method || 'get') + ' ' + (f.getAttribute('action') || '') + ' {' + [...new FormData(f).entries()].slice(0, 8).map(x => x[0] + '=' + String(x[1]).slice(0, 14)).join('&') + '}';
};
SB.pageHint = () => {
  const out = [];
  for (const e of document.querySelectorAll('[role=alert],[class*=alert],[class*=error],[class*=toast],[class*=swal],[class*=notif],[class*=invalid],[class*=message]')) {
    if (!isVis(e)) continue;
    const t = nstr(e.innerText || '');
    if (t && t.length < 160 && !out.includes(t)) out.push(t);
    if (out.length >= 3) break;
  }
  return out.join(' | ');
};
// ارسال به درگاه بانک را (فرم یا window.open به بیرون از سماد) نگه می‌دارد تا در مرورگر گوشی باز شود
SB.hookPay = () => {
  if (window.__sbHook) return true;
  window.__sbHook = true; window.__sbPay = '';
  const ext = u => { try { const h = new URL(u, location.href).hostname; return !/(^|\.)samad\.app$|guilan\.ac\.ir$/.test(h); } catch (e) { return false; } };
  const grab = f => {
    const a = f.action || '';
    if (!ext(a)) return false;
    window.__sbPay = JSON.stringify({m: (f.method || 'get').toLowerCase(), a, f: [...new FormData(f).entries()].map(x => [x[0], String(x[1])])});
    return true;
  };
  document.addEventListener('submit', e => { if (e.target && e.target.tagName === 'FORM' && grab(e.target)) { e.preventDefault(); e.stopImmediatePropagation(); } }, true);
  const os = HTMLFormElement.prototype.submit;
  HTMLFormElement.prototype.submit = function () { if (!grab(this)) os.call(this); };
  const oo = window.open;
  window.open = function (u) { if (u && ext(u)) { window.__sbPay = JSON.stringify({m: 'get', a: new URL(u, location.href).href, f: []}); return null; } return oo.apply(this, arguments); };
  return true;
};
SB.payInfo = () => window.__sbPay || '';


SB.has = s => !!(document.body && (document.body.innerText || '').indexOf(s) >= 0);

window.SB = SB;
})();
