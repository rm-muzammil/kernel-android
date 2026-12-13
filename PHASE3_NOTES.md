# Phase 3: Dashboard, plus Today now using the server's prayer window

Apply on top of Phases 1 and 2. There are no new dependencies.

    Expand-Archive -Path "<path>\kernel-phase3.zip" -DestinationPath "D:\Android\sk-widget" -Force
    cd D:\Android\sk-widget
    .\gradlew.bat installDebug

## Dashboard tab

- Life score ring with the number ("--" when the server sends null), the
  number of active provinces it covers, the ISO week, and one row per
  dimension (name, score, weight as a percentage). A single dimension, null
  scores and missing keys are all handled. characterScore and missionScore
  appear only when they are not null.
- Province cards, two per row: name, score (green above 70, amber 40 to 70,
  red below 40), streak, a dot for "done today", and a Stale tag. Provinces
  with active:false are kept, dimmed, at the end and tagged Inactive.
- Faith guidance card: greeting, special day, focus for today, weakness alert,
  the verse (Arabic laid out right to left, then translation and reference),
  the hadith, action items, and when it was generated.
- Pull down refreshes the scores and provinces. The guidance is asked for at
  most once per app foreground (a rotation does not count; leaving the app and
  coming back does). If the server answered, that counts as the one request,
  even if it was an error. If there was no connection, the next visit tries again.
- Offline: the last scores, provinces and guidance are shown, with a notice
  saying when they are from. All of it is cleared on sign-out.

## Today, changed

- The banner and the green outline now come from the server's
  currentPrayerWindow ("Now: Asr to Maghrib") and prayerTimes ("Next:
  Dhuhr at 12:15"). My earlier onTimeUntil logic is gone. The outline marks the
  prayer card named at the start of the window; "Before Fajr" and "After Isha"
  outline nothing. The window text is hidden when you are looking at an offline
  copy or another day, because it would be stale.
- When a prayer time passes while the screen is open, the schedule is
  fetched again so the window text keeps up.
- After Done or Undo succeeds, life score and provinces are refetched.
- If a reply says faithSync is "failed", a message says the item was saved but
  the Faith log did not update. Skipped and ignored: faithSyncPrevious.
- A 409 now shows the server's own text.

## Test checklist (I could not run any of this)

1. Dashboard: spinner, then the ring, province cards and guidance card.
2. Inactive provinces are dimmed and last. A stale one shows Stale.
3. The Arabic verse sits against the right edge and reads right to left.
4. Pull down: scores update, and the guidance "Generated" time does not change.
5. Switch Dashboard, Today, Dashboard: no new guidance request. Leave the app
   for a few seconds and come back: at most one.
6. Today: mark a Faith item Done, then open Dashboard. The scores should have
   moved. Undo it and they should move back.
7. Today banner: "Now: ... Next: ...". The outline sits on the right prayer card
   during a window that starts at a prayer, and nowhere before Fajr or after Isha.
8. Airplane mode, reopen: saved scores and guidance with a notice.
9. Sign out and back in: nothing from before is shown.

## What I could not check

- api-samples.json did not reach me: the uploads folder only held the old zips.
  Everything above follows the fields you described in words.
- Parsed but unconfirmed: the shape of specialDay and of each actionItems entry
  (strings are shown as they are; an object is shown as its text values
  joined with a dash), and whether hadith.text is Arabic or English (right to
  left is chosen automatically if it contains Arabic).
- The server's grouped lists (visible, missed, upcoming, done, skipped,
  commitments, notes) are not used yet. Today still builds its list from
  `tasks`, which the Phase 2 tests showed is still sent. Using the groups, and
  showing commitments and notes, needs the real item shapes.
- Scores are assumed to run from 0 to 100, and weights from 0 to 1.
- totalWeight, contribution and each province's url are read but not shown.
