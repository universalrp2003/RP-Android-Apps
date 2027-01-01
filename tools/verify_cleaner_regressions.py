#!/usr/bin/env python3
"""Fail publication if a required CleanSweep regression suite was missing or skipped."""
from pathlib import Path
import os
import sys
import xml.etree.ElementTree as ET

EXPECTED = {
    "com.universalrp.cleansweep.data.HomePlacePolicyTest": 6,
    "com.universalrp.cleansweep.data.HomePlacePreferencesTest": 7,
    "com.universalrp.cleansweep.weather.RainForecastDetailsTest": 4,
    "com.universalrp.cleansweep.data.ServingSignalPolicyTest": 18,
    "com.universalrp.cleansweep.notify.PillSignalPolicyTest": 16,
    "com.universalrp.cleansweep.data.TamilDayPreambleTest": 9,
    # 11 Dec 2026: the Tamil calendar line stopped being a typed-in table. These eight cases are the
    # computed almanac itself - month starts, lunar days and the fortnight boundary, each asserted
    # against a printed almanac or a published eclipse time rather than against the code.
    "com.universalrp.cleansweep.data.PanchangamTest": 8,
    "com.universalrp.cleansweep.data.NewsLanguageDefaultTest": 4,
    "com.universalrp.cleansweep.ui.LiveGuardAboutPolicyTest": 4,
    "com.universalrp.cleansweep.data.SimSignalPolicyTest": 12,
    "com.universalrp.cleansweep.data.RainNoticePolicyTest": 6,
    "com.universalrp.cleansweep.notify.NoSignalPolicyTest": 8,
    "com.universalrp.cleansweep.notify.NoSignalBeepTest": 6,
    "com.universalrp.cleansweep.widget.DisasterWidgetCacheTest": 19,
    "com.universalrp.cleansweep.data.NetworkSplitDayTest": 8,
    "com.universalrp.cleansweep.ui.HomeCompactPolicyTest": 4,
    "com.universalrp.cleansweep.notify.DisasterUpdateNotifierTest": 14,
    "com.universalrp.cleansweep.data.NetworkActivityPolicyTest": 8,
    "com.universalrp.cleansweep.data.OfficialCyclonePolicyTest": 21,
    "com.universalrp.cleansweep.notify.RoutineStatusTest": 12,
    "com.universalrp.cleansweep.data.NamedWeatherPlaceTest": 10,
    "com.universalrp.cleansweep.data.SecurityIdentityPolicyTest": 12,
    "com.universalrp.cleansweep.data.FeatureDiscoveryTest": 29,
    "com.universalrp.cleansweep.data.NewsDisasterPolicyTest": 34,
    "com.universalrp.cleansweep.data.NewsDisasterUpdatesTest": 45,
    "com.universalrp.cleansweep.data.NewsSpeechFormattingTest": 12,
    "com.universalrp.cleansweep.ui.DisasterWebPolicyTest": 12,
    "com.universalrp.cleansweep.voice.StableNetworkWindowTest": 6,
    "com.universalrp.cleansweep.data.SimpleWeatherPolicyTest": 13,
    "com.universalrp.cleansweep.data.DisasterReportsTest": 5,
    "com.universalrp.cleansweep.data.SimpleWeatherPreferencesTest": 6,
    "com.universalrp.cleansweep.data.LiveGuard283PolicyTest": 7,
    "com.universalrp.cleansweep.data.SavedRainWatchPreferencesTest": 5,
    "com.universalrp.cleansweep.weather.LiveGuard283ForecastTest": 7,
    # v3.23: the closing line, and the rule that only the last clip of a story marks it read. The
    # section transitions this used to pin ("அடுத்து …") were taken out in review, and the suite now
    # asserts that nothing is spoken between two stories instead. Same fourteen cases, different promise.
    "com.universalrp.cleansweep.voice.NewsPlaybackPlanTest": 14,
    "com.universalrp.cleansweep.voice.NewsTimingPolicyTest": 14,
    # v3.23: +10 cases. The morning outlook no longer guesses a temperature, the voice line shows
    # a name and never a raw profile id, and the evening summary waits for media instead of
    "com.universalrp.cleansweep.voice.BriefingsTest": 12,
    "com.universalrp.cleansweep.voice.NewsAutoScheduleTest": 19,
    # v3.23 news and price work. Each of these is the only thing that keeps a specific promise:
    # a backoff that survives a restart, a bulletin you can skip to the next story, a replay of
    # what was read today, a price sentence built only from numbers dated today, and home-place
    # ordering inside the state bucket rather than across the whole bulletin.
    # The gate counts one suite per class, so the feed-list cases that used to sit in this file
    # now live in TamilInfoStripFeedsTest.kt beside its own number.
    "com.universalrp.cleansweep.data.FeedBackoffPolicyTest": 10,
    # v3.23 review: +3 cases for the saved Home Place's own search feed — that it is added, that no
    # saved place adds nothing, and that it sits in the same list the six-hour backoff reads.
    "com.universalrp.cleansweep.data.TamilInfoStripFeedsTest": 8,
    # v3.23 review: the saved place mapped to its district and turned into a query. Pure arithmetic
    # over a table, and the whole reason a local story can be called local.
    "com.universalrp.cleansweep.data.NewsLocalPlaceTest": 11,
    # v3.23: the ASN is stored as digits so the Mobile screen's own "AS" label cannot double it.
    "com.universalrp.cleansweep.data.MobileAsnIdentityTest": 4,
    # v3.23 review: the shipped defaults, decided rather than drifted into - which briefing sections
    # speak on a fresh install, that price alerts are on but mute on a quiet day, that automatic news
    # does not wait for headphones, and that nothing in the build can capture the screen at all — the
    # magnifier lens was removed before release, and its absence is what is asserted now.
    "com.universalrp.cleansweep.data.LiveGuard323DefaultsTest": 7,
    "com.universalrp.cleansweep.data.DailyPricesPolicyTest": 17,
    # v3.24: the published `daily-prices.json` parsed through Android's own org.json (the bug this
    # suite exists for), the sheet's one-rupee-sign rows, a JSON null that must not read as the word
    # "null", and a "Preview speech" that checks every enabled category. +2 cases also land in
    # DailyPricesPolicyTest: the unit suffix and the two corrected Tamil names.
    "com.universalrp.cleansweep.data.DailyPricesParseTest": 10,
    "com.universalrp.cleansweep.data.TamilNaduDistrictsPolicyTest": 10,
    "com.universalrp.cleansweep.voice.NewsPlaybackProgressTest": 9,
    "com.universalrp.cleansweep.voice.NewsReadBatchTest": 8,
    "com.universalrp.cleansweep.data.NewsTranslationPolicyTest": 24,
    "com.universalrp.cleansweep.voice.NewsTranslatorTest": 8,
    "com.universalrp.cleansweep.data.BalancedNewsPolicyTest": 27,
    "com.universalrp.cleansweep.voice.NewsBulletinEditorTest": 12,
    "com.universalrp.cleansweep.notify.StatusPillContentTest": 7,
    "com.universalrp.cleansweep.data.SecuritySettingsRoutesTest": 14,
    "com.universalrp.cleansweep.ai.SecurityAiPromptTest": 9,
    "com.universalrp.cleansweep.data.ReadingPolicyTest": 10,
    "com.universalrp.cleansweep.data.PhoneAgeEstimatorTest": 12,
    # unshipped (8 Dec 2026): +4 entity-decoding cases — decimal, hexadecimal and upper-case
    # &#X…; numeric references, an astral-plane code point reaching a parsed headline,
    # unrepresentable references left byte-for-byte untouched, and decoding staying single-pass.
    "com.universalrp.cleansweep.data.NewsPolicyTest": 26,
    "com.universalrp.cleansweep.data.BatteryValuePolicyTest": 11,
    "com.universalrp.cleansweep.ai.AssistantEvidencePolicyTest": 10,
    "com.universalrp.cleansweep.widget.WidgetReadingPolicyTest": 12,
    "com.universalrp.cleansweep.voice.HdVoiceExplainerTest": 6,
    "com.universalrp.cleansweep.voice.VoiceDeliveryPolicyTest": 17,
    "com.universalrp.cleansweep.data.PlanPolicyTest": 27,
    "com.universalrp.cleansweep.data.PlanReadingPolicyTest": 9,
    "com.universalrp.cleansweep.data.CompatibilityReportTest": 4,
    "com.universalrp.cleansweep.data.SecurityHistoryPolicyTest": 17,
    "com.universalrp.cleansweep.data.ChargeHistoryPolicyTest": 14,
    "com.universalrp.cleansweep.data.DataBudgetPolicyTest": 14,
    "com.universalrp.cleansweep.data.MobileCounterPolicyTest": 8,
    "com.universalrp.cleansweep.data.PermissionObservationPolicyTest": 6,
    "com.universalrp.cleansweep.data.InsightsJsonTest": 8,
    "com.universalrp.cleansweep.ai.ActionChecklistTest": 12,
    "com.universalrp.cleansweep.ai.AiRequestPolicyTest": 8,
    "com.universalrp.cleansweep.ai.ProductEvidencePolicyTest": 12,
    "com.universalrp.cleansweep.ai.AssistantModePolicyTest": 6,
    "com.universalrp.cleansweep.ai.AiFailurePolicyTest": 8,
    "com.universalrp.cleansweep.ai.AiSecretStorageTest": 8,
    "com.universalrp.cleansweep.data.DisplayTimeTest": 8,
    "com.universalrp.cleansweep.data.PermissionReviewSummaryTest": 8,
    "com.universalrp.cleansweep.data.LocalizedTextTest": 4,
    "com.universalrp.cleansweep.voice.AnswerVoicePolicyTest": 12,
    # The reader itself is gone from production (2.40 core removal). Its historical pure
    # policy now lives in the TEST source set, so these 12 cases still run.
    "com.universalrp.cleansweep.notifications.NotificationReadingPolicyTest": 12,
    "com.universalrp.cleansweep.data.CorePrivacyMigrationPolicyTest": 6,
    "com.universalrp.cleansweep.data.LastUnplugPolicyTest": 8,
    "com.universalrp.cleansweep.widget.CompactWidgetPolicyTest": 12,
    "com.universalrp.cleansweep.data.FeatureSetupPolicyTest": 8,
    # 2.41: honest battery-side watts/amps, the owner-set 44 °C warning and the AI
    # output-budget + provider-model-check policies.
    "com.universalrp.cleansweep.data.ChargingHonestyPolicyTest": 9,
    "com.universalrp.cleansweep.data.ThermalWarningPolicyTest": 6,
    "com.universalrp.cleansweep.ai.AiOutputBudgetPolicyTest": 6,
    # 2.42: the battery-current source fallback, automatic answer voices, the default-on
    # monitors, one language source of truth and the home-screen spacing scale.
    "com.universalrp.cleansweep.data.LanguageSourcePolicyTest": 6,
    "com.universalrp.cleansweep.data.MonitorDefaultsPolicyTest": 6,
    "com.universalrp.cleansweep.ui.HomeLayoutPolicyTest": 5,
    # Follow-up review: observed charging ETA, full-content duplicate confirmation, live
    # socket-vs-historical network count, and AI secret redaction/storage codec.
    "com.universalrp.cleansweep.data.ChargingEtaPolicyTest": 5,
    "com.universalrp.cleansweep.data.DuplicateContentHashTest": 3,
    "com.universalrp.cleansweep.data.AppNetworkTrackerReportTest": 2,
    # 2.51: the operator SMS is copied and pasted by the user (no SMS permission);
    # these cases pin the shapes the owner receives and what must not be guessed.
    "com.universalrp.cleansweep.data.RechargeSmsParserTest": 10,
    # 2.56 & 2.57: 4G/5G radio transitions, 2147483647 cell sentinel filtering, 30-min rain
    # episode memory, 24x7 severe storm Quiet-Hours override, and PIN/village disambiguation.
    "com.universalrp.cleansweep.data.CellTowerAndRadioPolicyTest": 4,
    "com.universalrp.cleansweep.weather.WeatherAlertAndPlacePolicyTest": 7,
    "com.universalrp.cleansweep.weather.WeatherUpgradeAndBannerTest": 3,
    "com.universalrp.cleansweep.voice.NeuralCloudVoiceEngineTest": 5,
    # 2.76: eight-headline bulletins must survive the shared HD text cap as ordered parts.
    "com.universalrp.cleansweep.data.NewsBulletinHdPipelineTest": 9,
    # 2.77: prepare every news part before playback; bounded patient synthesis budgets.
    "com.universalrp.cleansweep.voice.NewsVoicePreparationPolicyTest": 7,
    # 2.95: the opening minute starts no feed fetch, Home's heavy readings are rate-limited, and the
    # serving-cell fallback counts physical slots instead of OEM list entries.
    "com.universalrp.cleansweep.data.NewsStartupPolicyTest": 5,
    "com.universalrp.cleansweep.data.SimAttributionPolicyTest": 4,
    # 3.14: the Wi-Fi percentage is the SIM curve applied to the router's dBm, labelled "W"
    # in the pill and never swapped in while the phone is on mobile data.
    "com.universalrp.cleansweep.data.WifiSignalPolicyTest": 7,
    "com.universalrp.cleansweep.ui.HomeRefreshPolicyTest": 5,
}


