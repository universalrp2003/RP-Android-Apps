# Candidate build digests

One section per candidate build run, newest first. Written by
`.github/workflows/build-apk.yml` (step "Record candidate APK digests") through
`tools/merge_candidate_digests.py`, which appends a run's rows and replaces only that run's
own previous section, and prunes older ones past the newest 8 — a pruned run's rows
stay in that run's job summary and its APK sidecars. The appdisabler candidate
workflow records its own APK digest in a separate single-run file and does not touch this one.

These are candidate build outputs. GitHub publication and Play Protect approval are separate
claims; a published release carries GitHub's own asset digests in
`docs/published-release-digests.md`, with the receipt beside it.

## Run 53146348607 · 2027-01-01T13:49:43Z

<!-- candidate-run: 53146348607 -->

- Source commit: 6dd37f6a5b4752aa01b4b39f65aa2f49c7c83d28
- Ref: refs/heads/arena/233b3f8b-rp-android-apps
- Apps built in this run: cleaner radio equalizer vocalremover
- Note: candidate build output only. GitHub publication is not Play Protect approval.

| File | Bytes | SHA-256 |
| --- | --- | --- |
| `announcer/build/outputs/apk/debug/announcer-debug.apk` | 10712749 | `e9af37dfaee7174075555cdde3fe8cc81f7c59781f3a8b08b424ca61f1b80ded` |
| `cleaner/build/outputs/apk/debug/CleanSweep-v3.24-debug.apk` | 22059766 | `98177aea45a57e24bb0354e1e16e5bed37461cbea9ee02474566de355c768302` |
| `cleaner/build/outputs/apk/release/CleanSweep-v3.24.apk` | 2924420 | `fa7bf9866888b11ae1ca04dea1565dc61a07677758ce4cc40f1b7fd9dad2ebde` |
| `dailyvault/build/outputs/apk/debug/dailyvault-debug.apk` | 18819318 | `acb88bb7c649d69a63754c98b304a7b2b4db4f712579c6c7cbb8e64d5455ae3e` |
| `equalizer/build/outputs/apk/debug/PulseEQ-v1.15-debug.apk` | 17933317 | `e549db66dde3685c9fea1cb19769c11f1dc9280bd90789de93d17ea83f0573a1` |
| `equalizer/build/outputs/apk/release/PulseEQ-v1.15.apk` | 1449946 | `2d6a647cb1ecf69dbe4f1d4794479e9f90f462b01274f590b06503792cdc28ba` |
| `expensetracker/build/outputs/apk/debug/expensetracker-debug.apk` | 17809334 | `03a6c63ab098be5fa4bfc463ffaf3418c124c5043592edc9ef2acf60a329c0a0` |
| `expensetracker/build/outputs/apk/release/Expense-Tracker-v1.2.apk` | 1015248 | `df4744e56975625f7bc16bc3cda5ea6f7519888c581c07e1e489afeef1690be5` |
| `launcher/build/outputs/apk/debug/launcher-debug.apk` | 18595327 | `e1ae843d9f5cf637ebc1f68a7ea4ece9a29213afab876d5ffce8d2395e0debc6` |
| `launcher/build/outputs/apk/release/launcher-release.apk` | 1093887 | `7c36babfbed1a48b2904471ee97bf53d241327667c1cf9554ce7d2f3f25b2548` |
| `oorarivippu/build/outputs/apk/debug/oorarivippu-debug.apk` | 18813423 | `4196ee480bed0487c618c331b8553b3d4717edf58af314b7301dfdb4e42eee65` |
| `podcast/build/outputs/apk/debug/podcast-debug.apk` | 18655219 | `5cd661344bca70a65cfb4e1d13279b2c6411f425357909664cfd96e421482849` |
| `podcast/build/outputs/apk/release/podcast-release.apk` | 1430592 | `38671c91f1b90ac628ecd196beb80a6c7eef3228f4acedda53a9b05758e79cd5` |
| `radio/build/outputs/apk/debug/Ramesh-Radio-v1.35-debug.apk` | 21843571 | `8d99dd87f649e1c6b41f0c206489a615bc994983caf573eb4ac9ccee36c2cdb9` |
| `radio/build/outputs/apk/release/Ramesh-Radio-v1.35.apk` | 2774741 | `a76925ebea3c20c021cbe26924d9479c16109457129bc509043b767ee87d235b` |
| `smsguard/build/outputs/apk/debug/smsguard-debug.apk` | 18853962 | `bf3a6f0d3aa49c0208a762a6a4f50c39ef5bc5a154501242d638e8dd1a7d2f1b` |
| `speechengine/build/outputs/apk/debug/speechengine-debug.apk` | 38278164 | `e66948ff494a68845a31882697ce3cce892cb988ec50fbda77fc8a5a554f0110` |
| `tamilanstore/build/outputs/apk/debug/tamilanstore-debug.apk` | 18234465 | `306df499674a742f01c03eeac95111d91e40565376a4fa3aab3c66e7520c2dc4` |
| `vasanthi/build/outputs/apk/debug/vasanthi-debug.apk` | 57133458 | `ef0d00b5e4f7e821b856c49746f07d96ab58736da208876e6ead0075fa54d896` |
| `vasanthi/build/outputs/apk/release/Vasanthi-AI-v1.1.7.apk` | 38508151 | `f46a39b160f94f46d676cae75325535d5e02859360eaa4c1866fb538fb70b2aa` |
| `vocalremover/build/outputs/apk/debug/RP-Vocal-Remover-Studio-v0.1.17-debug.apk` | 84227970 | `6607337dd63306e9cb470c90da42f610033c62ff9b8757f9c675189ac5650a0c` |
| `vocalremover/build/outputs/apk/release/RP-Vocal-Remover-Studio-v0.1.17.apk` | 22774010 | `a3c10631e294ee21802e01bd7b8e800551dd9df1f431e5f317a46865d742b6be` |
| `voiceengine/build/outputs/apk/debug/voiceengine-debug.apk` | 37757147 | `b3d45f2a74c449f776a6a3b870f8f8f48a06b1af711907a1cdba7231dcb472a2` |
| `voicenotes/build/outputs/apk/debug/voicenotes-debug.apk` | 18998186 | `b30dd6edca4004ba985153a8dfb8c129dd0bd8d66034ba0b362094726821ae6e` |
| `voicenotes/build/outputs/apk/release/Voice-Notes-v1.3.5.apk` | 1952870 | `13f165301151c2de7b5ff4f828ba86a5538acd942c9b576860159f11ec1044ed` |
| `cleaner/build/outputs/bundle/release/CleanSweep-v3.24.aab` | 6979573 | `6e3c53fab9bc63304ce5c1d451a1c5c47441b5293d82bc330b35c029d72823dd` |
| `equalizer/build/outputs/bundle/release/PulseEQ-v1.15.aab` | 3412024 | `282674cee7eac77303e0657491067a0c055478f8cac8069df3abb3364879159f` |
| `radio/build/outputs/bundle/release/Ramesh-Radio-v1.35.aab` | 6505878 | `15c8efc35529fd9acceb8486d502a5cd10c5628703a7a8f8154c7f062d451421` |

