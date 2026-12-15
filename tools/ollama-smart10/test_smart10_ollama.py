"""Contract/negative tests use a labelled HTTP stub, never a fake measured model run."""
import argparse
from contextlib import contextmanager, redirect_stderr, redirect_stdout
from copy import deepcopy
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import io
import json
from pathlib import Path
import tempfile
from threading import Thread
import unittest
from unittest.mock import patch

from pypdf import PdfWriter
from make_sample_pdf import create_pdf
from smart10_ollama import (DEFAULT_MODEL, DemoError, OllamaClient, extract_pdf,
                            generate, main, make_request, normalize, parse_pages, validate_proposal)


def fixture_proposal(pages):
    # These are deliberately labelled fixtures, not a purported Ollama result.
    return {"title": "HTTP-Testvorschlag", "question": "Welche Aussagen sind richtig?", "cards": [
        {"position": i + 1, "statement": f"Testaussage mit Nummer {i+1}.", "answer": i < 6,
         "explanation": "Begründung nur für den Vertrags-Test.",
         "source": {"page": pages[i % len(pages)]["page"], "quote": pages[i % len(pages)]["text"][:100]}}
        for i in range(12)]}


@contextmanager
def ollama_stub(proposal, *, response_override=None, redirect=False, status=200):
    requests = []

    class Handler(BaseHTTPRequestHandler):
        def log_message(self, *args):
            pass

        def do_GET(self):
            if redirect:
                self.send_response(302)
                self.send_header("Location", "https://example.com/should-never-be-contacted")
                self.end_headers()
                return
            responses = {
                "/api/version": {"version": "TEST-STUB-NOT-OLLAMA"},
                "/api/tags": {"models": [{"name": DEFAULT_MODEL, "digest": "sha256:test-stub", "size": 123}]},
                "/api/ps": {"models": []},
            }
            self.reply(responses[self.path])

        def do_POST(self):
            payload = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
            requests.append((self.path, payload))
            if self.path == "/api/show":
                self.reply({"details": {"family": "test-stub"}})
            elif status != 200:
                self.reply({"error": "Schema wird nicht unterstützt"}, status=status)
            else:
                self.reply(response_override if response_override is not None else {
                    "done": True, "done_reason": "stop", "message": {"content": json.dumps(proposal)},
                    "total_duration": 1234, "eval_count": 100,
                })

        def reply(self, body, status=200):
            data = json.dumps(body).encode()
            self.send_response(status)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

    server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
    thread = Thread(target=server.serve_forever, daemon=True)
    thread.start()
    try:
        yield f"http://127.0.0.1:{server.server_port}", requests
    finally:
        server.shutdown()
        server.server_close()
        thread.join()


