# Design

## Context
Sauberer Pull von 37b34d6 auf b3584fe. Heartbeat und Cloud-Konfiguration stammen aus Teamänderungen. Der Editor setzt bei Auswahlwechseln seine Fragenliste zurück; die KI-Übernahme ist pro Vorschlag gesperrt, auch nach Entfernung der übernommenen Frage.

## Goals / Non-Goals
**Goals:** Bearbeitung ohne Inhaltsverlust innerhalb des offenen Editors und weiterhin genau zwölf Smart10-Kartenplätze.
**Non-Goals:** Persistente Entwürfe im Browser, Rücknahme gespeicherter Spiele, Backend-/Modelländerungen, Rollout.

## Decisions
- Entfernte Fragen bleiben mit ihrer Position und ihrem Objekt in einer lokalen Liste. Wiederherstellung entfernt den Eintrag aus der Liste und erzeugt keine Kopie.
- Karten werden geleert statt aus dem Array entfernt. Lokale Sicherungen erlauben die Wiederherstellung des zuletzt geleerten Inhalts; separat kopierte KI-Originale erlauben auch nach direktem Leeren eines Eingabefeldes die Wiederherstellung. Unveränderte Nachbarkarten bleiben erhalten. Sammelwiederherstellung betrifft ausschließlich leere Karten.
- Fragenlisten und entfernte Fragen werden nach Spieltyp/Smart10-Modus getrennt im Komponenten-Arbeitsspeicher gehalten. Wiederholte Auswahl desselben Typs ist wirkungslos; Rückkehr stellt die Liste wieder her. CSV ergänzt nichtleere vorhandene Fragen.
- Alle Wiederherstellungsdaten bleiben UI-intern und werden nicht an die Spiele-API übertragen. Pflichtfelder verhindern das Speichern unvollständiger Karten; der Server prüft weiterhin zwölf vollständige Karten.

## Risks / Trade-offs
- Wiederherstellung nach Neuladen nicht verfügbar → Hinweis direkt im Editor.
- Versehentliche Duplikate → bereits wiederhergestellte Fragen können nicht erneut aus demselben Eintrag eingesetzt werden; KI-Übernahme bleibt einmalig.
- Dynamische Formulare beim Löschen → stabile Fragenidentitäten und DOM-Tests für erhaltene Eingabewerte.
