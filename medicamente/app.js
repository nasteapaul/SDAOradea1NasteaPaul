import {
  PENTRU, UNITATI, cantitate, cauta, citeste, nevoiAle, normal, ordoneaza, stareExpirare, stareNoua, uneste, vii,
} from './date.js';
import { dinNotite, textDinFisier } from './notite.js';

const CHEIE = 'medicamente-v1';
const $ = (id) => document.getElementById(id);
const ecran = $('ecran');
const fereastra = $('fereastra');

// Construiește elemente doar cu text, niciodată HTML: listele pot veni din fișiere.
function h(tag, atribute = {}, ...copii) {
  const el = document.createElement(tag);
  for (const [k, v] of Object.entries(atribute)) {
    if (k.startsWith('on')) el.addEventListener(k.slice(2), v);
    else if (k in el && typeof v !== 'string') el[k] = v;
    else if (v !== undefined) el.setAttribute(k, v);
  }
  el.append(...copii.flat().filter((c) => c !== null && c !== undefined && c !== false));
  return el;
}

let stare = stareNoua();
let stricata = false;
function incarca() {
  const brut = localStorage.getItem(CHEIE);
  if (!brut) return;
  try {
    stare = citeste(brut);
  } catch {
    stricata = true; // nu suprascriem datele pe care nu le putem citi
  }
}

function salveaza() {
  if (stricata) {
    localStorage.setItem(`${CHEIE}-necitibil`, localStorage.getItem(CHEIE));
    stricata = false;
  }
  try {
    localStorage.setItem(CHEIE, JSON.stringify(stare));
    return true;
  } catch {
    mesaj('Nu am putut salva: telefonul nu mai are loc.');
    return false;
  }
}

let ceas;
function mesaj(text, buton, actiune) {
  clearTimeout(ceas);
  $('mesaj').replaceChildren(text, ...(buton ? [h('button', { type: 'button', onclick: () => { mesaj(''); actiune(); } }, buton)] : []));
  if (text) ceas = setTimeout(() => $('mesaj').replaceChildren(), 6000);
}

function puneMed(med) {
  const nou = { ...med, m: Date.now() };
  const i = stare.med.findIndex((x) => x.id === nou.id);
  if (i < 0) stare.med.push(nou);
  else stare.med[i] = nou;
  const ok = salveaza();
  deseneaza();
  return ok;
}

// ---------- Ecrane ----------

const numar = (n) => (n === 0 ? 'nimic' : n === 1 ? '1 medicament' : cantitate(n, 'medicamente'));
const arataExp = (exp) => exp.split('-').reverse().join('/');

function cutie(m) {
  const st = stareExpirare(m.exp);
  const nevoi = nevoiAle(m, stare).map((n) => n.nume).join(', ');
  return h('li', { class: 'cutie' },
    h('div', { class: 'sus' },
      h('button', { type: 'button', class: 'nume', onclick: () => formular(m) }, m.nume),
      m.exp && h('span', { class: `exp ${st}` }, `EXP ${arataExp(m.exp)}`)),
    m.substanta && h('p', { class: 'sters' }, m.substanta),
    h('p', { class: 'sters' }, [nevoi, m.pentru !== PENTRU[0] && m.pentru, m.loc].filter(Boolean).join(' · ')),
    m.note && h('p', { class: 'sters' }, m.note),
    stari.completat[1](m) && h('button', { type: 'button', class: 'simplu', onclick: () => formular(m) },
      `Alege ${[!nevoi && 'nevoile', !m.exp && 'data expirării'].filter(Boolean).join(' și ')}`),
    st === 'expirat' && h('p', { class: 'avertisment' }, 'Expirat. Nu îl mai folosiți.'),
    m.cant !== null && h('div', { class: 'jos' },
      h('span', {}, m.cant === 0 ? 'S-a terminat' : cantitate(m.cant, m.unitate)),
      m.cant > 0 && st !== 'expirat' && h('button', {
        type: 'button', 'aria-label': `Am folosit 1 din ${m.nume}`,
        onclick: () => {
          puneMed({ ...m, cant: m.cant - 1 });
          mesaj(`${m.nume}: ${m.cant === 1 ? 's-a terminat' : `au rămas ${m.cant - 1}`}.`, 'Anulează', () => puneMed(m));
        },
      }, 'Am folosit 1')));
}

