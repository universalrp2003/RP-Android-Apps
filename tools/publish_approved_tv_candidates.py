#!/usr/bin/env python3
"""Publish one owner-authorized, immutable signed candidate after provenance rechecks.

This is a manual-only publisher for exactly the App Disabler 0.5.5 and 0.5.6, TV Guard 1.5.12,
Smart File Manager 0.9 or Animal Sounds 0.23 candidate pinned below. It never builds or retags APKs; each dispatch
publishes one app.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import time
import zipfile

ROOT = Path(__file__).resolve().parents[1]
SIGNER = '7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d'
CANDIDATES = {
    'smartgallery012': {
        'apk_bytes': 8795056,
        'apk_name': 'Smart-Gallery-v0.12.apk',
        'apk_sha256': '6840ea24867c975f201045eb4dce6237e61836b5a6b6acf11daeacaab39c05d7',
        'artifact_id': 18124035431,
        'artifact_name': 'Smart-Gallery-0.12-candidate',
        'artifact_sha256': '15145e07474aeb98d794b81e98c5f9b4805f47c26b174022ef190cfd02674a9b',
        'authorization': 'docs/smart-gallery-v0.12-publication-authorization.json',
        'bundle': ['Smart-Gallery-v0.12.apk', 'Smart-Gallery-v0.12.apk.sha256', 'permissions.txt'],
        'device_summary': 'No physical-device test of the 0.12 candidate was made before publication. The owner instructed fixing the verified Smart Gallery issues on 2026-12-29 after CI verified the same-source build (unit tests, lint, release signing and the Android 15 emulator suite in the candidate run); the installed file hash was not independently measured.',
        'job': 'verify',
        'notes': 'releases/smart-gallery-v0.12.md',
        'package': 'com.universalrp.smartgallery',
        'physical_device_test': True,
        'refused_permissions': ['android.permission.INTERNET', 'android.permission.MANAGE_EXTERNAL_STORAGE'],
        'run': 52469629418,
        'source': '48fe9152edd42ed0b0e689284ebcad3e4a2ac4c7',
        'steps': ['Check and sign gallery only', 'Exercise gallery on Android 15'],
        'tag': 'smart-gallery-v0.12',
        'title': 'Smart Gallery 0.12',
        'version': '0.12',
        'version_code': 12,
        'workflow': '.github/workflows/smartgallery-candidate.yml'
    },
    'filemanager011': {
        'apk_bytes': 8881857,
        'apk_name': 'Smart-File-Manager-v0.11.apk',
        'apk_sha256': 'f10f6006a60d3fea62fd3b162e894c6838c7ce61d9c18d976f0c60ce9365a682',
        'artifact_id': 18126933289,
        'artifact_name': 'Smart-File-Manager-0.11-candidate',
        'artifact_sha256': '195a8f8e2dd8d93da29afddc0b86fed6ba055eb24bb96ea8110cf52ff9f1925d',
        'authorization': 'docs/smart-file-manager-v0.11-publication-authorization.json',
        'bundle': ['Smart-File-Manager-v0.11.apk', 'Smart-File-Manager-v0.11.apk.sha256', 'badging.txt', 'signer.txt'],
        'device_summary': 'No physical-device test of the 0.11 candidate was made before publication. The owner instructed fixing the verified Smart File Manager issues on 2026-12-29 after CI verified the same-source build (unit tests, lint, release signing and the Android 15 emulator exercise in the candidate run); the installed file hash was not independently measured.',
        'job': 'verify',
        'notes': 'releases/smart-file-manager-v0.11.md',
        'package': 'com.universalrp.smartfiles',
        'physical_device_test': True,
        'refused_permissions': ['android.permission.REQUEST_INSTALL_PACKAGES'],
        'run': 52480289464,
        'source': 'ac08695b43ae45389cb27743b7bc75d002d8708e',
        'steps': ['Unit tests, lint and build', 'Verify the unit tests ran', 'Verify signed candidate identity and permissions', 'Exercise files, the built-in viewers, the file chooser and Wi-Fi transfer on Android 15', 'Verify native tests ran'],
        'tag': 'smart-file-manager-v0.11',
        'title': 'Smart File Manager 0.11',
        'version': '0.11',
        'version_code': 11,
        'workflow': '.github/workflows/filemanager-candidate.yml'
    },
    'keyboard123': {
        'apk_bytes': 927578,
        'apk_name': 'Tamilan-Keyboard-v1.23.apk',
        'apk_sha256': 'e0a032b554bca45dfd5a257d37a7b9114bc45012cd0df7dc12e3b9854e263535',
        'artifact_id': 18119047858,
        'artifact_name': 'tamilan-keyboard-1.1-signed-release-candidate',
        'artifact_sha256': '6998737f3bf76c7b16fbc750ad9eef0c0cddfa21ee0b49caab5401741401a562',
        'authorization': 'docs/tamilan-keyboard-v1.23-publication-authorization.json',
        'bundle': ['Tamilan-Keyboard-v1.23.apk', 'Tamilan-Keyboard-v1.23.apk.sha256', 'verification.json'],
        'device_summary': 'No physical-device test of the 1.23 candidate was made before publication. The owner instructed verifying and updating every About page on 2026-12-29 after CI verified the same-source build (unit tests, lint, release signing and Android-emulator editor exercise in the candidate run); the installed file hash was not independently measured.',
        'job': 'build',
        'notes': 'releases/tamilan-keyboard-v1.23.md',
        'package': 'com.universalrp.tamilkeyboard.experimental',
        'physical_device_test': False,
        'run': 52459231078,
        'source': '8cec84e4fdf4668fe2e00b7a3cf2acfd828d2786',
        'steps': ['Test and build keyboard candidate', 'Verify package and permissions', 'Check key rendering on Android 10', 'Exercise Tamil input in an actual Android editor', 'Download and verify existing public keyboard for upgrade test', 'Exercise signed release APK in an Android editor', 'Stage release bundle for exact publication'],
        'tag': 'tamilan-keyboard-v1.23',
        'title': 'Tamilan Keyboard 1.23',
        'version': '1.23',
        'version_code': 33,
        'workflow': '.github/workflows/tamil-keyboard-debug-candidate.yml'
    },
    'voiceengine011': {
        'apk_bytes': 26910366,
        'apk_name': 'RP-Voice-Engine-v0.11.apk',
        'apk_sha256': '8967ccc19c483af5ecc05ff07ec68966ef1b5158fb9eee0beb20013f1f4a3259',
        'artifact_id': 18118013130,
        'artifact_name': 'RP-Voice-Engine-0.11',
        'artifact_sha256': '324ac20c68a8261e63ef414c9619253060908d1e15564752c97afbcca1b6aea0',
        'authorization': 'docs/rp-voice-engine-v0.11-publication-authorization.json',
        'bundle': ['RP-Voice-Engine-v0.11.apk', 'RP-Voice-Engine-v0.11.apk.sha256', 'permissions.txt', 'badging.txt'],
        'device_summary': 'No physical-device test of the 0.11 candidate was made before publication. The owner instructed verifying and updating every About page on 2026-12-29 after CI verified the same-source build (unit tests, lint and release signing in the candidate run); the installed file hash was not independently measured.',
        'job': 'verify',
        'notes': 'releases/rp-voice-engine-v0.11.md',
        'package': 'com.universalrp.voiceengine',
        'physical_device_test': False,
        'refused_permissions': ['android.permission.MANAGE_EXTERNAL_STORAGE'],
        'run': 52459234338,
        'source': '8cec84e4fdf4668fe2e00b7a3cf2acfd828d2786',
        'steps': ['Check and sign voice engine only'],
        'tag': 'rp-voice-engine-v0.11',
        'title': 'RP Voice Engine 0.11',
        'version': '0.11',
        'version_code': 11,
        'workflow': '.github/workflows/voiceengine-candidate.yml'
    },
    'announcer015': {
        'apk_bytes': 1921868,
        'apk_name': 'RP-Smart-Announcer-v0.15.apk',
        'apk_sha256': '9fc81bba7f0bae9e7ddaaae8a87592b1d828ea5970fe4d5ece0a7a1c25e2a123',
        'artifact_id': 18117894773,
        'artifact_name': 'RP-Smart-Announcer-0.15',
        'artifact_sha256': 'd8a3fb97fbd834c9f6df366dc7b2b145feab33218ad476b9166fcff119f7ee63',
        'authorization': 'docs/rp-smart-announcer-v0.15-publication-authorization.json',
        'bundle': ['RP-Smart-Announcer-v0.15.apk', 'RP-Smart-Announcer-v0.15.apk.sha256', 'permissions.txt'],
        'device_summary': 'No physical-device test of the 0.15 candidate was made before publication. The owner instructed verifying and updating every About page on 2026-12-29 after CI verified the same-source build (unit tests, lint and release signing in the candidate run); the installed file hash was not independently measured.',
        'job': 'verify',
        'notes': 'releases/rp-smart-announcer-v0.15.md',
        'package': 'com.universalrp.announcer',
        'physical_device_test': False,
        'refused_permissions': ['android.permission.MANAGE_EXTERNAL_STORAGE', 'android.permission.INTERNET'],
        'run': 52459237457,
        'source': '8cec84e4fdf4668fe2e00b7a3cf2acfd828d2786',
        'steps': ['Check and sign announcer only'],
        'tag': 'rp-smart-announcer-v0.15',
        'title': 'RP Smart Announcer 0.15',
        'version': '0.15',
        'version_code': 15,
        'workflow': '.github/workflows/announcer-candidate.yml'
    },
    'tamilanstore032': {'apk_bytes': 27708397,
 'apk_name': 'Tamilan-Store-v0.32.apk',
 'apk_sha256': '2a76098b8a3b6377bc2a7d9eb4e0047037c12bf3a6c329ed4158fad16fd4d850',
 'artifact_id': 17304500057,
 'artifact_name': 'tamilan-store-0.32-signed-candidate',
 'artifact_sha256': 'dc5bb60a83a4524f0e6147694e7eb315bd34499923dfcbe8a94c25bf8e4098b0',
 'authorization': 'docs/tamilan-store-v0.32-publication-authorization.json',
 'bundle': ['Tamilan-Store-v0.32.apk', 'Tamilan-Store-v0.32.apk.sha256'],
 'job': 'Build and exercise signed Store 0.32 (candidate only)',
 'notes': 'releases/tamilan-store-v0.32.md',
 'package': 'com.universalrp.tamilanstore',
 'physical_device_test': False,
 'run': 50472950206,
 'source': '68dfc53dc32846eff5c30718e2c718316b7ea589',
 'steps': ['Verify catalog, Store identity, localization and source contracts',
           'Prepare private release signing identity',
           'Test, lint and build Store 0.32 release APK',
           'Verify APK package, version, signer and the catalog pins',
           'Verify packaged galleries',
           'Download and pin public Store 0.29 upgrade fixture',
           'Enable Android 15 emulator',
           'Exercise exact Store 0.32 update on Android 15',
           'Upload Android 15 upgrade evidence',
           'Recheck exact APK digest after emulator',
           'Upload signed candidate only (no publication)'],
 'tag': 'tamilan-store-v0.32',
 'title': 'Tamilan Store 0.32',
 'version': '0.32',
 'version_code': 34,
 'workflow': '.github/workflows/store-027-candidate.yml'},
    'keyboard119': {'apk_bytes': 940418,
 'apk_name': 'Tamilan-Keyboard-v1.19.apk',
 'apk_sha256': '7b2cd6c5c008d332bd26433396abebcab428b946af46d5a24b242f967cf68d09',
 'artifact_id': 17309067645,
 'artifact_name': 'Tamilan-Keyboard-1.19-offline-signed-candidate',
 'artifact_sha256': '7899b74e49c198cac916d1ea6b50f2de4c453f35945f9e2994de93cb8e7441da',
 'authorization': 'docs/tamilan-keyboard-1.19-authorization.json',
 'bundle': ['Tamilan-Keyboard-v1.19.apk',
            'Tamilan-Keyboard-v1.19.apk.sha256',
            'verification.json'],
 'device_summary': 'Owner demonstrated expanded drawing, colours, shapes and '
                   'WhatsApp sharing on Redmi 13 5G; installed bytes not '
                   'independently hashed.',
 'job': 'build',
 'notes': 'releases/tamilan-keyboard-v1.19.md',
 'package': 'com.universalrp.tamilkeyboard.experimental',
 'physical_device_test': True,
 'run': 50485172122,
 'source': 'be135d3310f93b239da8caffcb8babd051a1164b',
 'steps': ['Test and build keyboard',
           'Verify signed candidate, 1.19 identity and unchanged permissions',
           'Android 8.1 signed upgrade and 75% draw-pad checks',
           'Android 15 signed upgrade, 75% draw pad and orientation checks',
           'Verify tested artifact'],
 'tag': 'tamilan-keyboard-v1.19',
 'title': 'Tamilan Keyboard 1.19',
 'version': '1.19',
 'version_code': 29,
 'workflow': '.github/workflows/tamil-keyboard-112-smart-candidate.yml'},
    'keyboard120': {'apk_bytes': 926710,
 'apk_name': 'Tamilan-Keyboard-v1.20.apk',
 'apk_sha256': 'b74205125a997f60d38eca52c0e9ba15a681da636ca83886e3411db444fcf1c3',
 'artifact_id': 17845075847,
 'artifact_name': 'tamilan-keyboard-1.1-signed-release-candidate',
 'artifact_sha256': '5f731343a1dc08a6d6a12bc0e5f31bc7888c4d374a7c7e3cebda5e8ebd52d067',
 'authorization': 'docs/tamilan-keyboard-1.20-authorization.json',
 'bundle': ['Tamilan-Keyboard-v1.20.apk',
            'Tamilan-Keyboard-v1.20.apk.sha256',
            'verification.json'],
 'device_summary': 'Owner tested the feature-identical Stage 1+2 signed candidate on a Redmi phone (bottom-gap fix, live offline voice words in English and Tamil, final text retained after the fix); the 1.20 candidate differs only by the version bump and bundle staging. Installed bytes not independently hashed.',
 'job': 'build',
 'notes': 'releases/tamilan-keyboard-v1.20.md',
 'package': 'com.universalrp.tamilkeyboard.experimental',
 'physical_device_test': True,
 'run': 51774309543,
 'source': '23d80a84fd1a7f36ee7f915b1c96e48696236a5d',
 'steps': ['Test and build keyboard candidate',
           'Verify package and permissions',
           'Check key rendering on Android 10',
           'Exercise Tamil input in an actual Android editor',
           'Download and verify existing public keyboard for upgrade test',
           'Exercise signed release APK in an Android editor',
           'Stage release bundle for exact publication'],
 'tag': 'tamilan-keyboard-v1.20',
 'title': 'Tamilan Keyboard 1.20',
 'version': '1.20',
 'version_code': 30,
 'workflow': '.github/workflows/tamil-keyboard-debug-candidate.yml'},
    'keyboard121': {'apk_bytes': 927038,
 'apk_name': 'Tamilan-Keyboard-v1.21.apk',
 'apk_sha256': 'b398ab7d76bb9a800ec9b91436f29193c21a1987a91bd17eb10a4eaef5b60615',
 'artifact_id': 17855273064,
 'artifact_name': 'tamilan-keyboard-1.1-signed-release-candidate',
 'artifact_sha256': 'ef6f7c76854d01ba4d3b60b19b708ff1fc72ac38f825593e0dd037cb8c289bb3',
 'authorization': 'docs/tamilan-keyboard-1.21-authorization.json',
 'bundle': ['Tamilan-Keyboard-v1.21.apk',
            'Tamilan-Keyboard-v1.21.apk.sha256',
            'verification.json'],
 'device_summary': 'Owner installed the exact 1.21 signed candidate on a Redmi phone and confirmed the draw-pad Save/Share row works perfectly, sent a drawing from WhatsApp, and that the keyboard is back at the bottom with the original -/+ height buttons (no free-resize slider or move pill after their removal). Installed bytes not independently hashed.',
 'job': 'build',
 'notes': 'releases/tamilan-keyboard-v1.21.md',
 'package': 'com.universalrp.tamilkeyboard.experimental',
 'physical_device_test': True,
 'run': 51801538154,
 'source': '97dd8b6aa97fd512781563ca647ac623422123a2',
 'steps': ['Test and build keyboard candidate',
           'Verify package and permissions',
           'Check key rendering on Android 10',
           'Exercise Tamil input in an actual Android editor',
           'Download and verify existing public keyboard for upgrade test',
           'Exercise signed release APK in an Android editor',
           'Stage release bundle for exact publication'],
 'tag': 'tamilan-keyboard-v1.21',
 'title': 'Tamilan Keyboard 1.21',
 'version': '1.21',
 'version_code': 31,
 'workflow': '.github/workflows/tamil-keyboard-debug-candidate.yml'},
    'keyboard122': {'apk_bytes': 927370,
 'apk_name': 'Tamilan-Keyboard-v1.22.apk',
 'apk_sha256': '596475c3e4cedfe514f24c721601c38cc502904166431880f8a80356bf965917',
 'artifact_id': 18112004701,
 'artifact_name': 'tamilan-keyboard-1.1-signed-release-candidate',
 'artifact_sha256': '97068c9ac4f7c13567340709eff4d0edc47e2ede21081a9abb58827022d841d8',
 'authorization': 'docs/tamilan-keyboard-v1.22-publication-authorization.json',
 'bundle': ['Tamilan-Keyboard-v1.22.apk', 'Tamilan-Keyboard-v1.22.apk.sha256', 'verification.json'],
 'device_summary': 'No physical-device test of the 1.22 candidate was made before publication. The owner instructed publication everywhere on 2026-12-29 after CI verified the same-source build (unit tests, lint, release signing and Android-emulator editor exercise in the candidate run); the installed file hash was not independently measured.',
 'job': 'build',
 'notes': 'releases/tamilan-keyboard-v1.22.md',
 'package': 'com.universalrp.tamilkeyboard.experimental',
 'physical_device_test': False,
 'run': 52445184741,
 'source': 'b1e58780b9715ab0f4e08dfcdaf202b70f37f3e0',
 'steps': ['Test and build keyboard candidate', 'Verify package and permissions', 'Check key rendering on Android 10', 'Exercise Tamil input in an actual Android editor', 'Download and verify existing public keyboard for upgrade test', 'Exercise signed release APK in an Android editor', 'Stage release bundle for exact publication'],
 'tag': 'tamilan-keyboard-v1.22',
 'title': 'Tamilan Keyboard 1.22',
 'version': '1.22',
 'version_code': 32,
 'workflow': '.github/workflows/tamil-keyboard-debug-candidate.yml'
},
    'keyboard118': {'apk_bytes': 935370,
 'apk_name': 'Tamilan-Keyboard-v1.18.apk',
 'apk_sha256': 'f02c147b5f8bc2e98a915f3f48c21a3a7e30b18f7f7ee841f0331067cc7c2a94',
 'artifact_id': 17303199674,
 'artifact_name': 'Tamilan-Keyboard-1.18-offline-signed-candidate',
 'artifact_sha256': '7f141fd63dde89bbd8627d2c2b0949052d029fcab683b23fae042c6c68bf620e',
 'authorization': 'docs/tamilan-keyboard-1.18-authorization.json',
 'bundle': ['Tamilan-Keyboard-v1.18.apk',
            'Tamilan-Keyboard-v1.18.apk.sha256',
            'verification.json'],
 'job': 'build',
 'notes': 'releases/tamilan-keyboard-v1.18.md',
 'package': 'com.universalrp.tamilkeyboard.experimental',
 'physical_device_test': False,
 'run': 50472692959,
 'source': 'bc6480a9f5c41c1d2aba137a273b6842b8da64e3',
 'steps': ['Test and build keyboard',
           'Verify signed candidate, 1.18 identity and unchanged permissions',
           'Android 8.1 signed upgrade and 75% draw-pad checks',
           'Android 15 signed upgrade, 75% draw pad and orientation checks',
           'Verify tested artifact'],
 'tag': 'tamilan-keyboard-v1.18',
 'title': 'Tamilan Keyboard 1.18',
 'version': '1.18',
 'version_code': 28,
 'workflow': '.github/workflows/tamil-keyboard-112-smart-candidate.yml'},
    'speechengine09': {'apk_bytes': 266283574,
 'apk_name': 'RP-Speech-Recognition-Engine-v0.9.apk',
 'apk_sha256': '8d74c92d13cc092c1151e92fb4e21ffacb1954a055923657044d88ef7f38cc9f',
 'artifact_id': 17305845864,
 'artifact_name': 'RP-Speech-Recognition-Engine-0.9',
 'artifact_sha256': '29c7d111fdd6e526909bb289d5b626a286d561a0be64be9928473f6a8fb44ed4',
 'authorization': 'docs/rp-speech-recognition-engine-v0.9-publication-pins.json',
 'bundle': ['RP-Speech-Recognition-Engine-v0.9.apk',
            'RP-Speech-Recognition-Engine-v0.9.apk.sha256',
            'permissions.txt'],
 'job': 'verify',
 'notes': 'releases/rp-speech-recognition-engine-v0.9.md',
 'package': 'com.universalrp.speechengine',
 'physical_device_test': False,
 'run': 50477168981,
 'source': 'aeca3187b0591797e9e5a62d5a745e9a2b0daa08',
 'steps': ['Check and sign speech recognition engine only'],
 'tag': 'rp-speech-recognition-engine-v0.9',
 'title': 'RP Speech Recognition Engine 0.9',
 'version': '0.9',
 'version_code': 9,
 'workflow': '.github/workflows/speechengine-candidate.yml'},
    'speechengine010': {'apk_bytes': 265627800,
 'apk_name': 'RP-Speech-Recognition-Engine-v0.10.apk',
 'apk_sha256': '151eff96e97549e376ec8e4bbcba92069fc40f122018242a9175b4507aa167e1',
 'artifact_id': 17838096855,
 'artifact_name': 'RP-Speech-Recognition-Engine-0.10',
 'artifact_sha256': '72f81423cea066e40936a3f230201d702632cdd4047a11c9266dd78d750b4a01',
 'authorization': 'docs/rp-speech-recognition-engine-v0.10-publication-pins.json',
 'bundle': ['RP-Speech-Recognition-Engine-v0.10.apk',
            'RP-Speech-Recognition-Engine-v0.10.apk.sha256',
            'permissions.txt'],
 'device_summary': 'Owner installed this exact 0.10 candidate on a Redmi phone and dictated English and Tamil sentences through the keyboard; live offline words appeared while speaking and the final text stayed after stopping. Installed bytes were not independently hashed on the phone.',
 'job': 'verify',
 'notes': 'releases/rp-speech-recognition-engine-v0.10.md',
 'package': 'com.universalrp.speechengine',
 'physical_device_test': True,
 'run': 51758845377,
 'source': 'b274720917c9be0d87f3dc557a2fb76ba94d5c3d',
 'steps': ['Check and sign speech recognition engine only'],
 'tag': 'rp-speech-recognition-engine-v0.10',
 'title': 'RP Speech Recognition Engine 0.10',
 'version': '0.10',
 'version_code': 10,
 'workflow': '.github/workflows/speechengine-candidate.yml'},
    'speechengine011': {'apk_bytes': 265627832,
 'apk_name': 'RP-Speech-Recognition-Engine-v0.11.apk',
 'apk_sha256': '21445e74613984928c2e12d475cd153112adf3ed72541388e414bbf35d596df2',
 'artifact_id': 18113023212,
 'artifact_name': 'RP-Speech-Recognition-Engine-0.11',
 'artifact_sha256': 'a0b8b1bdb8762a2ef2dd33df687aaba714bf46d6ba31455748e57812d5f8c6fa',
 'authorization': 'docs/rp-speech-recognition-engine-v0.11-publication-authorization.json',
 'bundle': ['RP-Speech-Recognition-Engine-v0.11.apk', 'RP-Speech-Recognition-Engine-v0.11.apk.sha256', 'permissions.txt'],
 'device_summary': 'No physical-device test of the 0.11 candidate was made before publication. The owner instructed publication everywhere on 2026-12-29 after CI verified the same-source build (unit tests, lint and release signing in the candidate run); the installed file hash was not independently measured.',
 'job': 'verify',
 'notes': 'releases/rp-speech-recognition-engine-v0.11.md',
 'package': 'com.universalrp.speechengine',
 'physical_device_test': False,
 'run': 52445179078,
 'source': 'b1e58780b9715ab0f4e08dfcdaf202b70f37f3e0',
 'steps': ['Check and sign speech recognition engine only'],
 'tag': 'rp-speech-recognition-engine-v0.11',
 'title': 'RP Speech Recognition Engine 0.11',
 'version': '0.11',
 'version_code': 11,
 'workflow': '.github/workflows/speechengine-candidate.yml'
},
    'tamilanstore031': {'apk_bytes': 27692013,
 'apk_name': 'Tamilan-Store-v0.31.apk',
 'apk_sha256': '05798cedd6c77ddf88b33e7b6b294ae140fb0d5d0ef29afce7aacfa023daa80e',
 'artifact_id': 17300139883,
 'artifact_name': 'tamilan-store-0.31-signed-candidate',
 'artifact_sha256': 'daf26a554d34371b258bd03cfe28a80d5fdb1ed14c0b6dd38d5743e3a4c48424',
 'authorization': 'docs/tamilan-store-v0.31-publication-authorization.json',
 'bundle': ['Tamilan-Store-v0.31.apk', 'Tamilan-Store-v0.31.apk.sha256'],
 'job': 'Build and exercise signed Store 0.31 (candidate only)',
 'notes': 'releases/tamilan-store-v0.31.md',
 'package': 'com.universalrp.tamilanstore',
 'physical_device_test': False,
 'run': 50465094784,
 'source': 'c3d22604e601919c50248ad28d79848d1829cd0b',
 'steps': ['Verify catalog, Store identity, localization and source contracts',
           'Prepare private release signing identity',
           'Test, lint and build Store 0.31 release APK',
           'Verify APK package, version, signer and the catalog pins',
           'Verify packaged galleries',
           'Download and pin public Store 0.29 upgrade fixture',
           'Enable Android 15 emulator',
           'Exercise exact Store 0.31 update on Android 15',
           'Upload Android 15 upgrade evidence',
           'Recheck exact APK digest after emulator',
           'Upload signed candidate only (no publication)'],
 'tag': 'tamilan-store-v0.31',
 'title': 'Tamilan Store 0.31',
 'version': '0.31',
 'version_code': 33,
 'workflow': '.github/workflows/store-027-candidate.yml'},
    'speechengine07': {'apk_bytes': 266283574,
 'apk_name': 'RP-Speech-Recognition-Engine-v0.7.apk',
 'apk_sha256': '30e00ca5ff1ea998523444e7b4dd45d1d88e6fd6a57b132001e7818adb8a7503',
 'artifact_id': 17297544237,
 'artifact_name': 'RP-Speech-Recognition-Engine-0.7',
 'artifact_sha256': '4a2799d29f4136d2511a352d877b10dd0a7005d84df38311b53d20721227d76b',
 'authorization': 'docs/rp-speech-recognition-engine-v0.7-publication-pins.json',
 'bundle': ['RP-Speech-Recognition-Engine-v0.7.apk',
            'RP-Speech-Recognition-Engine-v0.7.apk.sha256',
            'permissions.txt'],
 'device_summary': 'Owner confirmed Tamil and English inline dictation on '
                   'Redmi with keyboard 1.16.',
 'job': 'verify',
 'notes': 'releases/rp-speech-recognition-engine-v0.7.md',
 'package': 'com.universalrp.speechengine',
 'physical_device_test': True,
 'run': 50459183864,
 'source': '0e779e43beb122d27e3b7a88ee9aafe37d92b565',
 'steps': ['Check and sign speech recognition engine only'],
 'tag': 'rp-speech-recognition-engine-v0.7',
 'title': 'RP Speech Recognition Engine 0.7',
 'version': '0.7',
 'version_code': 7,
 'workflow': '.github/workflows/speechengine-candidate.yml'},
    'keyboard117': {'apk_bytes': 934786,
 'apk_name': 'Tamilan-Keyboard-v1.17.apk',
 'apk_sha256': '56814665691fb6ef8c1477b22383f401a7d42a9e1f5fbaef883c6a46e7714368',
 'artifact_id': 17298829867,
 'artifact_name': 'Tamilan-Keyboard-1.17-offline-signed-candidate',
 'artifact_sha256': '478e2aa1e30a50bb19ca58e5899136a01e97d6bd6ee409db60c7ed8caa483ad5',
 'authorization': 'docs/tamilan-keyboard-1.17-authorization.json',
 'bundle': ['Tamilan-Keyboard-v1.17.apk',
            'Tamilan-Keyboard-v1.17.apk.sha256',
            'verification.json'],
 'job': 'build',
 'notes': 'releases/tamilan-keyboard-v1.17.md',
 'package': 'com.universalrp.tamilkeyboard.experimental',
 'physical_device_test': False,
 'run': 50462038101,
 'source': 'c25681d9a2d1372ae721b9ccb9736884fc839dde',
 'steps': ['Test and build keyboard',
           'Verify signed candidate, 1.17 identity and unchanged permissions',
           'Android 8.1 signed upgrade and 75% draw-pad checks',
           'Android 15 signed upgrade, 75% draw pad and orientation checks',
           'Verify tested artifact'],
 'tag': 'tamilan-keyboard-v1.17',
 'title': 'Tamilan Keyboard 1.17',
 'version': '1.17',
 'version_code': 27,
 'workflow': '.github/workflows/tamil-keyboard-112-smart-candidate.yml'},
    'keyboard114': {'apk_bytes': 930482,
 'apk_name': 'Tamilan-Keyboard-v1.14.apk',
 'apk_sha256': '22b2b23d43290bf718b0b33268431b178b3a9c378cbe397b17fe1574ad93afd3',
 'artifact_id': 17222488282,
 'artifact_name': 'Tamilan-Keyboard-1.14-offline-signed-candidate',
 'artifact_sha256': 'e5ae6d6c947f0653d5109ca4c421f2ecee21a6dc52b515df5ab34613e44f9d32',
 'authorization': 'docs/tamilan-keyboard-1.14-authorization.json',
 'bundle': ['Tamilan-Keyboard-v1.14.apk',
            'Tamilan-Keyboard-v1.14.apk.sha256',
            'verification.json'],
 'job': 'build',
 'notes': 'releases/tamilan-keyboard-v1.14.md',
 'package': 'com.universalrp.tamilkeyboard.experimental',
 'physical_device_test': False,
 'run': 50286948993,
 'source': 'c8777acea6debd09dc31f4f4814e82d3708a9f7f',
 'steps': ['Test and build keyboard',
           'Verify signed candidate, 1.14 identity and unchanged permissions',
           'Android 8.1 signed upgrade and 75% draw-pad checks',
           'Android 15 signed upgrade, 75% draw pad and orientation checks',
           'Verify tested artifact'],
 'tag': 'tamilan-keyboard-v1.14',
 'title': 'Tamilan Keyboard 1.14',
 'version': '1.14',
 'version_code': 24,
 'workflow': '.github/workflows/tamil-keyboard-112-smart-candidate.yml'},
    'appdisabler': {
        'authorization': 'docs/appdisabler-0.5.5-publication-authorization.json',
        'run': 48094682187,
        'source': 'a09ead296644e9c29ed96e614b6db4b909e7f112',
        'workflow': '.github/workflows/appdisabler-candidate.yml',
        'job': 'Build, test, and package System App Disabler',
        'steps': ('Test and assemble System App Disabler', 'Ensure emulator-only lab cannot ship in release',
                  'Upload non-debuggable release candidate on success', 'Record the release APK digest'),
        'artifact_id': 16183643596,
        'artifact_name': 'appdisabler-0.5.5-release-candidate',
        'artifact_sha256': 'b2ca1e63249492094e595fdaebdc95a94c68bb8c0492e53df7f715ae141f0bf6',
        'apk_sha256': 'bb5c75c2d3258346b0d7352537ebd73fc8e1b133fc22f7f59101ae3d90fad7a0',
        'apk_bytes': 11701525,
        'physical_device_test': False,
        'package': 'com.universalrp.appdisabler',
        'version': '0.5.5',
        'version_code': 11,
        'tag': 'system-app-disabler-v0.5.5',
        'apk_name': 'System-App-Disabler-v0.5.5.apk',
        'title': 'System App Disabler 0.5.5',
        'notes': 'releases/system-app-disabler-v0.5.5.md',
    },
    'appdisabler056': {
        'authorization': 'docs/appdisabler-0.5.6-publication-authorization.json',
        'run': 51541972961,
        'source': '0cc5e31e1bcf24ee62f474b43cc71b2fa750e5aa',
        'workflow': '.github/workflows/appdisabler-signed-tv-candidate.yml',
        'job': 'candidate',
        'steps': ('Prepare existing signing identity',
                  'Download and verify the public 0.5.1 baseline',
                  'Build signed candidate, instrumentation and release tests',
                  'Verify version, signer, release build and required unit tests',
                  'Upgrade public 0.5.1 and test exact signed bytes on disposable TV',
                  'Create candidate receipt'),
        'artifact_id': 17748644757,
        'artifact_name': 'appdisabler-0.5.6-stable-signed-tested-candidate',
        'artifact_sha256': '95b0aa4b43d4eff5b840f4436927788282ab64d2b51b23c4832548bea9527cb2',
        # The digest the candidate run reported for the APK inside the archive. The length is
        # taken from the receipt in the archive and checked against the bytes.
        'apk_sha256': '7129bd2b7d65f5ac3e625836e69bbcc629a89e133fc4193a6f473cf9540f3910',
        'apk_bytes': None,
        'candidate_file': 'System-App-Disabler-0.5.6-signed-candidate',
        # The owner installed this candidate on their phone and reported it working;
        # the installed hash was not independently measured on the device.
        'physical_device_test': True,
        'package': 'com.universalrp.appdisabler',
        'version': '0.5.6',
        'version_code': 12,
        'tag': 'system-app-disabler-v0.5.6',
        'apk_name': 'System-App-Disabler-v0.5.6.apk',
        'title': 'System App Disabler 0.5.6',
        'notes': 'releases/system-app-disabler-v0.5.6.md',
    },
    'appdisabler060': {
        'authorization': 'docs/appdisabler-0.6.0-publication-authorization.json',
        'run': 52524357467,
        'source': '199c2542decc7157180d1716f3f08f0129732d8f',
        'workflow': '.github/workflows/appdisabler-signed-tv-candidate.yml',
        'job': 'candidate',
        'steps': ('Prepare existing signing identity',
                  'Download and verify the public 0.5.6 baseline',
                  'Build signed candidate, instrumentation and release tests',
                  'Verify version, signer, release build and required unit tests',
                  'Upgrade public 0.5.6 and test exact signed bytes on disposable TV',
                  'Create candidate receipt'),
        'artifact_id': 18147030792,
        'artifact_name': 'appdisabler-0.6.0-stable-signed-tested-candidate',
        'artifact_sha256': 'a3d17d217db7fea105aa5baf479f305d3c22240d612df52a6883d250ce191727',
        # The lane's receipt notice reports the APK digest and byte size; the length is
        # taken from the receipt in the archive and checked against the bytes.
        'apk_sha256': '6f97bd94beada9d5627b58ed3ae979a7f229446da4dd170f9cc5b2d0bd06ea0d',
        'apk_bytes': None,
        'candidate_file': 'System-App-Disabler-0.6.0-signed-candidate',
        # No physical-device test of this candidate was made before publication; the
        # authorization record says so explicitly. The removed permission is refused.
        'physical_device_test': False,
        'refused_permissions': ('android.permission.REQUEST_DELETE_PACKAGES',),
        'package': 'com.universalrp.appdisabler',
        'version': '0.6.0',
        'version_code': 13,
        'tag': 'system-app-disabler-v0.6.0',
        'apk_name': 'System-App-Disabler-v0.6.0.apk',
        'title': 'System App Disabler 0.6.0',
        'notes': 'releases/system-app-disabler-v0.6.0.md',
    },
    'tvguard': {
        'authorization': 'docs/tvguard-v1.5.12-publication-authorization.json',
        'run': 50725340912,
        'source': '890d41070c66e5a28d3b616ebda8752c92673e3f',
        'workflow': '.github/workflows/tvguard-candidate.yml',
        'job': 'Verify a stable-signed TV candidate and update continuity',
        'steps': ('Verify release unit tests and exact APK identities',
                  'Exact signed APK, mismatch, same-key upgrade and TV navigation',
                  'Record the exact verified candidate', 'Offer only the exact tested candidate'),
        'artifact_id': 17407041014,
        'artifact_name': 'tvguard-1.5.12-stable-signed-tested-candidate',
        'artifact_sha256': 'fd26a1ffb1a3ab6cf1c3d08bbabdc480e4ad6219d63cb334e642992617c5ba6b',
        # The digest the candidate run reported for the APK inside the archive. The length is
        # taken from the receipt in the archive and checked against the bytes.
        'apk_sha256': '929b475573c822133803a2a6258f619f0231e0c76dce05061fe86ca50b15658b',
        'apk_bytes': None,
        'candidate_file': 'Android-TV-Guard-1.5.12-signed-candidate',
        # The owner reported this candidate working on their TV; installed hash not measured.
        'physical_device_test': True,
        'package': 'com.universalrp.tvguard',
        'version': '1.5.12',
        'version_code': 19,
        'tag': 'tvguard-v1.5.12',
        'apk_name': 'Android-TV-Guard-v1.5.12.apk',
        'title': 'Android TV Guard 1.5.12',
        'notes': 'releases/tvguard-v1.5.12.md',
    },
    'tvguard1513': {
        'authorization': 'docs/tvguard-v1.5.13-publication-authorization.json',
        'run': 52570772933,
        'source': 'b3a028adea9e959b096bd234bfeca113c533a9ed',
        'workflow': '.github/workflows/tvguard-candidate.yml',
        'job': 'Verify a stable-signed TV candidate and update continuity',
        'steps': ('Verify release unit tests and exact APK identities',
                  'Exact signed APK, mismatch, same-key upgrade and TV navigation',
                  'Record the exact verified candidate', 'Offer only the exact tested candidate'),
        'artifact_id': 18166583897,
        'artifact_name': 'tvguard-1.5.13-stable-signed-tested-candidate',
        'artifact_sha256': '8b9a2e9b465d0657800f1d6fa64bb3a76d6cfe2eda1086c85081a04c78fed157',
        # The digest the candidate run reported for the APK inside the archive. The length is
        # taken from the receipt in the archive and checked against the bytes.
        'apk_sha256': '58a2c02d59ed12d5315201337e006fab0e3baf9db048840cf171028c55223cae',
        'apk_bytes': None,
        'candidate_file': 'Android-TV-Guard-1.5.13-signed-candidate',
        # No physical-device test of this candidate was made before publication; the
        # authorization record says so explicitly. CI emulator evidence covers the
        # exact bytes (mismatch rejection, same-key upgrades, TV navigation).
        'physical_device_test': False,
        'package': 'com.universalrp.tvguard',
        'version': '1.5.13',
        'version_code': 20,
        'tag': 'tvguard-v1.5.13',
        'apk_name': 'Android-TV-Guard-v1.5.13.apk',
        'title': 'Android TV Guard 1.5.13',
        'notes': 'releases/tvguard-v1.5.13.md',
    },
    'smartgallery': {'authorization': 'docs/smart-gallery-v0.7-publication-authorization.json',
        'run': 49756292438,
        'source': '4a0738840184a9c0c2eaa32350d030120a2c2bfd',
        'workflow': '.github/workflows/smartgallery-candidate.yml',
        'job': 'verify',
        'steps': ('Check and sign gallery only', 'Exercise gallery on Android 15'),
        'artifact_id': 16979515682,
        'artifact_name': 'Smart-Gallery-0.7-candidate',
        'artifact_sha256': 'e2a530f273022f3b7bd7cd1f829a8f6070b689cf9f958dc0c80fe2e594191111',
        'apk_sha256': 'ac41ffafae14bb17fb2fb3d03e20baa3b0364bf3959bc253e9c088daca53dad2',
        'apk_bytes': 17342204,
        'bundle': ('Smart-Gallery-v0.7.apk',
                   'Smart-Gallery-v0.7.apk.sha256',
                   'permissions.txt'),
        'refused_permissions': ('android.permission.INTERNET',
                                'android.permission.MANAGE_EXTERNAL_STORAGE'),
        'physical_device_test': False,
        'package': 'com.universalrp.smartgallery',
        'version': '0.7',
        'version_code': 7,
        'tag': 'smart-gallery-v0.7',
        'apk_name': 'Smart-Gallery-v0.7.apk',
        'title': 'Smart Gallery 0.7',
        'notes': 'releases/smart-gallery-v0.7.md'},
    'filemanager010': {'authorization': 'docs/smart-file-manager-v0.10-publication-authorization.json',
         'run': 49764136671,
         'source': '6ed69aa9c38e7f13a1a7555c86cba785afa293aa',
         'workflow': '.github/workflows/filemanager-candidate.yml',
         'job': 'verify',
         'steps': ['Unit tests, lint and build',
                   'Verify the unit tests ran',
                   'Verify signed candidate identity and permissions',
                   'Exercise files, the built-in viewers, the file chooser and Wi-Fi '
                   'transfer on Android 15',
                   'Verify native tests ran'],
         'artifact_id': 16982302771,
         'artifact_name': 'Smart-File-Manager-0.10-candidate',
         'artifact_sha256': '275c93d7de71ad651f99ddcd29b5aab02d04c4b7462789f048ad1a708532c03d',
         'apk_sha256': 'ceee57b9f3f1df1e1c40bfe12bf7d2c5ab01ac61142b7bd5e0fe0138e484e2be',
         'apk_bytes': 18415119,
         'bundle': ['Smart-File-Manager-v0.10.apk',
                    'Smart-File-Manager-v0.10.apk.sha256',
                    'badging.txt',
                    'signer.txt'],
         'refused_permissions': ['android.permission.REQUEST_INSTALL_PACKAGES'],
         'physical_device_test': True,
         'package': 'com.universalrp.smartfiles',
         'version': '0.10',
         'version_code': 10,
         'tag': 'smart-file-manager-v0.10',
         'apk_name': 'Smart-File-Manager-v0.10.apk',
         'title': 'Smart File Manager 0.10',
         'notes': 'releases/smart-file-manager-v0.10.md',
         'device_summary': 'Owner reported successful physical testing of the supplied '
                           'updates and authorized publication. No independent device '
                           'matrix.'},
    'liveguard321': {'apk_bytes': 14922211,
 'apk_name': 'CleanSweep-v3.21.apk',
 'apk_sha256': '2306e3124927739f53877b5f29d8301285c160acbc3736c61e662f6484fab8cf',
 'artifact_id': 17206539779,
 'artifact_name': 'cleansweep-apk',
 'artifact_sha256': '553f299edd3655f37cb4ca075d53a5c507ce44dcd1e0f5bc7d05d58f4850145c',
 'authorization': 'docs/live-guard-v3.21-publication-authorization.json',
 'job': 'build',
 'notes': 'releases/live-guard-v3.21.md',
 'package': 'com.universalrp.cleansweep',
 'physical_device_test': False,
 'run': 50252964490,
 'source': '83497c8ed223acc3c57f78b96c09c84b6e873b08',
 'steps': ['Build the APKs',
           'Verify required CleanSweep regression suites',
           'Verify built APKs',
           'Upload CleanSweep APK'],
 'tag': 'live-guard-v3.21',
 'title': 'Live Guard 3.21',
 'version': '3.21',
 'version_code': 126,
 'workflow': '.github/workflows/build-apk.yml'},
    'announcer013': {'apk_bytes': 7984873,
 'apk_name': 'RP-Smart-Announcer-v0.13.apk',
 'apk_sha256': '1b1caa216706687641772d6b7d2dec30875d33273519ef5df0b39b2ea16b316d',
 'artifact_id': 17201964225,
 'artifact_name': 'RP-Smart-Announcer-0.13',
 'artifact_sha256': 'a1e2daf48b6fda69b0da028fb117a751430ed336d5593751ecdf2183ce5f9ff5',
 'authorization': 'docs/rp-smart-announcer-v0.13-publication-authorization.json',
 'bundle': ['RP-Smart-Announcer-v0.13.apk',
            'RP-Smart-Announcer-v0.13.apk.sha256',
            'permissions.txt'],
 'device_summary': 'Owner screenshots show version 0.13 with connected '
                   'listener, dashboard and settings. Not all events verified; '
                   'installed hash not independently measured.',
 'job': 'verify',
 'notes': 'releases/rp-smart-announcer-v0.13.md',
 'package': 'com.universalrp.announcer',
 'physical_device_test': True,
 'refused_permissions': ['android.permission.MANAGE_EXTERNAL_STORAGE',
                         'android.permission.INTERNET'],
 'run': 50242414705,
 'source': '5a4baad3f470fc42817d3e97017a4665d3fffa65',
 'steps': ['Check and sign announcer only'],
 'tag': 'rp-smart-announcer-v0.13',
 'title': 'RP Smart Announcer 0.13',
 'version': '0.13',
 'version_code': 13,
 'workflow': '.github/workflows/announcer-candidate.yml'},
    'announcer014': {'apk_bytes': 1921868,
 'apk_name': 'RP-Smart-Announcer-v0.14.apk',
 'apk_sha256': 'd9baca11f089f535a28534e2f6b97c3bd81e7268dc9a2e8f5af60a4cb184db4f',
 'artifact_id': 18109435117,
 'artifact_name': 'RP-Smart-Announcer-0.14',
 'artifact_sha256': '10e8831b6fa61a081c44392dab13a14e44eb7f07f8b70dcc77c59606b06fd66b',
 'authorization': 'docs/rp-smart-announcer-v0.14-publication-authorization.json',
 'bundle': ['RP-Smart-Announcer-v0.14.apk',
            'RP-Smart-Announcer-v0.14.apk.sha256',
            'permissions.txt'],
 'device_summary': 'No physical-device test of the 0.14 candidate was made before publication. The owner instructed publication everywhere on 2026-12-29 after CI verified the same-source build (unit tests, lint, signing); the installed file hash was not independently measured.',
 'job': 'verify',
 'notes': 'releases/rp-smart-announcer-v0.14.md',
 'package': 'com.universalrp.announcer',
 'physical_device_test': False,
 'refused_permissions': ['android.permission.MANAGE_EXTERNAL_STORAGE',
                         'android.permission.INTERNET'],
 'run': 52434492545,
 'source': 'd682b69c9045d016931e31ac210ab14af146799c',
 'steps': ['Check and sign announcer only'],
 'tag': 'rp-smart-announcer-v0.14',
 'title': 'RP Smart Announcer 0.14',
 'version': '0.14',
 'version_code': 14,
 'workflow': '.github/workflows/announcer-candidate.yml'},
    'announcer011': {'apk_bytes': 7302951,
 'apk_name': 'RP-Smart-Announcer-v0.11.apk',
 'apk_sha256': '200ab78185c40d7b43afc2efadacf64d29ff151733875acd655212255e7011a9',
 'artifact_id': 17195995633,
 'artifact_name': 'RP-Smart-Announcer-0.11',
 'artifact_sha256': '24c7cfbf4230f204d0d70e19c0974d09b1fc756a2174b43ab3712778761e10d6',
 'authorization': 'docs/rp-smart-announcer-v0.11-publication-authorization.json',
 'bundle': ['RP-Smart-Announcer-v0.11.apk',
            'RP-Smart-Announcer-v0.11.apk.sha256',
            'permissions.txt'],
 'device_summary': 'Not tested on physical hardware.',
 'job': 'verify',
 'notes': 'releases/rp-smart-announcer-v0.11.md',
 'package': 'com.universalrp.announcer',
 'physical_device_test': False,
 'refused_permissions': ['android.permission.MANAGE_EXTERNAL_STORAGE',
                         'android.permission.INTERNET'],
 'run': 50226079161,
 'source': '4243fea165d57dd9e05edc69a396b848b6795810',
 'steps': ['Check and sign announcer only'],
 'tag': 'rp-smart-announcer-v0.11',
 'title': 'RP Smart Announcer 0.11',
 'version': '0.11',
 'version_code': 11,
 'workflow': '.github/workflows/announcer-candidate.yml'},
    'announcer010': {'apk_bytes': 7302871,
 'apk_name': 'RP-Smart-Announcer-v0.10.apk',
 'apk_sha256': 'c74b9c844f3af2a448ff9e32477f4299b887173f010c9459728d1e3312e6b7d3',
 'artifact_id': 17139904484,
 'artifact_name': 'RP-Smart-Announcer-0.10',
 'artifact_sha256': '980f61923e82d73233362ce5722a06dc3eb0c091a54c5dfc9ade622e6537278c',
 'authorization': 'docs/rp-smart-announcer-v0.10-publication-authorization.json',
 'bundle': ['RP-Smart-Announcer-v0.10.apk',
            'RP-Smart-Announcer-v0.10.apk.sha256',
            'permissions.txt'],
 'device_summary': 'Owner reported successful physical phone testing of '
                   'version 0.10. Android controls background access.',
 'job': 'verify',
 'notes': 'releases/rp-smart-announcer-v0.10.md',
 'package': 'com.universalrp.announcer',
 'physical_device_test': True,
 'refused_permissions': ['android.permission.MANAGE_EXTERNAL_STORAGE',
                         'android.permission.INTERNET'],
 'run': 50107686195,
 'source': 'ae3f2bb7fa116a4854117eedbce0a696c2a52f11',
 'steps': ['Check and sign announcer only'],
 'tag': 'rp-smart-announcer-v0.10',
 'title': 'RP Smart Announcer 0.10',
 'version': '0.10',
 'version_code': 10,
 'workflow': '.github/workflows/announcer-candidate.yml'},
    'voiceengine09': {'apk_bytes': 34379314, 'apk_name': 'RP-Voice-Engine-v0.9.apk', 'apk_sha256': 'd43683659c7e7891e36cabacf33586a8827e64c92feab75f8d18f76a8850a14d', 'artifact_id': 17351243621, 'artifact_name': 'RP-Voice-Engine-0.9', 'artifact_sha256': '0fe25db15d0964a67a029e5193fe3e03b8fafaab55cf1985ffd31f1c04339ab9', 'authorization': 'docs/rp-voice-engine-v0.9-publication-authorization.json', 'bundle': ['RP-Voice-Engine-v0.9.apk', 'RP-Voice-Engine-v0.9.apk.sha256', 'permissions.txt', 'badging.txt'], 'device_summary': 'Owner reported the SPICOR-free candidate works on one phone; installed APK digest was not independently measured.', 'job': 'verify', 'notes': 'releases/rp-voice-engine-v0.9.md', 'package': 'com.universalrp.voiceengine', 'physical_device_test': False, 'refused_permissions': ['android.permission.MANAGE_EXTERNAL_STORAGE'], 'run': 50590502604, 'source': '9df7a19f78eda888570a4f4478fa641f44f4dad9', 'steps': ['Check and sign voice engine only'], 'tag': 'rp-voice-engine-v0.9', 'title': 'RP Voice Engine 0.9', 'version': '0.9', 'version_code': 9, 'workflow': '.github/workflows/voiceengine-candidate.yml'},
    'voiceengine010': {'apk_bytes': 26910366,
 'apk_name': 'RP-Voice-Engine-v0.10.apk',
 'apk_sha256': 'db02ea325ae03916bee0a54a81828189107d87b539a9032b44a0f26c9359e8a3',
 'artifact_id': 18114387622,
 'artifact_name': 'RP-Voice-Engine-0.10',
 'artifact_sha256': '861a49a48540bc562b030039a7d1ba449b1042561562bb7d3c1723ecb4896fd2',
 'authorization': 'docs/rp-voice-engine-v0.10-publication-authorization.json',
 'bundle': ['RP-Voice-Engine-v0.10.apk', 'RP-Voice-Engine-v0.10.apk.sha256', 'permissions.txt', 'badging.txt'],
 'device_summary': 'No physical-device test of the 0.10 candidate was made before publication. The owner instructed publication everywhere on 2026-12-29 after CI verified the same-source build (unit tests, lint and release signing in the candidate run); the installed file hash was not independently measured.',
 'job': 'verify',
 'notes': 'releases/rp-voice-engine-v0.10.md',
 'package': 'com.universalrp.voiceengine',
 'physical_device_test': False,
 'refused_permissions': ['android.permission.MANAGE_EXTERNAL_STORAGE'],
 'run': 52445181565,
 'source': 'b1e58780b9715ab0f4e08dfcdaf202b70f37f3e0',
 'steps': ['Check and sign voice engine only'],
 'tag': 'rp-voice-engine-v0.10',
 'title': 'RP Voice Engine 0.10',
 'version': '0.10',
 'version_code': 10,
 'workflow': '.github/workflows/voiceengine-candidate.yml'
},
    'voiceengine08': {'apk_bytes': 34379314,
 'apk_name': 'RP-Voice-Engine-v0.8.apk',
 'apk_sha256': '0a85fbee17621a7e4b935f38d452ddc06aaa4d743882329323ef907a1552dfe2',
 'artifact_id': 17195561265,
 'artifact_name': 'RP-Voice-Engine-0.8',
 'artifact_sha256': 'df5429db787acab3c746bc3f08c86884597eef93d55a8fcda21b81416e0ce103',
 'authorization': 'docs/rp-voice-engine-v0.8-publication-authorization.json',
 'bundle': ['RP-Voice-Engine-v0.8.apk',
            'RP-Voice-Engine-v0.8.apk.sha256',
            'permissions.txt'],
 'device_summary': 'Not tested on physical hardware.',
 'job': 'verify',
 'notes': 'releases/rp-voice-engine-v0.8.md',
 'package': 'com.universalrp.voiceengine',
 'physical_device_test': False,
 'refused_permissions': ['android.permission.MANAGE_EXTERNAL_STORAGE'],
 'run': 50226076236,
 'source': '33667ca0349d67b314f61330331f8a4e7ef44a26',
 'steps': ['Check and sign voice engine only'],
 'tag': 'rp-voice-engine-v0.8',
 'title': 'RP Voice Engine 0.8',
 'version': '0.8',
 'version_code': 8,
 'workflow': '.github/workflows/voiceengine-candidate.yml'},
    'voiceengine07': {'apk_bytes': 34379314,
 'apk_name': 'RP-Voice-Engine-v0.7.apk',
 'apk_sha256': '10564db20d76af9ce66e6ac823634657db7b330b3c3f7bd0e43b149de7a70ee5',
 'artifact_id': 17128814369,
 'artifact_name': 'RP-Voice-Engine-0.7',
 'artifact_sha256': 'e3a4391fde93efe9a36bd432a3ec5709cd72d65643a97fb0e20cbc646a03c34e',
 'authorization': 'docs/rp-voice-engine-v0.7-publication-authorization.json',
 'bundle': ['RP-Voice-Engine-v0.7.apk',
            'RP-Voice-Engine-v0.7.apk.sha256',
            'permissions.txt'],
 'device_summary': 'Owner Redmi screenshots show v0.7 as default TTS, Tamil '
                   'time preview and Reader. This is not an audio quality '
                   'certification.',
 'job': 'verify',
 'notes': 'releases/rp-voice-engine-v0.7.md',
 'package': 'com.universalrp.voiceengine',
 'physical_device_test': True,
 'refused_permissions': ['android.permission.MANAGE_EXTERNAL_STORAGE'],
 'run': 50084463755,
 'source': '80bef1726ff3962c2322cdb16a51d5df5469ca4d',
 'steps': ['Check and sign voice engine only'],
 'tag': 'rp-voice-engine-v0.7',
 'title': 'RP Voice Engine 0.7',
 'version': '0.7',
 'version_code': 7,
 'workflow': '.github/workflows/voiceengine-candidate.yml'},
    'smartgallery011': {'authorization': 'docs/smart-gallery-v0.11-publication-authorization.json',
         'run': 51511075341,
         'source': '1229e21497a60e635d70b899097e5faf7129c141',
         'workflow': '.github/workflows/smartgallery-candidate.yml',
         'job': 'verify',
         'steps': ['Check and sign gallery only', 'Exercise gallery on Android 15'],
         'artifact_id': 17737004678,
         'artifact_name': 'Smart-Gallery-0.11-candidate',
         'artifact_sha256': '88653b29d167b005ebe9d9ba4ae6af2c6cc8fc489a096cd7285fe5bbbd469d44',
         'apk_sha256': 'c31259c97d55db30aad79d110018839907dc74e0edb9411c31c3e7d8c6a496ce',
         'apk_bytes': 8815115,
         'bundle': ['Smart-Gallery-v0.11.apk',
                    'Smart-Gallery-v0.11.apk.sha256',
                    'permissions.txt'],
         'refused_permissions': ['android.permission.INTERNET',
                                 'android.permission.MANAGE_EXTERNAL_STORAGE'],
         'physical_device_test': True,
         'package': 'com.universalrp.smartgallery',
         'version': '0.11',
         'version_code': 11,
         'tag': 'smart-gallery-v0.11',
         'apk_name': 'Smart-Gallery-v0.11.apk',
         'title': 'Smart Gallery 0.11',
         'notes': 'releases/smart-gallery-v0.11.md',
         'device_summary': 'Owner installed these exact bytes on one phone on 24 December 2026: Play Protect passed, Settings shows 0.11, and the gallery was exercised. Android 15 emulator suite passed in the candidate run.'},
    'smartgallery010': {'authorization': 'docs/smart-gallery-v0.10-publication-authorization.json',
         'run': 50188256141,
         'source': 'aa80d329620b82e9650f3afd4202fed7b92d8db6',
         'workflow': '.github/workflows/smartgallery-candidate.yml',
         'job': 'verify',
         'steps': ['Check and sign gallery only', 'Exercise gallery on Android 15'],
         'artifact_id': 17178353592,
         'artifact_name': 'Smart-Gallery-0.10-candidate',
         'artifact_sha256': '93a9adedfd1f0cf23c10d4654a62d34edc7bba2236aa202237b299f5083b19c6',
         'apk_sha256': '38b8de1fa0971165ba1f249b37194e2e6974f7bd32824fb7c9cb1b3982e6e934',
         'apk_bytes': 17342272,
         'bundle': ['Smart-Gallery-v0.10.apk',
                    'Smart-Gallery-v0.10.apk.sha256',
                    'permissions.txt'],
         'refused_permissions': ['android.permission.INTERNET',
                                 'android.permission.MANAGE_EXTERNAL_STORAGE'],
         'physical_device_test': False,
         'package': 'com.universalrp.smartgallery',
         'version': '0.10',
         'version_code': 10,
         'tag': 'smart-gallery-v0.10',
         'apk_name': 'Smart-Gallery-v0.10.apk',
         'title': 'Smart Gallery 0.10',
         'notes': 'releases/smart-gallery-v0.10.md',
         'device_summary': 'Android 15 emulator suite passed. No physical-device test '
                           'of these exact bytes.'},
    'smartgallery09': {'authorization': 'docs/smart-gallery-v0.9-publication-authorization.json',
         'run': 49996551331,
         'source': '989ac837a51963c98c47f66bef814b90891d6c67',
         'workflow': '.github/workflows/smartgallery-candidate.yml',
         'job': 'verify',
         'steps': ['Check and sign gallery only', 'Exercise gallery on Android 15'],
         'artifact_id': 17090050477,
         'artifact_name': 'Smart-Gallery-0.9-candidate',
         'artifact_sha256': '9f0fd5c98edc860c014df1e3c385a93f8252bc75ed88089cca04c3bd12e64c21',
         'apk_sha256': '47a87b645d39b86a2de8cecf0f4550968a518224c08e51d0471fbb0be33ecaf4',
         'apk_bytes': 17342272,
         'bundle': ['Smart-Gallery-v0.9.apk',
                    'Smart-Gallery-v0.9.apk.sha256',
                    'permissions.txt'],
         'refused_permissions': ['android.permission.INTERNET',
                                 'android.permission.MANAGE_EXTERNAL_STORAGE'],
         'physical_device_test': False,
         'package': 'com.universalrp.smartgallery',
         'version': '0.9',
         'version_code': 9,
         'tag': 'smart-gallery-v0.9',
         'apk_name': 'Smart-Gallery-v0.9.apk',
         'title': 'Smart Gallery 0.9',
         'notes': 'releases/smart-gallery-v0.9.md',
         'device_summary': 'Android 15 emulator suite passed. No physical-device test '
                           'of these exact bytes.'},
    'smartgallery08': {'authorization': 'docs/smart-gallery-v0.8-publication-authorization.json',
         'run': 49764198649,
         'source': 'b626712343c86fec3eceec7d1b9fbcc780090b02',
         'workflow': '.github/workflows/smartgallery-candidate.yml',
         'job': 'verify',
         'steps': ['Check and sign gallery only', 'Exercise gallery on Android 15'],
         'artifact_id': 16981164903,
         'artifact_name': 'Smart-Gallery-0.8-candidate',
         'artifact_sha256': '35e4948a8cb6bd2a39757e4904d03b531cc49ff7524acf0f1a7e0c096767240d',
         'apk_sha256': '60dbad853372c57b1764a14b8460da5ad3d49fdf8e42041cb99a3ec17243f53c',
         'apk_bytes': 17342272,
         'bundle': ['Smart-Gallery-v0.8.apk',
                    'Smart-Gallery-v0.8.apk.sha256',
                    'permissions.txt'],
         'refused_permissions': ['android.permission.INTERNET',
                                 'android.permission.MANAGE_EXTERNAL_STORAGE'],
         'physical_device_test': True,
         'package': 'com.universalrp.smartgallery',
         'version': '0.8',
         'version_code': 8,
         'tag': 'smart-gallery-v0.8',
         'apk_name': 'Smart-Gallery-v0.8.apk',
         'title': 'Smart Gallery 0.8',
         'notes': 'releases/smart-gallery-v0.8.md',
         'device_summary': 'Owner reported successful physical testing of the supplied '
                           'updates and authorized publication. No independent device '
                           'matrix.'},
    'tamilanstore030': {'authorization': 'docs/tamilan-store-v0.30-publication-authorization.json',
         'run': 50217110187,
         'source': 'efef9109d87ade274bc5f0dbefa6f3168d9ce394',
         'workflow': '.github/workflows/store-027-candidate.yml',
         'job': 'Build and exercise signed Store 0.30 (candidate only)',
         'steps': ['Verify catalog, Store identity, localization and source contracts',
                   'Prepare private release signing identity',
                   'Test, lint and build Store 0.30 release APK',
                   'Verify APK package, version, signer and the catalog pins',
                   'Verify packaged galleries',
                   'Download and pin public Store 0.29 upgrade fixture',
                   'Enable Android 15 emulator',
                   'Exercise exact Store 0.30 update on Android 15',
                   'Upload Android 15 upgrade evidence',
                   'Recheck exact APK digest after emulator',
                   'Upload signed candidate only (no publication)'],
         'artifact_id': 17191726881,
         'artifact_name': 'tamilan-store-0.30-signed-candidate',
         'artifact_sha256': '593a53392eee3104d007ffc9d372c0d027efe3e2af90491f1f9cceda47637cba',
         'apk_sha256': '87d54f484001cf6b2bacc1b57e489038ec1494054101394b74a585907834e9de',
         'apk_bytes': 27053397,
         'bundle': ['Tamilan-Store-v0.30.apk', 'Tamilan-Store-v0.30.apk.sha256'],
         'physical_device_test': False,
         'package': 'com.universalrp.tamilanstore',
         'version': '0.30',
         'version_code': 32,
         'tag': 'tamilan-store-v0.30',
         'apk_name': 'Tamilan-Store-v0.30.apk',
         'title': 'Tamilan Store 0.30',
         'notes': 'releases/tamilan-store-v0.30.md'},
    'tamilanstore029': {'authorization': 'docs/tamilan-store-v0.29-publication-authorization.json',
         'run': 50197806313,
         'source': 'b6b8053b9dbbfc4128dbb78a95438a6a53088057',
         'workflow': '.github/workflows/store-027-candidate.yml',
         'job': 'Build and exercise signed Store 0.29 (candidate only)',
         'steps': ['Verify catalog, Store identity, localization and source contracts',
                   'Prepare private release signing identity',
                   'Test, lint and build Store 0.29 release APK',
                   'Verify APK package, version, signer and the catalog pins',
                   'Verify packaged galleries',
                   'Download and pin public Store 0.28 upgrade fixture',
                   'Enable Android 15 emulator',
                   'Exercise exact Store 0.29 update on Android 15',
                   'Upload Android 15 upgrade evidence',
                   'Recheck exact APK digest after emulator',
                   'Upload signed candidate only (no publication)'],
         'artifact_id': 17181898473,
         'artifact_name': 'tamilan-store-0.29-signed-candidate',
         'artifact_sha256': '7a97f10a8c6aa071411c5630ae3a41030f7c49193bdeb9d5c0c8e4ad13b25258',
         'apk_sha256': '1e0b4002556b784dcd9d8a51f31d108ae970e739f22504c637e90ed937ebf219',
         'apk_bytes': 26687286,
         'bundle': ['Tamilan-Store-v0.29.apk', 'Tamilan-Store-v0.29.apk.sha256'],
         'physical_device_test': False,
         'package': 'com.universalrp.tamilanstore',
         'version': '0.29',
         'version_code': 31,
         'tag': 'tamilan-store-v0.29',
         'apk_name': 'Tamilan-Store-v0.29.apk',
         'title': 'Tamilan Store 0.29',
         'notes': 'releases/tamilan-store-v0.29.md'},
    'tamilanstore028': {'authorization': 'docs/tamilan-store-v0.28-publication-authorization.json',
         'run': 49771395048,
         'source': '8271085ea1748a0ad0724e4f8dfe8127a01b0c93',
         'workflow': '.github/workflows/store-027-candidate.yml',
         'job': 'Build and exercise signed Store 0.28 (candidate only)',
         'steps': ['Verify catalog, Store identity, localization and source contracts',
                   'Prepare private release signing identity',
                   'Test, lint and build Store 0.28 release APK',
                   'Verify APK package, version, signer and the catalog pins',
                   'Verify packaged galleries',
                   'Download and pin public Store 0.27 upgrade fixture',
                   'Enable Android 15 emulator',
                   'Exercise exact Store 0.28 update on Android 15',
                   'Upload Android 15 upgrade evidence',
                   'Recheck exact APK digest after emulator',
                   'Upload signed candidate only (no publication)'],
         'artifact_id': 16986720595,
         'artifact_name': 'tamilan-store-0.28-signed-candidate',
         'artifact_sha256': '4665fcf3ee9524b33630523f6264604e40f6f1d3a8d652e6da5a25afe01fba58',
         'apk_sha256': 'd6aab86f4b1ffa4f57455a685f1068392b50a9d102835df75ad048269eefee45',
         'apk_bytes': 26074074,
         'bundle': ['Tamilan-Store-v0.28.apk', 'Tamilan-Store-v0.28.apk.sha256'],
         'physical_device_test': False,
         'package': 'com.universalrp.tamilanstore',
         'version': '0.28',
         'version_code': 30,
         'tag': 'tamilan-store-v0.28',
         'apk_name': 'Tamilan-Store-v0.28.apk',
         'title': 'Tamilan Store 0.28',
         'notes': 'releases/tamilan-store-v0.28.md'},
    'filemanager': {
        'authorization': 'docs/smart-file-manager-v0.9-publication-authorization.json',
        'run': 49702555583,
        'source': 'e4b6e1cea52a9389cc205349c52cabc8940f4c32',
        'workflow': '.github/workflows/filemanager-candidate.yml',
        'job': 'verify',
        'steps': ('Unit tests, lint and build', 'Verify the unit tests ran',
                  'Verify signed candidate identity and permissions',
                  'Exercise files, the built-in viewers, the file chooser and Wi-Fi transfer on Android 15',
                  'Verify native tests ran'),
        'artifact_id': 16955773278,
        'artifact_name': 'Smart-File-Manager-0.9-candidate',
        'artifact_sha256': '1f0e570268aba2df433b6d71378b8b192d64ec0e86b024364d40f26304449a78',
        'apk_sha256': '88325122011d26458163838d2a6f0ef9715c07f1e9fdcd0992dd997f75adf5bc',
        'apk_bytes': 18415119,
        # The archive holds the file under its public name, its checksum line and the two
        # reports the candidate run wrote about it.
        'bundle': ('Smart-File-Manager-v0.9.apk', 'Smart-File-Manager-v0.9.apk.sha256',
                   'badging.txt', 'signer.txt'),
        # A permission that must not be in the published file: Play Protect blocked 0.4, which
        # carried it, on the owner's phone.
        'refused_permissions': ('android.permission.REQUEST_INSTALL_PACKAGES',),
        # The owner tested the preceding build; this exact APK has emulator evidence only.
        'physical_device_test': False,
        'package': 'com.universalrp.smartfiles',
        'version': '0.9',
        'version_code': 9,
        'tag': 'smart-file-manager-v0.9',
        'apk_name': 'Smart-File-Manager-v0.9.apk',
        'title': 'Smart File Manager 0.9',
        'notes': 'releases/smart-file-manager-v0.9.md',
    },
    'animalvoice': {
        'authorization': 'docs/animal-sounds-v0.24-publication-authorization.json',
        'run': 52726923185,
        'source': '63a854e7542100ccd4633f6d0bd26957acf40dfa',
        'workflow': '.github/workflows/animalvoice-candidate.yml',
        'job': 'verify',
        'steps': ('Verify the bundled model, then unit tests, lint and build', 'Verify the unit tests ran',
                  'Verify signed candidate identity, permissions and size',
                  'Download and pin the published 0.23 for the update test',
                  'Screens at large text in Tamil and English, the bundled model, and the 0.24 candidate, on Android 15'),
        'artifact_id': 18231022581,
        'artifact_name': 'Animal-Sounds-0.24-candidate',
        'artifact_sha256': 'c7083b8fa01cf193db2d38b783a1c446e173250fc740846da8697891e8523324',
        # The release APK shrank from 52,813,729 bytes (0.23) because x86/x86_64 TFLite
        # libraries are no longer packaged; see releases/animal-sounds-v0.24.md.
        'apk_sha256': 'baa7d308be10303fda8b15cc53770d1a07ccfd3102e67b8a64441553bf3caf1a',
        'apk_bytes': 21660956,
        'bundle': ('Animal-Sounds-v0.24.apk', 'Animal-Sounds-v0.24.apk.sha256',
                   'badging.txt', 'signer.txt'),
        # The app listens through the microphone and keeps the audio on the phone. A file that
        # could read storage or the phone's identity is not the one that was approved.
        'refused_permissions': ('android.permission.READ_EXTERNAL_STORAGE',
                                'android.permission.WRITE_EXTERNAL_STORAGE',
                                'android.permission.READ_PHONE_STATE'),
        # No phone was used for 0.24: CI unit tests, lint, signing checks and the Android 15
        # emulator exercise (debug build; the release APK is ARM-only) are the whole record.
        'physical_device_test': False,
        'package': 'com.universalrp.animalvoice.experimental',
        'version': '0.24',
        'version_code': 24,
        'tag': 'animal-sounds-v0.24',
        'apk_name': 'Animal-Sounds-v0.24.apk',
        'title': 'விலங்கு ஒலிகள் · Animal Sounds 0.24',
        'notes': 'releases/animal-sounds-v0.24.md',
    },
}


def run(args: list[str], *, check: bool = True, stdout=None):
    result = subprocess.run(args, check=False, text=stdout is None, stdout=stdout, stderr=subprocess.PIPE)
    if check and result.returncode:
        detail = result.stderr.decode(errors='replace').strip() if isinstance(result.stderr, bytes) else result.stderr.strip()
        detail = detail or '(no stderr returned)'
        raise RuntimeError(f'Command failed ({result.returncode}): {args!r}: {detail}')
    return result


def api(repo: str, path: str):
    result = subprocess.run(['gh', 'api', f'repos/{repo}/{path}'], check=True,
                            text=True, stdout=subprocess.PIPE)
    return json.loads(result.stdout)


def validate_remote_tag(tag: str, source: str, returncode: int, stdout: str, stderr: str) -> None:
    if returncode == 0 and stdout.strip():
        entries = [line.split() for line in stdout.splitlines() if line.split()]
        matching = [entry for entry in entries if len(entry) >= 2 and entry[1] == f'refs/tags/{tag}']
        if len(matching) == 1 and matching[0][0] == source:
            return
        raise ValueError(f'Refusing existing release tag {tag}: it does not point directly at pinned source {source}')
    if returncode != 2 or stderr.strip():
        raise RuntimeError('Could not reliably determine whether the pinned source tag exists')
    # Repository policy blocks the workflow token from creating git refs. A maintainer may
    # pre-create this exact lightweight tag; all other existing refs are rejected above.


def select_existing_draft(releases: list[dict], pin: dict) -> dict | None:
    matches = [release for release in releases if release.get('tag_name') == pin['tag']]
    if len(matches) > 1:
        raise ValueError('Multiple GitHub releases exist for the candidate tag')
    if not matches:
        return None
    release = matches[0]
    if not release.get('draft') or release.get('prerelease'):
        raise ValueError('Refusing to resume a non-draft or prerelease release')
    expected_assets = sorted([pin['apk_name'], pin['apk_name'] + '.sha256'])
    actual_assets = sorted(asset.get('name', '') for asset in release.get('assets', []))
    if actual_assets != expected_assets:
        raise ValueError(f'Existing draft asset set mismatch: got {actual_assets!r}, expected {expected_assets!r}')
    return release


def verify_candidate(app: str, repo: str, work: Path) -> tuple[dict, Path, str]:
    pin = CANDIDATES[app]
    authorization = json.loads((ROOT / pin['authorization']).read_text())
    for key, expected in {
        'owner_authorized': True, 'tag': pin['tag'], 'version': pin['version'],
        'version_code': pin['version_code'], 'source': pin['source'],
        'candidate_run': pin['run'], 'artifact_id': pin['artifact_id'],
        'artifact_name': pin['artifact_name'], 'artifact_sha256': pin['artifact_sha256'],
        'signer': SIGNER,
    }.items():
        if authorization.get(key) != expected:
            raise ValueError(f'Publication authorization/pin drift for {key}: {authorization.get(key)!r}')
    # The record must say what was really done: no physical-device test for a candidate that had
    # none, and for one the owner tried on a device, a written account of that test.
    if authorization.get('physical_device_test') is not pin['physical_device_test']:
        raise ValueError('The publication record and the pin disagree on whether a physical-device test was made')
    if pin['physical_device_test'] and not str(authorization.get('physical_device_test_note', '')).strip():
        raise ValueError('A physical-device test must be described in the publication record')
    if app == 'tvguard' and authorization.get('emulator_candidate_test') is not True:
        raise ValueError('The TV candidate must retain its exact-emulator-test evidence')

    run_record = api(repo, f'actions/runs/{pin["run"]}')
    if (run_record['head_sha'], run_record['status'], run_record['conclusion'], run_record['path']) != (
            pin['source'], 'completed', 'success', pin['workflow']):
        raise ValueError('Candidate run provenance/status is not the pinned successful run')
    jobs = api(repo, f'actions/runs/{pin["run"]}/jobs')['jobs']
    matching = [job for job in jobs if job['name'] == pin['job']]
    if len(matching) != 1 or matching[0]['conclusion'] != 'success':
        raise ValueError('The pinned candidate job did not pass exactly once')
    steps = {step['name']: step['conclusion'] for step in matching[0]['steps']}
    failed = [step for step in pin['steps'] if steps.get(step) != 'success']
    if failed:
        raise ValueError('Required candidate evidence steps did not pass: ' + ', '.join(failed))

    artifact = api(repo, f'actions/artifacts/{pin["artifact_id"]}')
    expected_artifact = artifact.get('workflow_run', {})
    if (artifact.get('name'), artifact.get('expired'), artifact.get('digest'),
            expected_artifact.get('id'), expected_artifact.get('head_sha')) != (
            pin['artifact_name'], False, 'sha256:' + pin['artifact_sha256'], pin['run'], pin['source']):
        raise ValueError('Candidate artifact identity, digest, or source run changed')
    if not run_record['head_sha'] == pin['source']:
        raise ValueError('Candidate source mismatch')
    # Never publish from a source commit that has not landed on main.
    run(['git', 'merge-base', '--is-ancestor', pin['source'], 'HEAD'])

    tag_check = subprocess.run(['git', 'ls-remote', '--exit-code', '--tags', 'origin',
                                f'refs/tags/{pin["tag"]}'], text=True,
                               stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    validate_remote_tag(pin['tag'], pin['source'], tag_check.returncode,
                        tag_check.stdout, tag_check.stderr)
    existing = subprocess.run(['gh', 'api', f'repos/{repo}/releases/tags/{pin["tag"]}'],
                              text=True, stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    if existing.returncode == 0 or 'HTTP 404' not in existing.stderr:
        raise ValueError('Release tag lookup was not a clean not-found; refusing to publish')

    archive_path = work / 'candidate-artifact.zip'
    with archive_path.open('wb') as output:
        run(['gh', 'api', f'repos/{repo}/actions/artifacts/{pin["artifact_id"]}/zip'], stdout=output)
    archive_sha = hashlib.sha256(archive_path.read_bytes()).hexdigest()
    if archive_sha != pin['artifact_sha256']:
        raise ValueError('Downloaded candidate artifact archive SHA-256 mismatch')

    apk_bytes, receipt = None, None
    with zipfile.ZipFile(archive_path) as archive:
        members = [name for name in archive.namelist() if not name.endswith('/')]
        by_name = {Path(name).name: name for name in members}
        if app == 'radio134':
            if members != [pin['apk_name']]:
                raise ValueError('Radio artifact must contain exactly the pinned release APK')
            apk_bytes = archive.read(members[0])
        elif app == 'radio135':
            if members != [pin['apk_name']]:
                raise ValueError('Radio artifact must contain exactly the pinned release APK')
            apk_bytes = archive.read(members[0])
        elif app == 'appdisabler':
            apks = [name for name in members if name.lower().endswith('.apk')]
            if len(apks) != 1 or len(members) != 1:
                raise ValueError('Disabler artifact must contain exactly the pinned release APK')
            apk_bytes = archive.read(apks[0])
        elif app == 'liveguard321':
            release = 'release/' + pin['apk_name']
            debug = 'debug/CleanSweep-v3.21-debug.apk'
            if sorted(members) != sorted([release, debug, release + '.sha256', debug + '.sha256']):
                raise ValueError('Unexpected Live Guard artifact layout')
            apk_bytes = archive.read(release)
            if archive.read(release + '.sha256').decode().split() != [pin['apk_sha256'], 'cleaner/build/outputs/apk/' + release]:
                raise ValueError('Unexpected release digest record')
        elif 'bundle' in pin:
            if set(by_name) != set(pin['bundle']) or len(members) != len(pin['bundle']):
                raise ValueError('Candidate artifact contents differ from the pinned bundle')
            apk_bytes = archive.read(by_name[pin['apk_name']])
            listed = archive.read(by_name[pin['apk_name'] + '.sha256']).decode().split()
            if listed != [pin['apk_sha256'], pin['apk_name']]:
                raise ValueError('The checksum line in the candidate artifact names a different APK')
        else:
            candidate_file = pin['candidate_file']
            expected = {candidate_file + '.apk', candidate_file + '.sha256', 'verification.json'}
            if set(by_name) != expected or len(members) != len(expected):
                raise ValueError('TV artifact contents differ from the exact candidate receipt bundle')
            apk_bytes = archive.read(by_name[candidate_file + '.apk'])
            listed_sha = archive.read(by_name[candidate_file + '.sha256']).decode().split()[0]
            receipt = json.loads(archive.read(by_name['verification.json']))
            receipt_pins = {
                'package': pin['package'], 'versionName': pin['version'],
                'versionCode': pin['version_code'],
                'sourceCommit': pin['source'], 'workflowRun': str(pin['run']),
                'exactCandidateInstalledAndTested': True, 'published': False,
            }
            receipt_mismatches = [
                f'{key}: got {receipt.get(key)!r}, expected {expected!r}'
                for key, expected in receipt_pins.items() if receipt.get(key) != expected
            ]
            # A receipt that names a signer must name the pinned one. A receipt
            # that does not (the Disabler signed-TV lane never wrote the field)
            # is still bound below by apksigner verification of the extracted
            # APK against SIGNER, which is the authoritative check.
            if 'signerSha256' in receipt and receipt['signerSha256'] != SIGNER:
                receipt_mismatches.append(
                    f"signerSha256: got {receipt['signerSha256']!r}, expected {SIGNER!r}")
            if receipt_mismatches:
                raise ValueError('TV candidate receipt mismatch: ' + '; '.join(receipt_mismatches))
            if listed_sha != receipt.get('apkSha256') or len(apk_bytes) != receipt.get('apkBytes'):
                raise ValueError('TV candidate member bytes do not match the included receipt')
            if pin['apk_sha256'] is not None and listed_sha != pin['apk_sha256']:
                raise ValueError('TV candidate receipt names a different APK than the publication pin')
            pin['apk_sha256'] = listed_sha
            pin['apk_bytes'] = len(apk_bytes)

    apk_sha = hashlib.sha256(apk_bytes).hexdigest()
    if pin['apk_sha256'] is not None and apk_sha != pin['apk_sha256']:
        raise ValueError('APK SHA-256 does not match the immutable publication pin')
    if pin['apk_bytes'] is not None and len(apk_bytes) != pin['apk_bytes']:
        raise ValueError('APK length does not match the immutable publication pin')
    if len(apk_bytes) <= 0:
        raise ValueError('Empty candidate APK')

    apk_path = work / pin['apk_name']
    apk_path.write_bytes(apk_bytes)
    tools_root = Path(os.environ.get('ANDROID_HOME', '/usr/local/lib/android/sdk')) / 'build-tools'
    tool_dirs = sorted(path for path in tools_root.glob('*') if path.is_dir())
    if not tool_dirs:
        raise FileNotFoundError('Android build-tools are unavailable')
    tools = tool_dirs[-1]
    aapt = tools / 'aapt'
    apksigner = tools / 'apksigner'
    if not aapt.is_file() or not apksigner.is_file():
        raise FileNotFoundError('aapt/apksigner are unavailable')
    badging = subprocess.run([str(aapt), 'dump', 'badging', str(apk_path)], check=True,
                             text=True, stdout=subprocess.PIPE).stdout
    expected_badging = (f"package: name='{pin['package']}' versionCode='{pin['version_code']}' "
                        f"versionName='{pin['version']}'")
    if expected_badging not in badging or 'application-debuggable' in badging:
        raise ValueError('APK package/version/debuggable identity mismatch')
    for permission in pin.get('refused_permissions', ()):
        if f"name='{permission}'" in badging:
            raise ValueError(f'APK carries a permission this publication refuses: {permission}')
    signer_text = subprocess.run([str(apksigner), 'verify', '--print-certs', str(apk_path)], check=True,
                                 text=True, stdout=subprocess.PIPE).stdout
    signer_matches = {value.replace(':', '').lower() for value in re.findall(
        r'certificate SHA-256 digest:\s*([a-fA-F0-9:]+)', signer_text)}
    if signer_matches != {SIGNER}:
        raise ValueError('APK signature does not match the pinned fresh-install signer')
    if apk_sha != hashlib.sha256(apk_path.read_bytes()).hexdigest():
        raise ValueError('Staged APK bytes changed during verification')
    if app == 'liveguard321':
        prior = json.loads((ROOT / 'docs/live-guard-3.19-publication-receipt.json').read_text())
        run(['gh', 'release', 'download', prior['tag'], '--repo', repo, '--dir', str(work), '--pattern', 'CleanSweep-v3.19.apk'])
        previous = work / 'CleanSweep-v3.19.apk'
        if hashlib.sha256(previous.read_bytes()).hexdigest() != prior['apk_sha256']:
            raise ValueError('Prior Live Guard APK digest mismatch')
        for name, apk in [('previous', previous), ('candidate', apk_path)]:
            with (work / name).open('wb') as out:
                run([str(tools / 'aapt2'), 'dump', 'badging', str(apk)], stdout=out)
        result = subprocess.check_output(['python3', str(ROOT / 'tools/verify_release_permission_delta.py'),
            '--previous-badging', str(work / 'previous'), '--candidate-badging', str(work / 'candidate')], text=True)
        if 'EVIDENCE-REQUIRED: no' not in result.splitlines():
            raise ValueError('Permission change needs device evidence')
    return pin, apk_path, apk_sha


def publish(app: str, *, publish_release: bool):
    if os.environ.get('GITHUB_REF') != 'refs/heads/main':
        raise ValueError('Candidate verification/publication may only be dispatched from main')
    repo = os.environ['GH_REPO']
    work = Path(tempfile.mkdtemp(prefix='rp-approved-candidate-'))
    pin, apk_path, apk_sha = verify_candidate(app, repo, work)
    print(f"Verified pinned candidate: {pin['title']}\nAPK: {apk_path.name}\n"
          f"Bytes: {pin['apk_bytes']:,}\nSHA-256: {apk_sha}\n")
    if not publish_release:
        print('Verification-only run: no tag or release was created.')
        return
    drafts = api(repo, 'releases?per_page=100')
    draft = select_existing_draft(drafts, pin)
    if draft is None:
        notes = ROOT / pin['notes']
        if not notes.is_file():
            raise FileNotFoundError('Reviewed release notes are missing')
        checksum_path = work / (pin['apk_name'] + '.sha256')
        checksum_path.write_text(f'{apk_sha}  {pin["apk_name"]}\n')
        run(['gh', 'release', 'create', pin['tag'], str(apk_path), str(checksum_path),
             '--repo', repo, '--draft', '--verify-tag',
             '--title', pin['title'], '--notes-file', str(notes)])
        # Release-by-tag does not return drafts, but the release listing does.
        drafts = api(repo, 'releases?per_page=100')
        draft = select_existing_draft(drafts, pin)
        if draft is None:
            raise ValueError('Draft release was not visible after creation')

    staged = work / 'public-check'
    staged.mkdir()
    run(['gh', 'release', 'download', pin['tag'], '--repo', repo,
         '--pattern', pin['apk_name'], '--dir', str(staged)])
    public_apk = staged / pin['apk_name']
    if hashlib.sha256(public_apk.read_bytes()).hexdigest() != apk_sha:
        raise ValueError('Draft release download differs from the verified candidate APK')

    # GitHub CLI's --latest is a one-way flag; pass the REST API's explicit string enum
    # so publishing this app does not displace an unrelated repository-wide Latest release.
    run(['gh', 'api', '--method', 'PATCH',
         f'repos/{repo}/releases/{draft["id"]}',
         '-F', 'draft=false', '-f', 'make_latest=false'])
    release = None
    for attempt in range(8):
        release = api(repo, f'releases/tags/{pin["tag"]}')
        assets = [asset for asset in release.get('assets', []) if asset.get('name') == pin['apk_name']]
        if len(assets) == 1 and assets[0].get('digest') == 'sha256:' + apk_sha:
            break
        if attempt == 7:
            raise ValueError('Published GitHub asset metadata did not match the exact candidate')
        time.sleep(5)
    if release['draft'] or release['prerelease']:
        raise ValueError('Release was not published as a stable GitHub release')
    asset = assets[0]
    summary = (
        f"Published {pin['title']}\n\n"
        f"- Tag: `{pin['tag']}`\n"
        f"- Source: `{pin['source']}`\n"
        f"- Candidate run: [{pin['run']}](https://github.com/{repo}/actions/runs/{pin['run']})\n"
        f"- Asset: `{pin['apk_name']}` ({asset['size']:,} bytes)\n"
        f"- SHA-256: `{apk_sha}`\n"
        + ("- Physical-device test: "
           + pin.get('device_summary', 'the owner installed this candidate on one TV; see the release notes.') + "\n"
           if pin['physical_device_test'] else
           "- Physical-device test: not performed for these exact APK bytes.\n") +
        f"- Release: {release['html_url']}\n"
    )
    summary_path = os.environ.get('GITHUB_STEP_SUMMARY')
    if summary_path:
        with open(summary_path, 'a', encoding='utf-8') as output:
            output.write(summary)
    print(summary)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--app', choices=tuple(CANDIDATES), required=True)
    parser.add_argument('--publish', action='store_true',
                        help='Create and publish the stable GitHub release (otherwise verify only)')
    args = parser.parse_args()
    try:
        publish(args.app, publish_release=args.publish)
    except Exception as error:
        print(f'::error title=Candidate publication refused::{error}', file=sys.stderr)
        raise


if __name__ == '__main__':
    main()
