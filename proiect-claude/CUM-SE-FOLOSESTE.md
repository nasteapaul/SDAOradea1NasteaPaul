# Proiectul Claude „Agent vamal” - configurare

## Creare (o singură dată, ~2 minute)
1. Intrați pe claude.ai → **Projects** (Proiecte) → **Create project**.
2. Nume: `Agent vamal`.
3. La **Instructions** (instrucțiunile proiectului) copiați tot conținutul fișierului
   `instructiuni-agent-vamal.md`.
4. Opțional, în **Project knowledge** (fișierele proiectului) puteți adăuga lista oficială de birouri
   vamale (EU Customs Office List) sau proceduri interne ale firmei. Claude le va folosi la verificare.
   XML-ul oficial e mare; convertiți-l întâi într-un CSV mic cu
   `java -jar agent-vamal.jar --converteste-registru lista-COL.xml birouri.csv` (vezi README).

## Utilizare, la fiecare transport
1. Deschideți proiectul și porniți o conversație nouă (una per dosar).
2. Încărcați toate documentele: PDF-urile și pozele de la șofer.
3. Scrieți, de exemplu: „Verifică dosarul.” Pentru verificare dublă în pagina locală: „Dă-mi și JSON-ul.”

## Primul test
Încărcați fișierele din `examples/documente-test/` (date fictive). Rezultatul corect este verdictul
RESPINS, cu două erori: greutatea brută (5.500 kg pe CMR, factură și packing list, dar 5.850 kg în
declarație) și numărul de înmatriculare (BH 12 ABC pe CMR, dar BH 21 ABC în declarație).

## De reținut
- Documentele încărcate ajung la Anthropic prin contul dumneavoastră. Pentru documente reale ale firmei,
  cereți întâi acordul angajatorului.
- Claude poate citi greșit un scris de mână sau o poză neclară. Instrucțiunile îi cer să spună
  când nu e sigur, dar valorile marcate „de verificat” trebuie văzute pe original.
