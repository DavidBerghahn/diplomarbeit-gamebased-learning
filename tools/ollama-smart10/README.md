# Lokaler PDF/Ollama-Prototyp

**Browserintegration:** Inzwischen ist ein PDF-Upload in der regulären Spielerstellung
unter `http://localhost:4200/createGame` verfügbar (Lehrkraft-/Admin-Login, Smart10,
Wahr/Falsch). Diese Anleitung beschreibt weiterhin das eigenständige CLI.
Die Browseranbindung verwendet einen Quarkus-Endpunkt mit PDFBox und benötigt kein Python.

Dieser Prototyp erzeugt **eine zentrale Smart10-Frage mit zwölf Wahr/Falsch-Karten**
aus ausgewählten Seiten eines deutschsprachigen PDFs. Er läuft eigenständig und
legt noch kein Spiel an. Fortschritt, Belohnungen, Backend-/Editor-Anbindung und
LeoCloud sind nicht Teil dieses Schritts.

## Auf diesem Rechner starten

Die offizielle Ollama-Standalone-Version wurde lokal nach
`.local-data/ollama-runtime/` entpackt. Programm und Modelle gehören nicht in Git.
Der zum Testen verfügbare Python-Interpreter ist lokal in
`.local-data/ollama-smart10-python.txt` vermerkt; `run-demo.ps1` liest diesen Pfad.
Dieser lokale Vermerk wird ebenfalls nicht versioniert. Die Skripte unten werden
aus dem Repository-Hauptverzeichnis aufgerufen.

In **Terminal 1** den lokalen Dienst starten und das Fenster offen lassen:

```powershell
.\tools\ollama-smart10\start-ollama.ps1
```

In **Terminal 2** das ausgewählte Modell einmal herunterladen und die Demo starten:

```powershell
.\.local-data\ollama-runtime\ollama.exe pull qwen3.5:4b-q4_K_M
.\tools\ollama-smart10\run-demo.ps1
```

Der Modell-Download benötigt rund 3,3 GB zusätzlich zur lokalen Ollama-Laufzeit.
`start-ollama.ps1` bindet nur an `127.0.0.1:11434` und speichert Modelle unter
`.local-data/ollama-models/`. Zum Beenden im ersten Terminal Strg+C drücken.
Falls Ollama bereits über seine normale Windows-App läuft, diesen Dienst nutzen
und keinen zweiten Server auf demselben Port starten.

Anderes PDF beziehungsweise andere physische Seiten:

```powershell
.\tools\ollama-smart10\run-demo.ps1 -Pdf 'C:\Unterricht\Skript.pdf' -Pages '2-3,5'
```

Die Seitenangabe zählt PDF-Seiten ab **1**, unabhängig von gedruckten Seitenzahlen.
Auswählbarer Text ist erforderlich. Scans, verschlüsselte PDFs und zu große Auszüge
werden abgewiesen. Es findet kein OCR und kein stilles Kürzen statt.

## Andere Rechner / normale Python-Installation

