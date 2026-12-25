# Projektübergabe: Diplomarbeit Game-based Learning

Stand: 17. Dezember 2026

## Sprintprotokoll vom 17. Dezember 2026

Quelle ist das von David übergebene Protokoll von Frau Prof. Ivcevic. Die Rückmeldungen werden einzeln abgearbeitet.

**Laut Protokoll erledigt:** KI-Generierung, CSV-Import mehrerer Fragen, Achievement-gebundene Namenseffekte und die Änderungswünsche aus der vorherigen Besprechung.

**Offene Punkte**

| Thema | Rückmeldung aus der Besprechung |
|---|---|
| PDF-Auswahl | Mehrere PDFs in einem Auftrag zulassen. Höchstens 200 Seiten insgesamt. |
| KI-Ausgabe | Für jedes PDF wählbar machen, wie viele Fragen erzeugt werden. |
| KI-Vorschau | Das Häkchen „Ich habe alle zwölf Lösungen und Quellen geprüft“ entfernen. |
| Clue Jam | Erproben, ob KI erlaubte Begriffe und Tipps sowie die Korrektheit der Lösung in weniger als fünf Sekunden beurteilen kann. |
| Punkte | Idee für die Diskussion: Teilnahme allein gibt Punkte, richtige Antworten geben zusätzliche Punkte. |
| Klassenstatistik | Animierte Namenseffekte auch dort anzeigen und den Datumsfilter mit einer Aktion auf alle Daten zurücksetzen können. |
| Design | Rückmeldung: Die Oberfläche wirkt zu sehr nach KI. Betroffene Ansichten und gewünschte Richtung zuerst konkretisieren. |

**DA-Termine**

- Bis **8. Jänner 2027** ein detailliertes Inhaltsverzeichnis pro Schüler.
- Am **28. Jänner 2027** DA-Besprechung. Dafür ein Kapitel vorbereiten. Im Protokoll steht offen, ob das Kapitel pro Schüler oder gemeinsam vorzulegen ist.

**Brain-12-CSV lokal umgesetzt und geprüft:** Eine CSV-Vorlage enthält je einen Block für Wahr/Falsch, konkrete Antworten und Reihenfolge. Die Prüfung zeigt den Modus pro Block. Ein Frontendtest importiert alle drei Blöcke mit insgesamt 36 Karten und prüft die typgerechten Lösungen im Speicheraufruf. Ein HTTP-Test speichert dieselbe Kombination in einer lokalen PostgreSQL-Datenbank und liest die drei Blöcke mit ihren Lösungsdatentypen wieder aus. Produktiver Rollout steht aus.

**KI-Aufträge lokal umgesetzt und geprüft:** Ein eigener Reiter zeigt den Status laufender und wartender PDF-Aufträge. Bis zu fünf aktive Uploads je Lehrkraft oder Admin. Nach Annahme läuft die Generierung bei Seitenwechseln weiter. Die serverseitige Warteschlange enthält ausgelesenen Text im RAM. Fertige Vorschläge werden im Studio geprüft und dem zugehörigen Entwurf zugeordnet. Mehrere PDFs pro Auftrag und wählbare Fragenzahlen sind weitere Sprintpunkte. Produktiver Rollout steht aus.

**KI-Folgeaufträge lokal ergänzt:** Fortschrittsbalken und Abbruch sind im Auftragsreiter und im konkreten Spielentwurf verfügbar. Wartende und laufende Aufträge lassen sich im zugehörigen Entwurf öffnen. Weitere Blöcke können direkt aus demselben bereits ausgelesenen Seitenbereich oder aus einer anderen PDF-Datei in die Warteschlange. Die Folgeaufträge sind lokal geprüft und noch auszurollen.

**Spielbearbeitung und Job-Zuordnung lokal ergänzt:** Lehrkräfte bearbeiten eigene Spiele. Admins können alle Spiele in der Verwaltung bearbeiten. Für Brain 12 und Clue Jam ist der Inhaltseditor verfügbar. Ältere Typen behalten ihre Fragen und Lösungen bei Änderungen der Grunddaten. Bereits gespeicherte Spiele werden aus „KI-Aufträge“ mit „Spiel bearbeiten“ geöffnet. Ungespeicherte Entwürfe behalten ihren eigenen Einstieg.

**Mehrfach-PDF-Aufträge und Blockanzahl lokal ergänzt (21. Dezember):** Pro Einreichung sind bis zu fünf PDFs mit jeweils einem bis fünf Blöcken möglich. Das Backend ermittelt die tatsächliche Seitensumme (höchstens 200 Seiten) und übernimmt alle Blöcke atomar in die FIFO-Warteschlange. Dateien werden einzeln übertragen (10 MiB pro PDF); vorhandenes Textlimit je ausgewähltem Auszug bleibt erhalten. Nur ausgelesener Text und Herkunftsangaben liegen im RAM. Die fünf aktiven Uploadplätze gelten gemeinsam für Vorbereitung und laufende PDF-Gruppen. Studio und KI-Aufträge zeigen gruppierte PDFs mit einzeln prüfbaren Blöcken. Die Vorbereitung läuft auch beim Seitenwechsel weiter. Brain 12 und Clue Jam berücksichtigen bereits vorhandene Inhalte. Frontendtests, Backendtests für Batch, Kapazität und Duplikate sowie unabhängiger Nachreview erfolgreich. Noch kein Push oder Rollout dieses Stands. Ein Test der echten KI auf LeoCloud steht aus.


**Brain-12-Folgegenerierung (22. Dezember):** Bei mehreren Fragekarten aus identischem PDF/Seitenbereich werden gültige einzelne Aussagen auch bei einem Duplikat in derselben Gruppe beibehalten. Nur fehlende Positionen werden mit begrenzten Wiederholungen und gezielt ausgewählten Originalquellen angefragt. Die Prüfung von Quellen, Duplikaten, 12 Karten und 6/6 Wahr/Falsch bleibt aktiv. Zwei Versuche mit dem kurzen synthetischen Beispiel scheiterten vor der letzten Korrektur. Der anschließende echte LeoCloud-Ollama-Test mit dem früheren 12-Karten-Vorschlag aus Seiten 1–3 von `Beispiel_Lernstoff_Programmiersprachen.pdf` war erfolgreich (identischer PDF-SHA, 12 neue Karten, 6 wahr/6 falsch, Quellen auf Seiten 1–3, 325,1 Sekunden, zwei Prüfhinweise für die Lehrkraft). Der Test lief mit lokalem korrigiertem Generator gegen den echten Ollama-Dienst, ohne Spielinhalte in der produktiven Datenbank zu speichern. 34 gezielte KI-Tests und unabhängiger Nachreview erfolgreich.


**Zufällige Wahr/Falsch-Verteilung (22. Dezember):** Für jede KI-generierte Brain-12-Fragekarte gelten zwölf unabhängig zufällig gewählte Boolean-Lösungen, mindestens eine je Antwortart. Der Plan bleibt für Teilgruppen und Wiederholungen stabil; die fertigen Karten werden zufällig gemischt und neu nummeriert. Die vorherige 6/6-Regel gilt nur für den bereits erfolgten Modelltest. Der neue 8/4-Fall wurde mit simuliertem Modell im Backend für Einzel- und Folgejobs geprüft.


## WebSocket-Stabilität (23. Dezember 2026)

- Für Brain 12 und Clue Jam hält der Server getrennte Raumteilnahmen 60 Sekunden. Host und Gäste können sich mit neuem Ticket als derselbe Schulbenutzer wieder verbinden. Zugfristen laufen weiter. Ein ausdrücklicher Abgang versucht bei erreichbarem Server auch während der Wiederverbindung die Teilnahme zu beenden; wenn der Server die alte Verbindung noch nicht als getrennt registriert hat, wiederholt der Browser diesen Abgang begrenzt.
- Das bisherige Antwortlimit von 15 Sekunden beträgt nun eine Minute. Beim Warten und Wiederverbinden erscheinen Countdown und Fortschrittsanzeige. Ein abgerissener Spielbefehl wird nicht automatisch wiederholt. Raumzustände werden pro Empfänger geordnet asynchron zugestellt und verspätete Zustände anhand der Revision verworfen. Die Spielsperre bleibt für atomare Zustandsänderungen einschließlich Ergebnisverbuchung bestehen.
- Lokale vollständige Prüfung: 123 Backendtests bestanden (10 übersprungen), 143 Frontendtests und Produktionsbuild bestanden. 30 simulierte Schüler nutzten echte lokale WebSockets; Brain 12 mit 90 gemessenen Beitritts-, Ping- und Spielaktionen (p95 14,6 ms), Clue Jam mit 25 parallelen Hinweisen und fünf parallelen Tipps (p95 53,1 ms). Beide Testpartien wurden jeweils einmal mit 30 Teilnehmern in der Testdatenbank gespeichert. Personalisierte Clue-Jam-Broadcasts wurden für alle 30 Clients geprüft.
- CPU-Konfiguration des API-Deployments: Request 1 Kern, Limit 2 Kerne. Der Rollout erfolgt nach erfolgreicher GitHub-CI. Die lokalen Lastmessungen sind keine reale Klassenmessung auf LeoCloud.


## Brain 12: gesicherte Frageblöcke und kompakte Partie (23. Dezember 2026)

- Basis `c34d907` (Fabians Katalogkorrektur der gespielten Runden). Brain 12 unterscheidet gesicherte und aktuelle Blockpunkte. Pass und Blockende sichern die aktuellen Punkte; Fehler und Zugtimeout setzen ausschließlich den laufenden Block auf null. Ausschließlich der reguläre Abschluss schreibt ein dauerhaftes Ergebnis mit dem gesamten Teamwert.
- Gastabgang oder Ablauf der Wiederverbindungsfrist entfernt den Gast; verbleibende Spieler spielen weiter, ein fehlender Teamleiter wird ersetzt. Leere Teams werden übersprungen und aus der Abschlusswertung ausgeschlossen; eine bereits abgelaufene Zugfrist wird vor der Fristerneuerung ausgewertet. Hostabgang und fehlende aktive Spieler brechen die Partie ab. Clue-Jam-Regeln bleiben bestehen.
- Die aktive Brain-12-Partie nutzt den Bildschirm ohne Seitennavigation: Teamfarbe, aktueller Teamleiter, Zugcountdown, Frage, zwölf Karten, Zugaktionen und Punktestand befinden sich im selben Spielfeld. Mitgliederlisten pro Team sind aufklappbar. Chrome-Test mit 30 simulierten Spielern/6 Teams und zwölf Karten bei 1280×720, 1366×768 und 1600×900 ohne Seitenscrollen; bei 390×844 vertikal scrollbar ohne horizontalen Überlauf.
- Lokal geprüft: 129 Backendtests bestanden (10 übersprungen), 146 Frontendtests und Produktionsbuild erfolgreich. Die neuen Tests prüfen die Sicherung über mehrere Blöcke, Falschantwort und Timeout, Teamleiterverlust und eindeutige reguläre Speicherung sowie die kompakte UI.


## Clue Jam aus PDF und Ganz-PDF-Auswahl (16. Dezember)

- Lokaler Branch `codex/clue-jam-pdf`, Basis `9d259c8`. Der Editor verwendet für Clue Jam und Brain 12 standardmäßig das ganze PDF. „Seitenbereich auswählen“ begrenzt den Auszug bei Bedarf. Die bestehenden Upload-, Text- und Zeitgrenzen gelten weiterhin. Die Datei wird nicht abgelegt.
- Der Clue-Jam-Endpunkt erzeugt eine Karte mit sechs unterschiedlichen, wörtlich belegten Begriffen. Nach Prüfung übernimmt der Editor die Karte zum Bearbeiten. Der JSON-Quellennachweis bleibt getrennt vom CSV-Import. Die heruntergeladene Clue-Jam-Vorlage wurde mit zwei vollständigen Karten im Editor wieder eingelesen. Ein Export gespeicherter Spiele wurde nicht ergänzt.
- 91 Backendtests bestanden (neun übersprungen), 112 Frontendtests und Produktionsbuild erfolgreich. Lokaler Generator gegen das echte LeoCloud-Ollama: ein synthetisches Netzwerk-PDF ohne Seitenangabe ergab sechs Begriffe mit Originalquellen in 31 Sekunden. „Diplomarbeit · Reviewer“ prüfte nach den Korrekturen auch überlappende Begriffe aus mehreren Abschnitten.
- Für den nächsten Rollout das Image und den ergänzten Pfad `/api/ai/clue-jam` des vorhandenen PDF-Ingress bereitstellen. Die Ingress-Konfiguration wurde serverseitig im Trockenlauf geprüft. Kein Commit, Push oder Rollout. Der vollständige Browserlauf mit Schul-Login bleibt nach Veröffentlichung zu prüfen.

