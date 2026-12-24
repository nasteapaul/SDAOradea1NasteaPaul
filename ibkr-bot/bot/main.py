"""Comenzi:

  python -m bot semnal            arată ce poziții ar vrea strategia acum (fără IBKR)
  python -m bot verifica          se conectează la contul demo și verifică instrumentele
  python -m bot cauta QBTC        caută un simbol la IBKR (util pentru futures)
  python -m bot ruleaza           o singură rundă: calculează și ARATĂ ordinele, fără să le trimită
  python -m bot ruleaza --executa o rundă cu ordine reale în contul demo
  python -m bot porneste          rulează continuu: o rundă după fiecare bară de 4 ore (UTC 00,04,08,12,16,20)
  python -m bot stare             capitalul botului, pozițiile și ultimele tranzacții

Oprire de urgență: creează un fișier numit STOP în folderul botului. Botul închide pozițiile și nu mai tranzacționează.
"""
from __future__ import annotations

import argparse
import csv
import datetime as dt
import logging
import os
import sys
import time
import tomllib

from . import data, strategy
from .ledger import Ledger, plan_orders

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
STATE = os.path.join(ROOT, 'stare')
log = logging.getLogger('bot')


def utcnow():
    return dt.datetime.now(dt.timezone.utc).replace(tzinfo=None)


def load_cfg(path):
    if not os.path.exists(path):
        sys.exit(f'Lipsește {path}. Copiază config.example.toml în config.toml și completează-l.')
    with open(path, 'rb') as f:
        return tomllib.load(f)


def setup_logging():
    os.makedirs(STATE, exist_ok=True)
    fmt = logging.Formatter('%(asctime)s %(levelname)s %(message)s', '%Y-%m-%d %H:%M:%S')
    log.setLevel(logging.INFO)
    for h in (logging.StreamHandler(sys.stdout), logging.FileHandler(os.path.join(STATE, 'jurnal.log'), encoding='utf-8')):
        h.setFormatter(fmt)
        log.addHandler(h)


def append_csv(name, row: dict):
    p = os.path.join(STATE, name)
    new = not os.path.exists(p)
    with open(p, 'a', newline='', encoding='utf-8') as f:
        w = csv.DictWriter(f, fieldnames=list(row))
        if new:
            w.writeheader()
        w.writerow(row)


def signals(cfg):
    syms = [a['semnal'] for a in cfg['active']]
    bars = data.load_bars(syms)
    s = cfg['strategie']
    return syms, strategy.latest_targets(bars, long_short=(cfg['ibkr']['mod'] == 'futures'),
                                         vol_target=s['volatilitate_tinta'], cap=s['plafon_volatilitate'])


def cmd_semnal(cfg):
    _, t = signals(cfg)
    lev = cfg['strategie']['levier']
    print(f'Mod: {cfg["ibkr"]["mod"]}  levier x{lev}')
    for s, (w, ts, px) in t.items():
        dirn = 'LONG' if w > 0.01 else 'SHORT' if w < -0.01 else 'fără poziție'
        print(f'  {s}: {dirn:12s} expunere {w * lev:+.2f}x din bugetul monedei  (bara {ts} UTC, preț {px:,.2f})')


def instruments(cfg, br):
    out = {}
    mode = cfg['ibkr']['mod']
    for a in cfg['active']:
        if mode == 'crypto':
            c, mult, step = br.crypto(a['crypto'], cfg['ibkr'].get('bursa_crypto', 'PAXOS'))
        else:
            c, mult, step = br.future(a['futures'], a.get('bursa_futures', 'CME'), cfg['ibkr'].get('zile_minime_expirare', 7))
        out[a['semnal']] = (c, mult, step)
    return out


def budget_usd(cfg, br=None):
    b = cfg['buget']
    return b['ron'] / b['ron_pe_usd']


def cmd_verifica(cfg):
    from .broker import Broker
    br = Broker(cfg['ibkr']['host'], cfg['ibkr']['port'], cfg['ibkr']['client_id'])
    br.connect()
    try:
        print('Cont demo:', br.account)
        for k, (v, cur) in br.summary().items():
            print(f'  {k}: {v} {cur}')
        bud = budget_usd(cfg)
        print(f'Buget bot: {cfg["buget"]["ron"]:,.0f} RON ≈ {bud:,.0f} USD, adică {bud / len(cfg["active"]):,.0f} USD pe monedă')
        for s, (c, mult, step) in instruments(cfg, br).items():
            px = br.price(c)
            unit = px * mult * step
            print(f'  {s} → {c.localSymbol or c.symbol} ({c.secType}, {c.exchange}) preț {px:,.2f}, multiplicator {mult}, '
                  f'pas {step} ⇒ cea mai mică poziție ≈ {unit:,.2f} USD')
            if unit > bud / len(cfg['active']) * cfg['strategie']['levier']:
                print(f'    ATENȚIE: un singur pas ({unit:,.0f} USD) e mai mare decât expunerea maximă pe monedă. '
                      'Mărește bugetul sau botul nu va putea deschide poziții pe acest instrument.')
    finally:
        br.close()


