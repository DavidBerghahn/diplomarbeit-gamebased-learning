# Design
## Context
Ausgangspunkt d373846 mit funktionierendem lokalen Skriptprototyp und bestehender authentifizierter Spielerstellung. Nutzer korrigiert die bisherige Abgrenzung ausdrücklich um Browser/Backend-Anbindung.
## Goals / Non-Goals
**Goals:** Im Browser PDF hochladen, Seiten wählen, zwölf Karten mit Quellen prüfen und als neue editierbare Frage hinzufügen.
**Non-Goals:** Job-/Fortschrittsverwaltung, Belohnungen, automatische Veröffentlichung, Cloud-Rollout und persistente Quellenmigration.
## Decisions
PDF bis 5 MiB als JSON/Base64, maximal sechs ausgewählte Seiten, Extraktion mit PDFBox. Backend-Ziel und Modell nur serverseitig konfigurierbar; keine clientseitigen Zieladressen. Ein synchroner, begrenzter Generierungsaufruf pro Instanz, Zeitlimit 600 Sekunden. Keine Netzwerkweiterleitungen. Dokumenttext nur im Arbeitsspeicher, keine Prompt-Logs oder dauerhaften Uploads. Dev aktiviert, Prod nur per OLLAMA_ENABLED. Quellenprüfung und Vorschlagsvalidierung entsprechend Skript; menschliche Prüfung bleibt erforderlich. Übernahme fügt Inhalte hinzu und erhält vorhandene Fragen. Quellen bleiben in Vorschau/JSON-Download; das bestehende Spielschema speichert sie noch nicht.
## Risks / Trade-offs
- Lange CPU-Laufzeit → Wartehinweis und gesperrter Doppelaufruf, keine Prozentanzeige.
- Korrekte Zitate mit falschen Lösungen → explizite Prüfbestätigung, editierbare Inhalte, keine automatische Anlage.
- PDF-/Modellfehler → serverseitige Grenzen, konkrete Meldung und unveränderte Editorinhalte.
