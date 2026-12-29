// Transformă o notiță (text liber) în medicamente de verificat și citește fișierele exportate din aplicații de notițe.
import { normal, vii } from './date.js';

const LUNI = ['ian', 'feb', 'mar', 'apr', 'mai', 'iun', 'iul', 'aug', 'sep', 'oct', 'noi', 'dec'];
const PREFIX = '(?:\\b(?:exp|valabil)\\p{L}*[.:]*\\s*(?:(?:în|in|la|până|pana|pe|data|de)\\b\\s*)*:?\\s*)';
const SFARSIT = '(?![\\d])';
const TERMENE = [
  // 2027-03, 2027-03-15
  [new RegExp(`${PREFIX}?(?<!\\d)(20\\d\\d)-(\\d{1,2})(?:-\\d{1,2})?${SFARSIT}`, 'iu'), (r) => [r[1], +r[2]]],
  // 03/2027, 15.03.2027
  [new RegExp(`${PREFIX}?(?<![\\d.,/])(?:\\d{1,2}[./-])?(\\d{1,2})\\s?[./-]\\s?(20\\d\\d)${SFARSIT}`, 'iu'), (r) => [r[2], +r[1]]],
  // martie 2027
  [new RegExp(`${PREFIX}?(?<!\\p{L})(${LUNI.join('|')})\\p{L}*\\.?\\s+(20\\d\\d)${SFARSIT}`, 'iu'), (r) => [r[2], LUNI.indexOf(r[1].toLowerCase()) + 1]],
  // 03/27 doar după „exp”, altfel poate fi o doză
  [new RegExp(`${PREFIX}(\\d{1,2})\\s?[./-]\\s?(\\d\\d)${SFARSIT}`, 'iu'), (r) => [`20${r[2]}`, +r[1]]],
];

function scoateTermen(linie) {
  for (const [re, citeste] of TERMENE) {
    const r = re.exec(linie);
    if (!r) continue;
    const [an, luna] = citeste(r);
    if (luna < 1 || luna > 12) continue;
    return [linie.replace(r[0], ' '), `${an}-${String(luna).padStart(2, '0')}`];
  }
  return [linie, ''];
}

function nevoiDin(text, nevoi) {
  let rest = ` ${normal(text).replace(/[^\p{L}\p{N}]+/gu, ' ')} `;
  const gasite = new Set();
  const cautate = nevoi.flatMap((n) => [normal(n.nume), ...normal(n.nume).split(' si ')].map((nume) => [nume.replace(/[^\p{L}\p{N}]+/gu, ' ').trim(), n.id]))
    .filter(([nume]) => nume).sort((a, b) => b[0].length - a[0].length); // „durere în gât” înaintea lui „durere”
  for (const [nume, id] of cautate) {
    if (rest.includes(` ${nume} `)) { gasite.add(id); rest = rest.replaceAll(` ${nume} `, ' | '); }
  }
  return { ids: nevoi.map((n) => n.id).filter((id) => gasite.has(id)), rest: rest.replace(/\b(si|pentru|de)\b|[|\s]/g, '') };
}

const curata = (s) => s.replace(/\(\s*\)|\[\s*\]/g, ' ').replace(/\s+/g, ' ').replace(/^[\s,;:|–—-]+|[\s,;:|–—-]+$/g, '');