def cmd_cauta(cfg, text):
    from .broker import Broker
    br = Broker(cfg['ibkr']['host'], cfg['ibkr']['port'], cfg['ibkr']['client_id'])
    br.connect()
    try:
        for m in br.search(text):
            c = m.contract
            print(f'  {c.symbol:8s} {c.secType:6s} {c.primaryExchange or c.exchange:8s} {c.currency}  {getattr(c, "description", "")}'
                  f'  derivate: {",".join(m.derivativeSecTypes)}')
    finally:
        br.close()


def one_round(cfg, execute: bool):
    from .broker import Broker
    led_path = os.path.join(STATE, 'registru.json')
    bud = budget_usd(cfg)
    led = Ledger.load(led_path, bud)
    syms, tg = signals(cfg)
    br = Broker(cfg['ibkr']['host'], cfg['ibkr']['port'], cfg['ibkr']['client_id'])
    br.connect()
    try:
        ins = instruments(cfg, br)
        prices = {s: br.price(ins[s][0]) for s in syms}
        mults = {s: ins[s][1] for s in syms}
        steps = {s: ins[s][2] for s in syms}

        # contracte futures expirate sau schimbate: închide-le pe cele vechi
        rolls = {}
        for s, p in led.pos.items():
            if p.qty and s in ins and p.con_id and p.con_id != ins[s][0].conId:
                rolls[s] = p

        # verifică registrul față de pozițiile reale din cont
        real = br.positions()
        for s, p in led.pos.items():
            if p.con_id and p.qty and s not in rolls:
                q = real.get(p.con_id, (0.0, 0.0))[0]
                if abs(q - p.qty) > 1e-9:
                    log.warning('%s: registrul are %s, contul are %s. Folosesc valoarea din cont.', s, p.qty, q)
                    p.qty = q

        marks = {s: prices[s] for s in syms}
        eq = led.equity(marks)
        today = utcnow().strftime('%Y-%m-%d')
        led.new_day(today, eq)
        lim = cfg['risc']['pierdere_maxima_pe_zi']
        stop_file = os.path.exists(os.path.join(ROOT, 'STOP'))
        halt = stop_file or led.halted_day == today or eq < led.day_start * (1 - lim)
        if eq < led.day_start * (1 - lim) and led.halted_day != today:
            led.halted_day = today
            log.warning('Pierdere pe zi peste %.0f%%: închid tot și aștept ziua următoare (UTC).', lim * 100)
        if eq <= bud * (1 - cfg['risc']['pierdere_maxima_totala']):
            halt = True
            log.error('Capitalul botului a scăzut sub limita totală. Botul se oprește până îl repornești manual.')
            open(os.path.join(ROOT, 'STOP'), 'w').write('limita totala atinsa\n')

        lev = cfg['strategie']['levier']
        per = eq / len(syms)
        tgt_usd = {}
        for s in syms:
            w = 0.0 if halt else tg[s][0] * lev
            w = max(-cfg['risc']['expunere_maxima_pe_moneda'], min(cfg['risc']['expunere_maxima_pe_moneda'], w))
            if cfg['ibkr']['mod'] == 'crypto':
                w = max(0.0, w)      # crypto spot la IBKR: doar long
            tgt_usd[s] = w * per
        holdings = {s: (0.0 if s in rolls else (led.pos[s].qty if s in led.pos else 0.0)) for s in syms}
        plan = plan_orders(tgt_usd, holdings, prices, mults, steps, cfg['risc']['prag_minim_tranzactie'], per)

        log.info('Capital bot %.2f USD (start %.2f, zi %.2f)%s', eq, bud, led.day_start, '  [OPRIT]' if halt else '')
        for s in syms:
            have = led.pos.get(s).qty if s in led.pos else 0.0
            log.info('  %s: semnal %+.2f, țintă %+.0f USD, am %s, ordin %s', s, tg[s][0], tgt_usd[s], have, plan.get(s, 0))

        if not execute:
            log.info('Mod de probă: nu am trimis niciun ordin. Adaugă --executa ca să tranzacționez în contul demo.')
            return
        for s, p in rolls.items():
            from ib_async import Contract
            old = Contract(conId=p.con_id)
            br.ib.qualifyContracts(old)
            q, px, fee, st = br.execute(old, -p.qty, 'futures')
            led.fill(s, q, px, fee, p.mult, p.con_id, p.local)
            log.info('Rollover %s: închis contractul vechi %s', s, p.local)
            led.pos[s].con_id = 0
        for s, q in plan.items():
            c, mult, step = ins[s]
            got, px, fee, st = br.execute(c, q, cfg['ibkr']['mod'], tif=cfg['ibkr'].get('tif_crypto', 'IOC'))
            if got:
                led.fill(s, got, px, fee, mult, c.conId, c.localSymbol or c.symbol)
                append_csv('tranzactii.csv', dict(ora=utcnow().isoformat(timespec='seconds'), simbol=s,
                                                  instrument=c.localSymbol or c.symbol, cantitate=got, pret=round(px, 4),
                                                  comision=round(fee, 4), stare=st))
            elif q:
                log.warning('%s: ordinul nu s-a executat (%s)', s, st)
        led.save(led_path)
        marks = {s: br.price(ins[s][0]) for s in syms}
        append_csv('capital.csv', dict(ora=utcnow().isoformat(timespec='seconds'),
                                       capital_usd=round(led.equity(marks), 2), realizat=round(led.realized, 2),
                                       comisioane=round(led.fees, 2), **{f'poz_{s}': led.pos[s].qty if s in led.pos else 0 for s in syms}))
    finally:
        led.save(led_path)
        br.close()