class Smart10Tests(unittest.TestCase):
    def setUp(self):
        self.temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self.temporary.cleanup)
        self.root = Path(self.temporary.name)
        self.pdf = self.root / "test.pdf"
        create_pdf(self.pdf)
        self.source = extract_pdf(self.pdf, "1-2")

    def args(self, base_url):
        return argparse.Namespace(pdf=self.pdf, pages="2", model=DEFAULT_MODEL, base_url=base_url,
            output=self.root / "runs", num_ctx=16384, num_predict=4096, temperature=0.7, seed=42, timeout=2)

    def test_page_selection_and_normalization(self):
        self.assertEqual([1, 2, 4], parse_pages("1-2,4,2", 4))
        for invalid in ("", "0", "3-1", "1-9", "2.5", "1,,2", "1-999999999"):
            with self.subTest(invalid=invalid), self.assertRaises(DemoError):
                parse_pages(invalid, 4)
        selected = extract_pdf(self.pdf, "2")
        self.assertEqual([2], [p["page"] for p in selected["pages"]])
        self.assertNotIn("x = 5", selected["pages"][0]["text"])
        self.assertEqual("Zeichenkette", normalize("Zeichen-\nkette"))

    def test_blank_encrypted_and_corrupt_pdfs_are_rejected(self):
        blank = self.root / "blank.pdf"
        writer = PdfWriter()
        writer.add_blank_page(width=100, height=100)
        writer.write(blank)
        with self.assertRaisesRegex(DemoError, "OCR"):
            extract_pdf(blank, "1")
        writer.encrypt("secret")
        encrypted = self.root / "encrypted.pdf"
        writer.write(encrypted)
        with self.assertRaisesRegex(DemoError, "Verschlüsselte"):
            extract_pdf(encrypted, "1")
        broken = self.root / "broken.pdf"
        broken.write_bytes(b"not a PDF")
        with self.assertRaises(DemoError):
            extract_pdf(broken, "1")

    def test_valid_fixture_matches_quotes_but_requires_human_review(self):
        report = validate_proposal(fixture_proposal(self.source["pages"]), self.source["pages"])
        self.assertEqual(12, report["source_quotes_matched"])
        self.assertTrue(report["review_required"])
        self.assertFalse(report["truth_values_reviewed"])

    def test_bad_card_count_missing_fields_types_and_duplicates_are_rejected(self):
        valid = fixture_proposal(self.source["pages"])
        mutations = [
            lambda x: x["cards"].pop(),
            lambda x: x.pop("question"),
            lambda x: x["cards"][0].update(answer="true"),
            lambda x: x["cards"][0].update(position=True),
            lambda x: x["cards"][0].update(position=2),
            lambda x: x["cards"][0].update(statement=x["cards"][1]["statement"].upper()),
            lambda x: x["cards"][0].update(answer=False),
            lambda x: x.update(unexpected="field"),
        ]
        for mutate in mutations:
            candidate = deepcopy(valid)
            mutate(candidate)
            with self.subTest(candidate=candidate), self.assertRaises(DemoError):
                validate_proposal(candidate, self.source["pages"])

    def test_wrong_pages_and_invented_quotes_are_rejected(self):
        for source in ({"page": 3, "quote": "Nicht ausgewählte Seite."},
                       {"page": 1, "quote": "Dieses Zitat ist vollständig erfunden."}):
            proposal = fixture_proposal(self.source["pages"])
            proposal["cards"][0]["source"] = source
            with self.assertRaises(DemoError):
                validate_proposal(proposal, self.source["pages"])

    def test_false_claim_copied_from_source_produces_a_review_warning(self):
        proposal = fixture_proposal(self.source["pages"])
        proposal["cards"][6]["statement"] = proposal["cards"][6]["source"]["quote"]
        report = validate_proposal(proposal, self.source["pages"])
        self.assertEqual([7], [warning["position"] for warning in report["warnings"]])
        self.assertTrue(report["review_required"])
        self.assertFalse(report["truth_values_reviewed"])

    def test_programming_punctuation_is_not_removed_from_claim_checks(self):
        pages = [{"page": 1, "text": "Ein Kommentar beginnt mit dem Zeichen #."}]
        proposal = fixture_proposal(pages)
        proposal["cards"][6]["statement"] = "Ein Kommentar beginnt mit dem Zeichen ;."
        proposal["cards"][7]["statement"] = "Ein Kommentar beginnt mit dem Zeichen #."
        report = validate_proposal(proposal, pages)
        self.assertEqual([8], [warning["position"] for warning in report["warnings"]])

    def test_external_hosts_and_redirect_targets_are_not_allowed(self):
        for url in ("https://example.com", "http://192.168.1.1:11434", "http://localhost:bad",
                    "http://user:password@localhost:11434", "http://localhost:11434/proxy"):
            with self.subTest(url=url), self.assertRaises(DemoError):
                OllamaClient(url)

    def test_oversized_context_is_rejected_without_truncating(self):
        for text in ("A" * 100000, "界" * 5000):
            large = {"pages": [{"page": 1, "text": text}]}
            with self.assertRaisesRegex(DemoError, "nichts abgeschnitten"):
                make_request(large, DEFAULT_MODEL, {"num_predict": 4096, "num_ctx": 16384})

    def test_local_service_redirect_does_not_send_pdf_to_another_host(self):
        with ollama_stub(None, redirect=True) as (url, _):
            with self.assertRaisesRegex(DemoError, "Weiterleitungen"):
                OllamaClient(url).call("/api/version")

    def test_validate_rejects_non_object_and_wrong_pdf_hash(self):
        result = self.root / "invalid-result.json"
        for value in ([], {"input": None}, {"input": {"sha256": "wrong"}}):
            result.write_text(json.dumps(value), encoding="utf-8")
            with redirect_stdout(io.StringIO()), redirect_stderr(io.StringIO()):
                self.assertEqual(2, main(["validate", "--pdf", str(self.pdf), "--pages", "1-2", "--result", str(result)]))

    def test_http_contract_saves_result_measurements_and_only_selected_page(self):
        selected = extract_pdf(self.pdf, "2")
        with ollama_stub(fixture_proposal(selected["pages"])) as (url, requests), redirect_stdout(io.StringIO()):
            directory = generate(self.args(url))
        request = next(body for endpoint, body in requests if endpoint == "/api/chat")
        self.assertFalse(request["stream"])
        self.assertFalse(request["think"])
        self.assertEqual(12, request["format"]["properties"]["cards"]["minItems"])
        tuple_items = request["format"]["properties"]["cards"]["items"]
        self.assertEqual(list(range(1, 13)), [item["properties"]["position"]["const"] for item in tuple_items])
        self.assertEqual([True, False] * 6, [item["properties"]["answer"]["const"] for item in tuple_items])
        self.assertIn("PDF-SEITE 2", request["messages"][1]["content"])
        self.assertNotIn("PDF-SEITE 1", request["messages"][1]["content"])
        self.assertNotIn("x = 5", request["messages"][1]["content"])
        metrics = json.loads((directory / "metrics.json").read_text())
        self.assertEqual("validated_review_required", metrics["status"])
        self.assertEqual("sha256:test-stub", metrics["model_digest"])
        self.assertEqual(42, metrics["options"]["seed"])
        self.assertGreater(metrics["wall_seconds"], 0)
        self.assertEqual(12, (directory / "review.md").read_text(encoding="utf-8").count("Manuelles Urteil"))
        self.assertTrue((directory / "result.json").is_file())
        with redirect_stdout(io.StringIO()):
            self.assertEqual(0, main(["validate", "--pdf", str(self.pdf), "--pages", "2", "--result", str(directory / "result.json")]))

    def test_bad_response_preserves_diagnostics_without_publishing_a_result(self):
        for response in ({"done": True, "done_reason": "length", "message": {"content": "{}"}},
                         {"done": True, "message": {"content": "not JSON"}},
                         {"done": True, "message": None},
                         {"done": True, "message": {"content": "{\"cards\":[]}"}}):
            with ollama_stub(None, response_override=response) as (url, _), redirect_stdout(io.StringIO()):
                with self.assertRaises(DemoError):
                    generate(self.args(url))
        for directory in (self.root / "runs").iterdir():
            self.assertTrue((directory / "error.json").exists())
            self.assertTrue((directory / "raw-response.json").exists())
            self.assertFalse((directory / "result.json").exists())
            self.assertEqual("failed", json.loads((directory / "metrics.json").read_text())["status"])

    def test_connection_failure_is_recorded(self):
        with patch.object(OllamaClient, "call", side_effect=DemoError("Dienst läuft nicht")):
            with self.assertRaises(DemoError):
                generate(self.args("http://127.0.0.1:11434"))
        directory = next((self.root / "runs").iterdir())
        self.assertIn("Dienst läuft nicht", (directory / "error.json").read_text(encoding="utf-8"))
        self.assertEqual("failed", json.loads((directory / "metrics.json").read_text())["status"])

    def test_ollama_schema_error_is_preserved_in_diagnostics(self):
        with ollama_stub(None, status=400) as (url, _), redirect_stdout(io.StringIO()):
            with self.assertRaisesRegex(DemoError, "Schema wird nicht unterstützt"):
                generate(self.args(url))
        directory = next((self.root / "runs").iterdir())
        self.assertIn("HTTP 400", (directory / "error.json").read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main()