export function dinNotite(text, stare) {
  const nevoi = vii(stare.nevoi);
  const vazute = new Set(vii(stare.med).map((m) => normal(m.nume)));
  let linii = text.normalize('NFC').replace(/[\u200b\ufeff\ufffc]/g, '').split(/\r\n|[\n\r\u2028\u2029\f]/)
    .map((l) => l.trim()).filter((l) => /\p{L}/u.test(l));
  // O notiță scrisă pe un singur rând: „Nurofen, Smecta, Coldrex”.
  if (linii.length === 1) linii = linii[0].split(/[,;]/).filter((l) => /\p{L}/u.test(l));

  let sectiune = [];
  const rezultat = [];
  for (const bruta of linii) {
    const titlu = /^#+\s/.test(bruta) || /:[*_\s]*$/.test(bruta);
    const linie = bruta.replace(/\\([^\p{L}\p{N}\s])/gu, '$1').replace(/\*\*|__|~~|`/g, '')
      .replace(/^#+\s+/, '').replace(/^(?:[-*+•◦▪●○‣⁃–—☐☑☒✓✔✗]\s*)+/u, '').replace(/^\[[ xX]?\]\s*/, '').replace(/^\d{1,3}[.)]\s+/, '');
    const potrivire = nevoiDin(linie, nevoi);
    // Un rând care conține doar nevoi, de ex. „Febră:”, este titlu pentru rândurile de sub el.
    if (potrivire.ids.length && !potrivire.rest) { sectiune = potrivire.ids; continue; }
    if (titlu) sectiune = [];
    const [faraTermen, exp] = scoateTermen(linie);
    const parti = /^(.*?\p{L}.*?)(?:\s[-–—]+\s|\s?[:|]\s|\s->\s)(.*)$/u.exec(faraTermen);
    const nume = curata(parti ? parti[1] : faraTermen).slice(0, 120);
    if (!nume) continue;
    const note = curata(parti ? parti[2] : '').slice(0, 500);
    const exista = vazute.has(normal(nume));
    vazute.add(normal(nume));
    rezultat.push({ nume, note, exp, nevoi: [...new Set([...sectiune, ...nevoiDin(note, nevoi).ids])], exista, ales: !exista && !titlu });
  }
  return rezultat;
}

// ---------- Fișiere ----------

function decodeaza(octeti) {
  if (octeti[0] === 0xff && octeti[1] === 0xfe) return new TextDecoder('utf-16le').decode(octeti);
  if (octeti[0] === 0xfe && octeti[1] === 0xff) return new TextDecoder('utf-16be').decode(octeti);
  try {
    return new TextDecoder('utf-8', { fatal: true }).decode(octeti);
  } catch {
    return new TextDecoder('windows-1250').decode(octeti);
  }
}

function textDinHtml(html) {
  const doc = new DOMParser().parseFromString(html, 'text/html');
  for (const el of doc.querySelectorAll('script, style, title')) el.remove();
  for (const el of doc.querySelectorAll('br, p, div, li, tr, h1, h2, h3, h4, h5, h6')) { el.before('\n'); el.after('\n'); }
  return doc.body.textContent;
}

// Word (.docx) este o arhivă zip; ne trebuie doar word/document.xml.
async function textDinWord(octeti) {
  const v = new DataView(octeti.buffer, octeti.byteOffset, octeti.byteLength);
  let f = octeti.length - 22;
  while (f >= 0 && v.getUint32(f, true) !== 0x06054b50) f -= 1;
  if (f < 0) throw new Error('zip');
  let p = v.getUint32(f + 16, true);
  for (let i = v.getUint16(f + 10, true); i > 0; i -= 1) {
    const lungNume = v.getUint16(p + 28, true);
    if (decodeaza(octeti.subarray(p + 46, p + 46 + lungNume)) === 'word/document.xml') {
      const local = v.getUint32(p + 42, true);
      const start = local + 30 + v.getUint16(local + 26, true) + v.getUint16(local + 28, true);
      let date = new Blob([octeti.subarray(start, start + v.getUint32(p + 20, true))]);
      if (v.getUint16(p + 10, true) === 8) date = await new Response(date.stream().pipeThrough(new DecompressionStream('deflate-raw'))).blob();
      const xml = new DOMParser().parseFromString(await date.text(), 'application/xml');
      return [...xml.getElementsByTagNameNS('*', 'p')].map((par) => [...par.getElementsByTagNameNS('*', '*')]
        .map((e) => (e.localName === 't' ? e.textContent : e.localName === 'br' ? '\n' : e.localName === 'tab' ? ' ' : '')).join('')).join('\n');
    }
    p += 46 + lungNume + v.getUint16(p + 30, true) + v.getUint16(p + 32, true);
  }
  throw new Error('fără document');
}

async function textDinPdf(octeti) {
  if (!globalThis.pdfjsLib) {
    await new Promise((ok, nu) => {
      const s = document.createElement('script');
      s.src = 'pdf/pdf.min.js';
      s.onload = ok;
      s.onerror = () => { s.remove(); nu(new Error('internet')); };
      document.head.append(s);
    });
  }
  globalThis.pdfjsLib.GlobalWorkerOptions.workerSrc = 'pdf/pdf.worker.min.js';
  const pdf = await globalThis.pdfjsLib.getDocument({ data: octeti, isEvalSupported: false }).promise;
  let text = '';
  for (let i = 1; i <= pdf.numPages; i += 1) {
    let y = null;
    for (const el of (await (await pdf.getPage(i)).getTextContent()).items) {
      if (y !== null && el.str && Math.abs(el.transform[5] - y) > 3) text += '\n';
      if (el.str) [, , , , , y] = el.transform;
      text += el.str;
    }
    text += '\n';
  }
  pdf.destroy();
  return text;
}

export async function textDinFisier(fisier) {
  const octeti = new Uint8Array(await fisier.arrayBuffer());
  const inceput = String.fromCharCode(...octeti.subarray(0, 5));
  if (inceput === '%PDF-') return textDinPdf(octeti);
  if (inceput.startsWith('PK')) return textDinWord(octeti);
  if (inceput === '{\\rtf') throw new Error('rtf');
  const text = decodeaza(octeti);
  if (text.includes('\0')) throw new Error('binar');
  return /\.html?$/i.test(fisier.name) || /^\s*<(!doctype html|html)/i.test(text) ? textDinHtml(text) : text;
}