## Run 53127856693 · 2027-01-01T11:14:12Z

<!-- candidate-run: 53127856693 -->

- Source commit: efc2443eae169b5373f879dc4d48d022aa7b31cd
- Ref: refs/heads/arena/fc9b1ed2-rp-android-apps
- Apps built in this run: cleaner radio equalizer vocalremover
- Note: candidate build output only. GitHub publication is not Play Protect approval.

| File | Bytes | SHA-256 |
| --- | --- | --- |
| `announcer/build/outputs/apk/debug/announcer-debug.apk` | 10712749 | `e9af37dfaee7174075555cdde3fe8cc81f7c59781f3a8b08b424ca61f1b80ded` |
| `cleaner/build/outputs/apk/debug/CleanSweep-v3.24-debug.apk` | 22059618 | `d5cf8b877c8bdba57bd6036f2a809e978d9e45fb2f2b90b60ba66a4c74260666` |
| `cleaner/build/outputs/apk/release/CleanSweep-v3.24.apk` | 2924144 | `2cb10aaad0666022d340bc705f2b7d9bda1f536845d509933151d6c0700cc00d` |
| `dailyvault/build/outputs/apk/debug/dailyvault-debug.apk` | 18819318 | `01f32a95e610fd0a753f69e57f24a2eb3d1120a9b5aaa19341b46e2a6d38c18d` |
| `equalizer/build/outputs/apk/debug/PulseEQ-v1.15-debug.apk` | 17933317 | `dca3d93b773626ad4f60508391a86a31d61f869047622921649cf354fa595786` |
| `equalizer/build/outputs/apk/release/PulseEQ-v1.15.apk` | 1449946 | `909e184183e89fba7194039fb41320e3e0db5935ed3bffe565e8acd144905f74` |
| `expensetracker/build/outputs/apk/debug/expensetracker-debug.apk` | 17809334 | `67fca80894b0c14c620685b12fe7c547c5736c3fccf14c1ef6571ef466ebcce0` |
| `expensetracker/build/outputs/apk/release/Expense-Tracker-v1.2.apk` | 1015248 | `3451fb3a97feea52037765ce26434466c0de08550e8c62c26bfffa0a33cc9658` |
| `launcher/build/outputs/apk/debug/launcher-debug.apk` | 18578943 | `ffa929692c8ac43a32c12cf2c9a63e1037adaf19b37d2165588a7dcb984ac4cc` |
| `launcher/build/outputs/apk/release/launcher-release.apk` | 1093887 | `bc580c7ebf61e977055db8fffc978d247a374ac87fb257565a12a3814be25404` |
| `oorarivippu/build/outputs/apk/debug/oorarivippu-debug.apk` | 18813423 | `c16a0881e4ebf1db3877ffd80ac0a18ad789ae7bd99faec2b1799ce192f399fb` |
| `podcast/build/outputs/apk/debug/podcast-debug.apk` | 18655219 | `93bd40ac449dd956cb2843d1a7cc61c091c955738e0f3c14c70c8f355ede6ca9` |
| `podcast/build/outputs/apk/release/podcast-release.apk` | 1430592 | `ac163eb77fa9f275a5717c414aff419b0c13cc840879782ca5b2a1484f53ecd0` |
| `radio/build/outputs/apk/debug/Ramesh-Radio-v1.35-debug.apk` | 21843571 | `7643d3b973e2e52727ebc91155a60c7f9aa8b6b4525206f944eb87831f6acc54` |
| `radio/build/outputs/apk/release/Ramesh-Radio-v1.35.apk` | 2774741 | `9eb2cc44c50aa8a153f7eadb1ebe23da8d58e93d51972344246ddc67be045d05` |
| `smsguard/build/outputs/apk/debug/smsguard-debug.apk` | 18853962 | `5772c641aa6cede9a469cf33c834fc08a02d27f1c85846caffdbe07b5f28765e` |
| `speechengine/build/outputs/apk/debug/speechengine-debug.apk` | 38278164 | `e66948ff494a68845a31882697ce3cce892cb988ec50fbda77fc8a5a554f0110` |
| `tamilanstore/build/outputs/apk/debug/tamilanstore-debug.apk` | 18234073 | `eb52fb670b17459ba9697a9385a3c01b8aa771f560f82931bca9fb6335f8c513` |
| `vasanthi/build/outputs/apk/debug/vasanthi-debug.apk` | 57133458 | `a120dfd6e0a50214a31de5b54e5367f6358a8a8d77f9cb8275763175cd757a3c` |
| `vasanthi/build/outputs/apk/release/Vasanthi-AI-v1.1.7.apk` | 38508151 | `26e8a41b180ad40b721848cc2f8dd7470184aefaaf6e3733ded793c8880b573d` |
| `vocalremover/build/outputs/apk/debug/RP-Vocal-Remover-Studio-v0.1.17-debug.apk` | 84227682 | `8eb1f87daf1decacade4d821edfa7216652bac3f1419367af81858e8290fb681` |
| `vocalremover/build/outputs/apk/release/RP-Vocal-Remover-Studio-v0.1.17.apk` | 22773766 | `8056bc8c1eb2648d7068d5e415514368848a99ef7dd49f166044eeb9e1692666` |
| `voiceengine/build/outputs/apk/debug/voiceengine-debug.apk` | 37757147 | `b3d45f2a74c449f776a6a3b870f8f8f48a06b1af711907a1cdba7231dcb472a2` |
| `voicenotes/build/outputs/apk/debug/voicenotes-debug.apk` | 18998186 | `c38bbdb8a5c36ad3eab94f4fb2ed15509ef67335beee6be08d5048f5dc9633c9` |
| `voicenotes/build/outputs/apk/release/Voice-Notes-v1.3.5.apk` | 1952870 | `8c8dcd79fdf017d2c38375ee06d91c2001ea659426f0d1f6405381c83c1f7859` |
| `cleaner/build/outputs/bundle/release/CleanSweep-v3.24.aab` | 6979265 | `21f99ce512dbeceab214634eba0f7452e3dc710a160c2fa5fccea195e32a8cb4` |
| `equalizer/build/outputs/bundle/release/PulseEQ-v1.15.aab` | 3411857 | `d23443753bb48d7ba221a1ac4ba3afca016d272b9abf1b666aea4471d6eb9144` |
| `radio/build/outputs/bundle/release/Ramesh-Radio-v1.35.aab` | 6505620 | `0324dc8e2a6702ec72b5f4622c71f6d8cdc5788ecd0c22c9ed786e4f60ccbae3` |

