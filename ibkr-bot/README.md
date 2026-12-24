# Bot de trend pe contul demo Interactive Brokers

Rulează strategia testată pe 2022–2026: un ansamblu de 18 semnale de trend, long și short, pe BTC, ETH și SOL,
cu mărimea pozițiilor ajustată după volatilitate. Semnalele se calculează pe prețurile publice Binance
(aceleași date ca în test), iar ordinele merg în **contul tău demo** IBKR.

**Siguranță:** botul refuză să pornească dacă e conectat la un cont care nu e demo (codul contului trebuie să
înceapă cu `DU`). Fără `--executa`, nu trimite niciun ordin, doar îți arată ce ar face.

## Ce îți trebuie

- Python 3.11 sau mai nou.
- **IB Gateway** (mai simplu, recomandat) sau **TWS**, descărcat de pe site-ul Interactive Brokers.
- Contul demo („Paper Trading”) creat din Client Portal.

## Pași

### 1. Pornește IB Gateway pe contul demo
1. Deschide IB Gateway, alege **IB API** și **Paper Trading**, apoi loghează-te cu utilizatorul contului demo.
2. În *Configure → Settings → API → Settings*:
   - bifează **Enable ActiveX and Socket Clients**;
   - debifează **Read-Only API**;
   - verifică portul: **4002** la IB Gateway demo, **7497** la TWS demo;
   - la *Trusted IPs* lasă `127.0.0.1`.

### 2. Instalează botul
```bash
cd ibkr-bot
python -m venv .venv
# Windows: .venv\Scripts\activate     macOS/Linux: source .venv/bin/activate
pip install -r requirements.txt
cp config.example.toml config.toml        # pe Windows: copy config.example.toml config.toml
```
Deschide `config.toml` și verifică portul, bugetul (`ron`, `ron_pe_usd`) și levierul.

### 3. Verifică legătura și instrumentele
```bash
python -m bot semnal       # ce vrea strategia acum (nu are nevoie de IBKR)
python -m bot verifica     # cont demo, sold, contracte găsite, mărimea minimă a unei poziții
```
Dacă `verifica` nu găsește contractele futures, caută-le și pune numele corect în `config.toml`:
```bash
python -m bot cauta BTC
```

### 4. O rundă de probă, apoi una reală pe demo
```bash
python -m bot ruleaza              # arată ordinele, nu trimite nimic
python -m bot ruleaza --executa    # trimite ordinele în contul demo
python -m bot stare                # capitalul botului și pozițiile
```

### 5. Lasă-l să meargă
```bash
python -m bot porneste
```
Rulează după fiecare bară de 4 ore (00, 04, 08, 12, 16, 20 UTC, adică 02, 06, 10, 14, 18, 22 ora României iarna).
Calculatorul și IB Gateway trebuie să rămână pornite. IB Gateway se repornește automat o dată pe zi;
setează ora de repornire din *Configure → Settings → Lock and Exit*.

## Oprire de urgență
Creează un fișier gol numit `STOP` în folderul `ibkr-bot`. La runda următoare botul închide toate pozițiile
și nu mai tranzacționează. Ca să-l repornești, șterge fișierul. Ctrl+C oprește programul, dar lasă pozițiile deschise.

## Ce scrie botul
Totul ajunge în folderul `stare/`:
- `jurnal.log`: tot ce a făcut;
- `tranzactii.csv`: fiecare execuție;
- `capital.csv`: capitalul după fiecare rundă;
- `registru.json`: pozițiile și profitul botului.

Contul demo are de obicei 1.000.000 USD virtuali. Botul folosește doar bugetul din config și își ține singur
contabilitatea, așa că rezultatul arată ce s-ar fi întâmplat cu 5.000 RON.

## Moduri
| `mod` | Ce tranzacționează | Long/short | Observații |
|---|---|---|---|
| `futures` (implicit) | futures crypto CME „Spot-Quoted” | da | strategia testată; trebuie permisiuni de futures în cont |
| `crypto` | crypto spot la IBKR (PAXOS sau ZEROHASH) | doar long | varianta „doar long” a ieșit aproape pe zero în testul pe 2025–2026; comisionul minim de 1,75 USD pe ordin e mare față de un buget mic |

## Limite de risc (în `config.toml`)
- `pierdere_maxima_pe_zi = 0.10`: închide tot dacă botul pierde 10% într-o zi;
- `pierdere_maxima_totala = 0.50`: se oprește definitiv dacă pierde jumătate din buget;
- `expunere_maxima_pe_moneda = 3.0`: plafon absolut pe fiecare monedă;
- `prag_minim_tranzactie = 0.15`: nu face ajustări mici, care ar costa mai mult în comisioane decât aduc.

## Teste
```bash
pip install pytest
python -m pytest -q tests
```

Rezultatele din test nu garantează nimic pentru viitor. Contul demo e locul în care verifici asta.
