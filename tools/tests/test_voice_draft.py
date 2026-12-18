import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch, MagicMock
import finish_voice_draft as recovery


class DraftTest(unittest.TestCase):
    def test_fixed_length_first_attachments(self):
        with tempfile.TemporaryDirectory() as folder:
            apk = Path(folder) / 'voice.apk'
            apk.write_bytes(b'fixture')
            connection = MagicMock()
            connection.getresponse.return_value.status = 201
            with patch.dict(recovery.os.environ, GITHUB_REF='refs/heads/main', GITHUB_REPOSITORY=recovery.REPO,
                            GITHUB_RUN_ATTEMPT='1', ATTACH='true', GH_TOKEN='fixture'), \
                 patch.object(recovery, 'verify_candidate', return_value=({'tag': 'test'}, apk, 'digest')), \
                 patch.object(recovery, 'inspect') as check, patch.object(recovery.subprocess, 'run'), \
                 patch.object(recovery.http.client, 'HTTPSConnection', return_value=connection):
                recovery.finish()
            self.assertEqual(check.call_count, 3)
            self.assertEqual(connection.request.call_count, 2)
            for call in connection.request.call_args_list:
                self.assertEqual(call.kwargs['headers']['Content-Length'], str(len(call.kwargs['body'])))
