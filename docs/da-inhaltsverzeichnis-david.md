# Persönliches DA-Inhaltsverzeichnis – David Berghahn

**Individuelle Themenstellung laut DA-Antrag:** Entwicklung einer skalierbaren Backend-Struktur für Benutzerkonten, Lernfortschritte und Spielergebnisse in einer Plattform für Game-based Learning.

## 1. Aufgabenstellung und Anforderungen

- 1.1 Anforderungen an Benutzerkonten, Spielergebnisse und Lernfortschritte
- 1.2 Rollen und zulässige Plattformfunktionen für Schüler, Lehrkräfte und Administratoren
- 1.3 Schnittstellen zu den Lernspielen und zur KI-Funktion

## 2. Backend-Architektur

- 2.1 Technologieauswahl für Backend und Datenbank
- 2.2 Aufbau der Quarkus-Anwendung und Verantwortlichkeiten der Komponenten
- 2.3 REST-Schnittstellen für Benutzerverwaltung, Spielkatalog und Statistik
- 2.4 Anbindung der Lernspiele und Übergabe abgeschlossener Partien

## 3. Benutzerverwaltung und Zugriffsschutz

- 3.1 Anmeldevarianten und Begründung der Wahl des Schul-Keycloak
- 3.2 Zuordnung von Schulidentität, Benutzerkonto und Klasse
- 3.3 Rollen, Eigentümerschaft und Sichtbarkeit von Spielen
- 3.4 Serverseitige Begrenzung der Klassenstatistik und Behandlung klassenübergreifender Partien

## 4. Datenmodell und Persistenz

- 4.1 Entity-Relationship-Diagramm und gemeinsame Basistabellen
- 4.2 Spieltypen, Spielfamilien, Kopien und Versionen
- 4.3 Speicherung abgeschlossener Partien, Teilnahmen und Punkte
- 4.4 Zuordnung der Ergebnisse zum Benutzer und Auswertung nach aktueller Klasse
- 4.5 Datenbankmigrationen mit Flyway und Trennung der Entwicklungs- und Produktionsdatenbank
- 4.6 Erweiterbarkeit am Beispiel eines Blitzquiz und eines Bildquiz

## 5. Integration und Deployment

- 5.1 Zusammenspiel von Angular, Quarkus und PostgreSQL
- 5.2 Backend-Schnittstelle zur KI-Fragengenerierung und Abgrenzung zu Fabians Modell- und Inhaltsteil
- 5.3 Container, Konfiguration und Deployment auf LeoCloud
- 5.4 Prüfung der laufenden Version und Datenbankverbindung

## 6. Prüfung und Bewertung

- 6.1 Tests für Login, Rollen und Klassenabgrenzung
- 6.2 Tests für abgeschlossene Partien, Punkte und wiederholte Übermittlung
- 6.3 Bewertung der Architektur anhand gemessener oder nachvollziehbarer Kriterien
- 6.4 Grenzen der bisherigen Umsetzung und Erweiterungsmöglichkeiten
