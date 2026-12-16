# Play2Learn

KI-gestützte Spieleplattform für Game-based Learning.

## Aktueller Spiel- und Datenbankstand

Die Umsetzung der Classroom-Todos, der lokale Start mit dauerhafter H2-Datenbank,
das optionale PostgreSQL-Profil und die Schritte für den **späteren manuellen**
LeoCloud-Rollout stehen in [docs/classroom-todos-implementation.md](docs/classroom-todos-implementation.md).
Brain 12 und Clue Jam werden aus der Spieleübersicht gestartet; CSV-Vorlagen und
Import befinden sich in „Spiel erstellen“. Lehrkräfte erreichen die Klassenstatistik
und den Clue-Jam-Verlauf über die Navigation. In Produktion bleiben Migration und
persistierende Spielabläufe bis zur ausdrücklichen Freischaltung deaktiviert.

## Lokaler Ollama-Prototyp

Unter `http://localhost:4200/createGame` können Lehrkräfte und Admins PDF-Inhalte
mit Ollama erstellen. Brain 12 im Modus „Wahr oder falsch“ erzeugt zwölf Karten.
Clue Jam schlägt eine Karte mit sechs Begriffen vor.

Wähle eine PDF-Datei bis 10 MiB mit höchstens 200 physischen Seiten. Die App wertet
standardmäßig das ganze PDF aus. Über „Seitenbereich auswählen“ lässt sich der
Auszug begrenzen. Bei mehr als 36.000 UTF-8-Bytes auslesbarem Text muss der Bereich
verkleinert werden. Seiten ohne ausreichend auslesbaren Text werden bei gemischten
Auszügen in der Vorschau genannt. Längere Auszüge verarbeitet Ollama abschnittsweise.

Prüfe Vorschau und Originalquellen vor der Übernahme. „Spiel speichern“ speichert
die bearbeiteten Karten. „Quellen-Nachweis herunterladen“ legt einen JSON-Bericht
mit dem KI-Vorschlag, Seitenzahlen und Zitaten für deine Unterlagen ab.
Die CSV-Vorlage ist für eigene oder bereits tabellarisch erfasste Spielinhalte gedacht.
Eine CSV-Datei kann mehrere Karten enthalten. Für Clue Jam enthält jede Karte sechs
Begriffe. Der Quellen-Nachweis lässt sich nicht über den CSV-Importer einlesen.

Nach der KI-Übernahme führt „Übernommene Fragen bearbeiten“ zum Frageneditor.
Dort lassen sich eigene Fragen hinzufügen und einzelne Fragen entfernen, auch die
letzte. Unter „Entfernte Fragen“ können sie mit ihren bearbeiteten Karten wieder
eingesetzt werden. „Karte leeren“ leert nur einen der zwölf Kartenplätze; gesicherte
Inhalte lassen sich pro Karte wiederherstellen. Bei KI-Karten funktioniert das auch,
wenn der Text direkt im Eingabefeld gelöscht wurde. „Leere Karten wiederherstellen“
füllt nur leere Karten und erhält ausgefüllte, selbst bearbeitete Karten. Ein geänderter
zentraler KI-Fragetext kann separat wiederhergestellt werden.

Beim Wechsel von Spieltyp oder Brain-12-Modus bleiben die jeweiligen Fragenlisten im
offenen Editor erhalten und erscheinen bei der Rückkehr wieder. CSV-Import ergänzt
vorhandene Fragen. Diese Wiederherstellungsdaten gelten nur bis zum Verlassen oder
Neuladen der Seite und werden nicht als Spielinhalte gespeichert.

