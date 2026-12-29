import test from 'node:test';
import assert from 'node:assert/strict';
import { cantitate, cauta, citeste, ordoneaza, stareExpirare, stareNoua, uneste, vii } from '../date.js';

const med = (id, x = {}) => ({ id, nume: id, substanta: '', cant: 5, unitate: 'comprimate', exp: '', pentru: 'Copii', nevoi: [], loc: '', note: '', m: 1, sters: false, ...x });
const cu = (...m) => ({ ...stareNoua(), med: m });

test('expirarea: bun până la sfârșitul lunii', () => {
  assert.equal(stareExpirare('2027-03', new Date(2027, 2, 31, 23)), 'curand');
  assert.equal(stareExpirare('2027-03', new Date(2027, 3, 1)), 'expirat');
  assert.equal(stareExpirare('2027-01', new Date(2026, 11, 29)), 'curand');
  assert.equal(stareExpirare('2027-03', new Date(2026, 11, 29)), 'bun');
  assert.equal(stareExpirare(''), 'necunoscut');
});

test('cantități în română', () => {
  assert.deepEqual([1, 2, 19, 20, 101, 120].map((n) => cantitate(n, 'comprimate')),
    ['1 comprimat', '2 comprimate', '19 comprimate', '20 de comprimate', '101 comprimate', '120 de comprimate']);
});

test('căutare fără diacritice, inclusiv după nevoie', () => {
  const s = cu(med('Nurofen', { nevoi: ['febra'] }), med('Smecta', { nevoi: ['diaree'] }));
  assert.deepEqual(cauta(s, 'FEBRA').map((m) => m.id), ['Nurofen']);
  assert.deepEqual(cauta(s, 'nuro febră').map((m) => m.id), ['Nurofen']);
});

test('ordinea: expiră primul sus, terminate și expirate jos', () => {
  const l = [med('vechi', { exp: '2020-01' }), med('gata', { cant: 0, exp: '2027-02' }), med('tarziu', { exp: '2029-01' }), med('devreme', { exp: '2027-06' })];
  assert.deepEqual(ordoneaza(l, new Date(2026, 11, 29)).map((m) => m.id), ['devreme', 'tarziu', 'gata', 'vechi']);
});

test('unirea: ultima modificare câștigă, și la ștergere, în orice sens', () => {
  const a = cu(med('x', { cant: 3, m: 5 }), med('y', { sters: true, m: 9 }), med('doarA'));
  const b = cu(med('x', { cant: 8, m: 2 }), med('y', { m: 4 }), med('doarB'));
  for (const u of [uneste(a, b), uneste(b, a)]) {
    assert.deepEqual(vii(u.med).map((m) => m.id).sort(), ['doarA', 'doarB', 'x']);
    assert.equal(u.med.find((m) => m.id === 'x').cant, 3);
    assert.equal(u.nevoi.length, stareNoua().nevoi.length);
  }
});

test('unirea: aceeași nevoie creată pe două telefoane devine una', () => {
  const a = cu(med('p', { nevoi: ['n1'] })); a.nevoi.push({ id: 'n1', nume: 'Migrenă', m: 3, sters: false });
  const b = cu(med('q', { nevoi: ['n2'] })); b.nevoi.push({ id: 'n2', nume: 'migrena', m: 4, sters: false });
  for (const u of [uneste(a, b), uneste(b, a)]) assert.deepEqual(u.med.map((m) => m.nevoi), [['n1'], ['n1']]);
});

test('citirea: respinge fișiere străine și curăță valorile greșite', () => {
  assert.throws(() => citeste('{"a":1}'));
  assert.throws(() => citeste('salut'));
  const s = cu(med('x', { cant: -2, exp: '2027-13', unitate: 'toString', nevoi: null }), { id: 7 });
  const [m] = citeste(JSON.stringify(s)).med;
  assert.deepEqual([m.cant, m.exp, m.unitate, m.nevoi], [null, '', 'comprimate', []]);
  const bun = cu(med('ok', { exp: '2027-05', nevoi: ['tuse'] }));
  assert.deepEqual(citeste(JSON.stringify(bun)), bun);
});
