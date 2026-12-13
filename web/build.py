#!/usr/bin/env python3
"""Construiește web/agent-vamal.html: un singur fișier care conține aplicația,
biblioteca pdf.js și exemplul de dosar. Rulare: python3 web/build.py"""
from pathlib import Path

root = Path(__file__).resolve().parent
html = (root / "src" / "app.html").read_text(encoding="utf-8")
main = (root / "vendor" / "pdfjs" / "pdf.min.js").read_text(encoding="utf-8")
worker = (root / "vendor" / "pdfjs" / "pdf.worker.min.js").read_text(encoding="utf-8")
example = (root.parent / "examples" / "dosar-cu-erori.json").read_text(encoding="utf-8")

for name, code in (("pdf.min.js", main), ("pdf.worker.min.js", worker), ("exemplu", example)):
    if "</script" in code.lower() or "<!--" in code:
        raise SystemExit(f"{name} conține secvențe care nu pot fi incluse într-un <script>")

out = (html.replace("/*PDFJS_MAIN*/", main, 1)
           .replace("/*PDFJS_WORKER*/", worker, 1)
           .replace("/*EXAMPLE_JSON*/", example, 1))
target = root / "agent-vamal.html"
target.write_text(out, encoding="utf-8")
print(f"OK: {target} ({target.stat().st_size / 1024:.0f} KB)")
