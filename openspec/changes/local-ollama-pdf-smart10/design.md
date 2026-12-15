# Design

## Context

Ausgangspunkt ist main `08469b9`, sauber. Die Übergabe vom 15. Dezember weist Fabian Modellwahl und lokalen PDF-Test und David die spätere Backend-/Editor-Anbindung zu. Keine vorhandene Ollama-Anbindung. Der Rechner besitzt rund 32 GB RAM und eine Intel Arc 140V; GPU-Beschleunigung und Laufzeit sind erst zu messen. Python-PDF-Bibliotheken stehen in der lokalen Codex-Laufzeit bereit; Windows hat noch keinen allgemeinen Python-Interpreter im PATH.

## Goals / Non-Goals

**Goals:** Eigenständige lokale Demo mit echten Modellaufrufen und prüfbaren Artefakten; Start ohne Administrator und ohne Änderungen an der Anwendung.

**Non-Goals:** Weboberfläche, Backend-Endpunkt, Fortschrittsanzeige, Feedback, Badges, OCR, Cloud-Ollama, DB-Schreibzugriff, Commit/Push und Rollout.

## Decisions

- Ein kleines Python-CLI nutzt pypdf und die native Ollama-HTTP-API. Keine Java-Abhängigkeit, kein Ollama-SDK. Die begrenzte fachliche Struktur wird zusätzlich zum Ollama-JSON-Schema direkt lokal geprüft; dafür ist keine weitere Validierungsbibliothek nötig.
- Die Windows-Startanleitung unterstützt normales Ollama und eine lokal entpackte offizielle Standalone-Version unter `.local-data/`. Bindung nur an Loopback, Modelle und Laufartefakte ebenfalls ignoriert. Keine dauerhafte Windows-Automation.
- Standardmodell ist der konkrete Tag `qwen3.5:4b-q4_K_M`. Explizite Optionen und der tatsächliche Digest werden gespeichert. Kleine Seitenauszüge mit begrenztem Kontext vermeiden unkontrolliertes Abschneiden; zu große Auszüge werden abgewiesen.
- Die effektive Anfrage nutzt Draft-7-Tupel für zwölf feste Positionen mit abwechselnden Boolean-Zielwerten. Few-Shot-Anweisung und Feldreihenfolge Lösung → Quelle → Aussage reduzieren das beobachtete bloße Falsch-Markieren wahrer Quellensätze. `prefixItems` wird vom verwendeten Schema-Konverter nicht unterstützt. Auch mit unterstütztem Schema bleibt die fachliche Prüfung erforderlich; die unveränderte Originalantwort und zwei Begründungspräzisierungen werden getrennt dokumentiert.
- Quellenzitate werden nach Unicode- und Leerraumnormalisierung mit der angegebenen Seite abgeglichen. Der PDF-Inhalt ist untrusted Eingabematerial; der Systemauftrag verlangt allein Fakten daraus und ignoriert darin enthaltene Handlungsanweisungen. Eine menschliche Prüfung beurteilt insbesondere Falschaussage, Korrektur und korrekte Begründung.
- Das eigene Beispiel ist als synthetisches Unterrichtsblatt markiert und enthält klare Grundlagen der Programmierung. Es wird mit reportlab erzeugt und visuell geprüft. Fremde Lehrerunterlagen werden nicht vorausgesetzt.
- Jeder Lauf erhält ein eigenes Verzeichnis mit PDF-Hash, ausgewählten Texten, Anfrage, Rohantwort, gültigem Vorschlag oder Fehlerdiagnose und Messdaten. Ein erfolgreicher Vorschlag bleibt `review_required`, bis er fachlich geprüft wurde. Die JSON-Datei ist noch kein abgespeichertes Spiel und wird nicht automatisch in das Backend importiert.

## Risks / Trade-offs

- [Korrekt zitierte, aber fachlich falsche Lösung] → separate manuelle Einzelprüfung, kein künstlicher Erfolgszähler.
- [Modell verwechselt Zitat/Seite oder wiederholt Aussagen] → harter lokaler Fehler, Diagnose erhalten; kein stilles Reparieren oder Hinzuerfinden von Karten.
- [PDF hat zu wenig Fakten oder ist ein Scan] → verständlicher Fehler beziehungsweise ungültiger Vorschlag; kein erfundener Inhalt.
- [CPU-Ausführung ist langsam] → reale Zeit dokumentieren, begrenzter Auszug; keine garantierte Laufzeit behaupten.
- [Verschiedene Hardware trotz gleichem Seed] → Reproduzierbarkeit von Eingabe/Parametern, keine Garantie identischer Tokenfolgen.
