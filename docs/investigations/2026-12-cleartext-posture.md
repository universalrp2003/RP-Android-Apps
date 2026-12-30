# Cleartext traffic: where `http://` is still possible, and where it is a bug

Measured 5 December 2026 at `d772448`. `minSdk` is 26 for every app (`29` for Vocal Remover), so
the platform's *legacy* default applies to anything that does not declare the attribute: on API 26
and 27 an app that does not set `usesCleartextTraffic` **is allowed to send plaintext**.

## Current posture

| App | Declared `usesCleartextTraffic` | Plaintext possible? |
|---|---|---|
| Ramesh Radio | `true` | Yes — 202 of 616 seeded stations are `http://` |
| :shared, :shared-voice (library modules; host apps declare their own posture) | **undeclared** (libraries only) | Host-dependent; every app module now declares `false` (Radio excepted) |
| Every other active app — incl. Live Guard, Expense Tracker, Podcast, Secret Message (product manifest; the published build comes from wifi-test/) and Voice Notes (since 1.3.5) | `false` | No |
| Any app | no `networkSecurityConfig` anywhere | — |

No app in the repository has a `res/xml/network_security_config.xml`. The single-attribute approach
is doing all the work.

Every active app now states its posture explicitly (guarded by `tools/tests/test_release_security_and_abi.py`); only the two library modules inherit their hosts' declarations.

## Ramesh Radio — deliberate and correct

`android:usesCleartextTraffic="true"` with the comment *"Cleartext is required: many Tamil FM
streams are still plain http."* That is true: 202 of 616 seeded stations are `http://` and the
seeds are the product. `PRIVACY.md` and `SECURITY.md` both already describe it as a trade-off.

The cost is honest: a listener on a hostile network learns which station is being played, and a
network attacker can substitute the stream. No credentials or private data travel over those
connections, so the blast radius is the audio itself.

**Improvement that does not break anything:** replace the blanket `true` with a
`networkSecurityConfig` whose base config is `cleartextTrafficPermitted="false"` and which allows
cleartext only for the hosts actually in the seed. New plaintext hosts would then fail closed
instead of silently working, and every `https://` upgrade in the seed becomes a real improvement
rather than a coincidence. That is a behaviour change for future seeds, so it needs an owner
decision, not a quiet edit.

## Live Guard — this is a real bug, not a trade-off

Live Guard talks to AI providers. Every built-in provider is `https://` (Gemini, NVIDIA, OpenRouter,
Groq, OpenAI, and the keyless endpoints), so those are fine everywhere.

But Live Guard also offers a **custom** provider with a free-text base URL, and the field's
placeholder — the example the app puts in front of the user — is:

```
http://192.168.1.5:11434/v1
```

That is the address of a local Ollama server, and it is plaintext. On Android 9+ (API 28+) the
platform blocks it, so a user who follows the app's own example gets a connection failure with no
explanation. On API 26–27 it works, which is worse: the same settings behave differently depending
on the phone.

`AiConfig.resolvedBaseUrl` performs no scheme validation (`cleaner/.../ai/AiConfig.kt:189`), so
nothing catches this earlier.

Two things are wrong and only the first is easy:

1. **The example is unreachable on most devices.** Ollama should be reached on `localhost` from the
   phone itself, or over `https://` through a tunnel. The placeholder should show an `https://`
   example, and a `http://` entry should be rejected with a message that says why.
2. **The app's own security posture is implicit.** Live Guard was one of the undeclared apps (it now declares `false` explicitly), so
   it inherits permissive-on-26/27 behaviour it never asked for.

Because this is a user-visible functional failure, it should be fixed in the app, not merely
documented. It is listed in the follow-ups instead of done here because it changes UI text and
validation in a shipped app (Live Guard 3.13 / 118) and therefore wants its own version bump.

## What is now enforced

`tools/tests/test_privacy_disclosures.py` already required the radio cleartext disclosure. This pass
adds `tools/tests/test_cleartext_posture.py`, which pins the table above: the set of apps that
declare `false`, the set that is deliberately permissive (radio), and the set that is still
undeclared. Any new app that forgets to declare the attribute fails the suite instead of silently
joining the permissive-on-26/27 group, and any app that flips from `false` to `true` has to say so
in `PRIVACY.md` first.
