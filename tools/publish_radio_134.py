#!/usr/bin/env python3
"""Promote only the owner-authorized Ramesh Radio 1.34 signed candidate."""
import argparse
import publish_approved_tv_candidates as publisher

PIN = {'apk_bytes': 15248932,
 'apk_name': 'Ramesh-Radio-v1.34.apk',
 'apk_sha256': '1080eda0fe507e9147a24a01c119e1af21882175a853c836dc810b42bad8d774',
 'artifact_id': 17359808747,
 'artifact_name': 'Ramesh-Radio-1.34-signed-candidate',
 'artifact_sha256': 'b236c19a0dda873b23e28bfd6ace885575439bbcc7a4904bce97d65d71acd7e1',
 'authorization': 'docs/ramesh-radio-v1.34-publication-authorization.json',
 'device_summary': 'Owner reported version 1.34 works on one phone; installed APK bytes were not '
                   'independently hash-matched.',
 'job': 'verify',
 'notes': 'releases/ramesh-radio-v1.34.md',
 'package': 'com.universalrp.tamilnadufm',
 'physical_device_test': True,
 'run': 50612027293,
 'source': '7c44e5bcea01ff9de47fbd569c3506da3d9024bf',
 'steps': ['Source, localization and regressions',
           'Both JVM variants, release lint and signed APK',
           'Verify immutable phone-test artifact'],
 'tag': 'ramesh-radio-v1.34',
 'title': 'Ramesh Radio 1.34',
 'version': '1.34',
 'version_code': 34,
 'workflow': '.github/workflows/radio-candidate.yml'}

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--publish', action='store_true')
    args = parser.parse_args()
    publisher.CANDIDATES['radio134'] = PIN
    publisher.publish('radio134', publish_release=args.publish)

if __name__ == '__main__':
    main()
