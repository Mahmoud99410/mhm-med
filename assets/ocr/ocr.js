// MHM on-device text reader: pdf.js for PDFs (text layer, else render + OCR), Tesseract for images.
// Runs entirely in the page's main thread (no web workers), served from the app's assets.
import * as pdfjsLib from './pdf.min.mjs';
import * as pdfWorker from './pdf.worker.min.mjs';
globalThis.pdfjsWorker = pdfWorker;            // run pdf.js "worker" code in this thread

const bridge = globalThis.Android || { progress: (s) => console.log('progress', s), done: (t) => { globalThis.__result = t; console.log('DONE'); }, fail: (e) => { globalThis.__error = e; console.log('FAIL', e); } };

let core = null, api = null, apiLang = '';

function simdSupported() {
  try {
    return WebAssembly.validate(new Uint8Array([0,97,115,109,1,0,0,0,1,5,1,96,0,1,123,3,2,1,0,10,10,1,8,0,65,0,253,15,253,98,11]));
  } catch (e) { return false; }
}

function loadScript(src) {
  return new Promise((res, rej) => { const s = document.createElement('script'); s.src = src; s.onload = res; s.onerror = () => rej(new Error('load ' + src)); document.head.appendChild(s); });
}

const loaded = {};
let wantLang = 'eng';

/** Starts Tesseract with the wanted languages ('eng' or 'ara+eng'); reloads when the language changes. */
async function ensureEngine() {
  if (api && apiLang === wantLang) return;
  bridge.progress('init');
  if (!core) {
    const base = simdSupported() ? 'tesseract-core-simd-lstm' : 'tesseract-core-lstm';
    await loadScript(base + '.js');
    core = await globalThis.TesseractCore({ locateFile: (p) => p.endsWith('.wasm') ? base + '.wasm' : p });
  }
  for (const l of wantLang.split('+')) {
    if (loaded[l]) continue;
    const data = new Uint8Array(await (await fetch(l + '.traineddata')).arrayBuffer());
    core.FS.writeFile('./' + l + '.traineddata', data);
    loaded[l] = true;
  }
  if (api) { try { api.End(); } catch (e) {} }
  api = new core.TessBaseAPI();
  if (api.Init(null, wantLang, 1) === -1) throw new Error('init failed');
  api.SetVariable('tessedit_pageseg_mode', '6');
  api.SetVariable('preserve_interword_spaces', wantLang === 'eng' ? '1' : '0');
  apiLang = wantLang;
}

async function ocrBytes(bytes) {
  await ensureEngine();
  core.FS.writeFile('/input', bytes);
  if (api.SetImageFile(1, 0) === 1) throw new Error('bad image');
  api.Recognize(null);
  return api.GetUTF8Text();
}

async function canvasBytes(canvas) {
  const blob = await new Promise((r) => canvas.toBlob(r, 'image/png'));
  return new Uint8Array(await blob.arrayBuffer());
}

/** Groups pdf.js text items into lines (by baseline), in reading order; glyph pieces of one word are re-joined. */
function linesFrom(content) {
  const rows = [];
  for (const it of content.items) {
    if (!it.str || !it.str.trim()) continue;
    const y = it.transform[5], x = it.transform[4];
    const h = Math.abs(it.transform[3]) || Math.abs(it.height) || 10;
    let row = rows.find((r) => Math.abs(r.y - y) < Math.max(3, h * 0.35));
    if (!row) { row = { y, h, parts: [] }; rows.push(row); }
    row.parts.push({ x, w: it.width || 0, s: it.str.normalize('NFKC'), rtl: it.dir === 'rtl' || /[\u0600-\u06FF]/.test(it.str) });
  }
  rows.sort((a, b) => b.y - a.y);
  return rows.map((r) => {
    const rtl = r.parts.filter((p) => p.rtl).length * 2 > r.parts.length;
    const ps = r.parts.sort((a, b) => rtl ? b.x - a.x : a.x - b.x);
    let out = '';
    for (let i = 0; i < ps.length; i++) {
      if (i > 0) {
        const a = ps[i - 1], b = ps[i];
        // gap between the end of the previous piece and the start of this one, in reading order
        const gap = rtl ? a.x - (b.x + b.w) : b.x - (a.x + a.w);
        out += gap > r.h * 1.6 ? '   ' : gap > r.h * 0.18 ? ' ' : '';
      }
      out += ps[i].s;
    }
    return out.replace(/\s+([:：])/g, ' $1');
  }).join('\n');
}

async function readPdf(url, label) {
  const doc = await pdfjsLib.getDocument({ url, isEvalSupported: false, useSystemFonts: true }).promise;
  let out = '';
  const n = Math.min(doc.numPages, 8);
  for (let i = 1; i <= n; i++) {
    bridge.progress('page\t' + label + '\t' + i + '\t' + n);
    const page = await doc.getPage(i);
    const text = linesFrom(await page.getTextContent());
    if (text.replace(/\s/g, '').length > 40) { out += text + '\n'; continue; }
    // scanned PDF page: render and OCR it
    const vp = page.getViewport({ scale: 2.2 });
    const c = document.getElementById('c');
    c.width = Math.floor(vp.width); c.height = Math.floor(vp.height);
    const ctx = c.getContext('2d');
    ctx.fillStyle = '#fff'; ctx.fillRect(0, 0, c.width, c.height);
    await page.render({ canvasContext: ctx, viewport: vp }).promise;
    bridge.progress('ocrpage\t' + label + '\t' + i);
    out += await ocrBytes(await canvasBytes(c)) + '\n';
  }
  return out;
}

globalThis.MHM = {
  /** jobs: [{url, type: 'pdf'|'image', label}] */
  async run(jobs, lang) {
    try {
      wantLang = lang || 'eng';
      let all = '';
      for (const j of jobs) {
        if (j.type === 'pdf') all += await readPdf(j.url, j.label) + '\n';
        else {
          bridge.progress('read\t' + j.label);
          const bytes = new Uint8Array(await (await fetch(j.url)).arrayBuffer());
          all += await ocrBytes(bytes) + '\n';
        }
      }
      bridge.done(all);
    } catch (e) {
      bridge.fail(String(e && e.message || e));
    }
  },
};
bridge.progress('ready');
