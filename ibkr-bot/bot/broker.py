"""Legătura cu Interactive Brokers prin IB Gateway sau TWS, care rulează pe calculatorul tău.

Siguranță: botul refuză să lucreze dacă oricare cont conectat NU e cont demo (codul începe cu „DU”).
Nu există opțiune de a ocoli verificarea.
"""
from __future__ import annotations

import datetime as dt
import logging
import math

log = logging.getLogger('bot')


class NotPaperAccount(RuntimeError):
    pass


class Broker:
    def __init__(self, host: str, port: int, client_id: int):
        from ib_async import IB
        self.ib = IB()
        self.host, self.port, self.client_id = host, port, client_id
        self.account = ''
        self.min_tick = {}

    # ---------- conectare ----------
    def connect(self):
        self.ib.connect(self.host, self.port, clientId=self.client_id, timeout=15)
        accts = self.ib.managedAccounts()
        if not accts or any(not a.startswith('DU') for a in accts):
            self.ib.disconnect()
            raise NotPaperAccount(f'Conturi conectate: {accts}. Botul merge DOAR pe contul demo (cod „DU…”). '
                                  'Loghează-te în IB Gateway/TWS cu „Paper Trading”.')
        self.account = accts[0]
        self.ib.reqMarketDataType(3)   # cere date întârziate dacă nu ai abonament live; cu abonament primești live
        log.info('Conectat la contul demo %s', self.account)

    def close(self):
        if self.ib.isConnected():
            self.ib.disconnect()

    def summary(self) -> dict:
        vals = {v.tag: (v.value, v.currency) for v in self.ib.accountSummary(self.account)
                if v.tag in ('NetLiquidation', 'TotalCashValue', 'AvailableFunds', 'BuyingPower')}
        return vals

    # ---------- instrumente ----------
    def crypto(self, symbol: str, exchange: str, currency='USD'):
        from ib_async import Crypto
        c = Crypto(symbol, exchange, currency)
        q = self.ib.qualifyContracts(c)
        if not q:
            raise RuntimeError(f'IB nu găsește {symbol} pe {exchange}')
        det = self.ib.reqContractDetails(q[0])
        step = float(det[0].sizeIncrement or det[0].minSize or 1e-4) if det else 1e-4
        self.min_tick[q[0].conId] = float(det[0].minTick or 0.01) if det else 0.01
        return q[0], 1.0, step

    def future(self, symbol: str, exchange: str, min_days: int = 7):
        """Cel mai apropiat contract futures care mai are cel puțin `min_days` până la expirare."""
        from ib_async import Future
        det = self.ib.reqContractDetails(Future(symbol=symbol, exchange=exchange))
        if not det:
            raise RuntimeError(f'IB nu găsește futures „{symbol}” pe {exchange}. Rulează: python -m bot cauta {symbol}')
        today = dt.date.today()
        ok = []
        for d in det:
            exp = d.contract.lastTradeDateOrContractMonth[:8]
            try:
                e = dt.datetime.strptime(exp, '%Y%m%d').date()
            except ValueError:
                continue
            if (e - today).days >= min_days:
                ok.append((e, d))
        if not ok:
            raise RuntimeError(f'Niciun contract {symbol} cu expirare peste {min_days} zile')
        ok.sort(key=lambda x: x[0])
        c = ok[0][1].contract
        return c, float(c.multiplier or 1), 1.0

    def search(self, text: str):
        return self.ib.reqMatchingSymbols(text)

    def price(self, contract) -> float:
        t = self.ib.reqTickers(contract)[0]
        for v in (t.midpoint(), t.marketPrice(), t.last, t.close):
            if v is not None and not math.isnan(v) and v > 0:
                return float(v)
        raise RuntimeError(f'Nu am preț pentru {contract.localSymbol or contract.symbol}')

    def positions(self) -> dict:
        return {p.contract.conId: (float(p.position), float(p.avgCost)) for p in self.ib.positions(self.account)}

    # ---------- ordine ----------
    def execute(self, contract, qty: float, kind: str, slip: float = 0.003, wait_s: int = 60, tif: str = 'IOC'):
        """Trimite ordinul și așteaptă execuția. Întoarce (cantitate executată cu semn, preț mediu, comision)."""
        from ib_async import LimitOrder, MarketOrder
        action = 'BUY' if qty > 0 else 'SELL'
        n = abs(qty)
        if kind == 'crypto':
            px = self.price(contract)
            lim = px * (1 + slip) if qty > 0 else px * (1 - slip)
            tick = self.min_tick.get(contract.conId, 0.01)
            lim = round(round(lim / tick) * tick, 8)
            order = LimitOrder(action, n, lim, tif=tif, account=self.account)
        else:
            order = MarketOrder(action, n, account=self.account)
        trade = self.ib.placeOrder(contract, order)
        waited = 0.0
        while not trade.isDone() and waited < wait_s:
            self.ib.sleep(1)
            waited += 1
        if not trade.isDone():
            self.ib.cancelOrder(order)
            self.ib.sleep(2)
        filled = sum(float(f.execution.shares) for f in trade.fills)
        avg = (sum(float(f.execution.shares) * f.execution.price for f in trade.fills) / filled) if filled else 0.0
        self.ib.sleep(1)
        fee = 0.0
        for f in trade.fills:
            cr = f.commissionReport
            v = getattr(cr, 'commissionAndFees', None) if cr else None
            if v is None and cr:
                v = getattr(cr, 'commission', 0.0)    # versiuni mai vechi ale bibliotecii
            if v and abs(v) < 1e9:                    # IB trimite 1.7e308 când comisionul nu e încă știut
                fee += abs(v)
        status = trade.orderStatus.status
        log.info('%s %s %s: executat %s la %.4f, comision %.2f (%s)', action, n, contract.localSymbol or contract.symbol,
                 filled, avg, fee, status)
        return (filled if qty > 0 else -filled), avg, fee, status
