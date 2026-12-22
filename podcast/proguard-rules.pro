# Tamil Podcast Player R8 rules - deliberately narrow, same precedent as
# kurippu/app/proguard-rules.pro, voicenotes/proguard-rules.pro,
# launcher/proguard-rules.pro and announcer/proguard-rules.pro.
#
# Activities/services are manifest-referenced, and every library this app
# uses (AndroidX, Compose, OkHttp, :shared) publishes its own consumer
# rules or is plain Kotlin, so no keeps are needed today. Surveyed when
# minify was enabled: no reflection, resource-by-name lookup
# (getIdentifier), JNI, serialization or ServiceLoader surface in the app
# or :shared sources. Add a rule only when a minified-release regression
# is proven; crash stack traces can be retraced with the mapping.txt
# that R8 emits next to the release APK.
