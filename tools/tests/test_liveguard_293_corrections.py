import unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]
SRC=ROOT/'cleaner/src/main/java/com/universalrp/cleansweep'
class LiveGuard293Corrections(unittest.TestCase):
    def test_dbm_with_measurement_kind_and_visible_estimate(self):
        s=(SRC/'ui/HomeScreen.kt').read_text()
        self.assertIn('percent(mobile?.signalDbm, mobile?.signalKind)',s)
        self.assertIn('if (percent != null) Text("≈$percent%"',s)
        self.assertIn('SubscriptionSignalReader.read(context, tm, activeSimCount, reportedCells)',(SRC/'data/MobileNet.kt').read_text())
        self.assertIn('SimSignalPolicy.percent(it.first, it.second)',(SRC/'data/SubscriptionSignalReader.kt').read_text())
    def test_liveguard_only_about_filter_is_used(self):
        s=(SRC/'ui/AboutScreen.kt').read_text()
        self.assertIn('LiveGuardAboutPolicy.projectLinks',s)
        self.assertIn('LiveGuardAboutPolicy.releaseLinks',s)
        self.assertIn('Legacy Mirror Repository',(ROOT/'shared/src/main/java/com/universalrp/updates/SisterApps.kt').read_text())
    def test_manual_refresh_is_workmanaged_not_receiver_fetch(self):
        s=(SRC/'widget/CleanSweepWidget.kt').read_text()
        self.assertIn('WeatherWatchWorker.runWidgetCheck(app)',s)
        self.assertNotIn('WeatherWatchWorker.executeCheck',s)
        self.assertNotIn('disaster != null && height >= 180',s)
        s=(SRC/'work/WeatherWatchWorker.kt').read_text().split('val forced =',1)[0]
        self.assertIn('withTimeout(55_000)',s)
        self.assertIn('widgetOnly = true',s)
        self.assertIn('speakIfTriggered = false',s)
        self.assertNotIn('Result.retry()',s)
    def test_manual_reports_bypass_delivery_not_consent_and_have_status(self):
        s=(SRC/'data/NewsDisasterUpdates.kt').read_text()
        self.assertIn('widgetOnly || type == "TC"',s)
        self.assertIn('if (!widgetOnly) runCatching',s)
        # The widget branch stays anchored to the saved home place, deliberately unlike the spoken
        # bulletin. Owner, 10 December 2026: "For the location which is accurate tell that one" is about
        # what the app SAYS, and pickFix answers it there; DisasterWidgetCache.save() clears the widget's
        # cache when a bulletin origin is >1.2 km from home, so making the widget follow a phone fix would
        # blank it every time he travels. Pinned in both directions so neither half drifts back.
        self.assertIn('if (widgetOnly) WeatherAlertStore.savedPlace(c)',s)
        self.assertIn('internal fun pickFix',s)
        self.assertIn('minWithOrNull(compareBy<DeviceFix> { it.accuracyM }',s)
        self.assertIn('REFERENCE_MAX_ACCURACY_M',s)
        s=(SRC/'widget/DisasterWidgetCache.kt').read_text()
        for text in ('not checked', 'need refresh', 'unavailable', 'cached report'):
            self.assertIn(text, s)
        # Owner, 10 December 2026: the widget stays rain-only when a completed check found nothing, so the
        # "no matching reports" sentence is gone by design - and the state names above are what carry the
        # "a broken check must not look safe" duty now. Pinned by identifier, not by wording.
        self.assertIn('internal const val RAIN_ONLY', s)
        self.assertNotIn('No matching GDACS reports', s)
        # Owner instruction of 9 December 2026 removed the "not an all-clear" wording from every user
        # surface. The requirement this line used to carry was really "a widget state must say why there
        # are no details", which is what 'No matching GDACS reports' / 'unavailable' / 'need refresh'
        # still assert. The phrase itself must now be gone.
        self.assertNotIn('not an all-clear', s)
        self.assertNotIn('ஆபத்தில்லை என்பதல்ல', s)
    def test_widget_does_not_guarantee_monitoring(self):
        s=(SRC/'widget/CompactWidgetPolicy.kt').read_text()
        for claim in ('24×7','24/7','1-min radar','Staying quiet · Storm watch'):
            self.assertNotIn(claim,s)
        self.assertIn('Forecast snapshot · not live monitoring',s)
