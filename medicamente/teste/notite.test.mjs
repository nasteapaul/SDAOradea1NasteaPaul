import test from 'node:test';
import assert from 'node:assert/strict';
import { dinNotite } from '../notite.js';
import { stareNoua } from '../date.js';

const scurt = (t, s = stareNoua()) => dinNotite(t, s).map((x) => [x.nume, x.exp, x.nevoi.join('+'), x.note, x.ales]);

test('marcaje de listă, titluri și rânduri goale', () => {
  assert.deepEqual(scurt('# Medicamente\n\n- [ ] Nurofen\n• Smecta\n3. Coldrex\n\\- **No-Spa** 40 mg\nCo-Trimoxazol\n---').map((x) => [x[0], x[4]]),
    [['Medicamente', false], ['Nurofen', true], ['Smecta', true], ['Coldrex', true], ['No-Spa 40 mg', true], ['Co-Trimoxazol', true]]);
});

test('termene de expirare', () => {
  const t = (l) => scurt(`${l}\nX`)[0].slice(0, 2);
  assert.deepEqual(t('Nurofen exp 03/2027'), ['Nurofen', '2027-03']);
  assert.deepEqual(t('Nurofen (exp. 3.27)'), ['Nurofen', '2027-03']);
  assert.deepEqual(t('Nurofen, expiră în martie 2027'), ['Nurofen', '2027-03']);
  assert.deepEqual(t('Nurofen 400 mg 15.03.2027'), ['Nurofen 400 mg', '2027-03']);
  assert.deepEqual(t('Nurofen 2027-03-15'), ['Nurofen', '2027-03']);
  assert.deepEqual(t('Prestarium 5/10'), ['Prestarium 5/10', '']);
  assert.deepEqual(t('Exparel 13/2027'), ['Exparel 13/2027', '']);
});

test('nevoi multiple, din rând și din titlul de secțiune', () => {
  assert.deepEqual(scurt('Nurofen - durere, febra\nStrepsils: durere în gât\nFebră și răceală:\nColdrex\nAltele:\nSmecta - 10 plicuri'), [
    ['Nurofen', '', 'durere+febra', 'durere, febra', true], ['Strepsils', '', 'gat', 'durere în gât', true],
    ['Coldrex', '', 'febra+raceala', '', true], ['Altele', '', '', '', false], ['Smecta', '', '', '10 plicuri', true]]);
});

test('un singur rând cu virgule; cele existente rămân nebifate', () => {
  const s = stareNoua(); s.med.push({ id: 'a', nume: 'Smectă', sters: false });
  assert.deepEqual(scurt('Nurofen, smecta, Coldrex, nurofen', s).map((x) => [x[0], x[4]]),
    [['Nurofen', true], ['smecta', false], ['Coldrex', true], ['nurofen', false]]);
  assert.deepEqual(dinNotite(' \n--\n', s), []);
});
