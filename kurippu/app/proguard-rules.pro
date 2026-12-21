# Kurippu R8 rules — deliberately narrow, same precedent as voicenotes/proguard-rules.pro.
#
# The single launcher Activity is manifest-referenced, and every library
# Kurippu uses (AndroidX, Compose) publishes its own consumer rules, so no
# keeps are needed today. Add a rule only when a minified-release regression
# is proven; crash stack traces can be retraced with the mapping.txt that
# R8 emits next to the release APK.
