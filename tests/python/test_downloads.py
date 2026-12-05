"""Test the public notes and asset boundaries of the unified release."""
from pathlib import Path
import base64
import sys
import tempfile
from unittest import TestCase, mock
import json

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / 'tools'))
import downloads


def signed_feed(side, label, build):
    payload = f'channel={side}\r\nlabel={label}\r\ntag=build-{label}\r\nbuild={build}\r\n'
    return ('payload=' + base64.b64encode(payload.encode()).decode() + '\nsignature=test\n').encode('utf8')


class DownloadTests(TestCase):
    def test_first_release_explains_all_editions(self):
        data = {'editionOverview': True, 'changes': [{'title': '내부 수정', 'detail': '내부 설명'}]}
        notes = downloads.release_notes(data)
        for name in downloads.ASSETS.values():
            self.assertIn(name, notes)
        self.assertIn('해골 광산 엘리베이터', notes)
        self.assertIn('싱글플레이', notes)
        self.assertIn('인게임 자동 업데이트를 제공하지 않습니다', notes)
        self.assertNotIn('내부 수정', notes)

    def test_following_releases_include_authored_changes(self):
        notes = downloads.release_notes({'changes': [{'title': '낚시 연출', 'detail': '물고기의 착지를 다듬었습니다.'}]})
        self.assertIn('## 변경 사항', notes)
        self.assertIn('물고기의 착지를 다듬었습니다.', notes)
        self.assertNotIn('전용 서버 변경 사항이 없어', notes)

    def test_client_only_release_notes_explain_retained_server_feed(self):
        notes = downloads.release_notes(
            {'changes': [{'title': '범위 표시', 'detail': '자석 범위를 표시합니다.'}]},
            feed_sides=['client'],
        )
        self.assertIn('전용 서버 변경 사항이 없어', notes)

    def test_verify_latest_allows_retained_server_feed(self):
        client_feed = signed_feed('client', '2026.12.06.1', 2026120601)
        server_feed = signed_feed('server', '2026.12.05.1', 2026120501)
        with tempfile.TemporaryDirectory(prefix='bs-verify-latest-') as temp:
            root = Path(temp)
            with mock.patch.object(downloads, 'ROOT', root), \
                 mock.patch.object(downloads, 'origin_feed', side_effect=lambda side: client_feed if side == 'client' else server_feed), \
                 mock.patch.object(downloads, 'verify_public_feed'), \
                 mock.patch.object(downloads, 'verify_downloads') as verify_latest_dl, \
                 mock.patch.object(downloads, 'run') as run_cmd, \
                 mock.patch.object(downloads, 'verify_channel') as verify_older_server, \
                 mock.patch.object(downloads, 'output', return_value='build-2026.12.06.1'):
                downloads.verify_latest()
        self.assertEqual(verify_latest_dl.call_args.args[1], 'build-2026.12.06.1')
        self.assertEqual(set(verify_latest_dl.call_args.args[4].keys()), {'client'})
        self.assertIn('build-2026.12.05.1', run_cmd.call_args.args[0])
        self.assertEqual(verify_older_server.call_args.args[1], 'server')

    def test_unexpected_asset_stops_before_download(self):
        response = {'targetCommitish': 'source', 'assets': [
            {'name': name} for name in (*downloads.ASSETS.values(), 'update.properties')]}
        with mock.patch.object(downloads, 'output', return_value=json.dumps(response)), \
             mock.patch.object(downloads, 'run') as download, \
             self.assertRaisesRegex(RuntimeError, 'JAR 세 개'):
            downloads.verify_downloads(Path('.'), 'build-1', 'source', {}, {})
        download.assert_not_called()