const lista = (meduri) => h('ul', { class: 'lista' }, ordoneaza(meduri).map(cutie));

const stari = {
  expirate: ['Expirate', (m) => stareExpirare(m.exp) === 'expirat', 'expirat'],
  curand: ['Expiră curând', (m) => stareExpirare(m.exp) === 'curand', 'curand'],
  terminate: ['De cumpărat', (m) => m.cant === 0, ''],
  completat: ['De completat', (m) => !m.exp || nevoiAle(m, stare).length === 0, ''],
};

let termen = '';
function cuCautare(continut) {
  const zona = h('div');
  const umple = () => zona.replaceChildren(...[termen ? rezultate() : continut()].flat().filter(Boolean));
  const rezultate = () => {
    const gasite = cauta(stare, termen);
    return gasite.length ? lista(gasite) : h('p', { class: 'sters' }, `Nu aveți nimic pentru „${termen}”.`);
  };
  const camp = h('input', {
    type: 'search', placeholder: 'Caută nume, substanță sau nevoie', 'aria-label': 'Caută', autocomplete: 'off',
    oninput: (e) => { termen = e.target.value.trim(); umple(); },
  });
  camp.value = termen;
  umple();
  return [camp, zona];
}

function ecranNevoi() {
  const toate = vii(stare.med);
  if (!toate.length) {
    return [cap('Medicamentele din casă'), h('div', { class: 'gol-ecran' },
      h('p', {}, 'Luați cutiile la rând: scrieți numele, termenul de pe cutie și la ce vă ajută.'),
      h('button', { type: 'button', class: 'principal', onclick: () => formular() }, 'Adaugă primul medicament'),
      h('button', { type: 'button', onclick: () => importNotite() }, 'Adaugă din notițe'),
      h('button', { type: 'button', class: 'simplu', onclick: () => $('fisier').click() }, 'Am primit lista de pe alt telefon'))];
  }
  const nevoi = vii(stare.nevoi).map((n) => ({ ...n, nr: toate.filter((m) => m.nevoi.includes(n.id)).length }));
  nevoi.sort((a, b) => (b.nr > 0) - (a.nr > 0));
  return [cap('De ce aveți nevoie?'), ...cuCautare(() => {
    const atentii = Object.entries(stari).map(([id, [nume, test, clasa]]) => {
      const nr = toate.filter(test).length;
      return nr > 0 && h('a', { href: `#/stare/${id}`, class: clasa }, h('span', {}, nume), h('span', {}, String(nr)));
    }).filter(Boolean);
    return [atentii.length > 0 && h('div', { class: 'atentii' }, atentii),
      h('ul', { class: 'nevoi' }, nevoi.map((n) => h('li', {},
        h('a', { href: `#/nevoie/${encodeURIComponent(n.id)}`, class: n.nr ? '' : 'gol' }, n.nume, h('span', {}, numar(n.nr))))))];
  })];
}

const cap = (titlu) => h('div', { class: 'cap' }, h('h1', {}, titlu),
  h('button', { type: 'button', class: 'simplu', onclick: meniu }, 'Opțiuni'));

function ecranLista(titlu, meduri, nevoie) {
  return [h('a', { class: 'inapoi', href: '#/' }, '‹ Nevoi'), cap(titlu),
    meduri.length ? lista(meduri) : h('div', { class: 'gol-ecran' }, h('p', { class: 'sters' }, 'Nu aveți nimic aici.'),
      nevoie && h('button', { type: 'button', onclick: () => formular(null, nevoie) }, 'Adaugă un medicament'))];
}

