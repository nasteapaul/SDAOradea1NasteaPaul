"""Ansamblul de trend long/short testat pe 2022-2026.

Aceleași reguli ca în backtest: 10 semnale pe 4 ore și 8 semnale zilnice,
mediate pe fiecare monedă, apoi scalate după volatilitate (țintă 40%/an, plafon 3x).
Funcțiile primesc DataFrame-uri cu coloanele o, h, l, c și index de timp (începutul barei, UTC).
"""
from __future__ import annotations

import numpy as np
import pandas as pd

BARS_YR_4H = 6 * 365


def s_ema(d, f=20, s=100, ls=1):
    a = d.c.ewm(span=f, adjust=False).mean()
    b = d.c.ewm(span=s, adjust=False).mean()
    return pd.Series(np.where(a > b, 1.0, -1.0 if ls else 0.0), index=d.index)


def s_tsmom(d, n=100, ls=1):
    r = d.c / d.c.shift(n) - 1
    w = np.where(r > 0, 1.0, -1.0 if ls else 0.0)
    w[np.isnan(r.values)] = 0
    return pd.Series(w, index=d.index)


def s_donch(d, n=55, m=20, ls=1):
    hi = d.h.rolling(n).max().shift(1).values
    lo = d.l.rolling(n).min().shift(1).values
    xhi = d.h.rolling(m).max().shift(1).values
    xlo = d.l.rolling(m).min().shift(1).values
    c = d.c.values
    w = np.zeros(len(d))
    pos = 0.0
    for i in range(len(d)):
        if pos == 0:
            if c[i] > hi[i]:
                pos = 1.0
            elif ls and c[i] < lo[i]:
                pos = -1.0
        elif pos > 0 and c[i] < xlo[i]:
            pos = 0.0
        elif pos < 0 and c[i] > xhi[i]:
            pos = 0.0
        w[i] = pos
    return pd.Series(w, index=d.index)


def atr(d, n=14):
    pc = d.c.shift(1)
    tr = pd.concat([d.h - d.l, (d.h - pc).abs(), (d.l - pc).abs()], axis=1).max(axis=1)
    return tr.ewm(alpha=1 / n, adjust=False).mean()


def s_chand(d, n=22, k=3.0, ls=1):
    A = atr(d, n).values
    c = d.c.values
    hh = d.h.rolling(n).max().values
    ll = d.l.rolling(n).min().values
    w = np.zeros(len(d))
    pos = 0.0
    stop = np.nan
    for i in range(n, len(d)):
        if pos > 0 and c[i] < stop:
            pos = 0.0
        if pos < 0 and c[i] > stop:
            pos = 0.0
        if pos == 0:
            if c[i] > hh[i - 1]:
                pos, stop = 1.0, c[i] - k * A[i]
            elif ls and c[i] < ll[i - 1]:
                pos, stop = -1.0, c[i] + k * A[i]
        elif pos > 0:
            stop = max(stop, c[i] - k * A[i])
        else:
            stop = min(stop, c[i] + k * A[i])
        w[i] = pos
    return pd.Series(w, index=d.index)


FN = {'ema': s_ema, 'tsmom': s_tsmom, 'donch': s_donch, 'chand': s_chand}

CFG_4H = [('ema', dict(f=10, s=100)), ('ema', dict(f=20, s=100)), ('ema', dict(f=20, s=200)), ('ema', dict(f=50, s=200)),
          ('tsmom', dict(n=50)), ('tsmom', dict(n=100)), ('tsmom', dict(n=200)),
          ('donch', dict(n=55, m=20)), ('donch', dict(n=100, m=20)), ('chand', dict(n=22, k=3.0))]
CFG_1D = [('ema', dict(f=10, s=50)), ('ema', dict(f=20, s=100)),
          ('tsmom', dict(n=24)), ('tsmom', dict(n=50)), ('tsmom', dict(n=100)),
          ('donch', dict(n=20, m=10)), ('donch', dict(n=55, m=20)), ('chand', dict(n=22, k=3.0))]


def daily_to_4h(wd: pd.Series, idx: pd.DatetimeIndex) -> pd.Series:
    """Semnalul zilei D e cunoscut la închiderea zilei: îl aplicăm din bara de 4h care începe la D+20h."""
    return wd.set_axis(wd.index + pd.Timedelta(hours=20)).reindex(idx, method='ffill').fillna(0.0)


def ensemble(d4: pd.DataFrame, d1: pd.DataFrame, long_short: bool = True) -> pd.Series:
    ls = 1 if long_short else 0
    ws = [FN[n](d4, ls=ls, **p) for n, p in CFG_4H]
    ws += [daily_to_4h(FN[n](d1, ls=ls, **p), d4.index) for n, p in CFG_1D]
    return sum(ws) / len(ws)


def vol_scale(d4: pd.DataFrame, target: float = 0.4, cap: float = 3.0, look: int = 180) -> pd.Series:
    rv = d4.c.pct_change().rolling(look).std() * np.sqrt(BARS_YR_4H)
    return (target / rv).clip(upper=cap).fillna(0.0)


def weights(d4: pd.DataFrame, d1: pd.DataFrame, long_short=True, vol_target=0.4, cap=3.0) -> pd.Series:
    """Expunerea țintă pe bară, ca multiplu din capitalul alocat acestei monede (înainte de levier)."""
    return ensemble(d4, d1, long_short) * vol_scale(d4, vol_target, cap)


def latest_targets(bars: dict, long_short=True, vol_target=0.4, cap=3.0) -> dict:
    """bars: {simbol: (d4, d1)} doar cu bare închise. Întoarce {simbol: (expunere, ora barei, preț)}."""
    out = {}
    for sym, (d4, d1) in bars.items():
        w = weights(d4, d1, long_short, vol_target, cap)
        out[sym] = (float(w.iloc[-1]), d4.index[-1], float(d4.c.iloc[-1]))
    return out
