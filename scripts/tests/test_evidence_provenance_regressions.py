"""#64 / F79-4 and F79-5: transport and historical identity regressions."""
import copy
from contextlib import redirect_stderr, redirect_stdout
from contextlib import ExitStack
import http.server
import io
import json
import os
from pathlib import Path
import tempfile
import threading
import unittest
from unittest import mock
import urllib.request

import test_report_integration_evidence as fixtures

reporter = fixtures.reporter


class ProvenanceRegressions(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.base = Path(self.temp.name) / 'inputs'
        self.base.mkdir()
        self.f = fixtures.Fixture(self.base)
        self.entry = self.f.manifest['evidence'][0]

    def remote_fetch(self, path, binary):
        return fixtures.ReporterTests.remote_fetch(self, path, binary)

    def set_decoration(self, prs):
        item = self.f.manifest['attempts'][0]
        run = reporter.json_data(reporter.checked_file(self.base, item['run']))
        run['pull_requests'] = prs
        item['run'] = self.f.json_file('changed-run.json', run)

    def test_offline_advanced_head_and_base_decoration(self):
        self.set_decoration([{'number': 1, 'head': {'sha': 'e' * 40}, 'base': {'sha': 'f' * 40}}])
        self.assertEqual(self.f.row()['status'], 'PASS')

    def test_offline_empty_pr_after_merge(self):
        self.set_decoration([])
        self.assertEqual(self.f.row()['status'], 'PASS')
        self.assertIn('PR decoration may change or be absent', ' '.join(self.f.report()['limitations']))

    def test_online_decoration_drift_and_absence(self):
        for prs in ([], [{'number': 1, 'head': {'sha': 'e' * 40}, 'base': {'sha': 'f' * 40}}]):
            with self.subTest(prs=prs):
                def fetch(path, binary):
                    data = copy.deepcopy(self.remote_fetch(path, binary))
                    if path.startswith('/actions/runs/') and '/jobs?' not in path:
                        data['pull_requests'] = prs
                    return data
                self.assertIn('GitHub API verified', reporter.verify_github(self.f.manifest, self.base, fetch))

    def test_online_empty_local_with_nonempty_remote(self):
        original = copy.deepcopy(self.remote_fetch('/actions/runs/100/attempts/1', False))
        self.set_decoration([])
        def fetch(path, binary):
            return original if path.endswith('/attempts/1') else self.remote_fetch(path, binary)
        self.assertIn('GitHub API verified', reporter.verify_github(self.f.manifest, self.base, fetch))

    def test_wrong_ambiguous_or_malformed_pr_decoration_rejected(self):
        for prs in ([{'number': 2}], [{'number': 1}, {'number': 2}], None, {}, [None], [{'number': True}]):
            with self.subTest(prs=prs):
                self.set_decoration(prs)
                with self.assertRaises((ValueError, TypeError)):
                    self.f.report()

    def test_remote_wrong_pr_number_still_rejected(self):
        def fetch(path, binary):
            data = copy.deepcopy(self.remote_fetch(path, binary))
            if path.endswith('/attempts/1'):
                data['pull_requests'] = [{'number': 2}]
            return data
        with self.assertRaises(ValueError):
            reporter.verify_github(self.f.manifest, self.base, fetch)

    def test_empty_decoration_cannot_hide_wrong_execution_identity(self):
        self.set_decoration([])
        item = self.f.manifest['attempts'][0]
        original = reporter.json_data(reporter.checked_file(self.base, item['run']))
        for key, value in (('head_sha', fixtures.BASE), ('id', 101), ('run_attempt', 2),
                           ('event', 'push'), ('repository', {'full_name': 'other/repo'})):
            with self.subTest(key=key):
                run = dict(original, **{key: value})
                item['run'] = self.f.json_file('wrong-run.json', run)
                with self.assertRaises(ValueError):
                    self.f.report()

    def test_empty_decoration_cannot_hide_wrong_checkout_pr(self):
        self.set_decoration([])
        self.entry['checkout_log'] = self.f.file('wrong-pr.log', self.f.checkout_log().replace(b'/1/merge', b'/2/merge'))
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_empty_decoration_cannot_hide_forged_merge_parents(self):
        self.set_decoration([])
        raw = fixtures.COMMIT.replace(fixtures.BASE.encode(), ('e' * 40).encode())
        self.f.manifest['merge_commit'] = self.f.file('forged.commit', raw)
        with self.assertRaises(ValueError):
            self.f.report()

    def run_http_stub(self, *, status=200, chain=False, token=True, oversized=False, loop=False):
        """Real urlopen/opener, TCP servers and 302s; only URL routing is test-local."""
        seen = []
        outer = self
        class Handler(http.server.BaseHTTPRequestHandler):
            def log_message(self, *args):
                pass

            def do_GET(self):
                seen.append((self.server.server_port, self.path, self.headers.get('Authorization')))
                if self.path.endswith('/logs'):
                    self.send_response(302)
                    self.send_header('Location', target + ('/loop' if loop else '/hop' if chain else '/payload'))
                    self.end_headers()
                    return
                if self.path == '/hop':
                    self.send_response(302)
                    self.send_header('Location', origin + '/payload')
                    self.end_headers()
                    return
                if self.path == '/loop':
                    self.send_response(302)
                    self.send_header('Location', target + '/loop')
                    self.end_headers()
                    return
                if self.path == '/payload':
                    raw = b'x' * 1025 if oversized else outer.f.checkout_log()
                    self.send_response(status)
                else:
                    raw = json.dumps(outer.remote_fetch(self.path.removeprefix('/repos/example/sis'), False)).encode()
                    self.send_response(200)
                self.end_headers()
                self.wfile.write(raw)
        with ExitStack() as stack:
            servers = [http.server.ThreadingHTTPServer(('127.0.0.1', 0), Handler) for _ in range(2)]
            for server in servers:
                thread = threading.Thread(target=server.serve_forever, kwargs={'poll_interval': 0.01}, daemon=True)
                thread.start()
                stack.callback(server.server_close)
                stack.callback(server.shutdown)
            origin, target = [f'http://127.0.0.1:{server.server_port}' for server in servers]
            request = urllib.request.Request
            def local_request(url, *args, **kwargs):
                return request(url.replace('https://api.github.com', origin), *args, **kwargs)
            # Production has no loopback/HTTP option. Patch the narrow validator only
            # in this fixture; retain real redirect handling and both TCP requests.
            stack.enter_context(mock.patch.object(reporter, 'trusted_github_url',
                side_effect=lambda url: url.startswith(('https://api.github.com/', origin + '/', target + '/')), create=True))
            stack.enter_context(mock.patch.object(urllib.request, 'Request', side_effect=local_request))
            stack.enter_context(mock.patch.dict(os.environ, {'GITHUB_TOKEN': 'dummy-redirect-secret'} if token else {}, clear=True))
            if oversized:
                # Metadata fits; payload exceeds the same real read bound.
                stack.enter_context(mock.patch.object(reporter, 'MAX_BYTES', 1024))
            try:
                result = reporter.verify_github(self.f.manifest, self.base)
                error = None
            except Exception as failure:
                result, error = None, failure
                if isinstance(failure, reporter.urllib.error.HTTPError):
                    failure.close()
            return result, error, seen

    def test_real_http_cross_origin_redirect_never_receives_token(self):
        result, error, seen = self.run_http_stub()
        self.assertIsNone(error)
        self.assertIn('GitHub API verified', result)
        self.assertTrue(any(auth == 'Bearer dummy-redirect-secret' for _, url, auth in seen if url.endswith('/logs')))
        self.assertTrue(any(url == '/payload' for _, url, _ in seen))
        self.assertTrue(all(auth is None for _, url, auth in seen if url == '/payload'))
        self.assertNotIn('dummy-redirect-secret', result)

    def test_redirect_chain_back_to_api_does_not_restore_token(self):
        result, error, seen = self.run_http_stub(chain=True)
        self.assertIsNone(error)
        self.assertIn('GitHub API verified', result)
        self.assertTrue(all(auth is None for _, url, auth in seen if url in ('/hop', '/payload')))

    def test_real_http_without_token(self):
        result, error, seen = self.run_http_stub(token=False)
        self.assertIsNone(error)
        self.assertIn('GitHub API verified', result)
        self.assertTrue(all(auth is None for _, _, auth in seen))

    def test_http_failure_is_fail_closed_and_sanitized(self):
        for status in (401, 403, 429):
            with self.subTest(status=status):
                result, error, _ = self.run_http_stub(status=status)
                self.assertIsNone(result)
                self.assertIsInstance(error, reporter.EvidenceError)
                self.assertNotIn('127.0.0.1', str(error))
                self.assertNotIn('dummy-redirect-secret', str(error))

    def test_real_http_oversized_log_fails(self):
        result, error, _ = self.run_http_stub(oversized=True)
        self.assertIsNone(result)
        self.assertIsInstance(error, reporter.EvidenceError)

    def test_real_redirect_loop_is_bounded_and_sanitized(self):
        result, error, seen = self.run_http_stub(loop=True)
        self.assertIsNone(result)
        self.assertIsInstance(error, reporter.EvidenceError)
        self.assertLess(len(seen), 20)
        self.assertNotIn('127.0.0.1', str(error))

    def test_production_url_boundary(self):
        for url in ('https://api.github.com/repos/example/sis',
                    'https://productionresultssa0.blob.core.windows.net/log?sig=dummy',
                    'https://results.actions.githubusercontent.com/log'):
            with self.subTest(url=url):
                self.assertTrue(reporter.trusted_github_url(url))
        for url in ('http://api.github.com/repos/x/y', 'https://api.github.com:444/log',
                    'https://api.github.com.evil.invalid/log', 'https://evilblob.core.windows.net/log',
                    'https://api.github.com@evil.blob.core.windows.net/log',
                    'https://user:dummy@api.github.com/log', 'https://api.github.com/log#fragment',
                    'file:///local', 'ftp://api.github.com/log', 'https://127.0.0.1/log',
                    'https://api.github.com/\nlog', 'https://api.github.com:invalid/log'):
            with self.subTest(url=url):
                self.assertFalse(reporter.trusted_github_url(url))

    def test_untrusted_initial_url_never_opens_connection(self):
        with mock.patch.object(urllib.request, 'build_opener') as opener:
            for url in ('http://api.github.com/log', 'https://evil.invalid/log',
                        'https://storage.blob.core.windows.net/log'):
                with self.subTest(url=url), self.assertRaises(reporter.EvidenceError):
                    reporter.github_get(url)
            opener.assert_not_called()

    def test_redirect_policy_blocks_untrusted_targets(self):
        request = urllib.request.Request('https://api.github.com/log')
        handler = reporter.GitHubRedirectHandler()
        for url in ('http://api.github.com/log', 'https://evil.invalid/log',
                    'https://api.github.com.evil.invalid/log',
                    'https://user:secret@trusted.blob.core.windows.net/log',
                    'https://api.github.com:444/log'):
            with self.subTest(url=url), self.assertRaises(reporter.EvidenceError):
                handler.redirect_request(request, None, 302, 'Found', {}, url)

    def test_redirect_strips_sensitive_headers_case_insensitively(self):
        request = urllib.request.Request('https://api.github.com/log', headers={
            'aUtHoRiZaTiOn': 'dummy-secret', 'Proxy-Authorization': 'dummy-proxy', 'Cookie': 'dummy-cookie'})
        request.add_unredirected_header('Authorization', 'dummy-private')
        for url in ('https://api.github.com/next', 'https://trusted.blob.core.windows.net/log'):
            with self.subTest(url=url):
                redirected = reporter.GitHubRedirectHandler().redirect_request(request, None, 302, 'Found', {}, url)
                self.assertFalse(any(name.lower() in ('authorization', 'proxy-authorization', 'cookie')
                                     for name, _ in redirected.header_items()))

    def test_failed_cli_does_not_publish_token_or_signed_url(self):
        manifest = self.base / 'manifest.json'
        manifest.write_text(json.dumps(self.f.manifest), encoding='utf-8')
        output = self.base.parent / 'output'
        failure = reporter.urllib.error.URLError('https://storage.blob.core.windows.net/log?sig=dummy-signed-secret')
        stream = io.StringIO()
        with mock.patch.dict(os.environ, {'GITHUB_TOKEN': 'dummy-private-token'}), \
                mock.patch.object(urllib.request.OpenerDirector, 'open', side_effect=failure), \
                redirect_stdout(stream), redirect_stderr(stream):
            self.assertEqual(reporter.main(['--manifest', str(manifest), '--output', str(output)]), 1)
        text = stream.getvalue() + (output / 'report.json').read_text() + (output / 'report.md').read_text()
        self.assertEqual(json.loads((output / 'report.json').read_text())['status'], 'FAIL')
        for secret in ('dummy-private-token', 'dummy-signed-secret', 'sig=', 'storage.blob.core.windows.net'):
            self.assertNotIn(secret, text)

    def test_empty_decoration_cannot_hide_remote_execution_forgery(self):
        self.set_decoration([])
        def fetch(path, binary):
            data = copy.deepcopy(self.remote_fetch(path, binary))
            if '/jobs?' in path:
                data['jobs'][0]['completed_at'] = '2026-12-16T17:02:00Z'
            return data
        with self.assertRaisesRegex(ValueError, 'Remote job execution mismatch'):
            reporter.verify_github(self.f.manifest, self.base, fetch)


if __name__ == '__main__':
    unittest.main()