Backend, Frontend und der lokale Ollama-Dienst müssen laufen. Die Dev-Konfiguration
nutzt `http://127.0.0.1:11434` mit `qwen3.5:4b-q4_K_M`. Für einen späteren Serverbetrieb
sind `OLLAMA_ENABLED=true`, `OLLAMA_URL` und gegebenenfalls `OLLAMA_MODEL` zu setzen.
In Prod ist die KI-Anbindung standardmäßig deaktiviert. Uploads werden nur im
Arbeitsspeicher verarbeitet und nicht dauerhaft gespeichert. Die Antwort kann
mehrere Minuten benötigen. Im Browser werden PDF-Auswertung, KI-Vorbereitung,
die tatsächlich erzeugten Karten (0–12) und die abschließende Quellenprüfung angezeigt.
Der Balken zählt Karten und schätzt keine verbleibende Zeit. Während Vorbereitung
und Prüfung bleibt er unbestimmt. Verstrichene Sekunden und „Abbrechen“ sind direkt
darunter sichtbar. Abbruch oder Verlassen der Seite beendet die Verbindung; es gibt
keine dauerhaften Aufträge und keine Wiederaufnahme nach Neuladen. Vorhandene
Editorinhalte bleiben erhalten, Spiele werden weiterhin erst explizit gespeichert.
Belohnungen bleiben ein späterer Schritt.

Die authentifizierten Endpunkte `/api/ai/smart10/stream` und `/api/ai/clue-jam/stream`
liefern Fortschritt und Ergebnis als Server-Sent Events. Der ursprüngliche JSON-Endpunkt
`/api/ai/smart10` bleibt verfügbar. Die Endpunkte erlauben zusammen höchstens eine laufende
Generierung pro Backend-Instanz; das Zeitlimit beträgt 600 Sekunden einschließlich
des Lesens der Ollama-Antwort. Die Fortschrittsanzeige benötigt Backend und Frontend
auf diesem Stand. Reverse-Proxys müssen SSE ungepuffert weiterleiten.

Der ursprüngliche eigenständige CLI-Prototyp, Startskripte und Messdaten bleiben unter
[tools/ollama-smart10](tools/ollama-smart10/README.md) erhalten. Das Backend nutzt
PDFBox und die Ollama-HTTP-API direkt und benötigt dafür kein Python.

## Für Teammitglieder mit Codex

Die gemeinsamen Projektregeln stehen in [`AGENTS.md`](AGENTS.md). Wer eigene
sichtbare Supervisor- und Spezialisten-Chats einrichten möchte, verwendet die
Anleitung und den kopierbaren Einrichtungsauftrag in
[`docs/codex-team-setup.md`](docs/codex-team-setup.md). Diese Datei erstellt
keine Chats automatisch; jedes Teammitglied startet die Einrichtung im eigenen
Codex-Konto ausdrücklich selbst.

## OpenSpec

Neue, größere Funktionen können als OpenSpec-Change geplant werden. Die
Projektkonfiguration liegt in `openspec/config.yaml`; die Codex-Workflows liegen
unter `.agents/skills/`. Bei offenen Fragen hilft `$openspec-explore`. Ein
erster Change kann mit `$openspec-propose` erstellt, nach gemeinsamer Durchsicht
mit `$openspec-apply-change` umgesetzt, mit `$openspec-verify-change` geprüft
und nach Abschluss mit `$openspec-archive-change` archiviert werden. Für eine
gezielte Sicherheitsanalyse ist zusätzlich `$security-threat-model` vorhanden.

In Codex heißen die Skills `$openspec-*`; die Schreibweise `/opsx:*` gehört zu
anderen unterstützten Assistenten. `verify` ersetzt weder die projektspezifischen
Tests noch ein unabhängiges Review.

Der fachliche Entwurf in `docs/datenmodell-v1.md` dient als Grundlage für neue
Changes. Er beschreibt noch nicht den implementierten Datenbankstand. Der erste
geplante Change liegt unter `openspec/changes/game-visibility-and-ownership/`;
seine Anforderungen sind noch nicht implementiert.

## Backend

Das Backend ist als Quarkus-Anwendung vorbereitet und verwendet den
Schul-Keycloak der HTL Leonding. Die LDAP-Daten der Schule werden nicht direkt
aus der Anwendung gelesen, sondern kommen über Claims im Keycloak Token.

