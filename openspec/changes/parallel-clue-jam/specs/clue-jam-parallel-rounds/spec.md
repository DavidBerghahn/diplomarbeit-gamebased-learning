# Spec Delta

## Purpose

Clue Jam lässt Teams gleichzeitig Hinweise geben und raten. Der Host wertet die Teamversuche anschließend einzeln in einer gemeinsamen Runde aus.

## ADDED Requirements

### Requirement: Sechs verdeckte Begriffe im gemeinsamen Pot

Neue oder bearbeitete Clue-Jam-Karten sowie CSV-Importe SHALL sechs Begriffe pro Karte enthalten. Die Ratenden SHALL in Teamreihenfolge je eine freie verdeckte Position aus dem Pot dieser Runde ziehen. Eine reservierte Position MUST für weitere Teams gesperrt bleiben.

#### Scenario: Sechs Teams ziehen

- **WHEN** sechs Teams mit einer Karte mit sechs Begriffen spielen
- **THEN** zieht jedes Team genau eine andere Position und sein Ratender sieht den Zielbegriff vor der Auswertung nicht.

#### Scenario: Bestehende Karte mit fünf Begriffen

- **WHEN** ein Spiel noch Karten mit fünf Begriffen enthält
- **THEN** bleibt es mit bis zu fünf Teams spielbar und der Start mit sechs Teams nennt die fehlende Ergänzung im Editor.

### Requirement: Gleichzeitige Teamzüge und gemeinsames Warten

Nach dem letzten Zug aus dem Pot SHALL jedes Team unabhängig von den anderen Teams Hinweise sammeln und einen Tipp abgeben können. Die Rolle des Ratenden SHALL mit jeder Kategorie zyklisch durch die Mitgliederliste des Teams wechseln. Pro Kategorie SHALL jeder Hinweisgeber einmalig einen oder zwei einzelne Begriffe abgeben können. Doppelte Hinweise SHALL für den Ratenden ausgeblendet bleiben. Zielbegriffe, Hinweise und Tipps MUST bis zur Auswertung auf die für den jeweiligen Spielerschritt berechtigten Empfänger beschränkt bleiben. Nach seinem Tipp SHALL ein Team den Abgabefortschritt sehen und warten.

#### Scenario: Ein Team ist früher fertig

- **WHEN** Team A seinen Tipp abgibt und Team B noch spielt
- **THEN** sieht Team A den Warteschirm, Team B kann weiterspielen und der Host kann noch keinen Versuch bewerten.

### Requirement: Ein Host-Urteil für den gesamten Teamversuch

Erst nach allen Tipps SHALL der Host genau einen Teamversuch zur Bewertung sehen, mit Zielbegriff, sämtlichen abgegebenen Hinweisen und Tipp. Er SHALL den Versuch als Ganzes gültig oder ungültig bewerten. Hält er auch nur einen Begriff für unzulässig oder den Tipp für falsch, gilt der ganze Versuch als ungültig. Eine gültige Bewertung SHALL genau einen Punkt vergeben, eine ungültige keinen. Nach jedem Urteil SHALL der nächste Versuch in Teamreihenfolge folgen. Nach der letzten Bewertung SHALL der Host die nächste Karte starten können oder die Partie SHALL regulär abgeschlossen werden, wenn keine Karte mehr folgt. Am Ende SHALL die Anwendung alle Teams mit dem höchsten Punktestand als Gewinner anzeigen und die Rückkehr zur Startseite anbieten.

#### Scenario: Ein Hinweis ist ungültig

- **WHEN** der Tipp richtig ist, der Host aber wegen eines Hinweises auf ungültig entscheidet
- **THEN** erhält das Team keinen Punkt und der nächste Versuch wird angezeigt.

#### Scenario: Doppelte oder unberechtigte Bewertung

- **WHEN** ein Urteil für einen bereits bewerteten Versuch wiederholt wird oder ein Nicht-Host bewertet
- **THEN** ändern sich weder Punkte noch der aktuell angezeigte Versuch.
