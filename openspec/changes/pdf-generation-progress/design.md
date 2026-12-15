# Design

## Context
Ausgangspunkt ist der saubere Commit 96b146b. Der bestehende POST liefert erst nach vollständiger Generierung JSON. Ollama kann Nachrichten als NDJSON streamen; die Gesamtdauer ist vorab unbekannt.

## Goals / Non-Goals
**Goals:** Echte Zwischenstände bei unveränderten Zugriffsrechten und Quellenprüfungen.
**Non-Goals:** Persistente Jobs, Wiederaufnahme nach Neuladen, mehrere parallele Generierungen, Änderungen an der DB oder Bereitstellung.

## Decisions
- Zusätzlicher POST `/api/ai/smart10/stream` als SSE mit authentifiziertem Fetch. Der synchrone Endpunkt bleibt erhalten. Das vermeidet einen Auftragspeicher und zusätzliche Polling-/Besitzendpunkte.
- Ollama streamt beim neuen Aufruf. Nur syntaktisch vollständig empfangene Kartenobjekte zählen. Der Balken zeigt ausdrücklich Kartenfortschritt (0–12), keinen Zeitanteil; Modellvorbereitung und Quellenprüfung bleiben unbestimmt.
- Ereignisse enthalten nur Phase, Kartenzahl oder das vollständig geprüfte Ergebnis beziehungsweise eine Fehlermeldung. Keine PDF-Zitate in Zwischenständen und keine automatische Übernahme.
- Die blockierende Generierung läuft auf einem Worker. Abbruch schließt den Request; Verbindungstrennung unterbricht die Worker-Aufgabe. Das Zeitlimit umfasst auch das Lesen des Antwortstroms. Die bestehende Sperre gilt für beide Endpunkte.
- Browser verwaltet genau einen Stream, stoppt ihn bei Verlassen und zeigt Laufzeit, Fehler und explizite Abbruchmeldung. Kein Wiederverbinden mit automatischer Neugenerierung.

## Risks / Trade-offs
- Modellvorbereitung liefert keinen messbaren Prozentwert → ehrliche Phase mit unbestimmtem Balken.
- Unterbrochener oder ungültiger Strom → kein Erfolg und kein übernehmbares Teilergebnis, erneuter Versuch möglich.
- Proxy-Pufferung → SSE ohne Cache/Transformation und `X-Accel-Buffering: no`; lokale Übertragung testen, kein Cloud-Rollout.

## Migration Plan
Keine Migration. Backend und Frontend zusammen aktualisieren. Rückkehr zum bestehenden synchronen Aufruf möglich; keine gespeicherten Spiele betroffen.