## Größere PDF-Uploads ohne Ablage (16. Dezember)

- Lokaler Branch `codex/pdf-intake`. Die App akzeptiert bis zu 10 MiB pro PDF mit höchstens 200 Dokumentseiten. Pro ausgewähltem Auszug gelten 36.000 UTF-8-Bytes und die bisherige Modellanfragegrenze. Gemischte Auszüge können Seiten ohne ausreichend auslesbaren Text überspringen; die Vorschau meldet deren Seitennummern. Keine OCR und keine Speicherung des PDFs.
- Für den nächsten Rollout das Backend und den zusätzlichen PDF-Ingress aus [k8s/backend-ingress.yaml](k8s/backend-ingress.yaml) bereitstellen. Quarkus und dieser Ingress erlauben 16 MiB für den Base64-JSON-Transport. Ein HTTP-Test bestätigte, dass der Upload mit 10 MiB dekodierter Dateigröße die PDF-Prüfung erreicht.
- Die lokale Extraktionsprobe mit Seiten 1–40 des NoSQL-PDFs ergab 30 verwertbare Textseiten und zehn übersprungene Seiten. Tooltests: 84 Backendtests und 103 Frontendtests bestanden, neun Backendtests übersprungen. Produktionsbuild, OpenSpec-Validierung und lesender Nachweis durch „Diplomarbeit · Reviewer“ erfolgreich. Der Test über den produktiven Ingress und mit echtem Ollama steht nach dem Rollout aus.

## Live-PDF-Test mit Play2Learn (16. Dezember)

