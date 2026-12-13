#!/usr/bin/env python3
"""Generează documente de test (date fictive) pentru pagina web:
3 PDF-uri și o poză de CMR. Greșeli intenționate: declarația are 5.850 kg
în loc de 5.500 și numărul BH 21 ABC în loc de BH 12 ABC."""
import random
from pathlib import Path
from reportlab.lib.pagesizes import A4
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.pdfgen import canvas
from PIL import Image, ImageDraw, ImageFont, ImageFilter

FONT = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
FONT_B = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
pdfmetrics.registerFont(TTFont("DV", FONT))
pdfmetrics.registerFont(TTFont("DVB", FONT_B))
OUT = Path(__file__).resolve().parents[2] / "examples" / "documente-test"
OUT.mkdir(parents=True, exist_ok=True)


def pdf(name, title, blocks, table=None, totals=()):
    c = canvas.Canvas(str(OUT / name), pagesize=A4)
    c.setTitle(title)
    w, h = A4
    y = h - 60
    c.setFont("DVB", 16); c.drawString(50, y, title); y -= 30
    c.setFont("DV", 10)
    for left, right in blocks:
        if left: c.drawString(50, y, left)
        if right: c.drawString(320, y, right)
        y -= 15
    if table:
        y -= 15
        cols = [50, 75, 230, 320, 375, 450, 520]
        c.setFont("DVB", 9)
        for x, t in zip(cols, table[0]): c.drawString(x, y, t)
        y -= 14; c.setFont("DV", 9)
        for row in table[1:]:
            for x, t in zip(cols, row): c.drawString(x, y, t)
            y -= 14
    y -= 15
    c.setFont("DV", 10)
    for t in totals:
        c.drawString(50, y, t); y -= 15
    c.showPage(); c.save()


SELLER = ("Furnizor: Bihor Auto Parts SRL", "CUI: RO12345678")
BUYER = ("Cumpărător: Belgrad Auto Delovi DOO", "VAT: RS100200300")
ROWS = [["Nr.", "Denumire", "Cod HS", "Colete", "Brut kg", "Net kg", "Valoare"],
        ["1", "Discuri frână", "8708 30 10", "20", "4.200,00", "3.900,00", "18.400,00"],
        ["2", "Filtre ulei", "8421 23 00", "10", "1.300,00", "1.150,00", "6.250,00"]]

pdf("factura-FV1182.pdf", "FACTURĂ FISCALĂ", [
    ("Factura seria BHAP nr. 1182", "Data: 09.12.2026"),
    SELLER, ("Str. Exemplu 1, Oradea, România", ""), BUYER, ("Ulica Primer 5, Beograd, Serbia", ""), ("", ""),
    ("Țara de expediere: România", "Țara de destinație: Serbia"),
    ("Condiții de livrare: FCA Oradea", ""),
], ROWS, ["Total colete: 30", "Greutate brută totală: 5.500,00 kg", "Greutate netă totală: 5.050,00 kg",
          "Total de plată: 24.650,00 EUR"])

pdf("packing-list-PL1182.pdf", "PACKING LIST", [
    ("Packing list no. PL-1182", "Date: 09.12.2026"),
    ("Shipper: Bihor Auto Parts SRL", "Consignee: Belgrad Auto Delovi DOO"),
    ("Invoice: BHAP 1182", ""),
], [r[:6] for r in ROWS], ["Total packages: 30 pallets", "Total gross weight: 5.500,00 kg", "Total net weight: 5.050,00 kg"])

pdf("declaratie-export-26RO.pdf", "DECLARAȚIE DE EXPORT (EX A)", [
    ("MRN: 26RO0000000123A1B5", "Data: 10.12.2026"),
    ("Exportator: Bihor Auto Parts SRL", "EORI: RO12345678"),
    ("Destinatar: Belgrad Auto Delovi DOO", "EORI: RS100200300"),
    ("Țara de export: RO", "Țara de destinație: RS"),
    ("Biroul vamal de export: RO000001", "Biroul vamal de ieșire: RO000005"),
    ("Mijloc de transport la plecare: BH 21 ABC", ""),
    ("Număr colete: 30", ""),
    ("Greutate brută: 5.850,00 kg", "Greutate netă: 5.050,00 kg"),
    ("", ""),
    ("Cod mărfuri (NC): 8708 30 10, 8421 23 00", ""),
])

