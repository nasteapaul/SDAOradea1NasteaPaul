# Agent Vamal — verificarea documentelor de transport

## Varianta web (recomandată): `web/agent-vamal.html`

**Un singur fișier HTML** care se deschide cu dublu-click în browser (Chrome, Edge, Firefox).
Nu se instalează nimic, nu e nevoie de server, nu folosește niciun serviciu AI, iar documentele
**nu părăsesc calculatorul**.

1. Trageți în pagină documentele transportului: PDF-uri (factură, packing list, declarație, CMR) și poze de la șoferi.
2. **PDF-urile** sunt citite automat (text extras local cu pdf.js); valorile găsite apar în formular și trebuie doar verificate.
3. **Pozele** (și PDF-urile scanate) apar lângă un formular; pentru fiecare câmp pagina arată ce scrie în celelalte
   documente, iar operatorul confirmă („Pe document scrie la fel”) sau scrie valoarea pe care o vede în poză.
4. **Verifică dosarul** → raport cu erori și avertismente, cu link la documentul în cauză. Se poate printa sau salva ca PDF.
5. Dosarul se poate salva ca `.json` și redeschide mai târziu (format compatibil cu aplicația Java de mai jos).

**Varianta publicată pe claude.ai** (`web/artifact/`): aceeași pagină, plus butonul „✦ Citește cu Claude”, care
trimite documentul (textul PDF-ului sau poza) la Claude prin contul utilizatorului, doar la apăsare și cu acord
la prima folosire. Valorile citite apar marcate „citit de Claude - verificați”; verificarea finală rămâne cea locală.

Documente de test: `examples/documente-test/` (date fictive; declarația are intenționat altă greutate și alt număr de înmatriculare).

Pentru dezvoltare: sursa este `web/src/app.html`; după modificări rulați `python3 web/build.py`, care generează ambele variante și include pdf.js
(Mozilla, licență Apache 2.0, în `web/vendor/pdfjs/`) și exemplul în fișierul final.

## Varianta Java (linie de comandă)

Aplicație Java care primește **dosarul unui transport** (CMR, factură, packing list, declarație de
tranzit/export) și găsește **neconcordanțele** dintre documente înainte să ajungă la vamă.

## Ce verifică

| Categorie | Verificări |
|---|---|
| **Completitudine** | lipsă CMR / factură / declarație; câmpuri obligatorii lipsă pe fiecare tip de document |
| **Greutăți** | netă ≤ brută (total și pe poziție); suma pozițiilor = totalul; aceeași greutate brută/netă în toate documentele (cu toleranță); încărcătură neplauzibilă pentru camion |
| **Colete** | total = suma pozițiilor; același număr în toate documentele |
| **Transport** | același număr de înmatriculare vehicul/remorcă (normalizat: `BH-12-ABC` = `bh 12 abc`); containere identice și cu cifra de control ISO 6346 corectă; coduri de țară valide; aceleași țări și locuri de încărcare/livrare |
| **Parteneri** | același expeditor/destinatar (ignoră diacritice, majuscule, SRL/GmbH/DOO...; semnalează greșeli de scriere); format EORI/TVA și potrivire cu țara |
| **Birouri vamale** | format cod (`RO123456`); existență în lista oficială COL (dacă e încărcată); biroul de plecare în țara de încărcare; birou de ieșire obligatoriu la export în afara UE și situat în UE; tranzit prin afara UE fără birouri de tranzit; plecare = destinație; birouri diferite între documente |
| **Marfă** | coduri HS/NC valide (6/8/10 cifre); aceleași coduri în factură și declarație |

Fiecare constatare are o **severitate**: `EROARE` (trebuie corectat), `AVERTISMENT` (de verificat de un om), `INFO`.

## Rulare

La fiecare push și pull request, GitHub Actions (`.github/workflows/ci.yml`) rulează `mvn package` cu testele,
verifică exemplele și că `web/agent-vamal.html` e regenerat din `web/src/app.html`.

Cerințe: Java 21, Maven.

