# Kernel — Rename + Google Sign-In: What Changed

This delivery is your **entire project**, not a partial diff — because the
package directory itself moved (`com/rm/selfkhilafah` → `com/rm/kernel`), a
plain file-by-file merge would leave the old, now-dead package folder
sitting alongside the new one. See "How to apply this" below.

## 1. Full rename: Self-Khilafah / SK → Kernel

- Kotlin package: `com.rm.selfkhilafah` → `com.rm.kernel` (physical folder moved too)
- `applicationId` / `namespace` in `app/build.gradle.kts`: → `com.rm.kernel`
- `SkApi.kt` → renamed to `KernelApi.kt`, class `SkApi` → `KernelApi`
- App display name (`strings.xml`): "Self-Khilafah" → "Kernel"
- Widget picker labels: dropped the redundant "SK: " prefix (the widget
  picker already groups everything under the app name "Kernel") — e.g. "SK:
  Life Score" → just "Life Score"
- Internal storage keys (harmless to rename, fresh installs only):
  `sk_widget_cache` → `kernel_widget_cache`, `sk_widget_periodic_refresh` →
  `kernel_widget_periodic_refresh`
- User-facing text in widgets and the main screen: "Self-Khilafah" → "Kernel"
- **Not changed**: the backend domain is still `self-khilafah.vercel.app` —
  confirmed with you directly, since guessing this wrong would break every
  request outright.

## 2. Google Sign-In (Credential Manager) + backend auth

New files, all under `app/src/main/kotlin/com/rm/kernel/`:

- `KernelApplication.kt` — custom `Application` class; holds app `Context`
  for the plain-object singletons (`KernelApi`, `TokenManager`) that need
  one, and warms the token cache from disk at cold start.
- `auth/TokenManager.kt` — stores the app JWT in DataStore (durable) with an
  in-memory `@Volatile` cache (for synchronous reads inside the network
  interceptor, which can't suspend). **Not EncryptedSharedPreferences** —
  that's deprecated as of `security-crypto:1.1.0-alpha07`; Android already
  encrypts app-sandboxed storage at rest on API 26+, so plain DataStore is
  the current recommendation.
- `auth/AuthEvents.kt` — a buffered `SharedFlow` the Authenticator uses to
  signal "session expired" to the UI layer.
- `auth/AuthRepository.kt` — the actual Credential Manager sign-in flow:
  gets a Google ID token, exchanges it via `POST /api/mobile-auth`, stores
  the returned JWT. **Contains your Web client ID** (not the Android one) —
  see the comment there for why.
- `ui/SignInScreen.kt` — "Continue with Google" button, loading/error states.
- `ui/theme/Theme.kt` — small Material3 dark theme wrapper (added since
  `MainActivity` is now a real Compose screen instead of a plain `TextView`).

Modified:

- `data/KernelApi.kt` — added `exchangeGoogleIdToken()`, plus an OkHttp
  interceptor that attaches `Authorization: Bearer <token>` to every
  request, and an `Authenticator` that reacts to a 401 by clearing the
  token and notifying `AuthEvents`. **This means the 4 widgets are now
  authenticated automatically too** — they share the same `KernelApi`
  client, so no widget code needed to change at all.
- `MainActivity.kt` — now a `ComponentActivity` hosting Compose. Shows a
  loading spinner while checking for a stored token, then either
  `SignInScreen` or a simple signed-in confirmation screen (with a sign-out
  button). Also observes `AuthEvents.sessionExpired` and attempts a silent
  re-auth before falling back to showing the sign-in screen again.
- `data/Models.kt` — added `MobileAuthResponse`.
- `AndroidManifest.xml` — registered `KernelApplication`.
- `app/build.gradle.kts` — added Compose UI/BOM, DataStore, Credential
  Manager + Google ID dependencies.

## Architecture note: why the Authenticator doesn't retry inline

OkHttp's `Authenticator.authenticate()` runs synchronously on a background
thread with no Activity context. Credential Manager's sign-in is
suspend-based and can show UI, so it can't safely be driven directly from
that callback. Instead: the Authenticator clears the token and emits a
signal; `MainActivity` (which has both an Activity context and a coroutine
scope) reacts by attempting a **silent** re-auth first
(`filterByAuthorizedAccounts = true`, no picker shown), and only falls back
to the interactive sign-in screen if that also fails. Functionally this is
the same "silently retry, then show sign-in" behavior you asked for — it's
just split across two layers because of what each one has access to.

## What I could not verify

- Your Web client ID is hardcoded in `AuthRepository.kt`. If sign-in fails
  with a token whose `aud` claim doesn't match, double check this is the
  **Web application** client ID from Cloud Console, not the Android one.
- I have not run this build myself — same as every round so far, expect
  possibly one small compile error on the first `gradlew installDebug` and
  send it over if so.

## How to apply this

Since the package directory moved, **delete the old one first**, then
replace everything else:

```powershell
Remove-Item -Recurse -Force "D:\Android\sk-widget\app\src\main\kotlin\com\rm\selfkhilafah"
```

Then extract this zip somewhere (e.g. `D:\Android\kernel-delivery`) and
robocopy everything in on top of your project:

```powershell
robocopy "D:\Android\kernel-delivery" "D:\Android\sk-widget" /E
```

(robocopy only touches files that exist in the source, so this can't
delete your `gradlew.bat` / `gradlew` / `gradle\wrapper\` — they simply
aren't in this delivery, since you generate those locally.)

Then rebuild as usual:
```powershell
cd D:\Android\sk-widget
.\gradlew.bat installDebug
```

You may also want to rename the `D:\Android\sk-widget` folder itself to
`D:\Android\kernel` at some point for your own sanity, though nothing in
the build depends on the folder name.
