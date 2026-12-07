# Phase 2: Today screen

Apply Phase 1 first (kernel-phase1.zip). This zip changes some of the same
files, so it only works on top of Phase 1.

    Expand-Archive -Path "<path>\kernel-phase2.zip" -DestinationPath "D:\Android\sk-widget" -Force
    cd D:\Android\sk-widget
    .\gradlew.bat installDebug

## What it does

- Today tab: the schedule grouped by its time label (Fajr, After Fajr, ...),
  sorted by time then priority, with the date, "Updated HH:MM PKT" and "Now".
- Prayer window: a banner ("Now: Fajr, on time until 07:37" or "Next prayer:
  Dhuhr at 12:15") and a green outline on the current prayer's card.
- Buttons: prayers get Done and Undo only. Every other non-locked item gets
  Done, Skip and Undo. Locked items and kind=commitment items get none.
  Undo appears only on done or skipped items and sets them back to pending.
- Done / Skip / Undo update the screen immediately and roll back (with a
  message) if the server call fails or answers 409.
- Pull to refresh, plus a refresh when you return to the app after 2+ minutes.
- Regenerate: whole day ({"force":true}) or from now ({"mode":"from-now"}).
  If the server asks for confirmation, a dialog shows its prompt, and
  confirming resends with confirmedReplaceAi:true.
- Offline: the last schedule is shown read-only (no buttons) with a banner and
  its "Updated" time. The cache is cleared when you sign out.
- Future items (visibleAfter later than now) are dimmed.

## Test checklist (I could not run any of this)

1. Today tab shows today's items under headings, with times in PKT.
2. During a prayer's window the banner and green outline appear; between
   windows the banner names the next prayer.
3. Tap Done on a pending task: it shows done at once. Pull down to refresh: it
   is still done. Check the web app agrees. Undo returns it to pending.
4. Skip works on a non-prayer item. A prayer card has no Skip button.
5. Locked or commitment items show no buttons.
6. Airplane mode, then tap Done: the item flips back and a message says the
   change was not saved.
7. Airplane mode, then pull down or reopen the app: the offline banner appears,
   there are no buttons, and "Updated" shows the last fetch time.
8. Regenerate -> choose an option -> spinner -> success message and a refreshed
   list. If a confirmation dialog appears, check that Replace works and
   Cancel does nothing.
9. Sign out, then sign in again: the schedule loads fresh.

## Assumptions I made (tell me which are wrong)

- Missed and rescheduled items offer Done (and Skip if not a prayer). Your
  rules only covered pending, done and skipped.
- visibleAfter dims future items. hideAfter is read but not used: everything
  stays visible.
- The prayer window is derived from the prayer items themselves (startTime to
  onTimeUntil, else endTime). currentPrayerWindow and prayerTimes are stored
  as raw JSON and not used, because I have not seen their shape.
- After a PATCH only the status is taken from the server's reply. If the
  reply has none, the status you asked for is kept.
- A confirmation request is recognised in the body of a 200, 409 or any other
  non-success reply, because I do not know which status code the server uses.
- Schedule generation gets a 70 second read timeout. Other calls keep 15.
- The "sk" province is labelled "Kernel".
- A saved schedule from another date shows a "not today" banner, with no
  dimming or prayer highlight.

## Samples I still need

1. The PATCH reply for done, skipped and pending (including a linked Faith
   item), and the 409 body for a locked item.
2. POST /api/scheduler/generate: a normal success, the confirmationRequired
   reply (with its HTTP status), the 503, and a from-now call.
3. A real prayerTimes and currentPrayerWindow, and a planner-mode day with the
   skipped / commitments / notes fields.
