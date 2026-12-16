## Context

Das Spielstudio unterstützt neue Inhalte, CSV und PDF-KI, Spielkopien, die Übernahme vorhandener Fragen und die Bearbeitung eigener Clue-Jam-Spiele.

## Goals / Non-Goals

**Goals**

- Kurze Einrichtung und jeweils eine sichtbare Frage oder Begriffskarte.
- Sprung von der Zusammenfassung zur unvollständigen Eingabe.

**Non-Goals**

- Erweiterung der PDF-Generierung auf zusätzliche Modi oder dauerhafte Entwurfsspeicherung im Browser.

## Decisions

Schritt und ausgewählte Frage sind lokaler Zustand im vorhandenen Editor. Die bestehenden Entwürfe, Wiederherstellungsdaten und laufenden PDF-Vorgänge leben weiterhin in der Komponente. Vollständigkeit wird aus den Daten aller aktiven Fragen abgeleitet, da nur der ausgewählte Eintrag als Formular gerendert wird. Die Servervalidierung und der bisherige Speicherpfad bleiben bestehen.

## Risks / Trade-offs

Eine ältere Clue-Jam-Kopie kann nach dem Anlegen die Ergänzung eines sechsten Begriffs erfordern. Der Editor bringt die Lehrkraft in diesem Fall zurück zur betroffenen Karte.
