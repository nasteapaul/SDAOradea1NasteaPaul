"""Prețuri pentru semnale: lumânări publice Binance (aceleași date ca în backtest).

Nu are nevoie de cont sau cheie. Se ignoră bara care nu s-a închis încă.
"""
from __future__ import annotations

import json
import time
import urllib.parse
import urllib.request

import pandas as pd

HOSTS = ['https://api.binance.com', 'https://data-api.binance.vision']


def _get(path: str, params: dict, timeout=20):
    last = None
    for host in HOSTS:
        url = f'{host}{path}?{urllib.parse.urlencode(params)}'
        try:
            req = urllib.request.Request(url, headers={'User-Agent': 'ibkr-bot/1.0'})
            with urllib.request.urlopen(req, timeout=timeout) as r:
                return json.loads(r.read().decode())
        except Exception as e:  # încearcă următorul host
            last = e
    raise RuntimeError(f'Nu pot descărca prețurile de la Binance: {last}')


def klines(symbol: str, interval: str, bars: int, now_ms: int | None = None, fetch=_get) -> pd.DataFrame:
    """Ultimele `bars` lumânări închise. interval: '4h' sau '1d'."""
    now_ms = now_ms or int(time.time() * 1000)
    rows, end = [], now_ms
    while len(rows) < bars + 1:
        batch = fetch('/api/v3/klines', dict(symbol=symbol, interval=interval, limit=1000, endTime=end))
        if not batch:
            break
        rows = batch + rows
        end = batch[0][0] - 1
        if len(batch) < 1000:
            break
    seen, uniq = set(), []
    for r in rows:
        if r[0] not in seen:
            seen.add(r[0])
            uniq.append(r)
    uniq.sort(key=lambda r: r[0])
    uniq = [r for r in uniq if r[6] < now_ms]          # doar bare închise
    d = pd.DataFrame([[r[0], *map(float, r[1:6])] for r in uniq[-bars:]], columns=['t', 'o', 'h', 'l', 'c', 'v'])
    d.index = pd.to_datetime(d.pop('t'), unit='ms')
    return d


def load_bars(symbols, bars_4h=2000, bars_1d=600, fetch=_get) -> dict:
    out = {}
    for s in symbols:
        d4 = klines(s, '4h', bars_4h, fetch=fetch)
        d1 = klines(s, '1d', bars_1d, fetch=fetch)
        if len(d4) < 800 or len(d1) < 300:
            raise RuntimeError(f'Prea puține date pentru {s}: {len(d4)} bare 4h, {len(d1)} zilnice')
        out[s] = (d4, d1)
    return out
