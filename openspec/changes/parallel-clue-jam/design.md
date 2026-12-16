# Design

## Context

Ausgangscommit `5558aec`. Der Raumdienst hält aktuell einen einzelnen Clue-Jam-Zug. Die Lobby rendert diese eine Phase. Gespeicherte Versuche enthalten Team, Punktentscheidung und Korrekturstatus.

## Goals / Non-Goals

**Goals:** Teambezogene Aktionen synchronisieren, Informationen pro Verbindung filtern und die bestehende Ergebnisverbuchung für eine gemeinsame Runde nutzen.

**Non-Goals:** Neue Punkteformel, Änderung an Brain 12 oder Wiederaufnahme einer abgebrochenen Verbindung.

## Decisions

- Raumphasen für Ziehen, paralleles Spielen und Auswertung. Der Server verwaltet je Team Ratenden, Kartenposition, Hinweise und Tipp. Ein gemeinsamer Ziehindex reserviert Karten atomar. Gleichzeitiges Ziehen würde das ausdrücklich gewünschte Ziehen in Teamreihenfolge aufheben.
- WebSocket-Ansichten pro Empfänger erzeugen. Spieler sehen ihren Teamzustand und den gemeinsamen Abgabefortschritt. Hinweise vor dem Tipp stehen dem Ratenden erst nach vollständiger Abgabe zur Verfügung. Beim Urteil sieht der Host alle Hinweise des aktuellen Versuchs, auch ausgeblendete Duplikate. Derselbe Filter gilt für Broadcast und direkte Antworten.
- Host-Befehle binden das Urteil an Runde und Versuch. Stale oder doppelte Nachrichten bewerten dadurch nicht versehentlich das nächste Team. Abschluss und nachträgliche Punktkorrektur nutzen bestehende Versuchs- und Ergebnisdatensätze.
- Neue Inhalte, Vorlagen und mitgelieferte Beispiele nutzen sechs Begriffe. Der Raum prüft die kleinste Potgröße über alle Karten vor dem Start. Bestehende Inhalte mit fünf Begriffen bleiben für kleinere Gruppen unverändert spielbar. Der Editor stellt beim Bearbeiten einen sechsten Platz bereit.

## Risks / Trade-offs

- Ohne Tipp wartet die Runde weiter. Es gilt der bestehende Raumabbruch beim Verlassen oder Verbindungsverlust. Automatische Tipps werden nicht eingeführt.
- Die ältere Fünf-Begriffe-Regel in `smart10-session-persistence` beim Umsetzen mit diesem Change abgleichen.

## Migration Plan

Frontend und Backend gemeinsam veröffentlichen. Gespeicherte Karten und bisherige Ergebnisse bleiben lesbar. Sechs-Begriffe-Inhalte vor einem Rückwechsel auf einen Stand mit Fünf-Begriffe-Validierung berücksichtigen.
