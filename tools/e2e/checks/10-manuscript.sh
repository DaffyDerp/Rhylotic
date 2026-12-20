#!/usr/bin/env bash
# After journey 10: pull the compiled EPUB, Word and PDF files from Downloads and open each with a
# real reader: epubcheck (the W3C validator), python-docx and pypdf. The scene text must be inside.
set -u
OUT=$1; mkdir -p "$OUT"
adb shell 'ls -1 /sdcard/Download/' > "$OUT/downloads.txt"
for ext in epub docx pdf; do
  f=$(grep -i "\.$ext\$" "$OUT/downloads.txt" | head -1 | tr -d '\r')
  [ -n "$f" ] || { echo "No .$ext file in Downloads"; exit 1; }
  adb pull "/sdcard/Download/$f" "$OUT/compiled.$ext" >/dev/null
done
status=0
java -jar "${EPUBCHECK_JAR:?EPUBCHECK_JAR not set}" "$OUT/compiled.epub" --json "$OUT/epubcheck.json" > "$OUT/epubcheck.txt" 2>&1 || { echo "epubcheck found errors:"; cat "$OUT/epubcheck.txt"; status=1; }
python3 - "$OUT" <<'PY' || status=1
import sys, zipfile, docx, pypdf
out = sys.argv[1]
want = ["Mara reached the quay", "The island was quiet", "The night boat left without lights"]
d = docx.Document(f"{out}/compiled.docx")
text = "\n".join(p.text for p in d.paragraphs)
missing = [w for w in want if w not in text]
print(f"DOCX: {len(d.paragraphs)} paragraphs; missing: {missing}")
pdf = pypdf.PdfReader(f"{out}/compiled.pdf")
ptext = "\n".join((pg.extract_text() or "") for pg in pdf.pages)
pmissing = [w for w in want if w not in ptext]
print(f"PDF: {len(pdf.pages)} pages; missing: {pmissing}")
z = zipfile.ZipFile(f"{out}/compiled.epub")
etext = "".join(z.read(n).decode("utf-8", "replace") for n in z.namelist() if n.endswith((".xhtml", ".html")))
emissing = [w for w in want if w not in etext]
print(f"EPUB: {len(z.namelist())} entries; missing: {emissing}")
# Arrival was moved above Departure: the compiled order follows the board.
order_ok = etext.find("The island was quiet") < etext.find("Mara reached the quay")
print(f"EPUB order follows the board: {order_ok}")
sys.exit(1 if (missing or pmissing or emissing or not order_ok) else 0)
PY
exit $status
