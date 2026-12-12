import unittest
from unittest.mock import patch

import reviewed_cleanup as cleanup


class ReviewTest(unittest.TestCase):
    def test_snapshot_and_exclusions(self):
        rows = cleanup.reviewed()
        self.assertNotIn('main', rows)
        self.assertNotIn(cleanup.CURRENT, rows)
        self.assertEqual(len(cleanup.archive_refs()), 51)
        self.assertEqual(rows[cleanup.DAILY], ('50ebb5b71a044939c53aa0a80ff4769ad48cebce', 'keep'))
        live = {n: (sha, 'false') for n, (sha, _) in rows.items()}
        names = [n for n in rows if rows[n][1] == '1']
        del live[names[0]]
        live[names[1]] = ('0' * 40, 'false')
        live[names[2]] = (rows[names[2]][0], 'true')
        with patch.object(cleanup, 'remote', return_value=live), \
             patch.object(cleanup, 'api', return_value=[names[3]]), \
             patch.object(cleanup, 'run', return_value=names[4]):
            self.assertEqual(set(cleanup.plan('1')), set(names[5:]))
            self.assertEqual(set(cleanup.plan('2')), {n for n in rows if rows[n][1] == '2'})
            with self.assertRaises(ValueError):
                cleanup.plan('keep')

    @patch.object(cleanup, 'require_workspace')
    @patch.object(cleanup, 'verify', return_value='digest')
    @patch.object(cleanup.sys.stdin, 'isatty', return_value=True)
    @patch('builtins.input', return_value='BACKED UP DELETE 1 PHASE 1')
    @patch.object(cleanup, 'plan')
    @patch.object(cleanup, 'remote', return_value={cleanup.DAILY: ()})
    @patch.object(cleanup.subprocess, 'run')
    def test_recheck_and_leased_push(self, push, remote, plan, *_):
        name, sha = next((n, s) for n, (s, p) in cleanup.reviewed().items() if p == '1')
        targets = {name: sha}
        plan.return_value = {}
        with self.assertRaises(ValueError):
            cleanup.apply('1', targets)
        push.assert_not_called()
        plan.return_value = targets
        cleanup.apply('1', targets)
        args = push.call_args.args[0]
        self.assertIn('--atomic', args)
        self.assertIn(f'--force-with-lease=refs/heads/{name}:{sha}', args)
        self.assertEqual(args[-2:], ['origin', ':refs/heads/' + name])
