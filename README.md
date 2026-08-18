# AI Agent App — build instructions

## What this is
A working Android chat app that talks to any OpenAI-compatible endpoint
(NVIDIA NIM, Ollama, LM Studio, vLLM, OpenAI). It streams responses over SSE,
shows the model's `<think>...</think>` reasoning in a collapsible block, and
supports tool calling — but **every tool call requires an explicit tap on a
confirmation dialog before it executes.** There is no code path that runs a
tool automatically.

## What's intentionally NOT in this project
- No `AccessibilityService` — the app cannot read other apps' screens or
  inject taps/swipes into them.
- No silent/raw `su` execution. The one privileged-execution tool
  (`run_shell_command`) goes through Shizuku, which itself requires the user
  to grant permission in Shizuku's own separate approval UI, on top of this
  app's confirmation dialog.
- No background broadcast listeners that trigger autonomous actions.

If you need those specifically, you'll need to add them yourself — I'm not
going to build that combination even as a "starter."

## How to build the APK

### Option A — no install at all: GitHub Actions (recommended if you don't want to install anything)
1. Create a new **empty** repository on GitHub.
2. Push this whole `AIAgentApp` folder to it:
   ```bash
   cd AIAgentApp
   git init
   git add .
   git commit -m "init"
   git branch -M main
   git remote add origin https://github.com/YOUR_USERNAME/YOUR_REPO.git
   git push -u origin main
   ```
3. GitHub automatically runs `.github/workflows/build.yml` on push — it installs
   JDK, Android SDK, and Gradle itself on GitHub's servers, no local install needed.
4. On GitHub, open your repo → **Actions** tab → click the latest run → scroll to
   **Artifacts** → download `app-debug-apk` (a zip containing `app-debug.apk`).
5. Transfer that APK to your phone and install it (enable "install from unknown
   sources" first).

You can also trigger a build manually anytime from Actions → "Build APK" → "Run workflow".

### Option B — Android Studio (if you'd rather have a GUI / emulator / debugger)
1. Install **Android Studio** (Koala/2024.1 or newer).
2. `File > Open` → select the `AIAgentApp` folder.
3. Let Gradle sync (needs internet access to pull dependencies the first time).
4. Plug in a device (or start an emulator with Play Store image, API 26+).
5. `Build > Build Bundle(s) / APK(s) > Build APK(s)`.
6. The APK lands in `app/build/outputs/apk/debug/app-debug.apk`.

### Option C — command line only, no Android Studio GUI
1. Install JDK 17 and the Android SDK command-line tools (see links below).
2. Point `local.properties` at your SDK (`sdk.dir=/path/to/sdk`).
3. From the project root, run a locally installed Gradle:
   ```bash
   gradle assembleDebug
   ```
   (This project doesn't ship a `gradlew` wrapper jar, since that's a binary I
   can't generate without network access — installing Gradle itself, or using
   Option A, avoids needing it.)

## Configure your endpoint
Currently `AgentApp.kt` reads the base URL / API key from SharedPreferences
(`agent_config`). Easiest way to set them for a first test: add two lines in
`AgentApp.onCreate()` before `apiClient` is built, e.g.:
```kotlin
prefs.edit()
    .putString("base_url", "https://integrate.api.nvidia.com/v1")
    .putString("api_key", "YOUR_NIM_API_KEY")
    .apply()
```
Or wire up a simple Settings screen (not included here) that writes to the
same SharedPreferences keys.

## Enabling the floating orb
On first launch the app sends you to system settings to grant
"Display over other apps" — this is a manual toggle, Android does not allow
apps to grant it themselves. After granting it, start the bubble with:
```kotlin
startForegroundService(Intent(this, FloatingOrbService::class.java))
```
(wire this to a button in your UI — not auto-started on launch, by design.)

## Known gaps to finish before shipping
- `search_local_notes` tool has no UI yet for the user to actually add notes —
  wire `NoteDao.insert` to a simple form.
- No retry/backoff on network errors in `AgentApiClient`.
- Icon/launcher assets are placeholders — replace `mipmap/ic_launcher`.
