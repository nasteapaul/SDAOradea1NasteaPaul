// Logica aplicației, fără interfață: stare, termene de expirare, căutare, unire a două liste.

export const NEVOI_IMPLICITE = [
  ['durere', 'Durere'], ['febra', 'Febră'], ['raceala', 'Răceală și gripă'], ['tuse', 'Tuse'],
  ['gat', 'Durere în gât'], ['nas', 'Nas înfundat'], ['alergii', 'Alergii'], ['stomac', 'Stomac și digestie'],
  ['diaree', 'Diaree'], ['rani', 'Răni și arsuri'], ['piele', 'Piele'], ['ochi-urechi', 'Ochi și urechi'],
  ['vitamine', 'Vitamine'], ['cronic', 'Tratament zilnic'],
];

export const UNITATI = {
  comprimate: 'comprimat', capsule: 'capsulă', plicuri: 'plic', flacoane: 'flacon', tuburi: 'tub',
  fiole: 'fiolă', supozitoare: 'supozitor', bucăți: 'bucată',
};

export const PENTRU = ['Toată familia', 'Adulți', 'Copii'];

// Nevoile implicite au m=0 și id fix, ca să fie aceleași pe toate telefoanele.
export const stareNoua = () => ({
  v: 1, med: [], nevoi: NEVOI_IMPLICITE.map(([id, nume]) => ({ id, nume, m: 0, sters: false })),
});

export const normal = (s) => s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().trim();

export function cantitate(n, unitate) {
  if (n === 1) return `1 ${UNITATI[unitate]}`;
  const rest = n % 100;
  const de = n >= 20 && (rest === 0 || rest >= 20);
  return `${n} ${de ? 'de ' : ''}${unitate}`;
}

// „EXP 03/2027” înseamnă bun până la sfârșitul lunii martie 2027.
export function stareExpirare(exp, azi = new Date()) {
  if (!exp) return 'necunoscut';
  const [an, luna] = exp.split('-').map(Number);
  const luni = (an - azi.getFullYear()) * 12 + (luna - 1 - azi.getMonth());
  return luni < 0 ? 'expirat' : luni <= 2 ? 'curand' : 'bun';
}

export const vii = (lista) => lista.filter((x) => !x.sters);

export function nevoiAle(med, stare) {
  return vii(stare.nevoi).filter((n) => med.nevoi.includes(n.id));
}

export function cauta(stare, text) {
  const cuvinte = normal(text).split(/\s+/).filter(Boolean);
  return vii(stare.med).filter((m) => {
    const fan = normal([m.nume, m.substanta, m.loc, m.note, ...nevoiAle(m, stare).map((n) => n.nume)].join(' '));
    return cuvinte.every((c) => fan.includes(c));
  });
}

// Cele bune primele, de la cel care expiră cel mai repede; cele terminate și expirate la urmă.
export function ordoneaza(lista, azi = new Date()) {
  const rang = (m) => (stareExpirare(m.exp, azi) === 'expirat' ? 2 : m.cant === 0 ? 1 : 0);
  return [...lista].sort((a, b) => rang(a) - rang(b)
    || (a.exp || '9999').localeCompare(b.exp || '9999') || a.nume.localeCompare(b.nume, 'ro'));
}

const text = (x, max = 500) => (typeof x === 'string' ? x.slice(0, max) : '');
const timp = (x) => (Number.isFinite(x) && x >= 0 ? x : 0);

// Verifică și curăță o listă venită dintr-un fișier. Aruncă eroare dacă nu este a aplicației.
export function citeste(json) {
  const d = JSON.parse(json);
  if (d?.v !== 1 || !Array.isArray(d.med) || !Array.isArray(d.nevoi)) throw new Error('format necunoscut');
  const bune = (l) => l.filter((x) => x && typeof x.id === 'string' && x.id && text(x.nume).trim());
  return {
    v: 1,
    nevoi: bune(d.nevoi).map((n) => ({ id: n.id, nume: text(n.nume, 60), m: timp(n.m), sters: n.sters === true })),
    med: bune(d.med).map((m) => ({
      id: m.id, nume: text(m.nume, 120), substanta: text(m.substanta, 120),
      cant: Number.isInteger(m.cant) && m.cant >= 0 ? m.cant : null,
      unitate: Object.hasOwn(UNITATI, m.unitate) ? m.unitate : 'comprimate',
      exp: /^\d{4}-(0[1-9]|1[0-2])$/.test(m.exp) ? m.exp : '',
      pentru: PENTRU.includes(m.pentru) ? m.pentru : PENTRU[0],
      nevoi: Array.isArray(m.nevoi) ? m.nevoi.filter((x) => typeof x === 'string') : [],
      loc: text(m.loc, 120), note: text(m.note), m: timp(m.m), sters: m.sters === true,
    })),
  };
}

function unesteListe(a, b) {
  const rez = new Map(a.map((x) => [x.id, x]));
  for (const x of b) if (!rez.has(x.id) || x.m > rez.get(x.id).m) rez.set(x.id, x);
  return [...rez.values()];
}

// Pentru fiecare medicament câștigă ultima modificare, inclusiv ștergerile.
export function uneste(a, b) {
  let nevoi = unesteListe(a.nevoi, b.nevoi);
  let med = unesteListe(a.med, b.med);
  // Aceeași nevoie creată separat pe două telefoane devine una singură.
  const pastrate = new Map();
  const inlocuit = new Map();
  for (const n of [...vii(nevoi)].sort((x, y) => x.m - y.m || (x.id < y.id ? -1 : 1))) {
    const cheie = normal(n.nume);
    if (pastrate.has(cheie)) inlocuit.set(n.id, pastrate.get(cheie));
    else pastrate.set(cheie, n.id);
  }
  if (inlocuit.size) {
    nevoi = nevoi.filter((n) => !inlocuit.has(n.id));
    med = med.map((m) => ({ ...m, nevoi: [...new Set(m.nevoi.map((id) => inlocuit.get(id) ?? id))] }));
  }
  return { v: 1, nevoi, med };
}