```bash
mvn package
java -jar target/agent-vamal.jar examples/dosar-corect.json
java -jar target/agent-vamal.jar examples/dosar-cu-erori.json
java -jar target/agent-vamal.jar examples/dosar-cu-erori.json --json      # raport JSON
java -jar target/agent-vamal.jar dosar.json --toleranta 1 --toleranta-kg 5 --registru lista-COL.xml
```

Cod de ieșire: `0` = fără erori, `1` = există erori — util pentru integrare în alte sisteme.

## Formatul dosarului (JSON)

Vezi `examples/dosar-corect.json`. Pe scurt:

```json
{
  "id": "EXP-2026-0457",
  "documents": [
    {
      "type": "CMR",                       // CMR | INVOICE | PACKING_LIST | TRANSIT_DECLARATION | EXPORT_DECLARATION
      "number": "CMR-2026-0457",
      "date": "2026-12-10",
      "consignor": { "name": "...", "country": "RO", "vatOrEori": "RO12345678" },
      "consignee": { "name": "...", "country": "RS", "vatOrEori": "RS100200300" },
      "carrier":   { "name": "..." },
      "vehiclePlate": "BH 12 ABC", "trailerPlate": "BH 34 XYZ",
      "containerNumbers": ["CSQU3054383"],
      "countryOfLoading": "RO", "countryOfDestination": "RS",
      "placeOfLoading": "Oradea", "placeOfDelivery": "Beograd",
      "officeOfDeparture": "RO000001", "officeOfDestination": null,
      "officesOfTransit": [], "officeOfExit": "RO000005",
      "totalPackages": 30, "totalGrossKg": 5500, "totalNetKg": 5050,
      "items": [ { "description": "Discuri frână", "hsCode": "8708 30 10", "packages": 20, "grossKg": 4200, "netKg": 3900 } ]
    }
  ]
}
```

## Lista de birouri vamale (EU COL)

Fără listă, agentul verifică **doar formatul** codurilor de birou (`RO123456`), nu și dacă biroul există.
Pentru verificarea existenței se încarcă lista oficială *EU Customs Office List (COL)*:

1. Descărcați lista de pe portalul Comisiei Europene, *Reference Data & Customs Offices List*
   (https://ec.europa.eu/taxation_customs/dds2/rd/rd_home.jsp?Lang=en), fișierul XML cu birourile vamale.
2. Folosiți-o direct:
   - **pagina web**: butonul „Lista birouri vamale (.xml / .csv)”. Lista rămâne salvată în browser până apăsați „Uită lista”;
   - **Java**: `--registru lista-COL.xml`.
3. Opțional, convertiți-o într-un CSV mic (`cod;denumire`), mai ușor de încărcat și de pus în fișierele proiectului Claude:
   `java -jar target/agent-vamal.jar --converteste-registru lista-COL.xml birouri.csv`

Se acceptă și un CSV propriu: `cod;denumire`, sau cu antet (coloanele „Reference Number” și „Usual Name”).
Un birou care nu apare în listă dă un **avertisment** (`BIROU_NECUNOSCUT`), nu o eroare.
`examples/birouri-exemplu.csv` conține doar coduri inventate, folosite de teste.

## Arhitectură

```
ro.vamal.agent
├── Main / ShipmentLoader        CLI + citire JSON
├── CustomsAgent                 rulează toate regulile, sortează constatările
├── model/                       TransportDocument, Shipment, Item, Party, Finding...
├── rules/                       câte o clasă per regulă (interfața Rule)
└── report/                      Report + afișare text
```

Pentru o regulă nouă: implementați `Rule` și adăugați-o în `CustomsAgent.defaultRules()`.

## Pași următori

1. **Extragere automată din PDF/scan** — un `DocumentExtractor` care trimite documentul la un model AI
   (ex. Claude) și primește înapoi JSON-ul de mai sus; regulile rămân deterministe și verificabile.
2. Interfață web (upload dosar → raport).
3. Validarea traseului pe hartă.
