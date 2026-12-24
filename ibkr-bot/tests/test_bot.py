import os
import sys

import numpy as np
import pandas as pd
import pytest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
from bot import data, strategy  # noqa: E402
from bot.ledger import Ledger, plan_orders  # noqa: E402


def synth(n4=2000, seed=1, drift=0.0):
    rng = np.random.default_rng(seed)
    r = rng.normal(drift, 0.01, n4)
    c = 50000 * np.exp(np.cumsum(r))
    idx = pd.date_range('2025-01-01', periods=n4, freq='4h')
    o = np.r_[c[0], c[:-1]]
    d4 = pd.DataFrame({'o': o, 'h': np.maximum(o, c) * 1.002, 'l': np.minimum(o, c) * 0.998, 'c': c, 'v': 1.0}, index=idx)
    d1 = d4.resample('1D').agg({'o': 'first', 'h': 'max', 'l': 'min', 'c': 'last', 'v': 'sum'}).dropna()
    return d4, d1


def test_weights_bounded_and_trend_sign():
    up4, up1 = synth(drift=0.003)
    dn4, dn1 = synth(drift=-0.003)
    wu = strategy.weights(up4, up1)
    wd = strategy.weights(dn4, dn1)
    assert wu.abs().max() <= 3.0 + 1e-9 and wd.abs().max() <= 3.0 + 1e-9
    assert wu.iloc[-1] > 0 and wd.iloc[-1] < 0
    lo = strategy.weights(dn4, dn1, long_short=False)
    assert (lo >= 0).all()


def test_no_lookahead():
    """Schimbarea viitorului nu are voie să schimbe semnalul de azi."""
    d4, d1 = synth(seed=3)
    w = strategy.weights(d4, d1)
    cut = 1500
    t = d4.index[cut]
    d4b = d4.copy()
    d4b.iloc[cut + 1:, :4] *= 1.5
    d1b = d4b.resample('1D').agg({'o': 'first', 'h': 'max', 'l': 'min', 'c': 'last', 'v': 'sum'}).dropna()
    wb = strategy.weights(d4b, d1b)
    assert w.loc[:t].equals(wb.loc[:t])


def test_daily_signal_waits_for_day_close():
    idx = pd.date_range('2025-01-01', periods=12, freq='4h')
    wd = pd.Series([0.0, 1.0], index=pd.to_datetime(['2025-01-01', '2025-01-02']))
    m = strategy.daily_to_4h(wd, idx)
    assert m.loc['2025-01-01 16:00'] == 0.0      # ziua 1 nu e închisă încă
    assert m.loc['2025-01-01 20:00'] == 0.0      # semnalul zilei 1 (=0) devine valabil acum
    assert m.loc['2025-01-02 16:00'] == 0.0
    assert m.loc['2025-01-02 20:00'] == 1.0      # semnalul zilei 2 abia după închiderea ei


def test_ledger_long_short_and_reversal():
    L = Ledger(start_usd=1000)
    L.fill('BTC', 2, 100, fee=1)            # long 2 la 100
    L.fill('BTC', 1, 130, fee=1)            # mărește: medie 110
    assert L.pos['BTC'].avg == pytest.approx(110)
    L.fill('BTC', -1, 120, fee=1)           # închide 1: +10
    assert L.realized == pytest.approx(10)
    L.fill('BTC', -4, 90, fee=1)            # închide 2 (-40) și deschide short 2 la 90
    assert L.realized == pytest.approx(-30)
    assert L.pos['BTC'].qty == pytest.approx(-2) and L.pos['BTC'].avg == pytest.approx(90)
    assert L.equity({'BTC': 80}) == pytest.approx(1000 - 30 - 4 + 20)
    L.fill('ETH', 3, 10, fee=0, mult=5)     # futures cu multiplicator
    assert L.unrealized({'BTC': 90, 'ETH': 11}) == pytest.approx(15)


def test_ledger_roundtrip(tmp_path):
    L = Ledger(start_usd=500)
    L.fill('SOL', 1.5, 20, fee=0.5, mult=1, con_id=7, local='SOL')
    p = tmp_path / 'r.json'
    L.save(str(p))
    M = Ledger.load(str(p), 0)
    assert M.start_usd == 500 and M.pos['SOL'].qty == 1.5 and M.pos['SOL'].con_id == 7


def test_plan_orders_steps_and_deadband():
    prices = {'A': 100.0, 'B': 50.0, 'C': 10.0}
    mults = {'A': 1.0, 'B': 10.0, 'C': 1.0}
    steps = {'A': 0.01, 'B': 1.0, 'C': 0.1}
    hold = {'A': 0.0, 'B': 2.0, 'C': 5.0}
    tgt = {'A': 330.0, 'B': -1000.0, 'C': 52.0}
    plan = plan_orders(tgt, hold, prices, mults, steps, min_trade_frac=0.15, sleeve_per_sym=400)
    assert plan['A'] == pytest.approx(3.3)
    assert plan['B'] == pytest.approx(-4.0)            # de la +2 la -2 contracte
    assert 'C' not in plan                            # schimbare de 2 USD: sub prag
    flat = plan_orders({'C': 0.0}, {'C': 5.0}, prices, mults, steps, 0.15, 400)
    assert flat['C'] == pytest.approx(-5.0)           # închiderea completă trece de prag


def test_klines_pagination_and_open_bar_dropped():
    H = 4 * 3600_000
    t0 = 1_700_000_000_000 // H * H
    allrows = [[t0 + i * H, '1', '2', '0.5', str(1 + i), '1', t0 + (i + 1) * H - 1] for i in range(2500)]
    now = allrows[-1][0] + 1000                      # ultima bară încă deschisă

    def fake(path, p):
        rows = [r for r in allrows if r[0] <= p['endTime']]
        return rows[-p['limit']:]
    d = data.klines('X', '4h', 2000, now_ms=now, fetch=fake)
    assert len(d) == 2000
    assert d.index.is_monotonic_increasing and not d.index.duplicated().any()
    assert d.c.iloc[-1] == 2499.0                    # bara 2500 (deschisă) a fost scoasă
