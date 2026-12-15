# Proposal

## Why

Für Fabians lokale Demo am 17. Dezember fehlt ein nachvollziehbarer Ablauf von auswählbaren PDF-Seiten zu einer prüfbaren Smart10-Frage. Modell, Eingabetext, Einstellungen, Laufzeit und Quellen müssen unabhängig von späterer Backend- und Editor-Anbindung dokumentierbar sein.

## What Changes

- Ein eigenständiges Python-Werkzeug extrahiert gewählte physische PDF-Seiten und spricht ausschließlich einen lokalen Ollama-Dienst an.
- JSON-Schema und lokale Prüfung verlangen eine zentrale Frage mit zwölf unterschiedlichen Wahr/Falsch-Karten, jeweils mit Quellenzitat, Seite und Begründung; sechs Karten sind wahr und sechs falsch.
- Ein eigenes deutschsprachiges Text-PDF, Startskript, Tests sowie ein echter gemessener Demo-Lauf machen die Anbindung reproduzierbar.
- Modellvariante `qwen3.5:4b-q4_K_M`, Ollama-Version, Modelldigest, Eingabe-Hash und Einstellungen werden aufgezeichnet.
- Quellenzuordnung wird automatisch geprüft; die fachliche Lösungsprüfung bleibt ausdrücklich eine menschliche Prüfung. Kein automatisches Anlegen von Spielen.

## Capabilities

### New Capabilities

- `local-pdf-smart10`: Lokale quellengestützte PDF-Generierung, Validierung und Demo-Auswertung.

### Modified Capabilities

Keine.

## Impact

Neue Dateien unter `tools/ollama-smart10/` und Projektübergabe. Python mit pypdf; reportlab nur für das eigene Beispieldokument. Ollama und Modelldateien bleiben unter dem ignorierten `.local-data/`-Pfad. Keine Änderungen an Spielengine, Login, Datenbank, Frontend, Fortschritt, Badges oder LeoCloud. Kein Commit oder Push ohne eigenen Auftrag. Umsetzung gemäß bestehender Nutzerentscheidung in diesem Chat.
