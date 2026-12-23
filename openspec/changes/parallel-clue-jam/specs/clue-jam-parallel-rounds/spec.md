# Spec Delta

## Purpose

Clue Jam lässt Teams gleichzeitig Hinweise geben und raten. Der Host wertet die Teamversuche anschließend einzeln in einer gemeinsamen Runde aus.

## ADDED Requirements

### Requirement: Zufällige Begriffe aus dem gemeinsamen Spielpool

Jede Begriffskarte SHALL mindestens einen Begriff enthalten. Die Kategorie SHALL optional sein. Die Kartenanzahl bestimmt die Rundenzahl. Der Server SHALL vor dem Start mindestens so viele unterschiedliche Begriffe verlangen, wie es Teams mal Runden gibt. Groß- und Kleinschreibung sowie zusätzliche Leerzeichen MUST bei der Erkennung doppelter Begriffe ignoriert werden. Jedes spielfähige Team SHALL pro Runde automatisch einen zufälligen, in der Partie noch unbenutzten Begriff erhalten.

#### Scenario: Vier Runden und zwei Teams

- **WHEN** ein Spiel vier Begriffskarten und insgesamt acht unterschiedliche Begriffe enthält und zwei Teams starten
- **THEN** erhalten die Teams bis zum Spielende acht verschiedene Begriffe und gelangen ohne Kartenauswahl zur Hinweissammlung.

#### Scenario: Begriffspool zu klein

- **WHEN** die Anzahl unterschiedlicher Begriffe kleiner als die Anzahl der Teams mal der Anzahl der Karten ist
- **THEN** bleibt der Raum in der Lobby und der Server nennt die benötigte und die vorhandene Zahl an Begriffen.

### Requirement: Gleichzeitige Teamzüge und gemeinsames Warten

Nach der automatischen Zuteilung SHALL jedes Team unabhängig von den anderen Teams Hinweise sammeln und einen Tipp abgeben können. Die Rolle des Ratenden SHALL mit jeder Runde zyklisch durch die Mitgliederliste des Teams wechseln. Pro Runde SHALL jeder Hinweisgeber einmalig einen oder zwei einzelne Begriffe abgeben können. Doppelte Hinweise SHALL für den Ratenden ausgeblendet bleiben. Zielbegriffe, Hinweise und Tipps MUST bis zur Auswertung auf die für den jeweiligen Spielerschritt berechtigten Empfänger beschränkt bleiben. Nach seinem Tipp SHALL ein Team den Abgabefortschritt sehen und warten.

#### Scenario: Ein Team ist früher fertig

- **WHEN** Team A seinen Tipp abgibt und Team B noch spielt
- **THEN** sieht Team A den Warteschirm, Team B kann weiterspielen und der Host kann noch keinen Versuch bewerten.

### Requirement: Gastabgang während einer Partie

Bei endgültigem Verbindungsverlust nach 60 Sekunden oder explizitem Verlassen eines Gasts SHALL der Server den Gast aus Team und Spielerliste entfernen und die Partie mit den spielfähigen Teams fortsetzen. Teams unter zwei Mitgliedern SHALL keine neuen Versuche beginnen. Bereits abgegebene Tipps und ihre Hinweise bleiben bewertbar. Geht der Ratende nach der Zuteilung, SHALL der Server dessen noch offenen Versuch überspringen, da die anderen Teammitglieder den Zielbegriff sehen konnten. Fällt der Host endgültig aus, SHALL die Partie abgebrochen werden. Ein kurzzeitiger Transportverlust SHALL wie in `smart10-session-persistence` eine authentifizierte Wiederaufnahme der bestehenden Teilnahme erlauben.

#### Scenario: Ein Team kann nach dem Gastabgang nicht mehr raten

- **WHEN** ein Mitglied eines Zweierteams während der Hinweissammlung endgültig die Verbindung verliert und ein anderes Team noch spielfähig ist
- **THEN** kann das andere Team seine Hinweise und seinen Tipp abgeben und der Host kann den Versuch bewerten und die Partie fortsetzen oder regulär beenden.

### Requirement: Ein Host-Urteil für den gesamten Teamversuch

Erst nach allen Tipps SHALL der Host genau einen Teamversuch zur Bewertung sehen, mit Zielbegriff, sämtlichen abgegebenen Hinweisen und Tipp. Er SHALL den Versuch als Ganzes gültig oder ungültig bewerten. Hält er auch nur einen Begriff für unzulässig oder den Tipp für falsch, gilt der ganze Versuch als ungültig. Eine gültige Bewertung SHALL genau einen Punkt vergeben, eine ungültige keinen. Nach jedem Urteil SHALL der nächste Versuch in Teamreihenfolge folgen. Nach der letzten Bewertung SHALL der Host die nächste Karte starten können oder die Partie SHALL regulär abgeschlossen werden, wenn keine Karte mehr folgt. Am Ende SHALL die Anwendung alle Teams mit dem höchsten Punktestand als Gewinner anzeigen und die Rückkehr zur Startseite anbieten.

#### Scenario: Ein Hinweis ist ungültig

- **WHEN** der Tipp richtig ist, der Host aber wegen eines Hinweises auf ungültig entscheidet
- **THEN** erhält das Team keinen Punkt und der nächste Versuch wird angezeigt.

#### Scenario: Doppelte oder unberechtigte Bewertung

- **WHEN** ein Urteil für einen bereits bewerteten Versuch wiederholt wird oder ein Nicht-Host bewertet
- **THEN** ändern sich weder Punkte noch der aktuell angezeigte Versuch.