let rutaVeche;
function deseneaza() {
  const [, fel = '', id = ''] = location.hash.split('/');
  let fila = 'nevoi';
  let continut;
  const nevoie = fel === 'nevoie' && vii(stare.nevoi).find((n) => encodeURIComponent(n.id) === id);
  if (fel === 'toate') {
    fila = 'toate';
    continut = [cap('Toate medicamentele'), ...cuCautare(() => (vii(stare.med).length
      ? lista(vii(stare.med)) : h('p', { class: 'sters' }, 'Încă nu ați adăugat nimic.')))];
  } else if (nevoie) {
    continut = ecranLista(nevoie.nume, vii(stare.med).filter((m) => m.nevoi.includes(nevoie.id)), nevoie.id);
  } else if (fel === 'stare' && Object.hasOwn(stari, id)) {
    continut = ecranLista(stari[id][0], vii(stare.med).filter(stari[id][1]));
  } else continut = ecranNevoi();
  ecran.replaceChildren(...continut);
  for (const a of document.querySelectorAll('[data-fila]')) {
    if (a.dataset.fila === fila) a.setAttribute('aria-current', 'page');
    else a.removeAttribute('aria-current');
  }
  if (rutaVeche !== undefined && rutaVeche !== location.hash) { scrollTo(0, 0); ecran.focus({ preventScroll: true }); }
  rutaVeche = location.hash;
}

// ---------- Ferestre ----------

function deschide(titlu, continut) {
  fereastra.replaceChildren(continut);
  continut.prepend(h('div', { class: 'cap' }, h('h2', { id: 'titlu-fereastra' }, titlu),
    h('button', { type: 'button', class: 'simplu', onclick: () => fereastra.close() }, 'Închide')));
  if (!fereastra.open) fereastra.showModal();
  fereastra.scrollTop = 0;
}

const camp = (eticheta, el) => h('label', { class: 'camp' }, h('span', {}, eticheta), el);
const optiuni = (valori, aleasa) => valori.map(([v, t]) => h('option', { value: String(v), selected: v === aleasa }, t));

function formular(med, nevoie) {
  const [an, luna] = med?.exp ? med.exp.split('-') : ['', ''];
  const acum = new Date().getFullYear();
  const ani = new Set(Array.from({ length: 12 }, (_, i) => String(acum - 3 + i)));
  if (an) ani.add(an);
  const f = h('form', {
    onsubmit: (e) => {
      e.preventDefault();
      const d = new FormData(f);
      const nume = d.get('nume').trim();
      f.elements.nume.setCustomValidity(nume ? '' : 'Scrieți numele de pe cutie.');
      f.elements.an.setCustomValidity(!d.get('luna') !== !d.get('an') ? 'Alegeți și luna, și anul.' : '');
      if (!f.reportValidity()) return;
      const ascunse = (med?.nevoi ?? []).filter((id) => !vii(stare.nevoi).some((n) => n.id === id));
      const ok = puneMed({
        id: med?.id ?? crypto.randomUUID(), nume, substanta: d.get('substanta').trim(),
        cant: d.get('cant') === '' ? null : Number(d.get('cant')), unitate: d.get('unitate'),
        exp: d.get('an') ? `${d.get('an')}-${d.get('luna')}` : '', pentru: d.get('pentru'),
        nevoi: [...d.getAll('nevoi'), ...ascunse], loc: d.get('loc').trim(), note: d.get('note').trim(), sters: false,
      });
      if (!ok) return;
      fereastra.close();
      mesaj(med ? 'Modificarea este salvată.' : `${nume} este în listă.`);
    },
    // Mesajele proprii se șterg la prima modificare, altfel blochează trimiterea.
    oninput: () => { f.elements.nume.setCustomValidity(''); f.elements.an.setCustomValidity(''); },
  },
  camp('Nume', h('input', { name: 'nume', value: med?.nume ?? '', maxlength: '120', autocomplete: 'off', required: true })),
  h('fieldset', {}, h('legend', {}, 'La ce ajută (alegeți una sau mai multe)'), h('div', { class: 'pastile' }, vii(stare.nevoi).map((n) => h('label', {},
    h('input', { type: 'checkbox', name: 'nevoi', value: n.id, checked: med ? med.nevoi.includes(n.id) : n.id === nevoie }), h('span', {}, n.nume))))),
  h('fieldset', {}, h('legend', {}, 'Expiră în'), h('div', { class: 'doua' },
    h('select', { name: 'luna', 'aria-label': 'Luna expirării' }, optiuni([['', 'Luna'],
      ...Array.from({ length: 12 }, (_, i) => String(i + 1).padStart(2, '0')).map((l) => [l, l])], luna)),
    h('select', { name: 'an', 'aria-label': 'Anul expirării' }, optiuni([['', 'Anul'], ...[...ani].sort().map((a) => [a, a])], an)))),
  h('div', { class: 'doua' },
    camp('Câte aveți', h('input', { name: 'cant', type: 'number', inputmode: 'numeric', min: '0', max: '9999', step: '1', value: String(med?.cant ?? '') })),
    camp('Ce fel', h('select', { name: 'unitate' }, optiuni(Object.keys(UNITATI).map((u) => [u, u]), med?.unitate ?? 'comprimate')))),
  h('fieldset', {}, h('legend', {}, 'Pentru cine'), h('div', { class: 'pastile' }, PENTRU.map((p) => h('label', {},
    h('input', { type: 'radio', name: 'pentru', value: p, checked: p === (med?.pentru ?? PENTRU[0]) }), h('span', {}, p))))),
  camp('Substanța activă (opțional)', h('input', { name: 'substanta', value: med?.substanta ?? '', maxlength: '120', placeholder: 'de ex. ibuprofen 400 mg', autocomplete: 'off' })),
  camp('Unde îl țineți (opțional)', h('input', { name: 'loc', value: med?.loc ?? '', maxlength: '120', placeholder: 'de ex. sertarul din baie', autocomplete: 'off' })),
  camp('Notițe (opțional)', h('textarea', { name: 'note', rows: 2, maxLength: 500 }, med?.note ?? '')),
  h('div', { class: 'actiuni' },
    h('button', { type: 'submit', class: 'principal' }, 'Salvează'),
    med && h('button', {
      type: 'button', class: 'sterge',
      onclick: () => {
        fereastra.close();
        puneMed({ ...med, sters: true });
        mesaj(`${med.nume} a fost șters.`, 'Anulează', () => puneMed(med));
      },
    }, 'Șterge medicamentul')));
  deschide(med ? 'Modifică medicamentul' : 'Medicament nou', f);
}