Wichtige Endpoints:

```text
GET /api/health
GET /api/auth/me
GET /api/users/me
PUT /api/users/me
GET /api/users          # TEACHER oder ADMIN
PATCH /api/users/{id}   # ADMIN
GET /api/games
GET /api/games/grouped
GET /api/games/type/{gameType}
GET /api/games/{id}
POST /api/games         # TEACHER oder ADMIN
PUT /api/games/{id}     # TEACHER oder ADMIN
DELETE /api/games/{id}  # TEACHER oder ADMIN
WS  /user-socket
GET /api/docs
```

Die Keycloak-Anbindung läuft über den gleichen `AuthProvider`. Die fachliche
Datenbank für Userprofile, Fortschritt, Spiele und KI-Daten bleibt dadurch
stabil. Siehe `docs/auth-architecture.md`.

Eine einfache deutsche Erklärung zu Login, Userverwaltung, Docker, GHCR,
Kubernetes und LeoCloud steht in `docs/projektstand-einfach-erklärt.md`.

Lokal testen:

```bash
./mvnw test
```

Backend mit Keycloak-Login lokal starten:

```bash
./mvnw quarkus:dev \
  -Dquarkus.console.enabled=false \
  -Dquarkus.analytics.disabled=true \
  -Ddebug=false
```

Das Frontend sendet nach dem Schul-Login einen Bearer Token mit:

```text
Authorization: Bearer <keycloak-token>
```

Die integrierte Test-Loginseite ist danach unter `http://localhost:8080/`
erreichbar. Wenn Keycloak eine `invalid redirect_uri` Meldung zeigt, muss der
Keycloak-Client `frontend` von einem Admin für die lokale URL und die LeoCloud-
URL freigeschaltet werden.

Im Dev-Modus verwendet das Backend dateibasiertes H2 unter .local-data/; Tests verwenden H2 im Speicher. Das gebaute Docker-/LeoCloud-
Artefakt verwendet im `prod`-Profil PostgreSQL.

## Frontend und Spiele

Der Ordner `Website/Frontend` enthält das Angular-Frontend der Spieleplattform.
Im Docker-Build wird dieses Frontend gebaut und anschließend vom Quarkus-
Backend als statische Web-App ausgeliefert.

Das frühere separate Demo-Backend der Website wurde entfernt. Die fachlich
relevanten Teile daraus sind im Hauptbackend integriert:

```text
Game
Question
AnswerOption
GET /api/games
WS /user-socket
```

Damit laufen Login, Userverwaltung, Spiele-API und PostgreSQL über dasselbe
Backend.

## LeoCloud

Dieses Projekt ist für ein LeoCloud-Deployment vorbereitet.

- Namespace: `student-it220269`
- Host: `it220269.cloud.htl-leonding.ac.at`
- Image: `ghcr.io/davidberghahn/diplomarbeit-gamebased-learning:latest`
- Datenbank-Service: `gamebased-learning-postgres`

Beim nächsten Start legt das Backend die zwei freigegebenen gespeicherten
Programmier-Beispiele für Brain 12 und Clue Jam an, falls ihre IDs noch fehlen.
Details und die notwendige Spielfreischaltung `SMART10_PERSISTENCE_ENABLED=true`
stehen in [der Rollout-Anleitung](docs/classroom-todos-implementation.md#freigegebene-beispielspiele-für-den-nächsten-rollout-5-november-2026).

Deployment:

```bash
kubectl config use-context leocloud
kubectl apply -n student-it220269 -f k8s/postgres.yaml
kubectl apply -n student-it220269 -f k8s/backend.yaml
kubectl apply -n student-it220269 -f k8s/backend-ingress.yaml
kubectl rollout status deployment/gamebased-learning-api -n student-it220269
```

Danach sollte die Seite erreichbar sein unter:

```text
https://it220269.cloud.htl-leonding.ac.at/
```

Healthcheck:

```bash
curl https://it220269.cloud.htl-leonding.ac.at/api/health
```