def cmd_porneste(cfg):
    log.info('Pornit. Rulez după fiecare bară de 4 ore. Oprește cu Ctrl+C.')
    while True:
        now = utcnow()
        nxt = now.replace(minute=0, second=0, microsecond=0) + dt.timedelta(hours=4 - now.hour % 4)
        nxt += dt.timedelta(minutes=2)       # lasă bara să se închidă la Binance
        log.info('Următoarea rundă la %s UTC', nxt.strftime('%Y-%m-%d %H:%M'))
        time.sleep(max(5, (nxt - utcnow()).total_seconds()))
        for attempt in range(3):
            try:
                one_round(cfg, execute=True)
                break
            except Exception as e:
                log.exception('Runda a eșuat (încercarea %d): %s', attempt + 1, e)
                time.sleep(60)


def cmd_stare(cfg):
    led = Ledger.load(os.path.join(STATE, 'registru.json'), budget_usd(cfg))
    print(f'Start {led.start_usd:,.2f} USD | realizat {led.realized:+,.2f} | comisioane {led.fees:,.2f}')
    for s, p in led.pos.items():
        print(f'  {s}: {p.qty:+g} {p.local} la {p.avg:,.2f}')
    p = os.path.join(STATE, 'capital.csv')
    if os.path.exists(p):
        rows = list(csv.DictReader(open(p, encoding='utf-8')))
        print('Ultimele înregistrări de capital:')
        for r in rows[-6:]:
            print('  ', r['ora'], r['capital_usd'], 'USD')
    if os.path.exists(os.path.join(ROOT, 'STOP')):
        print('ATENȚIE: fișierul STOP există, botul nu tranzacționează.')


def main(argv=None):
    ap = argparse.ArgumentParser(prog='python -m bot', description='Bot de trend pe contul demo Interactive Brokers')
    ap.add_argument('comanda', choices=['semnal', 'verifica', 'cauta', 'ruleaza', 'porneste', 'stare'])
    ap.add_argument('text', nargs='?')
    ap.add_argument('--executa', action='store_true', help='trimite ordine în contul demo (fără asta doar arată planul)')
    ap.add_argument('--config', default=os.path.join(ROOT, 'config.toml'))
    a = ap.parse_args(argv)
    setup_logging()
    cfg = load_cfg(a.config)
    if a.comanda == 'semnal':
        cmd_semnal(cfg)
    elif a.comanda == 'verifica':
        cmd_verifica(cfg)
    elif a.comanda == 'cauta':
        cmd_cauta(cfg, a.text or 'BTC')
    elif a.comanda == 'ruleaza':
        one_round(cfg, a.executa)
    elif a.comanda == 'porneste':
        cmd_porneste(cfg)
    else:
        cmd_stare(cfg)
