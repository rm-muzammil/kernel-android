# Phase 1: auth, secure storage, session manager, settings

Extract over your project (adds new files, overwrites changed ones):

    Expand-Archive -Path "<path>\kernel-phase1.zip" -DestinationPath "D:\Android\sk-widget" -Force

Optional cleanup (AuthEvents.kt is replaced by SessionManager; leaving it is harmless):

    Remove-Item "D:\Android\sk-widget\app\src\main\kotlin\com\rm\kernel\auth\AuthEvents.kt"

Then build and install:

    cd D:\Android\sk-widget
    .\gradlew.bat installDebug

## Test checklist

I could not run any of this (no Android SDK or emulator on my side), so every
line below is for you to confirm.

1. App opens. If you were already signed in on the previous build, you should
   land on the three tabs without signing in again (the old plaintext token is
   migrated into encrypted storage). Otherwise you see the sign-in screen.
2. Sign in with Google -> the tabs appear. On failure the message includes the
   reason the server gave (debug builds only).
3. Settings -> Test connection -> "Connected (HTTP 200). Signed in."
4. Force-stop the app and reopen it -> straight to the tabs (the token decrypts).
5. Settings -> Debug -> "Simulate expired token", then "Test connection":
   expect a brief "Refreshing your sign-in..." banner, then "Connected".
   If silent sign-in is not possible you land on the sign-in screen saying the
   session expired, which is also correct behaviour.
6. Sign out -> sign-in screen ("You are signed out"). Close and reopen: it must
   STAY on the sign-in screen (no silent auto sign-in). Signing in again works.
7. Settings -> change the backend address to http://example.com -> rejected
   (HTTPS only). Save the production address again -> "Saved".
8. The home screen widgets still show data after signing in.

## What changed

New: config/BaseUrlProvider, auth/SecureTokenStore, auth/SessionManager,
data/ApiClient, ui/AppRoot, ui/ActivityExt, ui/settings/*.
Rewritten: auth/TokenManager, auth/AuthRepository, data/KernelApi,
ui/SignInScreen, MainActivity, KernelApplication.
Edited: Models.kt (safe defaults), AndroidManifest.xml (backup off, cleartext
off), app/build.gradle.kts (BuildConfig fields, navigation, lifecycle, Tink).
