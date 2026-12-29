# Medicamentele din casă

Aplicație web instalabilă (PWA) pentru iPhone și Android: ce medicamente aveți, la ce ajută, când expiră.
Independentă de Agentul Vamal din restul repository-ului.

## Punerea online (o singură dată)

GitHub → Settings → Pages → „Deploy from a branch” → alegeți branch-ul și folderul `/ (root)` → Save.
Adresa va fi `https://nasteapaul.github.io/SDAOradea1NasteaPaul/medicamente/`.

## Instalare

- **iPhone:** deschideți adresa în Safari → Partajare → „Adaugă la ecranul principal”. Adăugați medicamentele abia
  din aplicația instalată: iPhone-ul ține separat datele din Safari și cele din aplicație.
- **Android:** Chrome → meniu → „Instalează aplicația”.

## Date

Lista stă doar pe telefon; nu există server. „Opțiuni → Trimite lista pe alt telefon” creează un fișier, iar
„Adaugă lista primită” îl unește cu lista existentă (la fiecare medicament câștigă ultima modificare).

## Import din notițe

„Opțiuni → Adaugă din notițe” citește text lipit sau fișiere .txt, .md, .html, .docx și PDF (cu text, nu scanate), câte un
medicament pe rând. Recunoaște datele („exp 03/2027”) și nevoile scrise în notiță; lista se verifică înainte de adăugare.
Fișierele se citesc pe telefon. Pentru PDF se încarcă pdf.js din `pdf/` (Mozilla, Apache 2.0), deci e nevoie de internet.

## Dezvoltare

    node --test medicamente/teste/*.mjs
    python3 -m http.server     # apoi http://localhost:8000/medicamente/

La fiecare modificare măriți numărul din `CACHE` în `sw.js`, altfel telefoanele păstrează varianta veche.
