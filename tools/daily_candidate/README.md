# தின வசூல் · Daily Collection 1.0

[Android source at the reviewed revision](https://github.com/universalrp2003/RP-Android-Apps/tree/50ebb5b71a044939c53aa0a80ff4769ad48cebce/dailycollection) · [Download base source ZIP](https://github.com/universalrp2003/RP-Android-Apps/archive/50ebb5b71a044939c53aa0a80ff4769ad48cebce.zip)

The module lives separately from the main suite. The main ZIP contains the [staging script](../stage_daily_candidate.py), test and [release workflow](../../.github/workflows/dailycollection-candidate.yml), not the base module. The workflow checks out only `dailycollection` at the pinned revision, updates the manual update feed to `catalog-v8.json`, and registers `dailycollection/app` as `:dailycollection` in a disposable checkout. See the [release notes](../../releases/daily-collection-v1.0.md).

Daily Collection uses `.dvasool` backups. Keep Weekly Money and its `.vvasool` backups separate.