# --- poza CMR (simulăm o fotografie făcută de șofer) ---
W, H = 1240, 1650
img = Image.new("RGB", (W, H), (250, 248, 240))
d = ImageDraw.Draw(img)
f = ImageFont.truetype(FONT, 22); fb = ImageFont.truetype(FONT_B, 34); fs = ImageFont.truetype(FONT, 16)
hand = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Oblique.ttf", 28) if Path(
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Oblique.ttf").exists() else f
d.text((60, 40), "CMR  -  Scrisoare de trăsură internațională / Lettre de voiture", font=fb, fill=(20, 40, 120))
d.text((900, 100), "Nr. 0457", font=f, fill=(0, 0, 0))
boxes = [
    (60, 150, 620, 330, "1 Expeditor (nume, adresă, țară)", "Bihor Auto Parts SRL\nOradea, România"),
    (620, 150, 1180, 330, "16 Transportator", "Trans Crișana SRL\nOradea"),
    (60, 330, 620, 510, "2 Destinatar (nume, adresă, țară)", "Belgrad Auto Delovi DOO\nBeograd, Serbia"),
    (620, 330, 1180, 510, "17 Transportatori succesivi", ""),
    (60, 510, 620, 640, "3 Locul livrării mărfii", "Beograd, RS"),
    (60, 640, 620, 770, "4 Locul și data încărcării", "Oradea, RO  10.12.2026"),
    (620, 510, 1180, 770, "18 Rezerve și observații ale transportatorului", ""),
    (60, 770, 1180, 1050, "6-9 Marca, nr. colete, mod ambalare, natura mărfii", "30 paleți - piese auto (discuri frână, filtre ulei)"),
    (60, 1050, 620, 1180, "11 Greutate brută, kg", "5500"),
    (620, 1050, 1180, 1180, "Nr. înmatriculare vehicul / remorcă", "BH 12 ABC / BH 34 XYZ"),
    (60, 1180, 400, 1500, "22 Semnătura și ștampila expeditorului", "[ștampilă]"),
    (400, 1180, 780, 1500, "23 Semnătura transportatorului", "[semnătură]"),
    (780, 1180, 1180, 1500, "24 Marfa primită", ""),
]
for x1, y1, x2, y2, label, val in boxes:
    d.rectangle([x1, y1, x2, y2], outline=(30, 60, 150), width=2)
    d.text((x1 + 8, y1 + 6), label, font=fs, fill=(30, 60, 150))
    if val:
        d.multiline_text((x1 + 20, y1 + 45), val, font=hand, fill=(20, 20, 90), spacing=10)
d.ellipse([140, 1290, 320, 1430], outline=(140, 30, 160), width=5)
# „fotografie”: rotire ușoară, fundal, zgomot, blur
random.seed(7)
photo = Image.new("RGB", (W + 160, H + 160), (95, 85, 70))
photo.paste(img.rotate(-2.2, expand=False, fillcolor=(95, 85, 70)), (80, 70))
px = photo.load()
for _ in range(60000):
    x, y = random.randrange(photo.width), random.randrange(photo.height)
    r, g, b = px[x, y]; n = random.randint(-30, 30)
    px[x, y] = (max(0, min(255, r + n)),) * 1 + (max(0, min(255, g + n)), max(0, min(255, b + n)))
photo = photo.filter(ImageFilter.GaussianBlur(0.8)).resize(((W + 160) * 3 // 4, (H + 160) * 3 // 4))
photo.save(OUT / "poza-cmr-sofer.jpg", quality=80)
print("Generat în", OUT)
