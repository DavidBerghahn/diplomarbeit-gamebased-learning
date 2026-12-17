## Context

Das Spielstudio unterstützt neue Inhalte, CSV und PDF-KI, Spielkopien, die Übernahme vorhandener Fragen und die Bearbeitung eigener Clue-Jam-Spiele.

## Goals / Non-Goals

**Goals**

- Kurze Einrichtung und jeweils eine sichtbare Frage oder Begriffskarte.
- Sprung von der Zusammenfassung zur unvollständigen Eingabe.

**Non-Goals**

- Erweiterung der PDF-Generierung auf zusätzliche Modi oder dauerhafte Entwurfsspeicherung im Browser.

## Decisions

Schritt und ausgewählte Frage sind lokaler Zustand im vorhandenen Editor. Die bestehenden Entwürfe, Wiederherstellungsdaten und laufenden PDF-Vorgänge leben weiterhin in der Komponente. Vollständigkeit wird aus den Daten aller aktiven Fragen abgeleitet, da nur der ausgewählte Eintrag als Formular gerendert wird. Eine Spielkopie lädt die autorisierten Quellinhalte über die Spielbibliothek. Erst beim Speichern legt der Kopier-Endpunkt das Spiel mit den geprüften Inhalten und der gewählten Sichtbarkeit an. In Phase 2 steht der PDF-Upload für unterstützte Modi direkt über der Inhaltsauswahl.

## Risks / Trade-offs

Ältere Clue-Jam-Karten mit fünf Begriffen erhalten im Entwurf ein leeres sechstes Feld. Die Lehrkraft vervollständigt die Karte vor dem Speichern der Kopie.
