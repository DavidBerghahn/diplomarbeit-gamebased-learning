## Context

Der synchrone Endpunkt und der SSE-Endpunkt verwenden denselben Service. Der Editor übernimmt einen geprüften Vorschlag erst nach manueller Bestätigung.

## Decisions

- Bis zu 30 ausgewählte physische Seiten und 30.000 UTF-8-Bytes extrahierter Text pro Auftrag. Der Upload bleibt auf 5 MiB begrenzt. Kurze Auszüge können den bestehenden Einzeldurchlauf nutzen.
- Größere Auszüge geordnet an Absatz-, Satz- oder Wortgrenzen teilen. Seitenmarker je Teilabschnitt beibehalten. Höchstens sechs Kartenanfragen pro regulärem Lauf. Pro Abschnitt eine gerade Kartenzahl vergeben, insgesamt zwölf Karten. Bei drei Abschnitten vier Karten pro Abschnitt. Der Prompt und die reservierte Ausgabe müssen je Anfrage in das Kontextbudget passen.
- Für mehrere Abschnitte eine feste, gemeinsame Frage verwenden, die sich auf den ausgewählten Lernstoff bezieht. Karten fortlaufend nummerieren. Zitate gegen den tatsächlich übermittelten Abschnitt prüfen. Karten mit doppelten normalisierten Aussagen oder ungültigen Quellen einmal für den betroffenen Abschnitt erneut erzeugen. Danach bei erneutem Fehler den Auftrag ohne Teilvorschlag beenden.
- Im Mehrabschnittspfad wählt Ollama eine ID aus den mitgesendeten Quellenstellen des aktuellen Abschnitts. Das Backend löst sie in physische Seite und Originalzitat auf. Unbekannte IDs führen zur bestehenden begrenzten Wiederholung. Die API liefert weiterhin Seite und Zitat. Kurze Einzelanfragen behalten ihre Quellenprüfung.
- SSE meldet bei mehreren Anfragen den kumulierten Kartenfortschritt und kann den aktuellen Abschnitt anzeigen. Einzelauftragssperre, Heartbeat und gemeinsames Zeitlimit bleiben erhalten. Bei einem Wiederholungsversuch meldet SSE den erneuten Versuch und der Zähler läuft weiter monoton. Der Editor kann den SSE-Auftrag abbrechen. Der synchrone JSON-Endpunkt hat das gleiche Gesamtzeitlimit und verarbeitet eine begonnene Anfrage unter Umständen auch nach Trennung des Clients weiter.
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
