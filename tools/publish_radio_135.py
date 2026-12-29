#!/usr/bin/env python3
"""Promote only the owner-authorized Ramesh Radio 1.35 signed candidate."""
import argparse
import publish_approved_tv_candidates as publisher

PIN = {'apk_bytes': 2774741,
 'apk_name': 'Ramesh-Radio-v1.35.apk',
 'apk_sha256': 'f27eb7adb96dc356e63a951e2500a6ddfd8f8c10838bf607b5910f59e578c0f4',
 'artifact_id': 18171156313,
 'artifact_name': 'Ramesh-Radio-1.35-signed-candidate',
 'artifact_sha256': '269f3c1687ac0dad445c6cd2c46c433b961bfed4ecefeb1dff5a43e2fd4fd352',
 'authorization': 'docs/ramesh-radio-v1.35-publication-authorization.json',
 'device_summary': 'No physical-device test of the 1.35 candidate was made before publication. '
                   'The owner instructed publishing everywhere after the four verified radio '
                   'fixes were merged and CI verified the same-source build (unit tests, '
                   'release lint, signed assembly, signer and permission-delta checks in '
                   'the candidate run); the installed file hash was not independently measured.',
 'job': 'verify',
 'notes': 'releases/ramesh-radio-v1.35.md',
 'package': 'com.universalrp.tamilnadufm',
 'physical_device_test': False,
 'run': 52581734839,
 'source': 'afb0072ffad849d8004e461b507a08fe14fea954',
 'steps': ['Source, localization and regressions',
           'Debug JVM tests, release lint and signed APK',
           'Verify immutable phone-test artifact'],
 'tag': 'ramesh-radio-v1.35',
 'title': 'Ramesh Radio 1.35',
 'version': '1.35',
 'version_code': 35,
 'workflow': '.github/workflows/radio-candidate.yml'}

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--publish', action='store_true')
    args = parser.parse_args()
    publisher.CANDIDATES['radio135'] = PIN
    publisher.publish('radio135', publish_release=args.publish)

if __name__ == '__main__':
    main()