function meniu() {
  const instalata = matchMedia('(display-mode: standalone)').matches || navigator.standalone;
  deschide('Opțiuni', h('div', { class: 'continut' },
    h('div', { class: 'actiuni' },
      h('button', { type: 'button', onclick: () => importNotite() }, 'Adaugă din notițe'),
      h('button', { type: 'button', onclick: editorNevoi }, 'Modifică nevoile'),
      h('button', { type: 'button', onclick: trimite }, 'Trimite lista pe alt telefon'),
      h('button', { type: 'button', onclick: () => $('fisier').click() }, 'Adaugă lista primită')),
    h('p', { class: 'sters' }, 'Lista stă doar pe acest telefon. Când adăugați o listă primită, cele două se unesc: la fiecare medicament rămâne ultima modificare. Trimiteți-o din când în când, ca să aveți și o copie de rezervă.'),
    !instalata && h('p', {}, 'Instalare pe iPhone: deschideți pagina în Safari, apăsați Partajare, apoi „Adaugă la ecranul principal”. Faceți asta înainte să adăugați medicamentele. Pe Android: meniul Chrome, apoi „Instalează aplicația”.'),
    h('p', { class: 'sters' }, 'Aplicația ține evidența, nu dă sfaturi medicale. Pentru doze, citiți prospectul sau întrebați medicul ori farmacistul.')));
}

