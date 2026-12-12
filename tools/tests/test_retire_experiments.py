import unittest
from unittest.mock import patch

import retire_experiments as cleanup


class RetirementTest(unittest.TestCase):
    def setUp(self):
        self.live = {n: (sha, 'false') for n, sha in cleanup.SNAPSHOT.items()}
        self.live['main'] = ('mainSHA', 'false')
        self.name = next(iter(cleanup.EXPERIMENTS))

    @patch.object(cleanup, 'run', return_value='mainSHA')
    @patch.object(cleanup, 'api', return_value=[])
    def test_exact_tips_and_inactive_only(self, api, run):
        with patch.object(cleanup, 'remote', return_value=self.live):
            self.assertEqual(cleanup.check_ready(), 'mainSHA')
            api.return_value = [self.name]
            with self.assertRaises(ValueError):
                cleanup.check_ready()
            api.return_value = []
            for value in [('changed', 'false'), (self.live[self.name][0], 'true'), None]:
                self.live[self.name] = value
                with self.assertRaises(ValueError):
                    cleanup.check_ready()

    @patch.object(cleanup, 'require_workspace')
    @patch.object(cleanup, 'backup')
    @patch.object(cleanup, 'verify', return_value='digest')
    @patch.object(cleanup.sys.stdin, 'isatty', return_value=True)
    @patch('builtins.input', return_value='RETIRE 2 EXPERIMENTS')
    @patch.object(cleanup, 'check_ready')
    @patch.object(cleanup, 'remote', return_value={cleanup.DAILY: (), 'main': ()})
    @patch.object(cleanup.subprocess, 'run')
    def test_recheck_and_leased_push(self, push, remote, ready, confirm, tty, verify, *_):
        ready.side_effect = ['mainSHA', 'changed']
        with self.assertRaises(ValueError):
            cleanup.apply()
        push.assert_not_called()
        ready.side_effect = None
        verify.side_effect = ['ok', 'changed']
        with self.assertRaises(ValueError):
            cleanup.apply()
        push.assert_not_called()
        verify.side_effect = None
        confirm.return_value = ''
        cleanup.apply()
        push.assert_not_called()
        confirm.return_value = 'RETIRE 2 EXPERIMENTS'
        cleanup.apply()
        args = push.call_args.args[0]
        self.assertIn('--atomic', args)
        self.assertEqual(set(args[args.index('origin')+1:]), {
            ':refs/heads/arena/dca50fe3-rp-android-apps', ':refs/heads/arena/2f924db3-rp-android-apps'})
        for name, sha in cleanup.EXPERIMENTS.items():
            self.assertIn(f'--force-with-lease=refs/heads/{name}:{sha}', args)
