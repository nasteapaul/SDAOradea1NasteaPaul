"""O rundă completă cu un IBKR fals: verifică planul, execuțiile, registrul și siguranțele."""
import os
import sys
import tomllib
from types import SimpleNamespace

import pytest

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, ROOT)
from bot import broker, data, main  # noqa: E402
from bot.ledger import Ledger  # noqa: E402
from tests.test_bot import synth  # noqa: E402

PRICES = {'QBTC': 50000.0, 'QETH': 3000.0, 'QSOL': 100.0}
MULT = {'QBTC': 0.01, 'QETH': 0.1, 'QSOL': 1.0}


class FakeBroker:
    instances = []
    account_pos = {}
    accounts = ['DU1234567']

    def __init__(self, host, port, cid):
        self.orders, self.account = [], ''
        self.pos = FakeBroker.account_pos
        self.ib = SimpleNamespace(qualifyContracts=lambda *a: a)
        FakeBroker.instances.append(self)

    def connect(self):
        if any(not a.startswith('DU') for a in self.accounts):
            raise broker.NotPaperAccount('live')
        self.account = self.accounts[0]

    def close(self):
        pass

    def future(self, sym, exch, min_days):
        return SimpleNamespace(conId=hash(sym) % 10000, localSymbol=sym + 'Z6', symbol=sym), MULT[sym], 1.0

    def price(self, c):
        return PRICES[c.symbol]

    def positions(self):
        return {k: (v, 0.0) for k, v in self.pos.items()}

    def execute(self, c, qty, kind, tif='IOC'):
        self.orders.append((c.symbol, qty))
        self.pos[c.conId] = self.pos.get(c.conId, 0) + qty
        return qty, PRICES[c.symbol], 0.85 * abs(qty), 'Filled'


@pytest.fixture
def env(tmp_path, monkeypatch):
    cfg = tomllib.load(open(os.path.join(ROOT, 'config.example.toml'), 'rb'))
    monkeypatch.setattr(main, 'STATE', str(tmp_path))
    monkeypatch.setattr(main, 'ROOT', str(tmp_path))
    monkeypatch.setattr(broker, 'Broker', FakeBroker)
    trends = {'BTCUSDT': -0.003, 'ETHUSDT': 0.003, 'SOLUSDT': 0.0}
    monkeypatch.setattr(data, 'load_bars', lambda syms: {s: synth(seed=i, drift=trends[s]) for i, s in enumerate(syms)})
    FakeBroker.instances.clear()
    FakeBroker.accounts = ['DU1234567']
    FakeBroker.account_pos = {}
    return cfg, tmp_path


def test_dry_run_sends_nothing(env):
    cfg, tmp = env
    main.one_round(cfg, execute=False)
    assert FakeBroker.instances[-1].orders == []


def test_round_trades_and_records(env):
    cfg, tmp = env
    main.one_round(cfg, execute=True)
    orders = dict(FakeBroker.instances[-1].orders)
    assert orders['QBTC'] < 0 and orders['QETH'] > 0      # short pe trend descendent, long pe ascendent
    led = Ledger.load(str(tmp / 'registru.json'), 0)
    assert led.pos['BTCUSDT'].qty == orders['QBTC']
    assert led.fees > 0
    assert (tmp / 'tranzactii.csv').exists() and (tmp / 'capital.csv').exists()
    # a doua rundă cu aceleași semnale nu mai tranzacționează (doar diferențele)
    main.one_round(cfg, execute=True)
    assert FakeBroker.instances[-1].orders == []


def test_exposure_respects_budget(env):
    cfg, tmp = env
    main.one_round(cfg, execute=True)
    per = cfg['buget']['ron'] / cfg['buget']['ron_pe_usd'] / 3
    for sym, q in FakeBroker.instances[-1].orders:
        assert abs(q) * PRICES[sym] * MULT[sym] <= per * cfg['risc']['expunere_maxima_pe_moneda'] * 1.01


def test_stop_file_flattens(env):
    cfg, tmp = env
    main.one_round(cfg, execute=True)
    first = dict(FakeBroker.instances[-1].orders)
    (tmp / 'STOP').write_text('x')
    main.one_round(cfg, execute=True)
    second = dict(FakeBroker.instances[-1].orders)
    for k, v in first.items():
        assert second[k] == -v                              # fiecare poziție închisă complet


def test_crypto_mode_never_shorts(env):
    cfg, tmp = env
    cfg['ibkr']['mod'] = 'crypto'
    FakeBroker.crypto = lambda self, sym, exch: (SimpleNamespace(conId=hash(sym) % 999, localSymbol=sym, symbol='Q' + sym), 1.0, 0.0001)
    PRICES.update({'QBTC': 50000.0})
    main.one_round(cfg, execute=True)
    assert all(q > 0 for _, q in FakeBroker.instances[-1].orders)


def test_refuses_live_account(env):
    cfg, tmp = env
    FakeBroker.accounts = ['U7654321']
    with pytest.raises(broker.NotPaperAccount):
        main.one_round(cfg, execute=True)


def test_real_broker_refuses_live_account():
    """Verificarea din codul real, nu din cel fals."""
    b = object.__new__(broker.Broker)
    calls = []
    b.ib = SimpleNamespace(connect=lambda *a, **k: None, managedAccounts=lambda: ['DU111', 'U222'],
                           disconnect=lambda: calls.append('off'), reqMarketDataType=lambda t: None)
    b.host, b.port, b.client_id, b.account, b.min_tick = 'h', 1, 1, '', {}
    with pytest.raises(broker.NotPaperAccount):
        b.connect()
    assert calls == ['off']
    b.ib.managedAccounts = lambda: ['DU111']
    b.connect()
    assert b.account == 'DU111'