- `4c05e57` vereinte das Play2Learn-Design und PDF-Batches auf `main`. CI-Lauf [49798267277](https://github.com/DavidBerghahn/diplomarbeit-gamebased-learning/actions/runs/49798267277) war erfolgreich. Rollout geprüft mit bereitem API-Pod, Editor HTTP 200 und PostgreSQL `UP`. Ollama auf dem schnellen Knoten nutzt 4 CPU Request, 8 CPU Limit und für neue Anfragen 8 Modellthreads.
- Echtes LeoCloud-Modell mit dem Generator aus dem App-Commit getestet. Seiten 1–3 des Programmiersprachen-Beispiels ergaben zwölf Karten in 223,2 Sekunden ohne automatische Warnungen. Seiten 1–6 scheiterten im ersten Abschnitt an einem nicht wörtlichen Zitat, auch beim Wiederholen. Das führte zur serverseitigen Auflösung der Quellen-IDs im Mehrabschnittspfad. Der vollständige Browserlauf blieb beim Schul-Login hängen.
- Bei etwa 1.625 UTF-8-Bytes pro Seite wie in diesem Beispiel deckt das Textbudget rechnerisch rund 18 Seiten ab. Das ist eine Kapazitätsschätzung. Die Laufzeit und inhaltliche Qualität müssen an längeren realen Dokumenten gemessen werden.

## Lange PDFs abschnittsweise für Smart10 verarbeiten (16. Dezember)

- Hauptcheckout per Fast-forward auf `abcf3f7` aktualisiert. Der wiederherstellbare Frageneditor aus diesem Commit ist die Basis für die neuen Upload- und Fortschrittshinweise.
- OpenSpec [batch-pdf-smart10](openspec/changes/batch-pdf-smart10/) beschreibt den lokalen Stand. Pro Auftrag sind bis zu 30 ausgewählte Seiten, 30.000 UTF-8-Bytes extrahierter Text und 5 MiB Upload möglich. Kurze Auszüge passen in eine Anfrage. Die sechs Seiten des Beispiel-PDFs ergeben laut Planer drei aufeinanderfolgende Anfragen mit je vier Karten. Der Editor meldet Abschnitt, Kartenfortschritt und Wiederholung. Der Dienst prüft Zitate pro Abschnitt und wiederholt bei ungültigen Karten nur diesen Abschnitt einmal.
- Backend durch „Diplomarbeit · Coder“ umgesetzt und nach Korrekturen von „Diplomarbeit · Reviewer“ geprüft. Lokale Verifikation mit Java 21: 80 Backendtests bestanden, neun übersprungen (sieben PostgreSQL- und zwei echte Modelltests). 99 Frontendtests und Produktionsbuild bestanden. OpenSpec und Diff geprüft.
- [Messablauf](openspec/changes/batch-pdf-smart10/design.md#messablauf) für 4/8 CPU und Einzelanfrage gegenüber 3 × 4 vorbereitet. Das Ollama-Manifest reserviert 4 CPU und begrenzt auf 8 CPU bei weiterhin 6/8 GiB RAM. Der echte LeoCloud-Vergleich und der vollständige Browserlauf stehen aus. Die Änderungen liegen lokal ohne Commit, Push oder Rollout.

## Design#1 und neue Spielnamen (16. Dezember)

- Pull auf `main` war auf `abcf3f7` bereits aktuell. Design#1 aus der freigegebenen Vorlage umgesetzt. Die gemeinsame dunkelblaue Sidebar wird mobil zur Kopfnavigation. Farbige Spielkacheln, schmale Barlow-Condensed-Überschriften sowie Timer und Punktestand folgen der Vorlage. Teams 1 bis 4 verwenden die HTL-Abteilungsfarben Dunkelblau, Hellblau, Orange und Rot.
- Brain 12 und Clue Jam sind die sichtbaren Spielnamen. Technische Kennungen, Spiel-IDs und gespeicherte Daten bleiben kompatibel. Alte Demo-Links leiten auf die neuen Ziele weiter. Bekannte alte Beispieltitel erscheinen mit den neuen Namen.
- 100 Frontendtests bestanden. Backend: 76 bestanden, neun übersprungen. Produktionsbuild erfolgreich mit Größenwarnung bei 503,31 kB. In Edge mit lokalen Testdaten wurden Desktop, Mobilansicht, Filter, alte Links, zwölf Spielkarten und die vier Teamfarben geprüft. Echter Schullogin und Rollout waren nicht Teil der Prüfung.
- Nacharbeit auf Nutzerwunsch für konsistente Abstände und Design#1 auf allen Seiten. Gemeinsame Seitenränder und Panelabstände, kompakter Beitritt, Fußbereich im Seitenfluss, abgestimmte Formulare, Tabellen, Dialoge und Solo-/Demo-Ansichten. In Edge mit Testdaten sechs Breiten von 320 bis 1440 Pixeln auf gleiche Seitenränder und horizontalen Überlauf geprüft. Der Startdialog wurde zusätzlich bei 320 Pixeln geöffnet. Alle 100 Frontendtests und der Build bestanden. Die Größenwarnung liegt jetzt bei 506,96 kB.
- Die Oberfläche heißt Play2Learn. Die Sidebar führt Lehrkräfte über „Meine Spiele“ unterhalb von „Spiele“ zur eigenen Bibliothek. Der Beitritt erfolgt per Spielcode auf der Startseite. Brain 12 verwendet in Multiplayer, Solo und Demo denselben Rundenkopf und dasselbe Kartenraster. Die Multiplayer-Teamwertung zeigt Farben, Punkte und den aktuellen Zug. Die fertigen Ansichten wurden in Edge mit lokalen Testdaten auf Desktop und Mobil geprüft.

## KI-Inhalte im Editor bearbeiten und wiederherstellen (16. Dezember)

- Nutzer beauftragt sauberen Pull und Umsetzung des nächsten Editor-Schritts. Checkout war auf 37b34d6 sauber; `git pull --ff-only origin main` aktualisierte konfliktfrei auf b3584fe, einschließlich Team-Hotfix 17c5456 und Cloud-/Diagrammdokumentation. Keine lokalen Dateien verworfen. Umsetzung weiterhin in diesem Chat gemäß bestehender Entscheidung.
- Sichtbarer Frageneditor nach KI-Übernahme: manuelle Fragen ergänzen, jede Frage einschließlich der letzten entfernen und unter „Entfernte Fragen“ mit ihren bearbeiteten Inhalten zurückholen. Stabile Formularidentitäten verhindern, dass beim Entfernen Nachbarfelder vertauscht werden. Nur aktive Fragen werden gespeichert; Wiederherstellungsdaten bleiben UI-intern.
- Smart10-Karten einzeln leeren und wiederherstellen; zwölf Plätze bleiben erhalten. Separat kopierte KI-Originale erlauben Wiederherstellung auch nach direktem Löschen eines Textfelds. Sammelaktion füllt nur leere Karten; zentrale KI-Frage separat wiederherstellbar. Auch vollständig geleerte, wiederherstellbare KI-Fragen bleiben bei einem weiteren Import erhalten. Keine neue Modellanfrage zur Wiederherstellung.
- Wiederholte Spieltypauswahl löscht nichts. Zwischen Spieltypen und Smart10-Modi bleiben die jeweiligen Listen einschließlich entfernter Fragen und Kartensicherungen im Arbeitsspeicher erhalten. CSV ergänzt vorhandene Fragen. Hinweise im Editor und README: keine dauerhaften Browserentwürfe; Wiederherstellung endet beim Neuladen/Verlassen.
- Verifikation: 99 Frontendtests und Produktionsbuild erfolgreich, einschließlich acht neuer Regressionstests für Ergänzung, Einzelentfernung, letzte Frage, Kartensicherungen, direkte Feldlöschung, weitere PDF-/CSV-Übernahme, Auswahlwechsel und tatsächliche Formularbedienung. OpenSpec `recoverable-question-editor` und Diff-Prüfung erfolgreich. Keine Backendänderung; Backendtests für diesen Frontendauftrag nicht erneut ausgeführt. Kein neuer manueller Schullogin-/Browser-End-to-End-Test, kein Commit, Push oder Rollout.

## LeoCloud-Pilot für PDF-Fragengenerierung (16. Dezember 2026)

- Der anschließende Hotfix `17c5456` läuft auf LeoCloud ([CI-Lauf 49754539550](https://github.com/DavidBerghahn/diplomarbeit-gamebased-learning/actions/runs/49754539550)). Der PDF-Stream sendet alle zehn Sekunden ein Signal. Lokaler HTTP-Test und CI bestanden. Nach dem Rollout waren Editor, PostgreSQL und das konfigurierte Ollama-Modell erreichbar. Der vollständige Durchlauf mit Schullogin steht noch aus. Beim Beispiel-PDF passen die Abschnitte 1–3 und 4–6 jeweils in das Textbudget. Alle sechs Seiten zusammen überschreiten es.
- Erster LeoCloud-Rollout. Backend-Commit `37b34d6`, CI-Lauf 49584125570, Image-Digest `sha256:f0abda3eeb1dbad1c23f95c298f4542785ba7e918578acccbf285fbaac73a3dc`. Im Deployment sind `OLLAMA_ENABLED=true`, `OLLAMA_URL=http://gamebased-learning-ollama:11434` und `OLLAMA_MODEL=smart10-qwen35:4b-cpu4` gesetzt. Backend und PostgreSQL melden UP. Editor HTTP 200, KI-Stream ohne Anmeldung HTTP 401. Interne Verbindung vom laufenden Backend zu Ollama geprüft. Der Modelltest lief über den PDF-Generator mit dem echten LeoCloud-Ollama. Ein manueller Browser-Durchlauf mit Schul-Login steht offen.
- Ollama 0.40.22 läuft im Namespace `student-it220269` als separater interner Dienst. Die Konfiguration liegt in [k8s/ollama.yaml](k8s/ollama.yaml). Der Pod nutzt persistente Modelldateien auf einer 8-GiB-PVC und den LeoCloud-Knotenselektor `leocloud.htl-leonding.ac.at/cpu: fast`.
- Auf dem älteren CPU-Knoten wurde der erste Durchlauf bei vier zugeteilten CPU-Kernen und 40 Ollama-Threads ohne fertige Karte abgebrochen. Auf dem schnelleren Knoten `hulk` lief der Test mit dem Alias `smart10-qwen35:4b-cpu4` erfolgreich. Der Alias nutzt dieselben Gewichte wie `qwen3.5:4b-q4_K_M`. Er lässt sich mit `FROM qwen3.5:4b-q4_K_M` und `PARAMETER num_thread 4` in einem Ollama-Modelfile wiederherstellen.
- Messung mit dem zweitseitigen Beispiel-PDF, kaltem Modell und `num_ctx=16384`. Erste Karte nach 114,2 s, zwölfte nach 334,1 s, vollständiger Vorschlag mit zwölf Karten nach 335,3 s. Automatische Quellenprüfung ohne Warnungen. Ollama meldete 1244 Prompt- und 1313 Ausgabetokens. Pod-Speicher in den Kubernetes-Stichproben bis 4274 MiB. Eine einzelne Messung ist kein Lasttest.
- Für einen späteren Kontextvergleich zuerst dasselbe Modell, dieselben vier Threads, dasselbe PDF und dieselben Startbedingungen verwenden. Anschließend längere Auszüge messen. Seitenauswahl, Textgrenze und Kontextprüfung müssen dafür gemeinsam angepasst werden.

## Fortschrittsanzeige für PDF/KI (15. Dezember)

- Nutzer beauftragt nun ausdrücklich die zuvor zurückgestellte Fortschrittsanzeige. Ausgangspunkt sauberer `main` auf `96b146b`. Umsetzung weiter in diesem Chat gemäß bestehender Nutzerentscheidung; kein Commit, Push oder LeoCloud-Rollout in diesem Auftrag.
- Anschließender Nutzerauftrag: nach erneutem Pull die Fortschrittsanzeige committen und auf GitHub pushen, LeoCloud weiterhin ausnehmen. Änderungen einschließlich neuer Dateien vor dem Pull gesichert und konfliktfrei wiederhergestellt; `origin/main` war auf `96b146b` bereits aktuell. Getesteter Code unverändert, Diff und OpenSpec erneut geprüft. Lokale Datenbank, Modelle und Laufartefakte bleiben außerhalb von Git.
- Editor unter `/createGame`: vier Schritte (PDF auslesen, KI vorbereiten, zwölf Karten erstellen, Quellen prüfen), tatsächlich vollständig empfangene Karten als Zähler/Balken, verstrichene Sekunden und Abbruch. Vorbereitung/Prüfung zeigen unbestimmten Fortschritt; kein erfundener Gesamtzeit-Prozentwert. Manuelle Quellenprüfung und bestätigte Übernahme bleiben erforderlich. Kein Spiel wird automatisch angelegt.
- Authentifizierter POST `/api/ai/smart10/stream` überträgt JSON-Ereignisse als SSE; Ollama antwortet dafür gestreamt. Der bisherige JSON-Endpunkt bleibt kompatibel. Gemeinsame Generierungssperre, begrenzte Antwortgrößen und 600-Sekunden-Zeitlimit einschließlich Antwortlesen. Aktive Lehrkraft-/Adminrechte vor Verarbeitung; keine persistente Auftragsliste oder Uploads. Browserabbruch/Seitenwechsel beendet den Request und unterbricht den Worker. Kein Fortsetzen nach Neuladen. SSE ohne Cache/Transformation und mit ausgeschalteter Proxy-Pufferung angefordert; Cloud-Proxys nicht live geprüft.
- Verifikation: 91 Frontendtests und Produktionsbuild erfolgreich. Vollständiges Backend: 85 Tests, keine Fehler, neun übersprungen (sieben PostgreSQL-Tests ohne Instanz, zwei opt-in Modelltests). HTTP-Integration beweist Zwischenstand mit fünf Karten vor Abschluss, Rechteprüfung und Worker-Unterbrechung beim Verbindungsabbruch; weitere Tests prüfen Kartenzählung, unvollständige Antworten, ungültige Quellen, gemeinsame Sperre und Zeitlimit samt Freigabe.
- Separater echter lokaler Streaming-Lauf erfolgreich: zwölf Karten, keine Warnungen, 148,50 Sekunden. Erste Karte nach 45,2 Sekunden, zwölfte nach 148,0 Sekunden; Quellenprüfung danach erfolgreich. 16 gemessene Phasen-/Kartenereignisse und Ergebnis nur lokal unter `.local-data/browser-ollama-progress-result.json`. Live-Nachweis betrifft den Generator; kein neuer manueller Schullogin-/Browser-End-to-End-Test behauptet. OpenSpec `pdf-generation-progress` dokumentiert diesen Folgeauftrag.

## GitHub-Veröffentlichung und Bibliothek aufgeräumt (15. Dezember)

- Nutzer beauftragt das Entfernen des gesamten Bereichs „Eigene Spiele starten“ auf „Meine Spiele“ sowie Pull, Commit und GitHub-Push aller bisher lokalen Änderungen. Entwürfe, private und veröffentlichte Spiele samt Statusverwaltung und Erfolgsmeldung bleiben erhalten. LeoCloud-Rollout ausdrücklich ausgenommen.
- Änderungen vor `git pull --ff-only origin main` einschließlich neuer Dateien gesichert und danach konfliktfrei wiederhergestellt; Remote war auf Ausgangscommit `d373846` bereits aktuell. Lokale Datenbank, Ollama-Modelle und Laufartefakte bleiben ignoriert.
- Nach Entfernung erneut geprüft: 84 Frontendtests, Produktionsbuild, OpenSpec-Validierung und Diff-Prüfung erfolgreich. Backend: 77 Tests, keine Fehler, acht übersprungen (sieben PostgreSQL-Tests ohne Instanz, ein opt-in Live-Ollama-Test; früherer erfolgreicher Live-Lauf unten dokumentiert). Bestehende GitHub-CI baut beim Push ein Image; sie führt keinen Kubernetes-Rollout aus.

## Weiterleitung nach Spielerstellung (15. Dezember)

- Nach erfolgreichem Erstellen beziehungsweise Kopieren eines Spiels öffnet der Editor automatisch `/myGames`. Dort wird der eigene Katalog neu geladen und eine schließbare Meldung „Spiel erstellt!“ angezeigt. Die Meldung wird nur für diese Navigation übergeben und erscheint nicht erneut bei einem späteren normalen Seitenaufruf. Speicherfehler lassen den Editor samt Inhalt geöffnet.
- 84 Frontendtests und Produktionsbuild erfolgreich, einschließlich Router-Integration für Weiterleitung, aktualisierte Spielliste, Meldung und deren Schließen sowie Fehlerfall ohne Navigation. Bestehende PDF/Ollama-Arbeit erhalten; kein Commit, Push oder Rollout.

## Browserintegration PDF/Ollama (15. Dezember)

- Nutzer stellt nach dem Skriptprototyp ausdrücklich klar, dass die Anbindung im Browser integriert sein soll. Dieser Folgeauftrag ersetzt die frühere Abgrenzung nur für die Browser-/Backendanbindung. Fortschritt, Badges, Commit/Push und Cloud-Rollout bleiben außerhalb dieses Auftrags. Ausgangspunkt d373846, zuvor sauber.
- Unter `http://localhost:4200/createGame`: Lehrkraft/Admin anmelden, Smart10/Wahr-Falsch, neue Inhalte wählen. PDF bis 5 MiB und maximal sechs physische Seiten hochladen, Vorschlag generieren, alle Lösungen und Quellen prüfen, Bestätigung setzen und in den Editor übernehmen. Vorhandene Inhalte bleiben erhalten; Übernahme speichert kein Spiel. Quellen bleiben in Vorschau und JSON-Download; das bestehende Spielschema speichert sie noch nicht.
- Authentifizierter POST `/api/ai/smart10`, PDFBox 3.0.8 und native Ollama-HTTP-Anbindung. Ziel/Modell ausschließlich serverseitig konfiguriert, keine Nutzer-URLs, keine Weiterleitungen, keine dauerhaften Uploads. Eine Generierung pro Instanz, Kontext-/Seiten-/Antwortgrenzen, 600-Sekunden-Zeitlimit. Aktive Lehrkraft-/Adminrechte serverseitig erforderlich. Schüler/inaktive Konten abgewiesen; ohne Anmeldung HTTP 401 live geprüft.
- Dev aktiviert; Prod standardmäßig aus. Für spätere Bereitstellung `OLLAMA_ENABLED=true`, `OLLAMA_URL` auf den internen Dienst und gegebenenfalls `OLLAMA_MODEL` setzen. Kein Python im Backend erforderlich. `.local-data/` und lokale Python-Artefakte aus dem Docker-Buildkontext ausgeschlossen. Keine Migration und keine Änderung bestehender Daten.
- Verifikation: 82 Frontendtests und Produktionsbuild erfolgreich. Vollständiger Backendlauf: 77 Tests, davon 69 ausgeführt und acht übersprungen (sieben PostgreSQL-Migrationstests ohne Testinstanz, ein opt-in Live-Ollama-Test). Anschließend die sechs KI-Tests inklusive echtem Ollama-Lauf separat erfolgreich, keine übersprungen: zwölf Karten mit passenden PDF-Zitaten in 141,048 Sekunden. Messartefakt lokal unter `.local-data/browser-ollama-backend-result.json`. Das ist kein manueller Schul-Login-/Browser-End-to-End-Nachweis.
- Lokale Dienste zum Abschluss gestartet: Frontend 4200, Backend 8080, Ollama 11434. Browserroute HTTP 200 und Backend/DB UP geprüft. OpenSpec `browser-ollama-smart10`, keine Veröffentlichung durchgeführt.

## Fabians lokaler PDF/Ollama-Prototyp (15. Dezember)

- Ausgangspunkt main `08469b9`, zuvor sauber. Der Nutzer hat die lokale Ollama-Anbindung beauftragt, Fortschritt/Belohnungen bleiben später. Umsetzung gemäß seiner bestehenden Entscheidung in diesem Chat. Anschließend hat der Nutzer ausdrücklich Pull, Commit und GitHub-Push beauftragt. Der Pull war bereits aktuell. Backend-/Frontendumbau und LeoCloud-Rollout bleiben außerhalb dieses Auftrags.
- Eigenständiges Werkzeug unter `tools/ollama-smart10/`: physische PDF-Seiten auswählen, pypdf-Extraktion, lokale Ollama-HTTP-Anfrage, zwölf Karten mit Quellenzitaten, strenge Struktur-/Quellenprüfung und Messdaten/Prüfliste je Lauf. Keine Datenbankschreibzugriffe. Startskripte unterstützen normales Ollama und die ignorierte lokale Standalone-Laufzeit.
- Ollama 0.40.22 und `qwen3.5:4b-q4_K_M` lokal eingerichtet. Programme/Modelle und private Laufartefakte liegen unter `.local-data/`, nicht in Git. Der lokale Python-Pfad ist ebenfalls nur dort vermerkt. CPU-Ausführung auf Intel Core Ultra 7 258V mit rund 32 GB RAM; integrierte GPU standardmäßig nicht verwendet. Ein beobachteter Modellrunner-Prozess-Peak betrug 4516 MiB.
- Eigenes zweitseitiges Text-PDF unter `output/pdf/smart10-unterrichtsbeispiel.pdf`, beide Seiten gerendert und visuell geprüft. Keine fremden Unterrichtsunterlagen nötig. Reproduzierbar über `tools/ollama-smart10/run-demo.ps1`, Details im dortigen README.
- Echt gemessener geprüfter Lauf: Modellanfrage 152,641 s, vollständiger Ablauf 152,916 s, zwölf unterschiedliche Aussagen und zwölf passende Quellenzitate. Beim assistierten Quellenabgleich alle zwölf Lösungen korrekt; zwei Begründungen separat präzisiert. Originalausgabe, Einstellungen, Modelldigest, Messwerte, überarbeitete Fassung und Einzelprüfung liegen unter `tools/ollama-smart10/examples/`. Keine Lehrkraftfreigabe behauptet; diese bleibt erforderlich.
- Frühere Versuche mit falschen Lösungen trotz gültigem JSON sind in `examples/demo-report.md` dokumentiert. Die Anbindung gibt deshalb keine automatische fachliche Freigabe. Ein Wiederholungslauf wurde beim Ende der lokalen Dienstsitzung unterbrochen; kein Laufzeit-/Qualitätsergebnis daraus ableiten.
- Dienst anschließend erneut lokal gestartet. Wiederholung nach Neustart: Modellanfrage 171,353 s, vollständiger Ablauf 171,577 s; erneut zwölf Karten und zwölf Zitatnachweise. Abweichende Formulierungen trotz gleichem Seed; zwei unklare Formulierungen sind in der Auswertung hervorgehoben. Unveränderte Wiederholungsausgabe und Messwerte liegen als `repeat-output.json` und `repeat-metrics.json` vor. Ollama ist zum Abschluss lokal erreichbar; ein Neustart später erfolgt mit dem mitgelieferten Startskript.
- 15 gezielte Python-Tests erfolgreich, einschließlich HTTP-Vertrag, Fremdhost-/Weiterleitungsablehnung, Kontextgrenze, beschädigtem/verschlüsseltem/Scan-PDF, erfundenen Quellen und Prüfhinweisen. Bedeutungsvolle Programmierzeichen wie # und ; werden nicht bei der Aussageprüfung entfernt. Bestehende Java-/Angular-Dateien unverändert; deren Tests für diesen eigenständigen Prototyp nicht erneut ausgeführt. Neuer OpenSpec-Change: `local-ollama-pdf-smart10`.

## Sprintstand vom 15. Dezember 2026

- Die Klassenstatistik ist lokal auf die eigene Klasse beschränkt. Schüler ohne Klasse erhalten eine leere Liste. Bei gemischten Partien sehen Schüler nur Mitspielernamen aus ihrer Klasse. Aktive Lehrkräfte und Admins haben klassenübergreifenden Zugriff. Der Live-Rollout vom 5. November dokumentiert die frühere Regel.
- David hat bestätigt, dass ein separater Ollama-Dienst auf LeoCloud grundsätzlich möglich ist. Der Backend-Dienst hat aktuell ein Speicherlimit von 512 MiB. David hat im Projekt-Namespace Berechtigungen zum Erstellen von Deployments und Services. Daraus folgen keine bestätigte Hardwarezuteilung und kein laufender Ollama-Dienst.
- Fabian verantwortet Modellwahl und lokalen PDF-Test. Für die Dimensionierung des separaten Dienstes werden Modellvariante, Speicherbedarf und gemessene Generierungszeit benötigt. David übernimmt die Anbindung und den Betrieb. Der Dienst soll intern über einen Kubernetes-Service erreichbar sein.
- Davids persönliches Inhaltsverzeichnis liegt unter [docs/da-inhaltsverzeichnis-david.md](docs/da-inhaltsverzeichnis-david.md).

## Klassenstatistik für Schüler: live am 5. November, 11:05 Uhr

- David bestätigt ausdrücklich, dass Schüler **alle Klassen wie Lehrkräfte** lesen dürfen. Auf Basis `c187223` sind der Statistik-Leseendpunkt, die authentifizierte Route und der Navigationslink entsprechend geöffnet. Filter, Summen, Schülerverläufe und DTO-Inhalte bleiben unverändert; keine Migration.
- Klassen zuordnen und sonstige Verwaltungsaktionen bleiben ausschließlich aktiven Lehrkräften/Admins vorbehalten. Für Schüler fehlen die entsprechenden UI-Formulare und Aufforderungen; `assignClass()` sendet keinen PUT. Der bestehende Backend-Schreibschutz bleibt unverändert. Ohne Anmeldung bleibt Statistikzugriff gesperrt, inaktive Konten erhalten 403.
- Bestehender Coder-Chat hat umgesetzt; bestehender Reviewer-Chat meldet in der gezielten Rechteprüfung keinen wesentlichen Restbefund. Beide Delegationen funktionierten. Lokal 70 Backendtests, davon 63 erfolgreich ausgeführt und sieben PostgreSQL-Tests mangels Instanz übersprungen; 79 Frontendtests, Frontendbuild, Diff- und OpenSpec-Prüfung erfolgreich. Neues Lesen über Klassengrenzen sowie unveränderte Schreibsperren sind in den Tests enthalten.
- David hat Commit, GitHub-Push und LeoCloud-Rollout ausdrücklich freigegeben. Codecommit `b6d3469daac542074155c85361bfd91d33aad197` ist nach erfolgreichem GitHub-Lauf `42007009635` (Backend/H2, PostgreSQL, Frontend und Imagebau) auf LeoCloud ausgerollt. OCI-Revision geprüft; aktives Image `ghcr.io/davidberghahn/diplomarbeit-gamebased-learning@sha256:4c77fcb5aa607db40c7e9fdf411349ec72604d0a4c9f42083b62bcedc4a82876`.
- Live-Nachweis: eine bereite Instanz ohne Neustarts, Backend und Datenbank `UP`, Startseite HTTP 200, Statistik-API ohne Anmeldung HTTP 401. Kurzzeitiges HTTP 503 beim Start-/Routingwechsel ist anschließend nicht mehr aufgetreten. Der Zugriff als echter Schüler wurde nicht manuell mit Schul-Login durchgespielt; die Rollenfälle sind durch automatisierte Tests und Review belegt.
- Kein Schemawechsel; bestehende Deployment-Schalter erhalten. Backup außerhalb Git: `/Users/davidberghahn/.codex/backups/gamebased-student-statistics-20261105/before-rollout.dump`. Die neue fachliche Entscheidung ist in `docs/datenmodell-entscheidungen.md` und im bestehenden Smart10-Change festgehalten.

## Just-One-Zielwortschutz: Bugfix am 5. November

- **Live bestätigt am 5. November, 10:42 Uhr (Europe/Vienna):** Codecommit `cbd91cbf3c43bb95f74c18fa3fcb8fa1016edf42` nach erfolgreichem GitHub-Lauf `42002787662` ausgerollt (H2, PostgreSQL, Frontend und Imagebau erfolgreich). Die OCI-Revision wurde geprüft; aktives Image ist `ghcr.io/davidberghahn/diplomarbeit-gamebased-learning@sha256:95e21be1ffad8c2d0b1227822483ed388f1fe11e2258dec6a024fdb53a1b10e4`. Eine bereite Instanz ohne Neustarts, Backend und Datenbank `UP`.
- Direkte Liveprüfung über HTTP-Liste, Gruppierung, Typfilter und Detail sowie echte WebSocket-Verbindung mit `get_games`, `get_games_by_type`, `get_game`: Das gespeicherte Just-One-Beispiel enthält in diesen Antworten keine Zielwort-Optionen oder Kartenlösungen und bleibt `spielbar=true`. Editor und Library liefern ohne Anmeldung HTTP 401. Berechtigte Autorenabläufe sind durch lokale Tests und CI belegt, aber nicht erneut mit einem echten Schullogin manuell durchgespielt.
- Kein Schemawechsel und keine produktiven Spielinhalte verändert. Abschließendes Backup außerhalb Git: `/Users/davidberghahn/.codex/backups/gamebased-justone-fix-20261105/final-before-rollout.dump`. Bestehende Persistenz-, Beispiel- und Migrationsschalter beim Imagewechsel erhalten.
- Normale HTTP-Spielabrufe (Listen, Gruppierung, Typfilter, Details) und WebSocket-Katalogbefehle verwenden für Just One nun `PublicGameView`: keine Zielwörter/Antwortoptionen oder Kartenlösungen, aber unveränderte Metadaten und korrekt ermittelte Spielbarkeit. Die Projektion verändert keine gespeicherten Inhalte; der Raumdienst nutzt weiterhin vollständige Inhalte.
- Der Editor verlangt Besitzer-/Adminrecht. Für den schon erlaubten Autoren-Fragenimport dient der getrennte Endpunkt `GET /api/games/{id}/library`: nur aktive Lehrkräfte/Admins, öffentliche oder berechtigt zugängliche private Spiele, keine automatische persistente Kopie beim Lesen. `CreateGame.loadLibrary()` nutzt diesen Weg. Anonyme/Schüler und fremde private Inhalte bleiben ausgeschlossen.
- Umsetzung durch bestehenden Coder-Chat, unabhängige Prüfung durch bestehenden Reviewer-Chat; beide Delegationen funktionierten. Nach einer Korrekturrunde wegen des zunächst gebrochenen Fragenübernahme-Workflows kein wesentlicher Restbefund im geprüften Umfang. Regressionstests prüfen öffentliche HTTP-/Socket-Wege, geschützte Autorenwege, Kopieren/Bearbeiten und unveränderte gespeicherte Zielwörter.
- Lokal: 70 Backendtests, davon 63 erfolgreich ausgeführt und sieben PostgreSQL-Tests mangels Instanz übersprungen; 75 Frontendtests, Frontendbuild, Backend-Paketbau, OpenSpec-Validierung und Diff-Prüfung erfolgreich. Die zusätzliche PostgreSQL-Prüfung und der beauftragte LeoCloud-Rollout sind oben separat bestätigt.

## Folge-Rollout am 5. November, 09:50 Uhr (Europe/Vienna)

- Auf Davids Auftrag aktuellen `main` per Fast-forward auf `bcd2a56efa2e1468384bd8098490a65af88bcb38` aktualisiert und ausgerollt. Die lokalen Notizen zum ersten Rollout wurden vor dem Pull gezielt gestasht und unten wieder eingefügt; der Sicherungs-Stash bleibt erhalten. `docs/Datenmodell1.png` unverändert.
- GitHub-Actions-Lauf `41996849777` erfolgreich einschließlich Backend-/PostgreSQL-/Frontendprüfung und Imagebau. OCI-Revision geprüft; Deployment verwendet nun `ghcr.io/davidberghahn/diplomarbeit-gamebased-learning@sha256:2265e4dd91a23b27450c2ea83f7f1beb569087b89ea326b90d56d57dadb5f4b4`.
- Cloud-Backup vor dem Neustart lokal und nicht in Git: `/Users/davidberghahn/.codex/backups/gamebased-rollout-bcd2a56-20261105/before-rollout.dump`. Keine neue Migration; Flyway V1–V4 weiterhin erfolgreich. Bestehende Einstellungen für Persistenz und ausgeschaltete automatische Migration erhalten; zusätzlich `SAMPLE_GAMES_ENABLED=true` live gesetzt.
- Rollout erfolgreich: eine bereite Instanz ohne Neustarts. Öffentliches `/api/health` meldet Backend und Datenbank `UP`, Startseite HTTP 200. Beide Detailendpunkte für `sample-smart10-programming` und `sample-just-one-programming` liefern HTTP 200, `status=PUBLIC` und `spielbar=true`. Ein kurzfristiges HTTP 503 während des Start-/Routingwechsels ist anschließend nicht mehr aufgetreten. Vollständige Runden mit echtem Schullogin wurden nicht manuell geprüft.

## LeoCloud-Rollout am 5. November, 09:22 Uhr (Europe/Vienna)

- David beauftragte ausdrücklich Pull und Rollout. Hauptcheckout per Fast-forward auf `ef24c2865fdd008568dbe55a1e1a3060724b92ba` aktualisiert; die unversionierte `docs/Datenmodell1.png` blieb unangetastet. Frühere Aussagen unten über einen nicht erfolgten Cloud-Rollout gelten für ihren damaligen Zeitpunkt.
- GitHub-Actions-Lauf `41992882580` für diesen Commit war erfolgreich: H2, PostgreSQL, Frontend und Imagebau. Der zusätzliche lokale Backend-Paketbau mit ausgelassenen Tests bestand ebenfalls.
- Cloud-Bestand vor Migration: fünf Legacy-Tabellen ohne Flyway-Historie. Der bestehende sichtbare Reviewer-Chat prüfte den Schemaexport unabhängig gegen V1 und bestätigte Gleichwertigkeit; diese Delegation funktionierte. Backup in restriktivem lokalen Verzeichnis `/Users/davidberghahn/.codex/backups/gamebased-20261105/`, nicht in Git. Wiederherstellung und ausdrückliche Baseline 1 mit Migration V2–V4 wurden zuerst in einer lokalen Wegwerf-PostgreSQL-Kopie geprüft.
- Danach altes Backend auf null Instanzen gesetzt, abschließendes Backup erstellt und Cloud-Datenbank ausdrücklich auf Version 1 gebaselined sowie V2–V4 mit der Projekt-Flyway-Version migriert. Alle vier Historieneinträge erfolgreich. Fingerprints sämtlicher ursprünglicher Spaltenwerte und Zeilenzahlen blieben nach Migration unverändert: sieben Benutzer, zwei Spiele, eine Frage, zwei Antwortoptionen und vier Branch-Zuordnungen. Keine Beispiele in Prod angelegt und keine Bestandsdaten gelöscht.
- Deployment `student-it220269/gamebased-learning-api` verwendet eine Replica, Strategie `Recreate` und das unveränderliche Image `ghcr.io/davidberghahn/diplomarbeit-gamebased-learning@sha256:87fa050cb2edc8ffd37c74d6cd5d1d95207aa1d92cd5407d1fd43f814a8eb450`; OCI-Revision stimmt mit `ef24c28` überein. `SMART10_PERSISTENCE_ENABLED=true`, `FLYWAY_PROD_MIGRATE=false`; automatische Baseline bleibt deaktiviert. Diese Einstellungen wurden live gesetzt und stehen nicht vollständig im unveränderten Standardmanifest. Ein späteres blindes `kubectl apply` ist daher kein identischer Rollout.
- Nachweis: Kubernetes-Rollout erfolgreich, eine bereite Instanz; öffentliches `/api/health` meldet `status=UP` und `database=UP`, Startseite HTTP 200, Statistik-API ohne Anmeldung HTTP 401. Echte Schul-Logins, Solo-/Mehrspielerabschlüsse und Klassenstatistik mit angemeldeten Konten wurden dabei nicht manuell durchgespielt.
- Kein ungeschütztes Downgrade auf das alte Backend: Das Schema und der Zugriffsschutz haben sich geändert. Vor einem Rückfall das geprüfte Backup und einen dazu passenden Image-/Schema-Stand verwenden. Die historischen OpenSpec-Aufgaben sind durch diesen Rollout nicht automatisch vollständig verifiziert oder archiviert.

## Gespeicherte Beispiele für den nächsten Teampartner-Rollout

Nach der Prüfung des leeren öffentlichen LeoCloud-Katalogs hat der Nutzer
ausdrücklich beauftragt, die beiden gespeicherten Beispiele für den nächsten
Rollout vorzubereiten, zu committen und zu pushen. Der Teampartner übernimmt
den Rollout; hier wird kein Zugriff auf die Cloud-Datenbank ausgeführt.

`gamebased.sample-games.enabled` trennt die vollständigen Beispiele
`sample-smart10-programming` und `sample-just-one-programming` von der alten
Entwicklungs-Saat. In Prod ist ihre Anlage jetzt standardmäßig aktiv; mit
`SAMPLE_GAMES_ENABLED=false` kann sie deaktiviert werden. Fehlende IDs werden
über den versionierten Schreibadapter angelegt. Existierende und gelöschte
Einträge werden nicht überschrieben oder erneut veröffentlicht. Alte
Legacy-Demos bleiben in Prod aus. Diese ausdrückliche Freigabe ersetzt nur
für die beiden Beispiele die frühere Beschränkung produktiver Beispieldaten.

Der bestehende Schalter `SMART10_PERSISTENCE_ENABLED=true` muss beim Rollout
für das tatsächliche Spielen und Speichern gesetzt sein. Schemafreigabe und
Migration werden durch die Beispielanlage nicht verändert. Details stehen in
docs/classroom-todos-implementation.md im Abschnitt zum nächsten Rollout.

Prüfung dieses Folgeauftrags: Maven-Paketbau einschließlich Tests erfolgreich,
69 Tests insgesamt, davon 62 erfolgreich ausgeführt und sieben PostgreSQL-
Migrationstests mangels Testinstanz übersprungen. Drei neue Tests prüfen Anlage
ohne Legacy-Demos, unveränderte Versionen bei wiederholtem Start sowie den
idempotenten gespeicherten Smart10-Abschluss. Kein Frontendcode geändert.

## Klassenstatistik am 5. November

Ausgangspunkt dieses Folgeauftrags ist main b22af9a mit den unten beschriebenen
uncommitteten Startkorrekturen. Die Klassenansicht unter /statistics gruppiert
alle gespeicherten Schüler nach aktueller Klasse, zeigt ihre Punkte und deren
Summe pro Klasse und berücksichtigt den Datumsfilter auch bei den Summen.
Schüler ohne Spiele erscheinen mit null Punkten. Gemeinsame Sessions zählen
bei der Anzahl der Klassenspiele einmal; Teamwerte zählen je Schüler.

Nach ausdrücklicher Klarstellung des Nutzers zählen auch die Projektmitglieder
mit Rolle ADMIN als Schüler in ihrer Klasse. Die Statistik berücksichtigt daher
STUDENT und ADMIN, während TEACHER aus der Schülerwertung ausgeschlossen bleibt.
Fehlende Klassenzuordnungen lassen sich ebenfalls für diese Admin-Konten ergänzen.
Dabei bleiben Rollen und Berechtigungen unverändert.

Klassen aus dem Schulkonto werden normalisiert gespeichert. Ein fehlender Claim
löscht keine vorhandene Klasse mehr. Ohne bekannte Zuordnung erscheint ein Schüler
unter „Ohne Klasse“; Lehrer/Admins können diese über die Oberfläche ergänzen.
Der neue PUT-Endpunkt /api/users/{id}/school-class prüft aktive Lehrer-/Adminrechte
und erlaubt ausschließlich die Klasse eines Schülers. Eine spätere nichtleere
Klasse aus Keycloak hat Vorrang. Klassenwechsel beziehen sich auf die aktuelle
Gruppierung inklusive bisheriger Schülerpunkte, nicht auf historische Klassen.
Keine neue Migration und kein Datenreset. Der Nutzer hat anschließend ausdrücklich
Commit und GitHub-Push des gesamten lokalen Stands beauftragt; LeoCloud bleibt
ausgenommen. Der GitHub-Workflow baut/veröffentlicht ein Image, führt aber keinen
Kubernetes-Rollout aus.

Prüfung vor dem beauftragten Push: 74 Frontendtests und Produktionsbuild erfolgreich;
66 Backendtests insgesamt nach der Admin-Korrektur, davon 59 erfolgreich ausgeführt und sieben
PostgreSQL-Migrationstests mangels Testinstanz übersprungen. Lokales Backend mit
Datenbank meldet UP, /statistics liefert HTTP 200; Statistik- und Zuordnungs-API
weisen Aufrufe ohne Login mit 401 ab. OpenSpec-Validierung und git diff --check
erfolgreich. Kein neuer Nachweis eines echten Schul-Logins oder Cloudbetriebs.

## Lokaler Startfehler am 5. November

Der alte Entwicklungsdatensatz quizbattle-001 enthält nur zwei Single-Choice-Antworten
und ist kein vollständiges gespeichertes Smart10-Spiel. Er bleibt unverändert erhalten,
wird aber über die additive API-Angabe spielbar=false/startHinweis nicht mehr als startbereit
angeboten. Dev/Test ergänzen idempotent vollständige gespeicherte Programmierbeispiele
sample-smart10-programming (zwölf Karten) und sample-just-one-programming (fünf Begriffe).
Die alte Entwicklungs-Saat bleibt in Prod deaktiviert; die spätere ausdrückliche
Freigabe der zwei gespeicherten Beispiele ist im neuesten Abschnitt beschrieben.
Die Oberfläche zeigt API-Fehlermeldungen
ohne JSON-Hülle; Solo/Lobby verhindern den Start unvollständiger Inhalte.
Kein Datenbankreset und keine Änderung vorhandener Migrationen.

## Neuester Einstieg: Classroom-Todos angebunden

Die Umsetzung dieses Teammitglieds baut auf main 9301ae3 auf. Der Nutzer hat
ausdrücklich alle Classroom-Todos zur lokalen Umsetzung sowie Commit/GitHub-Push
freigegeben und nach Rückfrage die Arbeit ausschließlich im Supervisor-Chat gewählt.
Es wurden keine Spezialisten-Chats beauftragt. Kein LeoCloud-Rollout und keine
Änderung an der Cloud-Datenbank sind beauftragt oder durchgeführt.

Implementiert sind der ticketgebundene Angular-Multiplayertransport, gespeicherte
Smart10-Soloabläufe mit Commitbestätigung/Retry, Spielerstellung/Kopie/Status/Meine
Spiele mit Besitzschutz, Smart10-Zeitlimit 5–120 Sekunden, serverseitige Timeouts,
atomare Codes und 24-Stunden-Ablauf, Host-Mitspielen einschließlich Lehrer,
gleichmäßige Zufallszuordnung, freie Teamwahl/Host-Umverteilung/Bestätigung,
zufällige Teamleiter und Abschlussanzeige. Just One läuft über denselben Raumdienst
mit getrennten Nachrichten, Nummernwahl ohne Zielwort für den Ratenden, Hinweisen
und Hostbewertung. Korrekturen gespeicherter Versuche nehmen Punkte genau einmal
zurück und sind über den gehosteten Verlauf auch nach Raumende erreichbar.
CSV-Vorlagen und Import für beide Spiele sowie Lehrerstatistik aller Klassen,
Schüler, Häufigkeiten, Punkte und Mitspieler sind angeschlossen.

V1–V3 bleiben unverändert; V4 ergänzt Sichtbarkeit, Host-Mitspielen und
Just-One-Versuche. Dev-H2 speichert lokal unter dem ignorierten .local-data/-Pfad.
Optionales local-pg-Profil und DB-Healthcheck sind ergänzt. Das vorbereitete
Kubernetes-Manifest verwendet weiterhin eine Replica, jetzt mit Recreate.
Die GitHub-CI prüft H2, PostgreSQL und das Frontend. Prod-Migration und
SMART10_PERSISTENCE_ENABLED bleiben standardmäßig aus und müssen beim späteren
manuellen Rollout bewusst freigeschaltet werden.

Die Abnahmematrix und die lokale/Cloud-Anleitung stehen in
[docs/classroom-todos-implementation.md](docs/classroom-todos-implementation.md).
Öffentliche Kataloge und WebSocket-Lesewege geben keine privaten Spiele frei;
private Schüler-Einladungen bleiben ausgeschlossen. Der ursprüngliche Access-
und Foundation-Rollout-Change ist damit nicht automatisch vollständig abgenommen
oder archiviert. Nicht nachgewiesene ältere Smart10-Detailabnahmen bleiben in
der Aufgabenliste offen; das ist kein Hinweis, dass die neue Todo-Umsetzung
unimplementiert sei.

Aktuelle Prüfungen: 65 Frontendtests erfolgreich und Produktionsbuild erfolgreich.
Die vollständigen Backendläufe wurden getrennt mit H2 und PostgreSQL ausgeführt:
jeweils 58 Tests, keine Fehler und keine übersprungenen Tests. Der Backend-Paketbau
mit ausgelassenen Tests war ebenfalls erfolgreich. Ein echter
WebSocket-Integrationstest prüft Ticket, Lobby-Broadcast und Datenbankabschluss.
Ein lokaler pg_dump/pg_restore-Test erhielt 92 Spiele, 40 Sessions, 55 Teilnehmer
und vier Just-One-Versuche unverändert in einer zweiten lokalen Datenbank.
Keine Prüfung eines Cloud-Abzugs und kein echter Schul-Login im Browser.
Die bekannten H2/Flyway-Versionswarnungen wurden nicht durch einen Versionssprung
überdeckt. Details der vorherigen Entwicklungsstufen folgen als historische Angaben.

Die isolierte PostgreSQL-Testinstanz wurde danach beendet. Ihre Dateien liegen
noch unter dem lokalen TEMP-Unterordner diplomarbeit-pg-d7bce349, da die automatische
Sicherheitsprüfung das rekursive Aufräumen blockierte. Kein Testport ist ein dauerhafter
Projektzugang; für weitere Tests eine neue lokale Testinstanz starten.

## Team-Einstieg: veröffentlichter Arbeitsstand vom 4. November

**Zielbranch: `main`. Dies ist ein unvollständiger Entwicklungsstand, keine fertige Smart10-Anbindung und keine Rollout-Freigabe.** David hat ausdrücklich beauftragt, den zunächst unter `codex/smart10-db-integration-wip` veröffentlichten Commit `eb3c4d5` auf `main` zu übernehmen, damit das Team ihn direkt abrufen kann. Ausgangspunkt war `106209b`. Enthalten sind die Datenmodell-/Flyway-Foundation, der geprüfte Smart10-Plan sowie die bis zum Nutzungslimit entstandene Backend-Teilimplementierung. Der Push auf `main` löst den vorhandenen Build-/Image-Workflow aus; ein erfolgreicher Workflow oder LeoCloud-Rollout ist damit nicht nachgewiesen. Die nachfolgenden Abschnitte dokumentieren frühere Meilensteine; diese Team-Zusammenfassung ist der aktuelle Einstieg.

### Einstieg für den Codex-Chat eines Teamkollegen

1. Eigenen Arbeitsstand sichern und prüfen, dann `git fetch origin` und den aktuellen Stand von `origin/main` in einem geeigneten Checkout übernehmen. Bei einem unveränderten lokalen `main` genügt `git pull --ff-only origin main`. Keine eigenen Änderungen überschreiben. `git status --short --branch` und `git log -1` prüfen.
2. `AGENTS.md`, diese Übergabe, `docs/datenmodell-entscheidungen.md` und alle Artefakte in `openspec/changes/smart10-session-persistence/` lesen. Die persönlichen Rollen-Chats und lokalen Pfade von David sind auf anderen Rechnern nicht automatisch verfügbar; siehe `docs/codex-team-setup.md`.
3. Erst den tatsächlichen Zwischenstand abgleichen, dann den freigegebenen Smart10-Change fortsetzen. Keine produktiven Daten verwenden, keine V1/V2-Migrationsdateien umschreiben. Ein Push ist keine Freigabe zum Merge oder LeoCloud-Rollout.

### Enthalten und noch offen

- **Foundation:** Flyway V1/V2 für H2/PostgreSQL, versionierte Inhalte, Tags und atomarer interner Ergebnisspeicher. Dieser frühere Stand wurde mit 42 Tests je Datenbank geprüft und unabhängig nachgebessert; diese Zahlen gelten nicht automatisch für den jetzigen Smart10-Zwischenstand. `database-model-foundation` bleibt bei 22/23 Aufgaben; die Rollout-/Rollback-Aufgabe 5.3 ist offen.
- **Smart10-Backend begonnen:** additive `V3__smart10_cards_and_answer_slots.sql`, typisierte zwölf Karten, Snapshot-Adapter, Kartenbezug im Ergebnisspeicher, `Smart10SoloService`/`Smart10SoloResource`, `Smart10Tickets`/`Smart10TicketResource` und Änderungen an `GameSocket`/`MultiplayerGameService`. Vor Fortsetzung besonders Autorisierung, Protokollkompatibilität, Abbruch, Nullpunkte, Abschluss und Retry gegen den Plan prüfen. Für den neuen Code liegt noch kein unabhängiges abschließendes Review vor.
- **WebSockets beachten:** Katalog-/Spieldaten laufen über `GameWebSocketService`, Multiplayer über `MultiplayerWebSocketService`, beide auf `/user-socket`. Das Backend hat bereits eine Ticketbindung ergänzt; die Angular-Dienste sind in diesem Zwischenstand noch nicht angepasst. Der bisherige Client und das neue Backend sind deshalb noch nicht als zusammen funktionierender Spielablauf bestätigt.
- **Frontend noch offen:** Solo-/Lobby-/Socket-Anbindung, Speicherbestätigung und Retry-Oberfläche, ausdrückliche ungespeicherte Demo sowie die tatsächliche Speicherung aus `CreateGame.submit()`. Die vorhandene Erstelloberfläche bereitet bislang nur lokal vor. Keine neue vollständige Fragenbibliothek nebenbei implementieren.
- **Beschlüsse:** Host spielt nicht mit und erhält keinen Fortschritt. Nur regulär abgeschlossene Runden speichern. Jedes Smart10-Teammitglied erhält den tatsächlichen Team-Endwert einschließlich 0; kein erfundener Top-3-Bonus. Fehler/Zugtimeout setzt ein Team auf 0 und eliminiert es für die restliche Runde; Fragenwechsel belebt es nicht wieder. Transportabbruch ist vom regulären Zugtimeout zu unterscheiden. Solo-Formel bleibt `correctCards + completedQuestions * 10 + bestStreak * 2`, künftig serverseitig.
- **Freischaltung:** `gamebased.smart10.persistence.enabled` ist für Dev/Test eingeschaltet und für Prod standardmäßig aus (`SMART10_PERSISTENCE_ENABLED=false`). `game-visibility-and-ownership` steht weiterhin bei 0/13; private Einladungen und aktive Lehrer-Teilnahme im Multiplayer sind nicht fachlich freigegeben. Der neue persistente Pfad soll Lehrer-Teilnahme bis zum Beschluss serverseitig ablehnen, Lehrer-Solo und Hosting zulassen.

### Prüfstand und nächster Auftrag

Der Supervisor hat den aktuellen Backend-Paketbau mit `./mvnw package -DskipTests` erfolgreich ausgeführt; das führt keine Tests aus. `git diff --check` war unauffällig. Der Coder meldete gezielte erfolgreiche Foundation- und Smart10-Inhaltstests; ein vollständiger H2-/PostgreSQL-/Frontend-Nachweis für diesen Zwischenstand fehlt. Der bekannte Frontend-Testfehler `just-one.spec.ts` importiert weiterhin `JustOne` statt `JustOneComponent`. Die 28 Smart10-Aufgaben sind noch nicht als erledigt markiert. Coder und zuletzt auch Writer wurden vom Nutzungslimit gestoppt; die zweite Diagramm-/Modelldokumentationsrunde wurde nicht ausgeführt.

**Nächster konkreter Auftrag:** Backend-Teilimplementierung prüfen, vorhandene Angular-WebSocket-/Solo-/Erstellenwege anschließen, fehlende Migration-/Engine-/Identitäts-/Retrytests ergänzen, dann vollständige Tests auf H2 und einer neu angelegten lokalen Wegwerf-PostgreSQL-Datenbank sowie Frontend-Tests und Build ausführen. Danach einen eindeutig festgelegten Stand unabhängig reviewen und Aufgaben nur anhand des Nachweises abhaken. Modelldokument und Diagramme um `smart10_cards` ergänzen; Entity-Kurzfassung und Flyway-Anleitung sind bereits ergänzt. Kein lokaler Testcontainer-Port ist ein dauerhafter Projektzugang. Kein LeoCloud-Rollout wurde durchgeführt.

## Aktueller Auftrag: Smart10-Anbindung in Umsetzung

- David bestätigte am 4. November für Smart10-Mehrspieler: Jedes aktive Teammitglied erhält den tatsächlichen finalen Teamwert, einschließlich null; ein zusätzlicher Top-3-Bonus folgt erst nach einer späteren Entscheidung. Der datierte Nachtrag in [docs/datenmodell-entscheidungen.md](docs/datenmodell-entscheidungen.md) hält diese Präzisierung fest.
- Der sichtbare Writer-Chat hat den Folgechange [`smart10-session-persistence`](openspec/changes/smart10-session-persistence/proposal.md) mit Proposal, Design, Spezifikation und 28 offenen Aufgaben erstellt. Die Planung umfasst zwölf versionierte Karten je Gruppenfrage, serverseitige Bewertung und Identität, Host-/Teilnehmer-Trennung sowie atomare Speicherung regulärer Solo- und Mehrspieler-Abschlüsse. Eliminierte Teams bleiben bis zum Rundenende ausgeschieden; ein normaler Zugtimeout ist vom Transportabbruch zu unterscheiden.
- David hat die Umsetzung am 4. November ausdrücklich beauftragt und auf die bestehenden WebSocket-Ladewege hingewiesen. Der sichtbare Coder-Chat arbeitet im Hauptcheckout an V3, Kartenadapter, Ergebnisspeicher und Frontend-/Transportanbindung. Der aktuelle Zwischenstand ist noch kein vollständig geprüftes Smart10-Ergebnis. V1/V2 bleiben unverändert; kein Commit, Push oder LeoCloud-Rollout ist beauftragt. Der Access-Change und die Foundation-Rollout-Aufgabe bleiben getrennte Voraussetzungen für die produktive Freischaltung. Private Schüler-Einladungen und aktive Lehrer-Teilnahme im Multiplayer bleiben offen.
- Der sichtbare Reviewer-Chat hat den Plan unabhängig geprüft. Nach einer Korrekturrunde sind beide Befunde behoben: `ORDERING` verlangt die vollständige Permutation 1–12 bei Schreib- und Startvalidierung; aktive `TEACHER`-Teilnahme wird auf dem neuen persistenten Mehrspielerpfad bis zum fachlichen Beschluss serverseitig abgewiesen, während Lehrer-Solo und Hosting möglich bleiben. Die Nachprüfung meldet keinen Restbefund im Umfang. Writer- und Reviewer-Delegation haben tatsächlich funktioniert. `openspec validate smart10-session-persistence --strict` und `git diff --check` waren erfolgreich; dies ist kein Nachweis einer Smart10-Implementierung oder bestandener Anwendungstests.
- Für die Abnahme: Smart10-Change vollständig gegen Code und Tests prüfen und einen festgelegten Stand unabhängig vom bestehenden Reviewer-Chat prüfen lassen. Der Writer ergänzt ausschließlich `docs/flyway.md` und `docs/datenmodellEntities.md`; der Supervisor pflegt diese Übergabe. Im Hauptcheckout arbeiten; alte Rollen-Worktrees enthalten die uncommittete Foundation nicht automatisch. Die aktuelle lokale Wegwerf-PostgreSQL-Instanz und ihr Port sind keine dauerhaften Projektzugänge und werden nach der Prüfung entfernt.

## Aktueller Einstieg: Datenmodell-Foundation lokal umgesetzt

- David hat die lokale Umsetzung des angepassten Fachmodells am 3. November freigegeben. Im Hauptcheckout auf `main`, weiterhin ausgehend von `106209b`, liegen die Änderungen uncommittet vor. Die frühere Flyway-Grundlage ist um V2-Migrationen, versionierte Inhalte und einen internen Ergebnis-Speicherdienst erweitert. Es gab keinen Push, kein Deployment und keine produktive Bestandsübernahme.
- Die sichtbaren Chats „Diplomarbeit · Coder“ und „Diplomarbeit · Writer“ haben den ersten Implementierungs- und Dokumentationsstand geliefert. Der Reviewer hat die fünf Modelldokumente nach einer Kardinalitätskorrektur ohne Restbefund im geprüften Umfang bestätigt. Ein visuelles PlantUML-Rendering ist nicht nachgewiesen.
- Der erste Backendstand bestand am 3. November 39 Tests je Datenbankkonfiguration. Nach Korrekturrunde 1 haben Coder und Supervisor den aktuellen Stand am 4. November erneut vollständig geprüft: **42 Tests mit H2 und 42 mit PostgreSQL, jeweils ohne Fehler und ohne übersprungene Tests**. Die Quarkus-Tests verwenden PostgreSQL beziehungsweise H2 als tatsächliche Backend-Datenbank; zusätzliche Migrationstests prüfen jeweils beide Dialekte.
- Die drei Code-Review-Befunde sind korrigiert und unabhängig nachgeprüft: stabile Frage-IDs auch im REST-Rundlauf, Erhalt zusätzlicher Tags und interner Lösungsdaten beim normalen PUT sowie ausschließlich `SINGLEPLAYER`/`MULTIPLAYER` mit geprüfter Einzelspielerform. Die Frage-ID ist eine additive JSON-Ergänzung; eindeutige ältere Anfragen ohne IDs bleiben unterstützt, mehrdeutige oder fremde Zuordnungen werden abgewiesen. Der Reviewer meldet keinen Restbefund in den geprüften Korrekturpfaden. Die sichtbare Delegation an Coder, Writer und Reviewer hat tatsächlich stattgefunden.
- Der Supervisor hat auch den aktuellen Backend-Paketbau mit `./mvnw package -DskipTests` erfolgreich geprüft. Die lokale Testinstanz `codex-foundation-test-20261104` wurde nach den Prüfungen beendet und automatisch entfernt; Port 49484 ist kein dauerhaft verfügbarer Projektzugang. Für eine Fortsetzung mit PostgreSQL eine neue Wegwerf-Instanz verwenden.
- Unabhängige Migrationsprüfung am 3. November: künstlicher V1-Bestand mit einem Benutzer, zwei Spielen (davon eines ohne Ersteller), zwei Branches, einer Frage und zwei Antwortoptionen. `pg_dump`/`pg_restore`, ausdrückliche Baseline 1 und Migration der finalen PostgreSQL-V2 auf einer lokalen Wegwerf-Datenbank waren erfolgreich; ein zweiter Migrationslauf führte keine Änderung aus. Der Fingerprint aller ursprünglichen Datenwerte blieb `40457f6db7a0f25a14725c8aab35784e`. Danach bestanden zwei Familien, zwei Spielversionen, eine Frageversion, ein gemeinsamer Tag und zwei Tag-Zuordnungen; es wurden keine Sessions erfunden. Dies ist **keine** Prüfung eines LeoCloud-Datenbankabzugs.
- Die PostgreSQL-V2 dieser Prüfung hat SHA-256 `35c46a325b838dfb95cbc852f07de83df9c5141d4a13fd26a07bf1bf4972ef4f`. V1 bleibt unverändert. Flyway ist der gemeinsame Migrationseigner: Foundation zuerst, die spätere Access-Migration im selben Versionsraum. Die Tests mit Sichtbarkeits-Fixtures prüfen beide Reihenfolgen und den Erhalt vorhandener `PRIVATE`-Werte, implementieren aber den Access-Change nicht.
- Der unveränderte Frontend-Testbefehl scheitert an `just-one.spec.ts:3`: Import `JustOne`, obwohl die Komponente `JustOneComponent` exportiert. `npm run build` war erfolgreich. Die DB-Änderung hat diesen Testfehler nicht eingeführt; Frontend-Dateien wurden nicht geändert.
- Weiter außerhalb des Auftrags: LeoCloud-Rollout, produktive Baseline, neue Spieleengine-/Frontend-Anbindung, Punkteformel, Leaderboards und KI. Die neuen Ergebnisdaten werden nur über einen internen, vertrauenswürdigen Speicherweg angenommen; bestehende flüchtige Spiele sind noch nicht automatisch daran angeschlossen. Den Testcontainer und Port bei Fortsetzung neu prüfen, nicht aus diesem Text als laufend voraussetzen.

### Prüfbericht `database-model-foundation` vom 4. November

| Dimension | Ergebnis |
|---|---|
| Vollständigkeit | 22 von 23 Aufgaben erledigt; 5.3 bleibt offen |
| Korrektheit | 10 Foundation-Anforderungen gegen Code und Tests abgeglichen; aktuelle Backendtests mit beiden DB-Konfigurationen erfolgreich |
| Kohärenz | Modelldokumente und gezielte Codekorrekturen unabhängig geprüft; ergänzte REST-Regeln im Design und in der Spezifikation festgehalten |

- **Vor Archivierung offen:** Aufgabe 5.3 verlangt die vollständige spätere Rollout-/Rollback-Anweisung einschließlich Sicherheitsprobe für einen alten Backendstand. Backup/Restore des künstlichen Altbestands ist geprüft; daraus folgt noch keine sichere Rollout- oder Rückfallfreigabe für LeoCloud. Den Change deshalb nicht als vollständig abgeschlossen archivieren. Vor produktiver Übernahme sind außerdem das tatsächliche Ziel-Schema, ein aktuelles Backup und der separate Zugriffsschutz abzugleichen.
- **Bekannte Warnung:** Der unveränderte Angular-Testlauf scheitert an `just-one.spec.ts:3`, während der Frontend-Build besteht. Aufgabe 5.2 ist als tatsächlich ausgeführte und dokumentierte Prüfung abgehakt, **nicht** als vollständig grüner Frontend-Testnachweis.
- **Bekannte Versionswarnung:** Flyway meldet die H2-Version als neuer als seine getestete Unterstützung. Die geprüften Tests bestehen; es erfolgte kein eigenmächtiger Versionssprung außerhalb der Quarkus-BOM.

## Rückblick auf die Flyway-Grundlage vom 1. November 2026

- Im Hauptcheckout auf `main`, ausgehend von `106209b`, ist Flyway lokal integriert. Die Änderungen sind noch nicht committet, gepusht oder auf LeoCloud ausgerollt. Vor Fortsetzung den tatsächlichen Git-Stand prüfen; die nachfolgenden September-Abschnitte sind historisch.
- Die neuen H2- und PostgreSQL-Migrationen `V1__current_legacy_schema.sql` bilden nur die fünf bestehenden Tabellen ab. Die Migrationsnummer `V1` bedeutet **nicht**, dass der fachliche V1-Entwurf mit Versionen, Tags, Meldungen und Ergebnissen bereits implementiert ist. Im Change `database-model-foundation` sind dafür die ursprünglichen 20 Aufgaben weiterhin offen; der gesonderte Flyway-Teilauftrag ist umgesetzt.
- Lokal und im Test legt Flyway ein leeres Schema an; Hibernate verwendet `validate` statt `update`. Automatisches Baseline, Clean und Repair sind deaktiviert. Auf Prod bleibt die automatische Migration ohne ausdrücklichen Opt-in `FLYWAY_PROD_MIGRATE=true` ausgeschaltet. Eine unbekannte nichtleere Datenbank wird bei einem Migrationsversuch nicht automatisch übernommen.
- Der Supervisor hat `./mvnw test -Dflyway.test.pg-url=jdbc:postgresql://127.0.0.1:53721/flyway_test` gegen eine ausschließlich lokale Wegwerf-PostgreSQL-Instanz wiederholt: **26 Tests, keine Fehler, keine übersprungenen Tests**. Darin sind je vier H2-/PostgreSQL-Migrationstests für Anlage/Wiederholung/Datenerhalt, unbekannte Schemas, ausdrückliche Baseline und Prüfsummenfehler enthalten. Der Port gehört nur zu diesem temporären Testlauf. Der Coder hat zusätzlich einen Quarkus-Starttest mit PostgreSQL und Hibernate-Validierung erfolgreich ausgeführt.
- Nach dem unabhängigen Review wurde die Baseline-Testlücke korrigiert: Hibernate erzeugt den repräsentativen Altbestand direkt aus den bestehenden Entities, ohne vorher Flyway-V1 auszuführen. Der Supervisor hat den vollständigen Lauf am 1. November erneut mit allen 26 Tests erfolgreich wiederholt. Der Backend-Build `./mvnw package -DskipTests` war ebenfalls erfolgreich; dieses Kommando selbst führt keine Tests aus.
- Die sichtbaren Chats „Diplomarbeit · Coder“ und „Diplomarbeit · Reviewer“ haben Umsetzung und Nachprüfung abgeschlossen. Der Reviewer bestätigt die Korrektur ohne Restbefund in diesem Umfang. Der ausschließlich für diese Prüfung angelegte PostgreSQL-Container wurde anschließend beendet und automatisch entfernt; für erneute PostgreSQL-Tests ist eine neue lokale Testinstanz nötig.
- Es bleibt eine Versionswarnung der BOM-Abhängigkeiten: Flyway meldet H2 2.3.230 als neuer als seine getestete H2-Unterstützung. Die genannten Tests bestehen; daraus wird keine generelle Kompatibilitätsgarantie abgeleitet. Abhängigkeiten wurden nicht außerhalb der Quarkus-BOM aktualisiert.
- Start, neue SQL-Migrationen und der sichere spätere Bestandsübergang sind in [docs/flyway.md](docs/flyway.md) beschrieben. Vor einer produktiven Baseline sind ein getestetes Backup und der Abgleich des tatsächlichen PostgreSQL-Schemas nötig. Produktive Daten und Berechtigungen wurden nicht geprüft oder verändert. Ein echter Lehrerlogin, Frontendtests und ein Deployment sind durch diesen Backend-Teilauftrag nicht nachgewiesen.
- Nächster Schritt für das Fachmodell: die noch offenen Aufgaben des DB-Changes in abgegrenzten Schritten umsetzen. Die Sichtbarkeits-/Eigentümerregeln bleiben im separaten offenen Change; ein späterer Rollout muss dessen Migration und Zugriffsschutz berücksichtigen.

## Historischer Einstieg vom 23. September 2026

Das Projekt ist eine KI-gestützte Spieleplattform für Game-based Learning an der HTL Leonding. Davids Schwerpunkt umfasst Backend, Schul-Keycloak-Login, Benutzer- und Rollenverwaltung, PostgreSQL, APIs sowie das Deployment auf LeoCloud. Die Teamkollegen arbeiten vor allem an Spielen und KI-Inhalten.

Der nächste sinnvolle Einstieg ist:

1. Mit dem Supervisor und passenden Spezialisten das [Entscheidungsprotokoll der drei Datenmodell-Fragerunden](docs/datenmodell-entscheidungen.md) gegen den [V1-Entwurf](docs/datenmodell-v1.md) und bestehende OpenSpec-Changes abgleichen. Die dort markierte Frage zum Singleplayer für Lehrkräfte nicht stillschweigend entscheiden. Dies ist zunächst eine Planungs- und Prüfaufgabe, kein Umsetzungsauftrag.
2. Den geplanten OpenSpec-Change [`game-visibility-and-ownership`](openspec/changes/game-visibility-and-ownership/proposal.md) gemeinsam durchsehen. Er regelt private/öffentliche Spiele und Eigentümerrechte, ist aber **noch nicht implementiert**. Erst nach einem neuen Umsetzungsauftrag mit `$openspec-apply-change` beginnen.
3. Vor einer späteren Produktivschaltung die Datenmigration und den Rollback-Schutz aus dem [Design](openspec/changes/game-visibility-and-ownership/design.md) prüfen. Ein alter Backend-Stand würde private Spiele offenlegen.
4. Den echten Lehrerlogin mit einem Lehreraccount end-to-end prüfen. Danach weitere Datenmodellteile wie Kopien, Sessions, Ergebnisse und Fortschritt in getrennten Changes angehen.

## Fortsetzung am 23. September 2026

- Die Rollen- und Autorisierungsänderungen sowie der fachliche [Datenmodell-Entwurf Version 1](docs/datenmodell-v1.md) sind mit `c9f3859` committet. Der Entwurf ist noch nicht als vollständiges Persistenzmodell umgesetzt.
- Die drei ursprünglichen Fragerunden mit Davids Antworten und späteren Korrekturen sind als [Entscheidungsprotokoll zum Datenmodell](docs/datenmodell-entscheidungen.md) festgehalten. Vor einer neuen Modell- oder OpenSpec-Bearbeitung dieses Protokoll mit dem V1-Entwurf abgleichen. Die Frage, ob Lehrkräfte öffentliche Spiele auch alleine spielen dürfen, bleibt wegen zweier Aussagen ausdrücklich offen.
- OpenSpec und die Projekt-Skills wurden mit `17e3d12` eingerichtet. Proposal, Spezifikation, Design und Aufgabenliste des ersten Changes wurden mit `173b655` committet; `openspec validate game-visibility-and-ownership --strict` war erfolgreich. Anwendungscode wurde dafür nicht geändert.
- Fünf Codex-Worktrees wurden mit dem lokalen `main` synchronisiert und waren danach sauber; `openspec doctor` war dort erfolgreich. Die vorherigen, unversionierten OpenSpec-Kopien wurden zur Sicherheit in fünf Git-Stashes abgelegt. Den HEAD der Worktrees bei Fortsetzung erneut prüfen.
- Für Supervisor, Researcher, Coder, Writer und Reviewer wurden zuvor separate Codex-Aufgaben angestoßen, aber am 23. September war in der Aufgabenliste nur der ursprüngliche Projektchat nachweisbar. Die Worktrees allein belegen keine einsatzbereiten Chats. Keine doppelte Anlage ohne Statusklärung.
- Der erste Supervisor-Test zu `game-visibility-and-ownership` nutzte einen internen Unteragenten für den lesenden Codeabgleich, nicht einen bestehenden, separat sichtbaren Researcher-Chat. Der Befund war nachvollziehbar, testete aber nicht den gewünschten Chat-übergreifenden Ablauf. Die Projektregel in `AGENTS.md` verlangt für größere delegierte Arbeiten deshalb ausdrücklich die Beauftragung und Rückmeldung aus der vorhandenen Rollen-Aufgabe. Ob alle Rollen-Aufgaben aktuell erreichbar sind, muss vor dem nächsten Test geprüft werden.
- Die Zusammenarbeit ist nun in `AGENTS.md` als sichtbare Supervisor-zu-Rollen-Chat-Kette mit klarer Datei-Zuständigkeit, Rückmeldung, Integration und unabhängigem Review beschrieben. Der Supervisor trägt außerdem die Verantwortung, OpenSpec-Artefakte und Aufgabenstand passend zu Anforderungen, Code und Tests halten zu lassen. Die Regel ist noch kein Nachweis, dass die vier Spezialisten-Aufgaben tatsächlich erreichbar sind.
- Der lokale Branch `main` stand vor dieser Dokumentationsaktualisierung auf `173b655`, `origin/main` auf `c9f3859` (zwei lokale Commits voraus). Diese Commits wurden nicht gepusht. Der Git-Stand muss beim nächsten Einstieg erneut geprüft werden.
- LeoCloud, Lehrerlogin, Maven-/Angular-Tests und Deployment wurden am 23. September **nicht** erneut geprüft. Frühere Nachweise unten gelten nur für ihr jeweiliges Datum.

## Rückblick: Fortsetzung am 22. September 2026

- Ein echter Login wurde live erneut durchgeführt. Das verwendete Konto wurde von `GET /api/auth/me` korrekt als `STUDENT` erkannt; ein echter Lehreraccount wurde dabei nicht verwendet. Der Nachweis für `role: TEACHER` bleibt daher offen.
- Die Frontend-Routen unterscheiden jetzt zwischen allgemeinen angemeldeten Benutzern und `TEACHER`/`ADMIN`. `Meine Spiele`, `Spiel erstellen` und die Host-Lobby sind für Schüler weder als Aktion sichtbar noch direkt per URL erreichbar.
- Der OIDC-PKCE-Flow bewahrt ein geprüftes internes Rücksprungziel. Externe oder unbekannte Ziele werden auf `/home` zurückgesetzt.
- Inaktive Konten werden bei schreibenden Spieleaktionen und allen Endpunkten der Benutzerverwaltung auch serverseitig mit `403` abgewiesen.
- Die Änderungen waren zu diesem Zeitpunkt lokal implementiert und geprüft, aber noch nicht committet, gepusht oder deployt. Der spätere Commit-Stand steht oben.

## Verifizierter Projektzugang

- Lokaler Pfad: `/Users/davidberghahn/Documents/diplomarbeit-gamebased-learning`
- Repository: `https://github.com/DavidBerghahn/diplomarbeit-gamebased-learning`
- Branch: `main`
- Zuletzt vor dieser Dokumentationsaktualisierung verifiziert: lokal `173b655`, `origin/main` `c9f3859`. Lokale Commits sind nicht automatisch veröffentlicht; der Git-Stand kann sich danach ändern.
- LeoCloud-Namespace: `student-it220269`
- Live-Adresse: `https://it220269.cloud.htl-leonding.ac.at/`
- Container-Image: `ghcr.io/davidberghahn/diplomarbeit-gamebased-learning:latest`

## Am 22. September 2026 verifizierter Live-Zustand

Am 22. September 2026 wurden folgende Punkte read-only geprüft:

- `GET /api/health` antwortet mit `status: UP`.
- Das API-Deployment hat `1/1` verfügbare Replica.
- Der PostgreSQL-Pod ist `1/1 Running`.
- Service und Ingress sind vorhanden; der Ingress zeigt auf `it220269.cloud.htl-leonding.ac.at`.

Das belegt die Erreichbarkeit und den Kubernetes-Zustand nur an diesem Datum. Am 23. September wurde kein neuer Live-Check durchgeführt. Ein vollständiger End-to-End-Login mit einem Lehreraccount bleibt offen.

## Architektur

### Backend

- Java 21 und Quarkus 3.15.3
- REST-Endpunkte mit Quarkus REST/Jackson
- Hibernate ORM mit Panache
- H2 im lokalen Dev-/Testbetrieb
- PostgreSQL im `prod`-Profil auf LeoCloud
- OIDC-/JWT-Prüfung über den Schul-Keycloak
- WebSocket-Endpunkt `/user-socket` für die Spieleintegration

Relevante Bereiche:

- Authentifizierung: [`src/main/java/at/htlleonding/gamebasedlearning/auth`](src/main/java/at/htlleonding/gamebasedlearning/auth)
- Benutzerverwaltung: [`src/main/java/at/htlleonding/gamebasedlearning/users`](src/main/java/at/htlleonding/gamebasedlearning/users)
- Spiele-API: [`src/main/java/at/htlleonding/gamebasedlearning/games`](src/main/java/at/htlleonding/gamebasedlearning/games)
- Konfiguration: [`src/main/resources/application.properties`](src/main/resources/application.properties)

### Frontend

- Angular 22 unter [`Website/Frontend`](Website/Frontend)
- Das Frontend wird im Docker-Build gebaut und anschließend vom Quarkus-Backend als statische Web-App ausgeliefert.
- Enthalten sind Start/Login, Home, Spieleübersicht, eigene Spiele, Spiel erstellen, Lobby und ein Quizbattle-Entwurf.
- `AuthService` führt den OIDC Authorization Code Flow mit PKCE aus und speichert die Tokens nur im Browser-`sessionStorage`.
- Auf `/home` können über `Login-Details` das Backendprofil und die dekodierten Claims angezeigt werden. Der rohe Token wird nicht angezeigt.

Relevante Dateien:

- [`Website/Frontend/src/app/auth.service.ts`](Website/Frontend/src/app/auth.service.ts)
- [`Website/Frontend/src/app/app.routes.ts`](Website/Frontend/src/app/app.routes.ts)
- [`Website/Frontend/src/app/home`](Website/Frontend/src/app/home)
- [`Website/Frontend/src/app/game-websocket.service.ts`](Website/Frontend/src/app/game-websocket.service.ts)

### Login und Rollen

Die Anwendung speichert keine Schulpasswörter. Keycloak authentifiziert den Benutzer; das Backend validiert den Bearer-Token und legt anhand der Keycloak-Subject-ID einen eigenen App-User in PostgreSQL an oder aktualisiert ihn.

Bestätigte Rollenlogik:

- Schüler-Token enthalten im `distinguishedName` einen LDAP-Pfad mit `OU=Students` und üblicherweise der Klasse.
- Ein realer Lehrer-Token enthielt `OU=Teachers,OU=HTL,...`.
- Seit Commit `e37c583` wertet `KeycloakAuthProvider` den LDAP-DN strukturiert aus und ordnet `OU=Teachers` der Rolle `TEACHER` zu.
- Ein bestehender App-User wird bei einem erneuten Aufruf von `/api/auth/me` aus der aktuellen Identität aktualisiert.
- Zusätzlich werden Rollen aus `custom_roles`, `groups`, `realm_access.roles` und clientbezogenen Resource-Rollen berücksichtigt.
- Intern gesetzte Rollen `TEACHER` und `ADMIN` werden durch einen späteren Standard-Studentenclaim nicht ungewollt herabgestuft.

Es wurden keine Token, Passwörter oder personenbezogenen Lehrerdaten in diese Übergabe übernommen.

## Lokaler Start

Backend:

```bash
cd /Users/davidberghahn/Documents/diplomarbeit-gamebased-learning
./mvnw quarkus:dev
```

Frontend in einem zweiten Terminal:

```bash
cd /Users/davidberghahn/Documents/diplomarbeit-gamebased-learning/Website/Frontend
npm start
```

Die gemeinsame lokale Oberfläche unter `http://localhost:4200` verwenden. `localhost:8080` ist das Backend und kann weiterhin eine separate statische Quarkus-Seite ausliefern.

Prüfungen:

```bash
./mvnw test
cd Website/Frontend
npm run build
```

Historisch nachgewiesen am 22. September 2026; nach den späteren Commits hier nicht erneut ausgeführt:

- Maven: 9 Tests, 0 Fehler
- Angular: 29 Tests, 0 Fehler
- Angular-Produktionsbuild erfolgreich

## Deployment

- [`Dockerfile`](Dockerfile) baut zuerst Angular, kopiert das Ergebnis nach `META-INF/resources` und baut anschließend die Quarkus-Anwendung.
- [`.github/workflows/ci.yaml`](.github/workflows/ci.yaml) führt die Maven-Tests aus und veröffentlicht bei Änderungen auf `main` das Image in GHCR.
- [`k8s/backend.yaml`](k8s/backend.yaml) startet das API-Image und enthält wegen der internen Namensauflösung einen `hostAliases`-Eintrag für `auth.htl-leonding.ac.at` auf `10.191.112.13`.
- [`k8s/postgres.yaml`](k8s/postgres.yaml) startet PostgreSQL mit persistentem Volume.
- [`k8s/backend-ingress.yaml`](k8s/backend-ingress.yaml) veröffentlicht die Anwendung über die LeoCloud-URL.

Nach einem erfolgreichen GitHub-Actions-Imagebuild:

```bash
kubectl rollout restart deployment/gamebased-learning-api -n student-it220269
kubectl rollout status deployment/gamebased-learning-api -n student-it220269
curl https://it220269.cloud.htl-leonding.ac.at/api/health
```

Ein `git push` allein aktualisiert das Image in GHCR, startet aber das bestehende Kubernetes-Deployment nicht automatisch neu.

## Bekannte offene Punkte und Altlasten

1. Der Lehrer-Login muss mit dem aktuellen Deployment einmal end-to-end bestätigt werden. Die Backendlogik und Unit-Tests sind vorhanden, der reale Nachweis nach der Änderung fehlt noch.
2. Das Frontend besitzt bereits erste Route-Guards, weicht aber noch vom Fachentwurf ab: Schüler dürfen laut Entwurf öffentliche Spiele hosten; die derzeitige Lobby ist auf `TEACHER`/`ADMIN` beschränkt.
3. Spielsichtbarkeit und Erstellerrechte sind fachlich modelliert und als OpenSpec-Change geplant, aber noch nicht im Code umgesetzt. Kopien, Versionen, Sessions, Ergebnisse und Fortschritt folgen später.
4. Achievements und KI-Daten sind fachlich vorgesehen, aber noch nicht als vollständige persistente Domänenmodelle umgesetzt.
5. Der frühere Ordner `Website/Backend` wurde von Team-Commits wieder eingefügt und enthält unter anderem generierte Angular-Cache- und lokale Datenbankdateien. Er gehört nicht zur aktuellen Hauptarchitektur und sollte nach Abstimmung bereinigt sowie über `.gitignore` ausgeschlossen werden.
6. Das README verweist auf `docs/auth-architecture.md` und `docs/projektstand-einfach-erklärt.md`; diese Pfade existieren im aktuellen Stand nicht. Die vorhandene Erklärung heißt [`docs/leocloud-keycloak-backend-erklärt.md`](docs/leocloud-keycloak-backend-erklärt.md) und enthält am Ende noch eine veraltete Aussage, dass die LeoCloud-Keycloak-Verbindung offen sei. Diese Dokumentation muss aktualisiert werden.
7. Das PostgreSQL-Manifest enthält derzeit einfache, im Repository definierte Zugangswerte. Vor einer echten produktiven Nutzung mit sensiblen Daten sollte das Secret außerhalb des Manifests verwaltet und rotiert werden.
8. Das Frontend hatte zuletzt eine nicht-blockierende Angular-Budgetwarnung für `quizbattle.css`.

## Zusammenarbeit und Grenzen

- Vor Änderungen zuerst den aktuellen Git-Status, neue Team-Commits und die betroffenen Dateien prüfen.
- Änderungen der Teamkollegen nicht überschreiben; mit vorhandenen Änderungen arbeiten.
- Umlaute in deutschen Texten als `ä`, `ö`, `ü` schreiben, nicht als `ae`, `oe`, `ue`.
- David möchte Aufgaben in einem Chat stellen; bei größeren, sinnvoll teilbaren Aufgaben geeignete Spezialisten koordinieren.
- Veröffentlichungen nur als erfolgreich bezeichnen, wenn Build, Image und Live-Rollout jeweils tatsächlich geprüft wurden.
- Keine vollständigen Tokens, Zugangsdaten oder personenbezogenen User-Claims in Git oder Dokumentation speichern.
