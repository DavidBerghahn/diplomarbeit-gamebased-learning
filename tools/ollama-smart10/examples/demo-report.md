# Demo-Auswertung für David

Stand: 15. Dezember 2026. Eigenständiger lokaler Prototyp, noch keine Editor-/Backend-Anbindung.

## Reproduzieren

Im Repository `tools/ollama-smart10/run-demo.ps1` ausführen. Die lokale Laufzeit
und das Modell müssen laufen bzw. bereits geladen sein; die vollständigen Schritte
stehen in `../README.md`. Eingabe ist das eigene, zweitseitige Unterrichts-PDF
`output/pdf/smart10-unterrichtsbeispiel.pdf`, physische Seiten **1-2**.
PDF-SHA-256: `424c194c22e14962af232ac3fd84f2e7a7cdd2c245e675a57c35afccf44ca52f`.
Es handelt sich um einen eigenen synthetischen Beispieltext, keine fremde Lehrerunterlage.

## Modell, Einstellungen und Hardware

- Modell: **qwen3.5:4b-q4_K_M**, rund 3,3 GB Modelldateien.
- Digest: `d8b0f5e9760cd1682034f292d7ef72ec46f432149be0df7574bf2d6e92e38c04`.
- Ollama: **0.40.22**, Python **3.12.16**.
- Temperature 0,7; top_p 0,8; top_k 20; Seed 42; num_ctx 16384; num_predict 4096;
  Thinking und Streaming ausgeschaltet. Modellvoreinstellungen zusätzlich in model.json.
- Intel Core Ultra 7 258V, rund 32 GB RAM. **CPU-Ausführung**, keine GPU-Beschleunigung
  im gemessenen Lauf (`size_vram=0`). Intel Arc 140V wird standardmäßig nicht verwendet.
- Ollama meldete 3.661.616.904 Bytes belegten Modellspeicher. Ein beobachteter
  Prozess-Peak des Modellrunners lag bei 4516 MiB, zuzüglich des Ollama-Servers.
  Das ist eine lokale Prozessmessung, keine garantierte Container-Dimensionierung.

## Gemessene Versuche

| Versuch | Modellanfrage | Ergebnis |
| --- | --- | --- |
| Erste freie Struktur | 121,856 s | 12 Quellenzitate, aber 11 Wahr/1 Falsch; wegen Verteilung abgewiesen. Die eine Falsch-Markierung war fachlich falsch. |
| Schema mit prefixItems | Kein gültiger Modelllauf | Vom Ollama-Schema-Konverter mit HTTP 400 abgewiesen; auf unterstützte Draft-7-Tupel umgestellt. |
| Feste Verteilung, alte Feldreihenfolge | 158,444 s | Strukturell 6/6 und zwölf Zitate, aber sechs korrekte Quellenaussagen fälschlich als falsch markiert. Nicht als fertiges Spiel geeignet. |
| Few-Shot und Evidenz vor Aussage | **152,641 s** | 12 unterschiedliche Aussagen, zwölf passende Zitate, alle zwölf Wahr/Falsch-Lösungen korrekt; zwei Begründungen präzisiert. |
| Wiederholung nach Dienstneustart, identische Eingaben/Optionen | **171,353 s** | Erneut zwölf Karten und zwölf passende Quellenzitate; andere Formulierungen trotz identischem Seed. Redaktionelle Prüfung weiter erforderlich. |

Der letzte dokumentierte Lauf umfasst 1343 Eingabe- und 1333 Ausgabetokens.
Modell-Ladezeit laut Ollama 0,015 s, Generierungszeit 130,911 s; der vollständige
Ablauf inklusive Extraktion, Metadaten und Prüfung dauerte **152,916 s**.
Die Dateien metrics.json und request.json enthalten die ungerundeten Messwerte
beziehungsweise den vollständigen tatsächlich verwendeten Auftrag.

Die Wiederholung nach Dienstneustart ist separat in `repeat-output.json` und
`repeat-metrics.json` dokumentiert. Gesamtablauf 171,577 s, Modell-Ladezeit 4,335 s.
Die unklare Formulierung „innerhalb einer Variable“ in Karte 8 sollte anhand der
Quelle neu formuliert werden; der Beleg spricht von Kommentaren außerhalb von
Zeichenketten. Karte 10 verwendet das unscharfe „unklar“ statt einer präzisen
Wahr/Falsch-Bedingung. Diese Wiederholung ist deshalb kein zusätzlich fachlich
freigegebenes Spiel. Keine Rohantwort wurde dafür nachträglich umgeschrieben.

## Ergebnisprüfung

**12/12 Quellenzitate** automatisch auf der richtigen ausgewählten Seite gefunden.
**12/12 Wahr/Falsch-Lösungen** beim assistierten Abgleich durch Codex korrekt.
**0 Lösungskorrekturen**, aber **2 Begründungen** präzisiert:

- Karte 2: True und False beginnen jeweils mit einem Großbuchstaben; der
  ursprüngliche Zusatz „kleines t und F“ war falsch.
- Karte 4: Ganze Zahlen sind auch reelle Zahlen. Statt „keine reelle Zahl“ muss
  die Erklärung auf die nicht ganzzahligen Beispiele 3.14 und -5.5 eingehen.

Original: `model-output.json`. Separat überarbeitete Fassung mit dokumentierten
Vorher-/Nachher-Werten: `reviewed-proposal.json`. Einzelprüfung: `review.md`.
Die generierten `review_required`-Kennzeichnungen bleiben erhalten; eine
Lehrkraftfreigabe oder allgemeine Qualitätsgarantie wird nicht behauptet.

## Bedeutung für die weitere Anbindung

Eine erfolgreiche JSON-/Zitatprüfung beweist keine richtige Lösung. Die Versuche
zeigen ausdrücklich, dass ein strukturierter Vorschlag weiterhin fachlich geprüft
werden muss. Ein einzelnes einfaches Beispiel-PDF ist kein repräsentativer Test
für sämtliche Fächer oder Lehrerunterlagen. Laufzeiten hängen von Hardware,
Seitenauszug, Kontext und Modell ab; der Seed garantiert keine identischen Ausgaben.

Späterer Adapter: zentrale Frage → Frage vom Typ TRUE_FALSE; Kartenposition,
Aussage und Boolean-Lösung → Smart10-Karten. Quellen und Prüfstatus müssen im
Editor zusätzlich erhalten bleiben. Dieser Prototyp sendet keinen Schreibaufruf
an die Spiele-API und legt keine Spiel-/Frageversion in der Datenbank an.

Es wurden keine Cloud-Änderungen ausgeführt. Der Nutzer hat anschließend den
Abgleich mit GitHub sowie Commit und Push des Prototyps ausdrücklich beauftragt.
15 automatisierte Python-Tests bestehen; sie verwenden ausdrücklich gekennzeichnete
HTTP-Testantworten, nicht die hier dokumentierten echten Laufzeitmessungen.