function editorNevoi() {
  const pune = (n) => {
    const nou = { ...n, m: Date.now() };
    const i = stare.nevoi.findIndex((x) => x.id === n.id);
    if (i < 0) stare.nevoi.push(nou); else stare.nevoi[i] = nou;
    salveaza();
    deseneaza();
  };
  const exista = (nume, id) => vii(stare.nevoi).some((n) => n.id !== id && normal(n.nume) === normal(nume));
  const verifica = (c, id) => {
    const nume = c.value.trim();
    c.setCustomValidity(!nume ? 'Scrieți un nume.' : exista(nume, id) ? 'Aveți deja această nevoie.' : '');
    return c.reportValidity() && nume;
  };
  const curata = (e) => e.target.setCustomValidity('');
  const nou = h('input', { 'aria-label': 'Nevoie nouă', placeholder: 'Nevoie nouă', maxlength: '60', oninput: curata });
  deschide('Nevoi', h('form', {
    onsubmit: (e) => {
      e.preventDefault();
      // Enter într-un câmp de redenumire doar salvează numele.
      if (!nou.value && document.activeElement !== nou && e.submitter !== document.activeElement) { document.activeElement.blur(); return; }
      const nume = verifica(nou);
      if (nume) { pune({ id: crypto.randomUUID(), nume, sters: false }); editorNevoi(); }
    },
  },
  h('div', { class: 'rand' }, nou, h('button', { type: 'submit', class: 'principal' }, 'Adaugă')),
  vii(stare.nevoi).map((n) => h('div', { class: 'rand' },
    h('input', {
      value: n.nume, 'aria-label': `Numele nevoii ${n.nume}`, maxlength: '60', oninput: curata,
      onchange: (e) => { const nume = verifica(e.target, n.id); if (nume) pune({ ...n, nume }); },
    }),
    h('button', {
      type: 'button', class: 'sterge', 'aria-label': `Șterge ${n.nume}`,
      onclick: () => {
        const nr = vii(stare.med).filter((m) => m.nevoi.includes(n.id)).length;
        if (nr && !confirm(`Ștergeți „${n.nume}”? Medicamentele de aici (${nr}) rămân în listă.`)) return;
        pune({ ...n, sters: true });
        editorNevoi();
      },
    }, 'Șterge')))));
}

// ---------- Import din notițe ----------

function importNotite(text = '', eroare = '') {
  const zona = h('textarea', { 'aria-label': 'Textul notiței', rows: 7, placeholder: 'Nurofen\nSmecta - diaree\nPanadol exp 03/2027' });
  zona.value = text;
  const stareFisier = h('p', { class: eroare ? 'avertisment' : 'sters', role: 'status' }, eroare);
  // Fără „accept”: iPhone-ul ar ascunde unele fișiere, de ex. .md.
  const fisier = h('input', {
    type: 'file', hidden: true,
    onchange: async () => {
      const ales = fisier.files[0];
      if (!ales) return;
      stareFisier.className = 'sters';
      stareFisier.textContent = 'Citesc fișierul…';
      let continut;
      try {
        continut = await textDinFisier(ales);
      } catch (e) {
        if (!stareFisier.isConnected) return;
        importNotite(zona.value, e.message === 'internet' ? 'Pentru fișiere PDF e nevoie de internet. Conectați-vă și încercați din nou.'
          : 'Nu pot citi acest tip de fișier. Deschideți notița, copiați textul și lipiți-l aici.');
        return;
      }
      if (!stareFisier.isConnected) return;
      try { adaugaLista(citeste(continut)); return; } catch { /* nu e lista aplicației, deci e o notiță */ }
      arata(continut, 'În fișier nu este text, poate doar o poză sau scris de mână. Copiați textul din notiță și lipiți-l aici.');
    },
  });
  const arata = (continut, gol) => {
    const gasite = dinNotite(continut, stare);
    if (gasite.length) verificaNotite(gasite, continut);
    else importNotite(continut.trim(), gol);
  };
  deschide('Adaugă din notițe', h('form', {
    onsubmit: (e) => { e.preventDefault(); arata(zona.value, 'Lipiți întâi textul notiței.'); },
  },
  h('button', { type: 'button', onclick: () => fisier.click() }, 'Alege fișierul'), fisier, stareFisier,
  camp('Sau lipiți textul, câte un medicament pe rând', zona),
  h('button', { type: 'submit', class: 'principal' }, 'Continuă')));
}

