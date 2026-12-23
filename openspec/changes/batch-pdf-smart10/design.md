## Context

Der synchrone Endpunkt und der SSE-Endpunkt verwenden denselben Service. Der Editor übernimmt einen geprüften Vorschlag erst nach manueller Bestätigung.

## Decisions

- PDFs bis 10 MiB und 200 physische Dokumentseiten verarbeiten. Aus den gewählten Seiten gehen bis zu 36.000 UTF-8-Bytes extrahierter Text in einen Auftrag. JSON mit Base64-Upload benötigt ein Transportlimit von 16 MiB. Nur die beiden KI-Endpunkte erhalten am LeoCloud-Ingress das erhöhte Limit und leiten den Request ohne vollständige Zwischenpufferung weiter. Dokument, Seiten und Ergebnis werden während des Auftrags im Speicher verarbeitet. Die App hinterlegt keine PDF-Datei. Kurze Auszüge können den Einzeldurchlauf nutzen.
- Ausgewählte Seiten mit weniger als 30 auslesbaren Zeichen überspringen, wenn andere ausgewählte Seiten verwertbaren Text enthalten. Die Vorschau nennt die physischen Seitennummern. Enthält die Auswahl keinen verwertbaren Text, endet der Auftrag vor der Modellanfrage. Bildtexte werden nicht per OCR ausgewertet.
- Größere Auszüge geordnet an Absatz-, Satz- oder Wortgrenzen teilen. Seitenmarker je Teilabschnitt beibehalten. Höchstens sechs Kartenanfragen pro regulärem Lauf. Pro Abschnitt eine gerade Kartenzahl vergeben, insgesamt zwölf Karten. Bei drei Abschnitten vier Karten pro Abschnitt. Der Prompt und die reservierte Ausgabe müssen je Anfrage in das Kontextbudget passen.
- Für mehrere Abschnitte eine feste, gemeinsame Frage verwenden, die sich auf den ausgewählten Lernstoff bezieht. Karten fortlaufend nummerieren. Zitate gegen den tatsächlich übermittelten Abschnitt prüfen. Karten mit doppelten normalisierten Aussagen oder ungültigen Quellen einmal für den betroffenen Abschnitt erneut erzeugen. Danach bei erneutem Fehler den Auftrag ohne Teilvorschlag beenden.
- Im Mehrabschnittspfad wählt Ollama eine ID aus den mitgesendeten Quellenstellen des aktuellen Abschnitts. Das Backend löst sie in physische Seite und Originalzitat auf. Unbekannte IDs führen zur bestehenden begrenzten Wiederholung. Die API liefert weiterhin Seite und Zitat. Kurze Einzelanfragen behalten ihre Quellenprüfung.
- SSE meldet bei mehreren Anfragen den kumulierten Kartenfortschritt und kann den aktuellen Abschnitt anzeigen. Einzelauftragssperre, Heartbeat und gemeinsames Zeitlimit bleiben erhalten. Bei einem Wiederholungsversuch meldet SSE den erneuten Versuch und der Zähler läuft weiter monoton. Der Editor kann den SSE-Auftrag abbrechen. Der synchrone JSON-Endpunkt hat das gleiche Gesamtzeitlimit und verarbeitet eine begonnene Anfrage unter Umständen auch nach Trennung des Clients weiter.
- Für jede Brain-12-Fragekarte eine zufällige Belegung der zwölf Wahr-/Falsch-Lösungen mit mindestens einer Aussage beider Arten erzeugen. Das Verhältnis gilt für die gesamte Fragekarte, auch wenn Modellanfragen in Abschnitte unterteilt sind. Der Plan bleibt bei Wiederholungen stabil; die fertigen Karten werden vor der Rückgabe gemischt.
- Nach einem erfolgreichen Brain-12-Lauf den ausgewählten Text mit Quellen, Dateiname und Prüfsumme über eine kontogebundene Referenz bis zu 30 Minuten ab der letzten Nutzung im begrenzten Prozessspeicher bereithalten. Weitere Läufe mit dieser Referenz übertragen nur die Ausschlussliste. PDF-Datei und Base64-Daten werden für Folgeanfragen nicht aufbewahrt. Wechsel von Datei oder Seitenauswahl gibt die bisherige Referenz frei.
- Der Editor sendet vorhandene Fragen und Kartentexte zur Erzeugung weiterer Blöcke mit. Das Backend prüft normalisierte Duplikate über den ganzen Block und gegen die Vorlagenliste. Ein wiederholt ungültiger Vorschlag bleibt gesperrt.
- CPU-Benchmark mit gleichem PDF, Modell, Kontext und vergleichbarer Auslastung. Ollama soll mit vier oder acht Threads messbar sein. Mehrere Modellanfragen laufen weiterhin nacheinander.

## Messablauf

1. Für den CPU-Vergleich dasselbe zweitseitige Text-PDF, denselben Modellstand und `num_ctx=16384` beibehalten. Auf einem schnellen Knoten zunächst vier CPU und vier Threads, anschließend acht CPU und acht Threads messen. Kalte und warme Durchläufe jeweils getrennt vergleichen.
2. Für den Strategievergleich denselben Text und dieselbe CPU-Konfiguration verwenden. Einen Auszug wählen, der sowohl als Einzelanfrage als auch in drei Abschnitten verarbeitet werden kann. Mit einem längeren PDF einen separaten Durchlauf für die zusätzliche Kapazität durchführen.
3. Je Lauf Zeit bis zur ersten gültigen Karte, Gesamtzeit, CPU-Drosselung, Spitzen-RAM, Zahl der Wiederholungen und Quellenfehler erfassen. Beim echten Modelltest die in `OLLAMA_NUM_THREAD` angegebene Threadzahl für den jeweiligen Serverbetrieb beziehungsweise `-Dollama.test.threads=4` oder `=8` für den Opt-in-Test verwenden. Der Opt-in-Test benötigt Ollama unter `127.0.0.1:11434`.

Beispiel für einen Lauf mit einem Text-PDF, das ins Budget einer Einzelanfrage passt:

```bash
./mvnw -Dtest=PdfSmart10LiveProgressTest \
  -Dollama.test.live=true \
  -Dollama.test.pdf=/pfad/zum/beispiel.pdf -Dollama.test.pages=1-3 \
  -Dollama.test.model=smart10-qwen35:4b-cpu4 \
  -Dollama.test.threads=4 -Dollama.test.strategy=single \
  -Dollama.test.output=.local-data/benchmark-4-single.json test
```

Für den Strategievergleich mit identischem Auszug `-Dollama.test.strategy=three`
setzen und einen eigenen Ausgabepfad verwenden. `auto` entspricht der Auswahl im
Editor. Soll die Messung direkt gegen einen anderen Ollama-Endpunkt laufen, lässt
sich dessen URL mit `-Dollama.test.url` setzen. Der Test schreibt die Zeit und Kartenereignisse ins Log. JSON-Ergebnisse mit Quellenmaterial bleiben unter `.local-data/`.