Python 3.11+ und [Ollama für Windows](https://ollama.com/download/windows) installieren.
Abhängigkeiten am besten in einer eigenen Umgebung installieren:

```powershell
py -3 -m venv tools/ollama-smart10/.venv
.\tools\ollama-smart10\.venv\Scripts\python.exe -m pip install -r tools/ollama-smart10/requirements.txt
ollama pull qwen3.5:4b-q4_K_M
.\tools\ollama-smart10\run-demo.ps1 -Python '.\tools\ollama-smart10\.venv\Scripts\python.exe'
```

Das mitgelieferte eigene Text-PDF liegt unter
`output/pdf/smart10-unterrichtsbeispiel.pdf` und ist ausdrücklich keine echte
Lehrerunterlage. Der Quelltext in `make_sample_pdf.py` erzeugt es erneut:

```powershell
py -3 tools/ollama-smart10/make_sample_pdf.py
```

## Ergebnis und Nachweise

Jeder Versuch erhält ein neues Verzeichnis unter `.local-data/ollama-smart10/`.
Nichts wird bei einem erneuten Lauf überschrieben. Dort stehen:

| Datei | Inhalt |
| --- | --- |
| `source.json` | Nur ausgewählte Seiten, normalisierter Text, Dateiname und SHA-256 des PDFs |
| `request.json` | Vollständiger Prompt, JSON-Schema und konkrete Optionen |
| `model.json` | Informationen zum tatsächlich angesprochenen lokalen Modell |
| `raw-response.json` | Unveränderte JSON-Antwort des Ollama-Dienstes, sobald vorhanden |
| `result.json` | Nur bei bestandener Struktur-/Quellenprüfung: Vorschlag und Prüfstatus |
| `review.md` | Zwölf Einzelprüfungen für Lösungen und Begründungen |
| `metrics.json` | Tatsächliche Laufzeit, Version, Digest, Einstellungen und Ollama-Messwerte |
| `error.json` | Nur bei Fehler: Diagnose, ohne gültiges Ergebnis vorzutäuschen |

Die grundlegende Vorschlagsstruktur ist in `proposal.schema.json` festgelegt. Eine Karte enthält
`position`, `statement`, die echte Boolean-Lösung `answer`, `explanation` sowie
`source.page` und `source.quote`. Es werden genau sechs wahre und sechs falsche
Aussagen verlangt. Für die Generierung konkretisiert `request.json` das Schema:
ungerade Positionen sind wahr, gerade falsch. Das wird vor der Generierung mit
festen Schemawerten vorgegeben; die erhaltenen Lösungen werden nicht nachträglich
umetikettiert. Wortgleiche Aussagen werden auch bei abweichender Großschreibung
oder abschließenden Satzzeichen zurückgewiesen. Bedeutungsvolle Zeichen wie #,
; und Vergleichsoperatoren bleiben erhalten. Inhaltlich ähnliche Umformulierungen benötigen
weiterhin menschliche Prüfung.

Die lokale Prüfung vergleicht **alle zwölf Zitate mit der jeweiligen PDF-Seite**
und prüft Kartenzahl, Positionen, Pflichtfelder, Typen und Verteilung. Sie beweist
keine inhaltliche Richtigkeit: Auch ein echtes Zitat kann falsch interpretiert
werden. Deshalb bleibt `truth_values_reviewed=false` und `review_required=true`.
Insbesondere Falschaussagen müssen mit der Begründung durch die Quelle widerlegt
werden. Das `review.md` ist vor der Übergabe fachlich auszufüllen.
Falsch markierte Aussagen, die wortgleich im Quellenzitat stehen, bekommen außerdem
einen ausdrücklichen Prüfhinweis. Das ist eine Heuristik und keine automatische
inhaltliche Entscheidung.

Für Davids spätere Anbindung benötigt man **PDF, result.json, metrics.json und die
ausgefüllte Prüfliste**. In der Auswertung separat nennen: belegte Zitate, fachlich
richtige Lösungen, notwendige Korrekturen und Laufzeit. Testserver-Antworten sind
keine echten Modellmessungen. Persönliche Unterrichts-PDFs und Laufverzeichnisse
werden nicht automatisch in Git übernommen.

## Modell und Startwerte

| Einstellung | Wert |
| --- | --- |
| Modell | `qwen3.5:4b-q4_K_M` (konkrete 4-Bit-Variante) |
| Temperature | `0.7` |
| top_p / top_k | `0.8` / `20` |
| seed | `42` |
| num_ctx / num_predict | `16384` / `4096` |
| Thinking / Streaming | `false` / `false` |
| Zeitlimit | 600 Sekunden pro Generierungsanfrage |

Diese Werte sind ein dokumentierter Ausgangspunkt, kein nachgewiesenes Optimum.
Der Seed garantiert keine identische Ausgabe über verschiedene Hardware oder
Ollama-Versionen hinweg. Maßgeblich für Wiederholbarkeit sind auch PDF-Hash,
Seitenauszug, Prompt, genaue Ollama-Version und Modelldigest. Das Modell ist auf
einem Rechner mit rund 32 GB RAM als kompakter erster Kandidat gewählt worden;
GPU-Nutzung, Laufzeit und Qualität sind am echten Lauf zu messen.

## Direktes CLI und Tests

Mit dem jeweils verwendeten Python-Interpreter:

```powershell
py -3 tools/ollama-smart10/smart10_ollama.py generate --pdf output/pdf/smart10-unterrichtsbeispiel.pdf --pages 1-2
py -3 tools/ollama-smart10/smart10_ollama.py validate --pdf output/pdf/smart10-unterrichtsbeispiel.pdf --pages 1-2 --result 'PFAD-ZUM-LAUF/result.json'
py -3 -m unittest discover -s tools/ollama-smart10 -v
```

`validate` benötigt keinen Modellaufruf. Bei gespeicherten Laufdateien wird auch
der ursprüngliche PDF-Hash kontrolliert. Fehler enden mit Exitcode 2 und einer
konkreten Meldung; Ergebnisse werden nicht durch erfundene Ersatzkarten ergänzt.
Standardbibliothek-HTTP statt zusätzlichem Ollama-SDK, pypdf für PDF-Text; reportlab
wird nur zum Erstellen des Beispiel-PDFs und für die Tests benötigt.

## Quellen

- [Ollama-Modell und Downloadgröße](https://ollama.com/library/qwen3.5:4b-q4_K_M)
- [Offizieller Windows-/Standalone-Betrieb](https://docs.ollama.com/windows)
- [Chat-API und Messwerte](https://docs.ollama.com/api/chat)
- [Strukturierte JSON-Ausgaben](https://docs.ollama.com/capabilities/structured-outputs)
- [Herstellerempfehlungen zu Modellparametern](https://huggingface.co/Qwen/Qwen3.5-4B)

## Verifizierter Stand

PDF erzeugt und beide Seiten visuell geprüft. Automatisierte Tests verwenden einen
ausdrücklich gekennzeichneten lokalen HTTP-Testserver. Ollama 0.40.22 läuft lokal;
das echte Modell ist heruntergeladen. Der zunächst blockierte kombinierte Start
konnte nach erneuter Nutzerbitte direkt ausgeführt werden. Der erste echte Lauf
benötigte 121,856 Sekunden für die Modellanfrage und wurde korrekt abgewiesen:
zwölf Quellenzitate vorhanden, aber elf Wahr- und eine Falsch-Markierung. Die
Falsch-Markierung zur Kommentar-Syntax widersprach dem PDF. Das führte zu einer
präziseren Generierungsvorgabe mit vorgegebenen Positionen und Wahr/Falsch-Werten.
Mit Few-Shot-Anweisung und der Reihenfolge Lösung → Quelle → Aussage lief ein
weiterer Aufruf in **152,641 Sekunden** (Modellanfrage) beziehungsweise **152,916
Sekunden** (Gesamtablauf). Alle zwölf Lösungen stimmen beim assistierten
Quellenabgleich. Zwei Begründungen wurden in einer separaten Fassung präzisiert.
Die unveränderte Modellausgabe bleibt unter [examples/model-output.json](examples/model-output.json)
erhalten; [examples/reviewed-proposal.json](examples/reviewed-proposal.json) enthält
die explizit dokumentierten Präzisierungen. Eine Lehrkraftfreigabe wird dadurch
nicht behauptet. [Einzelprüfung](examples/review.md) und
[Auswertung für David](examples/demo-report.md) erklären die Grenzen und Messwerte.
Ein erneuter Aufruf nach Dienstneustart lieferte in 171,353 Sekunden erneut zwölf
Karten mit Quellenzitaten. Die abweichenden Formulierungen und verbleibenden
redaktionellen Mängel sind in der Auswertung separat dokumentiert. 15 automatisierte
Tests bestehen. Ein echter Modelllauf ersetzt weiterhin keine fachliche Freigabe.
