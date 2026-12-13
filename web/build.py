#!/usr/bin/env python3
"""Construiește aplicația din web/src/app.html:
  web/agent-vamal.html - un singur fișier, merge offline (dublu-click), fără Claude;
  web/artifact/        - varianta publicată pe claude.ai (index.html + pdf.js separat),
                         unde butonul „Citește cu Claude” folosește contul utilizatorului.
Rulare: python3 web/build.py"""
import shutil
from pathlib import Path

root = Path(__file__).resolve().parent
html = (root / "src" / "app.html").read_text(encoding="utf-8")
vendor = root / "vendor" / "pdfjs"
main = (vendor / "pdf.min.js").read_text(encoding="utf-8")
worker = (vendor / "pdf.worker.min.js").read_text(encoding="utf-8")
example = (root.parent / "examples" / "dosar-cu-erori.json").read_text(encoding="utf-8").replace("<", "\\u003c")

for name, code in (("pdf.min.js", main), ("pdf.worker.min.js", worker)):
    if "</script" in code.lower() or "<!--" in code:
        raise SystemExit(f"{name} conține secvențe care nu pot fi incluse într-un <script>")

# Lista oficială de birouri vamale (EU COL), actualizată de .github/workflows/birouri-vamale.yml
col = root.parent / "src" / "main" / "resources" / "birouri-vamale-col.csv"
offices = col.read_text(encoding="utf-8") if col.exists() else ""
if "<" in offices:
    raise SystemExit("birouri-vamale-col.csv conține '<', nu poate fi inclus în pagină")

base = html.replace("/*EXAMPLE_JSON*/", example, 1).replace("/*OFFICES_CSV*/", offices, 1)

offline = (base.replace("<script>/*PDFJS_MAIN*/</script>", "<script>" + main + "</script>", 1)
               .replace("/*PDFJS_WORKER*/", worker, 1))
(root / "agent-vamal.html").write_text(offline, encoding="utf-8")

art = root / "artifact"
art.mkdir(exist_ok=True)
online = (base.replace("<script>/*PDFJS_MAIN*/</script>", '<script src="pdf.min.js"></script>', 1)
              .replace("/*PDFJS_WORKER*/", "", 1))
(art / "index.html").write_text(online, encoding="utf-8")
shutil.copy(vendor / "pdf.min.js", art / "pdf.min.js")
shutil.copy(vendor / "pdf.worker.min.js", art / "pdf.worker.min.js")

for f in (root / "agent-vamal.html", art / "index.html"):
    print(f"OK: {f.relative_to(root.parent)} ({f.stat().st_size / 1024:.0f} KB)")
