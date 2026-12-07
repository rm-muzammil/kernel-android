# Self-Khilafah — Android Widget

A widget-only Android app: four home screen widgets backed by the SK APIs.
There is no real in-app UI in v1 — `MainActivity` just tells the user to add
the widgets from the home screen widget picker.

## Widgets

| # | Class | Size | Shows |
|---|-------|------|-------|
| 1 | `LifeScoreWidget` | 2×2 | Big life score, streak, last updated |
| 2 | `ProvinceOverviewWidget` | 4×2 | Life score bar, all 6 province scores, salah count, streak |
| 3 | `FaithDetailWidget` | 2×2 | Salah dots (n/5), raku ✓/✗, verse ✓/✗, faith score |
| 4 | `DailyVerseWidget` | 4×1 | Today's verse (Arabic + translation), falls back to An-Najm 53:39 |

## How refresh works

- `WidgetRepository.refresh()` is called from every widget's `provideGlance`.
  It calls `SkApi.fetchAll()` (OkHttp, plain GET, no auth) for both
  `/api/life-score` and `/api/provinces`. On success it caches the raw JSON
  in `SharedPreferences` (`WidgetCache`); on failure it falls back to
  whatever was last cached and flags `isOffline = true`.
- **On widget add**: Android calls `onUpdate` automatically, which triggers
  `provideGlance` → an immediate fetch.
- **On tap**: every widget's root `Column` has
  `.clickable(actionRunCallback<RefreshActionCallback>())`, which calls
  `WidgetUpdater.updateAllWidgets()` → re-runs `provideGlance` on all four.
- **Every 30 minutes**: `RefreshWorker` (a `CoroutineWorker`, network-constrained)
  is scheduled via `WorkManager.enqueueUniquePeriodicWork` from
  `WidgetLifecycle.onAnyWidgetEnabled`, called from each receiver's
  `onEnabled`. It's cancelled once the last SK widget of any kind is removed
  (`WidgetLifecycle.onAnyWidgetDisabled`, checked across all 4 providers).
- **Offline**: cached data renders with a small "· offline" marker instead of
  blank/error states.

## ⚠️ Things to verify against the real API

The spec's `Province.cachedDetails` is typed `Map<String, Any?>` — a shape
kotlinx.serialization can't decode directly since it's fully dynamic. It's
modeled here as a raw `JsonElement`, and `FaithDetails.kt`
(`extractFaithDetails`) pulls out the salah count, raku/verse booleans, and
verse text using **best-guess key names** (`salahCount`, `rakuDoneToday`,
`verseArabic`, etc. — each with a couple of fallback spellings tried in
order). Once you can inspect a real response:

```bash
curl https://self-khilafah.vercel.app/api/provinces
curl https://self-khilafah.vercel.app/api/life-score
```

check the field names in `cachedDetails` for the `faith` province and update
the `TODO`-marked keys in `FaithDetails.kt` accordingly. Same goes for
`SkApi.parseProvinces` — it currently tries decoding `/api/provinces` as a
bare JSON array first, and falls back to `{ "provinces": [...] }` if that
fails; if the real shape is something else entirely, adjust there.

Province ordering in the 4×2 grid assumes slugs `faith`, `personal`,
`wealth`, `roadmap`, `relationships`, `work` (matching the mockup) — see
`PROVINCE_ORDER` in `ProvinceOverviewWidget.kt`.

## Building

This project has no committed Gradle wrapper JAR (binary files aren't
practical to hand-write). Easiest path:

1. Open the folder in **Android Studio** (Koala/Ladybug or newer) — it will
   offer to generate the wrapper and sync automatically.
2. Or, if you have a system Gradle 8.7+ install: `gradle wrapper` in the
   project root once, then `./gradlew installDebug`.

Requires JDK 17, Android SDK platform 34, minSdk 26.

## Project structure

```
app/
  src/main/
    kotlin/com/rm/selfkhilafah/
      MainActivity.kt              — empty placeholder screen
      widget/
        LifeScoreWidget.kt         — Widget 1 (2x2)
        ProvinceOverviewWidget.kt  — Widget 2 (4x2)
        FaithDetailWidget.kt       — Widget 3 (2x2)
        DailyVerseWidget.kt        — Widget 4 (4x1)
        *WidgetReceiver.kt         — one GlanceAppWidgetReceiver per widget
        WidgetUpdater.kt           — updateAll() helper shared by tap + worker
        RefreshActionCallback.kt   — tap-to-refresh action
        WidgetLifecycle.kt         — schedule/cancel refresh across all 4 providers
        WidgetFormat.kt            — shared "Updated h:mm a" formatting
      data/
        Models.kt                 — Province, Dimension, LifeScoreResult
        FaithDetails.kt           — extracts faith fields from cachedDetails
        SkApi.kt                  — OkHttp GETs + kotlinx.serialization parsing
        WidgetCache.kt            — SharedPreferences cache of raw JSON
        WidgetRepository.kt       — network-with-cache-fallback → WidgetData
      worker/
        RefreshWorker.kt          — 30-min periodic WorkManager job
      ui/theme/
        Colors.kt                 — SK brand colors (zinc-950/900, brand-500)
    res/
      xml/*_widget_info.xml       — one AppWidgetProviderInfo per widget
      layout/widget_loading.xml   — placeholder shown before Glance composes
      drawable/, mipmap-anydpi-v26/ — vector-based adaptive launcher icon
  build.gradle.kts
AndroidManifest.xml
```
