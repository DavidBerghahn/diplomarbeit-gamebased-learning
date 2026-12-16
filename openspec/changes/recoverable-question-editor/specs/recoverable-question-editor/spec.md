# Spec Delta

## Purpose
Autoren können übernommene KI-Inhalte und eigene Fragen im offenen Spiel-Editor bearbeiten, entfernen und ohne erneute Generierung wiederherstellen.

## ADDED Requirements

### Requirement: Einzelne Fragen bearbeiten und wiederherstellen
Der Editor SHALL nach KI-Übernahme weitere manuelle Fragen anbieten und jede einzelne Frage einschließlich der letzten entfernen lassen. Entfernte Fragen SHALL mit allen aktuellen Inhalten im offenen Editor wiederherstellbar sein, ohne andere Fragen zu ändern oder dieselbe Frage doppelt einzufügen.
#### Scenario: KI-Frage entfernen und zurückholen
- **WHEN** ein Autor eine KI-Frage bearbeitet, entfernt und wiederherstellt
- **THEN** stehen Fragetext und alle zwölf Karten samt Bearbeitungen wieder bereit, ohne KI- oder Speicheraufruf.
#### Scenario: Eigene Frage ergänzen
- **WHEN** nach einer KI-Übernahme eine manuelle Frage hinzugefügt und eine andere entfernt wird
- **THEN** bleiben die übrigen Fragen unverändert editierbar und allein die aktive Liste wird gespeichert.

### Requirement: Einzelne Karten wiederherstellen
Smart10-Fragen SHALL stets zwölf Kartenplätze behalten. Das Leeren einer Karte SHALL nur deren Inhalt betreffen. Der zuletzt geleerte Inhalt und manuell geleerte KI-Inhalte SHALL gezielt wiederherstellbar sein. Sammelwiederherstellung SHALL bereits ausgefüllte Karten erhalten.
#### Scenario: Eine Karte leeren
- **WHEN** eine Karte geleert und wiederhergestellt wird
- **THEN** werden ihr Text und ihre Lösung wieder eingesetzt und die elf anderen Karten bleiben unverändert.
#### Scenario: KI-Text direkt im Feld löschen
- **WHEN** ein Autor den Text einer übernommenen KI-Karte manuell leert
- **THEN** ist der ursprüngliche KI-Inhalt ohne erneute Generierung wiederherstellbar.

### Requirement: Auswahlwechsel erhalten Inhalte
Ein Wechsel des Spieltyps oder Smart10-Modus SHALL die bisherige Fragenliste für eine Rückkehr im offenen Editor erhalten. Wiederholte Auswahl derselben Option SHALL nichts löschen. CSV-Import SHALL vorhandene ausgefüllte Fragen erhalten.
#### Scenario: Modus wechseln und zurückkehren
- **WHEN** der Autor von Wahr/Falsch zu Reihenfolge und zurück wechselt
- **THEN** erscheinen die bisherigen Wahr/Falsch-Fragen samt Wiederherstellungsdaten erneut.
#### Scenario: Seite verlassen
- **WHEN** der Autor die Seite neu lädt oder verlässt
- **THEN** gilt keine dauerhafte Wiederherstellungsgarantie, worauf der Editor hinweist.
