## Context

Brain 12 und Clue Jam erzeugen belegte Vorschläge aus PDF-Auszügen. Die Vorschläge werden vor der Übernahme im Studio geprüft.

## Decisions

- `/api/ai/smart10/jobs` bietet die Auftragsschnittstelle für beide Spiele unter dem bestehenden Upload-Ingress. Der Server prüft das aktive Lehrkraft- oder Adminkonto für jede Aktion.
- Der Server reserviert beim Upload einen der fünf aktiven Plätze. Er legt den Auftrag erst mit ausgelesenem Text in die FIFO-Warteschlange. Die Modellaufrufe teilen sich einen Ausführungsplatz. FIFO gilt für die Aufträge der neuen Oberfläche. Die früheren direkten API-Aufrufe teilen das Ausführungslimit. PDF-Bytes und Base64 verbleiben nicht in der Warteschlange.
- Warteschlange, Ergebnis und ausgelesener Text sind begrenzt und liegen nur im Prozessspeicher. Der Server hält höchstens 50 Blockeinträge insgesamt. Abgeschlossene Ergebnisse laufen nach 30 Minuten ab. Die App navigiert unabhängig vom Auftrag. Der Auftragsreiter fragt den Status ab und öffnet einen einzelnen fertigen Vorschlag im Studio.
- Die Zuordnung zum Spielentwurf erfolgt über eine ID. Der offene Browser-Tab hält die Spielinhalte zu Aufträgen im Arbeitsspeicher. Wenn der Tab neu geladen wurde, lässt sich ein noch verfügbarer Vorschlag in einem neuen Entwurf prüfen.

- Beim Öffnen eines Auftrags ist der zugehörige Entwurf auch vor Abschluss der Generierung zugänglich. Im Auftragsreiter und im Entwurf zeigen laufende Aufträge ihren Karten- oder Begriffsfortschritt.
- Weitere Aufträge desselben Kontos, Entwurfs und Spieltyps können die bereits ausgelesene Quelle eines Auftrags referenzieren. Die Anzeige übernimmt den ursprünglichen Seitenbereich. Brain 12 schließt Fragen und Aussagen früherer erfolgreich generierter Blöcke desselben Entwurfs auch bei bereits eingereihten Folgeaufträgen aus.

- Eine Einreichung umfasst bis zu fünf PDFs mit je einem bis fünf Frageblöcken. Jede Datei wird einzeln über den vorhandenen Uploadpfad vorbereitet (10 MiB pro PDF); im RAM verbleiben nur Text, Herkunft und die tatsächliche Seitenanzahl. Eine nachfolgende atomare Batch-Annahme validiert insgesamt höchstens 200 Dokumentseiten einschließlich nicht ausgewählter Seiten. Vorbereitete Quellen sind kontogebunden und werden nach Annahme oder Abbruch entfernt, spätestens nach Ablauf ihres Zeitlimits.
- Ein PDF reserviert einen der fünf aktiven Uploadplätze bis alle seine Blöcke beendet sind. Jeder Block bleibt einzeln als Job prüfbar, abbrechbar und speicherbar. Die Oberfläche gruppiert die Jobs über eine gemeinsame Upload-ID. Die FIFO-Warteschlange enthält höchstens 50 Blöcke.

- Für Brain-12-Folgejobs werden kleine Kartengruppen mit gezielter Quellenauswahl angefragt. Pro fehlender Position begrenzt das JSON-Schema die erlaubten Originalquellen; gültige Einzelkarten bleiben bei Wiederholungen erhalten. Die vollständige Duplikat-, Quellen- und Verteilungsprüfung sowie die bestehende Zeitgrenze bleiben bindend.