## Run 53117550207 · 2027-01-01T09:25:47Z

<!-- candidate-run: 53117550207 -->

- Source commit: d908f7216d9768c927afdd7c7c277ac899b8b3a9
- Ref: refs/heads/arena/fc9b1ed2-rp-android-apps
- Apps built in this run: cleaner radio equalizer vocalremover
- Note: candidate build output only. GitHub publication is not Play Protect approval.
- Note: recorded by this step before it appended; converted on the next write.

| File | Bytes | SHA-256 |
| --- | --- | --- |
| `announcer/build/outputs/apk/debug/announcer-debug.apk` | 10712749 | `e9af37dfaee7174075555cdde3fe8cc81f7c59781f3a8b08b424ca61f1b80ded` |
| `cleaner/build/outputs/apk/debug/CleanSweep-v3.23-debug.apk` | 22058610 | `88e6b647d9ec9bb76b53bb5a008d7eb80561343440e9cbf06e2434c52e189ecd` |
| `cleaner/build/outputs/apk/release/CleanSweep-v3.23.apk` | 2923752 | `bda0f2e8055e003778bd5dc062f82f70bb37ae5b33b4e5a536025489f0952bff` |
| `dailyvault/build/outputs/apk/debug/dailyvault-debug.apk` | 18819318 | `32fdd142439da4c5aa34ed2f1fdbd15f7f016982da8309f24c9bcd2772ab30b9` |
| `equalizer/build/outputs/apk/debug/PulseEQ-v1.15-debug.apk` | 17933317 | `6247cce3a4b8d7d566efb3a5494d35ba7661b04b9ffb1a91461467c998cc0e57` |
| `equalizer/build/outputs/apk/release/PulseEQ-v1.15.apk` | 1449946 | `ae99cf64f6128a8a6495be2d4b81024c5f44868f553ca604d608d86c903aaab6` |
| `expensetracker/build/outputs/apk/debug/expensetracker-debug.apk` | 17809334 | `ff7db12accd92e3f3bcb38ce201ce0ee7de38119abc82e8ba2bc7c0c6a1bbcad` |
| `expensetracker/build/outputs/apk/release/Expense-Tracker-v1.2.apk` | 1015248 | `0195695c776c3a550e36c50541dd3f7acfca7729504cd1dff67adf34393a47a9` |
| `launcher/build/outputs/apk/debug/launcher-debug.apk` | 18578943 | `426b40e20c02669e3a73f2cad23c8695d4799dc89bcd35b5eb5ec446545a90df` |
| `launcher/build/outputs/apk/release/launcher-release.apk` | 1093887 | `00e0e137ef3f5179648a8c932f83f7417f3205fbf52a96ea23fff620b58bbd54` |
| `oorarivippu/build/outputs/apk/debug/oorarivippu-debug.apk` | 18813423 | `3a47521faa94fd8569cbec5084fd8f26979e1df9c1dece72b426100bf3dab067` |
| `podcast/build/outputs/apk/debug/podcast-debug.apk` | 18655219 | `1485eddb39910d507166d0b95fa975b4b8b8e7d33f40512bfc01440d095a5051` |
| `podcast/build/outputs/apk/release/podcast-release.apk` | 1430592 | `a481833d64c2abb5e9d6a98cf14703d4ccca02ddfda0cd375df9d602140272ec` |
| `radio/build/outputs/apk/debug/Ramesh-Radio-v1.35-debug.apk` | 21843571 | `8b46d479ce8f345b0a3959aa1dddc3a9dea8fbac27d0a3ea9af7bb6b3e324fbf` |
| `radio/build/outputs/apk/release/Ramesh-Radio-v1.35.apk` | 2774741 | `8fc1a295f2c980e92c63968700dd9c206f0c07c4e979f42feac982786116d54f` |
| `smsguard/build/outputs/apk/debug/smsguard-debug.apk` | 18853962 | `9b484709215ad30fc83f09f4161e4776b330476886eeda4bdc81156d7d78ed49` |
| `speechengine/build/outputs/apk/debug/speechengine-debug.apk` | 38278164 | `e66948ff494a68845a31882697ce3cce892cb988ec50fbda77fc8a5a554f0110` |
| `tamilanstore/build/outputs/apk/debug/tamilanstore-debug.apk` | 18234141 | `9f22b51ebcc69b1c0237bf7888736e1bc2a92e1578828658b72a69c73ed92fb5` |
| `vasanthi/build/outputs/apk/debug/vasanthi-debug.apk` | 57133458 | `8778ded54824e2407fc9e38ff8ce859ae46057b21c759dad5ba4d40369929137` |
| `vasanthi/build/outputs/apk/release/Vasanthi-AI-v1.1.7.apk` | 38508151 | `577724ea6f8804bfc4152c778076cd419f16305c493f815381abbb7473a7fee0` |
| `vocalremover/build/outputs/apk/debug/RP-Vocal-Remover-Studio-v0.1.17-debug.apk` | 84227682 | `fc6a69bec2a1d70c81b7d952117a20a800bc2f5685a6449213ec3ad17f70f1d2` |
| `vocalremover/build/outputs/apk/release/RP-Vocal-Remover-Studio-v0.1.17.apk` | 22773762 | `73a545500b11cb4e7029ecd919f1a43c9d18ce2bc192e58bd4133eb106874499` |
| `voiceengine/build/outputs/apk/debug/voiceengine-debug.apk` | 37757147 | `b3d45f2a74c449f776a6a3b870f8f8f48a06b1af711907a1cdba7231dcb472a2` |
| `voicenotes/build/outputs/apk/debug/voicenotes-debug.apk` | 18998186 | `e2c8bc91f8fb9f5019cf7063575cc662299c9b4ab2a5cb77188ab6ccf4ac6a6d` |
| `voicenotes/build/outputs/apk/release/Voice-Notes-v1.3.5.apk` | 1952870 | `7ff3a0a384d35b2f10175dc78cd54dad98b595453b0a8106158e466f789c3469` |
| `cleaner/build/outputs/bundle/release/CleanSweep-v3.23.aab` | 6977168 | `6bebed126118cfa7f9fd7b3fc0fcee4e487bd4aa81d6082f65a76360e45a884d` |
| `equalizer/build/outputs/bundle/release/PulseEQ-v1.15.aab` | 3411853 | `09d29541da2a807451fb720b91dc284cf0cd8c5177d7e7584fd63c1b6094ecbd` |
| `radio/build/outputs/bundle/release/Ramesh-Radio-v1.35.aab` | 6505606 | `1cf3a17edc1ff1ad39d4f028060c3f304ea793284f73c4e861e6efb2ec75e9d8` |
