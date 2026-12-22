# Ramesh Radio R8 rules - deliberately narrow, same precedent as
# kurippu/app/proguard-rules.pro, voicenotes/proguard-rules.pro,
# launcher/proguard-rules.pro, announcer/proguard-rules.pro,
# podcast/proguard-rules.pro, tamilanstore/proguard-rules.pro and
# expensetracker/proguard-rules.pro.
#
# Activities/services (incl. the Media3 MediaSessionService) are
# manifest-referenced, and every library this app uses (AndroidX,
# Compose, Media3 ExoPlayer/HLS/session, OkHttp, :shared) publishes its
# own consumer rules - Media3's cover its builders and session plumbing,
# and this app constructs players directly with the default renderers.
# Surveyed when minify was enabled: no reflection, resource-by-name
# lookup (getIdentifier), JNI, serialization or ServiceLoader surface in
# the app or :shared sources. Add a rule only when a minified-release
# regression is proven; crash stack traces can be retraced with the
# mapping.txt that R8 emits next to the release APK.
