import importlib.util
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
spec = importlib.util.spec_from_file_location('role_smoke_ui', ROOT/'smsguard/tools/role_smoke_ui.py')
ui = importlib.util.module_from_spec(spec)
spec.loader.exec_module(ui)


class SmsRoleUpdateNoticeTest(unittest.TestCase):
    def test_update_that_blocked_the_116_upgrade_smoke(self):
        # Observed on main in run 48939034528, before the local voice choice appeared.
        labels = ['', 'புதுப்பிப்பு உள்ளது',
                  'புதிய பதிப்பு 1.1.25 அதிகாரப்பூர்வ இணையதளத்தில் உள்ளது. உலாவியில் பதிவிறக்குங்கள்; இந்தச் செயலி APK-ஐப் பதிவிறக்கவோ நிறுவவோ செய்யாது.',
                  '', 'அதிகாரப்பூர்வ இணையதளத்தைத் திற', 'பிறகு', '']
        nodes = [ET.Element('node', text=t, package=ui.PACKAGE, enabled='true') for t in labels]
        self.assertIs(ui.known_update_later(nodes), nodes[5])
        self.assertIsNone(ui.known_update_later(nodes + [nodes[5]]))
        for notice in ui.notices("1.1.26"):
            self.assertIn(notice, ui.NOTICES)  # observed stale 1.1.26 feed after 1.1.27 publication
        for notice in ui.notices(ui.published_version()):
            self.assertIn(notice, ui.NOTICES)

    def test_only_exact_app_owned_update_notice_can_be_deferred(self):
        def nodes(labels, package=ui.PACKAGE):
            return [ET.Element('node', text=t, package=package, enabled='true', bounds='[10,20][30,40]') for t in labels]
        for labels in ui.NOTICES:
            with self.subTest(labels=labels):
                ns = nodes(labels)
                self.assertIn(ui.known_update_later(ns).get('text'), ('Later', 'பிறகு'))
                self.assertIsNone(ui.known_update_later(nodes(labels, 'com.google.android.gms')))
                self.assertIsNone(ui.known_update_later(nodes(labels, 'com.android.permissioncontroller')))
                self.assertIsNone(ui.known_update_later(nodes(labels | {'Harmful app blocked'})))
                self.assertIsNone(ui.known_update_later(nodes(labels | {'SMS மட்டும் ஏற்கிறேன் — தொடர்க'})))
                button = ui.known_update_later(ns)
                button.set('enabled', 'false')
                self.assertIsNone(ui.known_update_later(ns))
        for labels in (set(), {'Later'}, {'Update available', 'Later'}, {'Harmful app blocked', 'Later'}, {'SMS Guard', 'Set as default'}):
            self.assertIsNone(ui.known_update_later(nodes(labels)))
        import re
        unknown_version = {re.sub(r'[0-9]+(?:\.[0-9]+){1,3}', '1.1.99', text) for text in ui.NOTICES[-1]}
        self.assertNotEqual(unknown_version, ui.NOTICES[-1])
        self.assertIsNone(ui.known_update_later(nodes(unknown_version)))
        source = (ROOT/'smsguard/tools/default-role-smoke.py').read_text()
        for assertion in ("assert installed_hash() == expected_hash", "assert uid() == old_uid", "assert holder()==PKG", "'incoming SMS persisted and visible'", "'SMS survives normal update'", "'Declining changed default app'", "'Cancelling Android chooser changed role'"):
            self.assertIn(assertion, source)
