## Context

Brain 12 und Clue Jam erzeugen belegte Vorschläge aus PDF-Auszügen. Die Vorschläge werden vor der Übernahme im Studio geprüft.

## Decisions

- `/api/ai/smart10/jobs` bietet die Auftragsschnittstelle für beide Spiele unter dem bestehenden Upload-Ingress. Der Server prüft das aktive Lehrkraft- oder Adminkonto für jede Aktion.
- Der Server reserviert beim Upload einen der fünf aktiven Plätze. Er legt den Auftrag erst mit ausgelesenem Text in die FIFO-Warteschlange. Die Modellaufrufe teilen sich einen Ausführungsplatz. FIFO gilt für die Aufträge der neuen Oberfläche. Die früheren direkten API-Aufrufe teilen das Ausführungslimit. PDF-Bytes und Base64 verbleiben nicht in der Warteschlange.
- Warteschlange, Ergebnis und ausgelesener Text sind begrenzt und liegen nur im Prozessspeicher. Der Server hält höchstens 24 Einträge insgesamt. Abgeschlossene Ergebnisse laufen nach 30 Minuten ab. Die App navigiert unabhängig vom Auftrag. Der Auftragsreiter fragt den Status ab und öffnet einen einzelnen fertigen Vorschlag im Studio.
- Die Zuordnung zum Spielentwurf erfolgt über eine ID. Der offene Browser-Tab hält die Spielinhalte zu Aufträgen im Arbeitsspeicher. Wenn der Tab neu geladen wurde, lässt sich ein noch verfügbarer Vorschlag in einem neuen Entwurf prüfen.

- Beim Öffnen eines Auftrags ist der zugehörige Entwurf auch vor Abschluss der Generierung zugänglich. Im Auftragsreiter und im Entwurf zeigen laufende Aufträge ihren Karten- oder Begriffsfortschritt.
- Weitere Aufträge desselben Kontos, Entwurfs und Spieltyps können die bereits ausgelesene Quelle eines Auftrags referenzieren. Die Anzeige übernimmt den ursprünglichen Seitenbereich. Brain 12 schließt Fragen und Aussagen früherer erfolgreich generierter Blöcke desselben Entwurfs auch bei bereits eingereihten Folgeaufträgen aus.