# CleanSweep pins testBuildType=release, and AGP 9 creates unit-test tasks
# only for the tested build type by default, so Release is the only unit-test
# variant that runs now. (Both variants ran under the retired
# android.onlyEnableUnitTestForTheTestedBuildType=false opt-out.)
def verify(results_root: Path, variants=("Release",)) -> list[str]:
    """Every reason the gate is unhappy, not just the first one.

    This used to raise on the first problem, which made a CI failure unreadable from the log: the
    owner saw one line and had to re-run the whole job to learn about the next one. Collecting the
    whole list costs nothing and a failing run then says everything at once.
    """
    problems: list[str] = []
    summaries = []
    for variant in variants:
        directory = results_root / f"test{variant}UnitTest"
        paths = sorted(directory.glob("TEST-*.xml"))
        reports = []
        for path in paths:
            try:
                reports.append(ET.parse(path).getroot())
            except ET.ParseError as error:  # a half-written report is a gate failure, not a crash
                problems.append(f"{variant}: {path.name} is not readable XML ({error})")
        if not reports:
            problems.append(f"No {variant} unit-test XML reports in {directory}")
            continue
        suites = {report.get("name"): report for report in reports}
        for name, expected in EXPECTED.items():
            suite = suites.get(name)
            if suite is None:
                problems.append(f"{variant}: required suite {name} did not run")
                continue
            actual = int(suite.get("tests", "0"))
            cases = len(suite.findall("testcase"))
            if actual != expected or cases != expected:
                problems.append(f"{variant}: {name} ran {actual} tests ({cases} <testcase> elements), expected {expected}")
            for field in ("failures", "errors", "skipped"):
                count = int(suite.get(field, "0"))
                if count != 0:
                    named = [case.get("name") for case in suite.findall("testcase")
                             if case.find("skipped") is not None or case.find(field) is not None]
                    problems.append(f"{variant}: {name} has nonzero {field} ({count}): {', '.join(named[:6]) or 'suite level'}")
            if any(case.find("skipped") is not None for case in suite.findall("testcase")):
                problems.append(f"{variant}: {name} contains a skipped test case")
        if any(int(report.get(field, "0")) for report in reports for field in ("failures", "errors")):
            broken = sorted(str(report.get("name")) for report in reports
                            for field in ("failures", "errors") if int(report.get(field, "0")))
            problems.append(f"{variant}: an existing CleanSweep test failed in {len(broken)} suite(s): {', '.join(broken[:8])}")
        if not problems:
            total = sum(int(report.get("tests", "0")) for report in reports)
            summaries.append(f"CleanSweep {variant.lower()}: {total} tests passed; all {sum(EXPECTED.values())} required regression tests ran, none skipped.")
        else:
            # Which classes actually ran, so a "did not run" line can be read without the log.
            summaries_note = ", ".join(sorted(s for s in suites if s not in EXPECTED)[:10])
            problems.append(f"{variant}: {len(suites)} suite(s) reported; suites outside the required list: {summaries_note or 'none'}")
    if problems:
        for problem in problems:
            print(f"FAIL: {problem}", file=sys.stderr)
        raise SystemExit(1)
    return summaries


def main() -> int:
    root = Path(sys.argv[1]) if len(sys.argv) > 1 else Path("cleaner/build/test-results")
    try:
        summaries = verify(root)
    except SystemExit:
        return 1
    except (ValueError, OSError, ET.ParseError) as error:
        print(f"FAIL: {error}", file=sys.stderr)
        return 1
    for summary in summaries:
        print(f"PASS: {summary}")
    summary_path = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary_path:
        with open(summary_path, "a", encoding="utf-8") as stream:
            stream.write("## CleanSweep regression validation\n\n")
            stream.writelines(f"- {summary}\n" for summary in summaries)
            stream.write("\nPure JVM tests only; OEM settings and overlay rendering still require physical-device validation.\n")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
