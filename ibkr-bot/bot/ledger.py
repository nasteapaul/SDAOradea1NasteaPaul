"""Contabilitatea „coșului” botului, separată de restul contului demo.

Contul demo IBKR are de obicei 1.000.000 USD virtuali. Botul tranzacționează doar
bugetul din config (de exemplu 5.000 RON) și își ține singur evidența:
capital = start + profit realizat - comisioane + profit nerealizat.
"""
from __future__ import annotations

import json
import os
from dataclasses import dataclass, field, asdict


@dataclass
class Pos:
    qty: float = 0.0          # contracte sau monede; negativ = short
    avg: float = 0.0          # preț mediu de intrare
    mult: float = 1.0         # multiplicatorul contractului (1 la crypto spot)
    con_id: int = 0
    local: str = ''           # ex. numele contractului futures


@dataclass
class Ledger:
    start_usd: float
    realized: float = 0.0
    fees: float = 0.0
    pos: dict = field(default_factory=dict)
    day: str = ''
    day_start: float = 0.0
    halted_day: str = ''

    # ---------- persistență ----------
    @classmethod
    def load(cls, path: str, start_usd: float) -> 'Ledger':
        if os.path.exists(path):
            with open(path) as f:
                raw = json.load(f)
            led = cls(**{k: v for k, v in raw.items() if k != 'pos'})
            led.pos = {k: Pos(**v) for k, v in raw.get('pos', {}).items()}
            return led
        return cls(start_usd=start_usd)

    def save(self, path: str):
        tmp = path + '.tmp'
        with open(tmp, 'w') as f:
            json.dump({**{k: v for k, v in asdict(self).items() if k != 'pos'},
                       'pos': {k: asdict(v) for k, v in self.pos.items()}}, f, indent=2)
        os.replace(tmp, path)

    # ---------- calcule ----------
    def fill(self, sym: str, qty: float, price: float, fee: float, mult: float = 1.0, con_id: int = 0, local: str = ''):
        """Înregistrează o execuție. qty pozitiv = cumpărare, negativ = vânzare."""
        p = self.pos.setdefault(sym, Pos(mult=mult, con_id=con_id, local=local))
        p.mult, p.con_id, p.local = mult, con_id or p.con_id, local or p.local
        self.fees += abs(fee)
        if p.qty == 0 or (p.qty > 0) == (qty > 0):           # deschide sau mărește
            new = p.qty + qty
            p.avg = (p.avg * p.qty + price * qty) / new if new else 0.0
            p.qty = new
            return
        close = min(abs(qty), abs(p.qty)) * (1 if qty > 0 else -1)   # partea care închide
        self.realized += (p.avg - price) * close * p.mult
        p.qty += close
        rest = qty - close
        if abs(p.qty) < 1e-12:
            p.qty, p.avg = 0.0, 0.0
        if abs(rest) > 1e-12:                                  # inversare de direcție
            p.qty, p.avg = rest, price

    def unrealized(self, marks: dict) -> float:
        return sum((marks.get(s, p.avg) - p.avg) * p.qty * p.mult for s, p in self.pos.items() if p.qty)

    def equity(self, marks: dict) -> float:
        return self.start_usd + self.realized - self.fees + self.unrealized(marks)

    def new_day(self, today: str, equity: float):
        if today != self.day:
            self.day, self.day_start = today, equity


def plan_orders(targets_usd: dict, holdings: dict, prices: dict, mults: dict, steps: dict,
                min_trade_frac: float, sleeve_per_sym: float) -> dict:
    """Câte unități să cumpere/vândă pe fiecare simbol.

    targets_usd: expunerea dorită în USD (negativ = short).
    holdings: cantitatea deținută acum pe fiecare simbol.
    steps: pasul minim de cantitate (1 contract la futures, ex. 0.0001 BTC la crypto).
    min_trade_frac: nu tranzacționa schimbări mai mici de atâta din bugetul monedei (evită comisioane inutile).
    """
    out = {}
    for s, tgt in targets_usd.items():
        px, mult, step = prices[s], mults.get(s, 1.0), steps.get(s, 1.0)
        unit_val = px * mult
        want = round(tgt / unit_val / step) * step
        have = holdings.get(s, 0.0)
        delta = round((want - have) / step) * step
        if abs(delta) < step / 2:
            continue
        going_flat = want == 0 and have != 0
        if not going_flat and abs(delta) * unit_val < min_trade_frac * sleeve_per_sym:
            continue
        out[s] = delta
    return out
