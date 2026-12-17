## Why

Bei textreichen PDFs überschreitet der ausgewählte Auszug das Eingabebudget einer einzelnen Ollama-Anfrage. Lehrkräfte sollen auch aus größeren Auszügen einen prüfbaren Smart10-Vorschlag erzeugen können.

## What Changes

- Größere Seitenauszüge innerhalb fester Upload- und Textgrenzen abschnittsweise verarbeiten.
- Karten sequenziell erzeugen, Quellen je Abschnitt prüfen, doppelte Aussagen erkennen und fehlerhafte Abschnitte begrenzt neu versuchen.
- Fortschritt im bestehenden Editor über alle Abschnitte anzeigen.
- Weitere Brain-12-Blöcke aus demselben ausgewählten Auszug ohne erneuten Datei-Transfer erzeugen und vorhandene Fragen und Aussagen ausschließen.
- Einen reproduzierbaren CPU-Vergleich für Ollama vorbereiten.

## Capabilities

### New Capabilities

- `batch-pdf-smart10`: Abschnittsweise Smart10-Generierung aus PDF-Text.

## Impact

Quarkus-PDF-Generator, Editor-Upload und Ollama-Konfiguration. Der Vorschlag bleibt ein Smart10-Spiel mit zwölf Karten. Keine Datenbankmigration.