function verificaNotite(gasite, text) {
  const buton = h('button', { type: 'submit', class: 'principal' });
  const numeNevoi = (ids) => vii(stare.nevoi).filter((n) => ids.includes(n.id)).map((n) => n.nume).join(', ');
  const randuri = gasite.map((g) => {
    const bifa = h('input', { type: 'checkbox', checked: g.ales, 'aria-label': `Adaugă ${g.nume}`, onchange: () => numara() });
    const nume = h('input', { value: g.nume, maxlength: '120', 'aria-label': 'Nume' });
    const detalii = [g.exista && 'Apare deja în listă', g.exp && `EXP ${arataExp(g.exp)}`, numeNevoi(g.nevoi), g.note].filter(Boolean).join(' · ');
    return { g, bifa, nume, el: h('div', { class: 'gasit' }, h('label', {}, bifa), h('div', {}, nume, detalii && h('p', { class: 'sters' }, detalii))) };
  });
  const alese = () => randuri.filter((r) => r.bifa.checked && r.nume.value.trim());
  const numara = () => { buton.disabled = !alese().length; buton.textContent = `Adaugă ${numar(alese().length)}`; };
  numara();
  deschide('Verificați lista', h('form', {
    oninput: numara,
    onsubmit: (e) => {
      e.preventDefault();
      const veche = stare;
      const noi = alese().map(({ g, nume }) => ({
        id: crypto.randomUUID(), nume: nume.value.trim(), substanta: '', cant: null, unitate: 'comprimate', exp: g.exp,
        pentru: PENTRU[0], nevoi: g.nevoi, loc: '', note: g.note, m: Date.now(), sters: false,
      }));
      if (!noi.length) return;
      stare = { ...stare, med: [...stare.med, ...noi] };
      if (!salveaza()) { stare = veche; return; }
      fereastra.close();
      const ruta = noi.some(stari.completat[1]) ? '#/stare/completat' : '#/toate';
      if (location.hash === ruta) deseneaza(); else location.hash = ruta;
      mesaj(`Am adăugat ${numar(noi.length)}.`);
    },
  },
  h('p', { class: 'sters' }, 'Debifați rândurile care nu sunt medicamente. Nevoile și datele le completați după aceea.'),
  randuri.map((r) => r.el),
  h('div', { class: 'actiuni lipit' }, buton,
    h('button', { type: 'button', class: 'simplu', onclick: () => importNotite(text) }, 'Înapoi la text'))));
}

// ---------- Schimbul de liste între telefoane ----------

async function trimite() {
  const nume = `medicamente-${new Date().toISOString().slice(0, 10)}.txt`;
  const fisier = new File([JSON.stringify(stare)], nume, { type: 'text/plain' });
  if (navigator.canShare?.({ files: [fisier] })) {
    try {
      await navigator.share({ files: [fisier] });
      return;
    } catch (e) {
      if (e.name === 'AbortError') return;
    }
  }
  const url = URL.createObjectURL(fisier);
  h('a', { href: url, download: nume }).click();
  setTimeout(() => URL.revokeObjectURL(url), 60000);
  fereastra.close();
  mesaj(`Am descărcat fișierul ${nume}.`);
}

function adaugaLista(primita) {
  const veche = stare;
  stare = uneste(stare, primita);
  fereastra.close();
  if (salveaza()) mesaj(`Listele sunt unite: aveți ${numar(vii(stare.med).length)}.`);
  else stare = veche;
  deseneaza();
}

$('fisier').addEventListener('change', async (e) => {
  const fisier = e.target.files[0];
  e.target.value = '';
  if (!fisier) return;
  let primita;
  try {
    primita = citeste(await fisier.text());
  } catch {
    fereastra.close();
    mesaj('Fișierul acesta nu este o listă trimisă din aplicație.');
    return;
  }
  adaugaLista(primita);
});

$('adauga').addEventListener('click', () => {
  const [, fel, id] = location.hash.split('/');
  formular(null, fel === 'nevoie' ? decodeURIComponent(id) : undefined);
});
fereastra.addEventListener('close', () => fereastra.replaceChildren());
addEventListener('hashchange', () => { termen = ''; deseneaza(); });
addEventListener('storage', (e) => { if (e.key === CHEIE) { incarca(); deseneaza(); } });
// Aplicația poate rămâne deschisă zile întregi; termenele se recalculează la revenire.
document.addEventListener('visibilitychange', () => { if (!document.hidden) deseneaza(); });

incarca();
deseneaza();
if (stricata) mesaj('Lista salvată nu poate fi citită. O păstrez separat; adăugați copia de rezervă din Opțiuni.');
navigator.storage?.persist?.();
if ('serviceWorker' in navigator) navigator.serviceWorker.register('sw.js');
