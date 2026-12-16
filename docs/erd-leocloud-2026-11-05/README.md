# LeoCloud-ERD – 5. November 2026

## Gesamtbild und Detailblätter

Die vier Diagramme wurden mit dem am 16. November 2026 lesend exportierten
PostgreSQL-Schema `public` abgeglichen.

| Ansicht | Inhalt | Dateien |
| --- | --- | --- |
| Gesamt-ERD | 23 Tabellen mit allen 129 Attributen und Datentypen sowie allen 33 Fremdschlüsselbeziehungen | [SVG](erd-leocloud-gesamt.svg) · [PNG](erd-leocloud-gesamt.png) |
| Spiele und Versionen | Spiele, Versionen, Tags und die Verknüpfung mit Fragen | [SVG](erd-leocloud-spiele.svg) · [PNG](erd-leocloud-spiele.png) |
| Fragen und Antwortformate | Fragen, Frageversionen, Antwortformate, Smart10-Karten und Meldungen | [SVG](erd-leocloud-fragen.svg) · [PNG](erd-leocloud-fragen.png) |
| Partien, Teams und Ergebnisse | Partien, Teams, Konten, Teilnahmen, Antworten und Just-One-Versuche | [SVG](erd-leocloud-partien.svg) · [PNG](erd-leocloud-partien.png) |

Die Detailblätter zeigen alle Spalten und Datentypen der enthaltenen Tabellen.
Gemeinsame Tabellen können auf mehreren Blättern erscheinen. Zusammen decken
sie alle 129 Spalten und 33 Fremdschlüssel ab. Die Legende erklärt die
Krähenfußnotation. Beim Überfahren einer Linie im SVG werden die beteiligten
Quell- und Zielspalten angezeigt. Die technische Tabelle
`flyway_schema_history` steht im Gesamt- und Partienblatt separat.

## Ursprünglicher Export

Direkt aus einem ausschließlich lesenden Schemaexport der produktiven PostgreSQL-Datenbank abgeleitet. Keine Benutzerdaten enthalten. Flyway-Historie V1–V4 erfolgreich. Physisches Modell einschließlich Legacy- und technischen Tabellen; nicht der ältere fachliche Entwurf.

`erd-leocloud.svg` ist das zoombare Diagramm, `erd-leocloud.png` die Bildfassung. DOT und Mermaid sind bearbeitbare Quellen. `schema.json` enthält die extrahierten Spalten, Primär-/Unique-Schlüssel und tatsächlichen Fremdschlüssel.

Die Kanten zeigen SQL-Kardinalitäten: Ein Elternsatz kann zunächst auch keine Kinder besitzen. `?` bedeutet NULL zulässig; zusammengesetzte Schlüssel sind ausdrücklich aufgeführt. Genau zwölf Smart10-Karten werden zusätzlich durch Anwendung/Startvalidierung sichergestellt und sind keine alleinige FK-Kardinalität.

`just_one_attempts.session_id` hat einen echten FK auf `game_sessions`. `team_name` hat dagegen keinen FK auf `teams`; die gestrichelte Linie bezeichnet nur die fachliche Zuordnung derselben Session über den Teamnamen. `flyway_schema_history` ist eine eigenständige technische Tabelle.

Vorhandene Doppelbezüge (aktuelle Version gegenüber Historie, Frage gegenüber Frageversion, Session gegenüber gespielter Version) werden absichtlich nicht zu vermeintlich einfacheren Beziehungen zusammengefasst. Einige zusätzliche Konsistenzregeln werden im Backend geprüft. Ein Live-Snapshot kann durch spätere Migrationen veralten.

Prüfung: Der bestehende sichtbare Reviewer-Chat hat die Metadaten unabhängig gegen den Cloud-Schemaexport abgeglichen: 23 Tabellen, 129 Spalten, 23 Primärschlüssel, 15 Unique-Schlüssel und 33 Fremdschlüssel einschließlich vier zusammengesetzter Beziehungen ohne Abweichung. Der Supervisor hat die gerenderte Grafik visuell sowie die Anzahl ihrer Tabellen und Kanten geprüft. Die erfolgreiche Flyway-Historie V1–V4 wurde separat direkt lesend abgefragt. Es wurden keine Datenbankinhalte verändert, keine Migration ausgeführt und kein Commit oder Push vorgenommen.
