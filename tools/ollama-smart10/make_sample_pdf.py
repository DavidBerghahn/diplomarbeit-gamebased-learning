"""Create the team's own text-selectable, two-page teaching sample (CC0)."""
from pathlib import Path
from xml.sax.saxutils import escape

from reportlab.lib import colors
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import ParagraphStyle
from reportlab.pdfgen import canvas
from reportlab.platypus import Paragraph

PAGES = [
    ("Daten und Werte", [
        "In Python weist x = 5 dem Namen x den ganzzahligen Wert 5 zu.",
        "Ein boolescher Wert ist in Python entweder True oder False.",
        "Ein String ist eine Zeichenkette und kann Text enthalten.",
        "Ein Integer beschreibt eine ganze Zahl, zum Beispiel -3 oder 12.",
        "Eine Liste kann mehrere Elemente speichern.",
        "Das erste Element einer Python-Liste hat den Index 0.",
        "Mit len(liste) lässt sich die Anzahl der Elemente einer Liste ermitteln.",
        "Außerhalb einer Zeichenkette beginnt ein Kommentar in Python mit dem Zeichen #.",
    ]),
    ("Steuerung und Funktionen", [
        "Eine if-Anweisung führt ihren eingerückten Block nur aus, wenn die Bedingung wahr ist.",
        "Bei einer einfachen if/else-Verzweigung wird der else-Zweig ausgeführt, wenn die if-Bedingung falsch ist.",
        "Eine for-Schleife durchläuft die Elemente einer Folge, zum Beispiel einer Liste.",
        "Eine while-Schleife wiederholt ihren Block, solange ihre Bedingung wahr ist.",
        "Mit dem Schlüsselwort def wird in Python eine Funktion definiert.",
        "Parameter ermöglichen es, einer Funktion Werte beim Aufruf zu übergeben.",
        "Die Anweisung return beendet den aktuellen Funktionsaufruf und kann einen Wert zurückgeben.",
        "Einrückungen legen in Python fest, welche Anweisungen zu einem Block gehören.",
    ]),
]


def create_pdf(output: Path) -> None:
    output.parent.mkdir(parents=True, exist_ok=True)
    document = canvas.Canvas(str(output), pagesize=A4, invariant=1)
    document.setTitle("Grundlagen der Programmierung - Unterrichtsbeispiel")
    document.setAuthor("Diplomarbeit Game-based Learning")
    width, height = A4
    style = ParagraphStyle("body", fontName="Helvetica", fontSize=11, leading=17, textColor=colors.HexColor("#17334d"))
    small = ParagraphStyle("small", parent=style, fontSize=9, leading=14)
    for number, (title, facts) in enumerate(PAGES, 1):
        document.setFillColor(colors.HexColor("#004b8a"))
        document.roundRect(42, height - 157, width - 84, 112, 12, stroke=0, fill=1)
        document.setFillColor(colors.white)
        document.setFont("Helvetica", 10)
        document.drawString(60, height - 70, "GAME-BASED LEARNING / EIGENES UNTERRICHTSBEISPIEL")
        document.setFont("Helvetica-Bold", 22)
        document.drawString(60, height - 104, "Grundlagen der Programmierung")
        document.setFont("Helvetica", 13)
        document.drawString(60, height - 133, title)
        paragraph = Paragraph("Dieses synthetische Unterrichtsblatt dient ausschließlich dem lokalen PDF/Ollama-Prototyp. Die folgenden Aussagen sind die Quellenbasis für prüfbare Smart10-Karten.", small)
        _, block_height = paragraph.wrap(width - 120, 100)
        paragraph.drawOn(document, 60, height - 184 - block_height)
        y = height - 258
        for index, fact in enumerate(facts, 1):
            document.setFont("Helvetica-Bold", 10)
            document.setFillColor(colors.HexColor("#0074bc"))
            document.drawString(60, y - 11, f"{(number-1)*8+index:02d}")
            paragraph = Paragraph(escape(fact), style)
            _, block_height = paragraph.wrap(width - 155, 100)
            paragraph.drawOn(document, 92, y - block_height)
            y -= max(block_height, 24) + 22
        document.setStrokeColor(colors.HexColor("#cfe3f1"))
        document.line(60, 67, width - 60, 67)
        document.setFont("Helvetica", 9)
        document.setFillColor(colors.HexColor("#416078"))
        document.drawString(60, 48, "Eigener Beispieltext, CC0 | Text auswählbar | Keine Original-Lehrerunterlage")
        document.drawRightString(width - 60, 32, f"Physische PDF-Seite {number} / 2")
        document.showPage()
    document.save()


if __name__ == "__main__":
    output = Path(__file__).resolve().parents[2] / "output" / "pdf" / "smart10-unterrichtsbeispiel.pdf"
    create_pdf(output)
    print(output)
