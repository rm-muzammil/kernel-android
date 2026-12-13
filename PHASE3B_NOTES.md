# Phase 3b: adhkar links, refresh on resume, "Learning"

Apply on top of Phase 3. One new dependency (androidx.browser, for Chrome
Custom Tabs), so the first sync downloads it.

    Expand-Archive -Path "<path>\kernel-phase3b.zip" -DestinationPath "D:\Android\sk-widget" -Force
    cd D:\Android\sk-widget
    .\gradlew.bat installDebug

## What changed

- Items with an href (the adhkar) show Open and Skip instead of Done and Skip.
  Open opens the backend base URL plus the href in a Chrome Custom Tab (Chrome
  if it is installed, otherwise another browser that supports Custom Tabs).
- An adhkar item can never be sent a done request: there is no Done button,
  and the ViewModel also refuses a Done for any item that has an href.
- The schedule is fetched again every time the app comes back to the
  foreground (it used to skip this if the data was under 2 minutes old). When
  the fetch shows an item that was not done is now done (finished on the
  website), the life score and provinces are refreshed too.
- The "sk" province chip now reads "Learning".
- The planner's drop reason "no-window" is shown as "No free time window today".

## Rules for the Open link

- It must start with a single "/" and must end up as https on the same host as
  the base URL. Anything else shows "Could not open this link." This stops a
  bad value from sending you to another site.
- The app's sign-in token is not put in the address. The website page uses
  whatever session your browser already has.
- Open is hidden while you are looking at the offline copy, like every other button.

## Test checklist (I could not run any of this)

1. A pending adhkar item shows Open and Skip, and no Done.
2. Tap Open: a Custom Tab opens at the base URL plus the item's href. Finish
   the item on the website and close the tab: the list refreshes by itself and
   the item shows as done. Open the Dashboard: the scores include it.
3. In the server log or Network tab, no PATCH with status "done" is ever sent
   for an adhkar item.
4. Skip works on an adhkar item, and Undo brings it back to pending.
5. Airplane mode: the item shows no Open button.
6. Change the backend address in Settings: Open follows it.
7. An item whose text is "no-window" reads "No free time window today".
8. An "sk" item's chip reads "Learning".

## Assumptions (tell me which are wrong)

- Open shows for pending, missed and rescheduled items. A done or skipped
  adhkar item shows Undo as before, and Undo sends "pending", never "done". If
  you would rather hide Undo for adhkar items (so the app cannot un-do something
  finished on the website), say so.
- I do not know which field carries the "no-window" reason, so I replace it in
  the two places where the app already shows server text: an item's
  description and the generation-problem banner. If it arrives somewhere else
  (inside `extra`, or in the server's grouped `skipped` list), I need to see it.
- Only the Today chips say "Learning". The Dashboard shows province names as the
  server sends them. Tell me if "sk" can appear there too.
