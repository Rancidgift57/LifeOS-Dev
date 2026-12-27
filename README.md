# LifeOS Dev

An offline-first personal assistant for Android: notes, tasks, reminders, a searchable knowledge base, automation, voice commands, DevOps monitoring, music control and an LG webOS TV remote, in one app.

Built with Kotlin and Jetpack Compose, with a small Go rule engine. Designed around a modest phone (Realme C15, 4 GB RAM, Android 11).

> **Project status: in development.** Earlier phases have been built and run in an Android emulator. The newer features (see [Feature status](#feature-status)) have not yet been confirmed by a build or a device test.

## Contents

- [Principles](#principles)
- [Feature status](#feature-status)
- [Architecture](#architecture)
- [Technology](#technology)
- [Project structure](#project-structure)
- [Getting started](#getting-started)
- [Android manifest](#android-manifest)
- [Building and testing](#building-and-testing)
- [Using the app](#using-the-app)
- [Connecting services](#connecting-services)
- [Go rule engine](#go-rule-engine)
- [Database](#database)
- [Backup, restore and merge](#backup-restore-and-merge)
- [Security and privacy](#security-and-privacy)
- [Troubleshooting](#troubleshooting)
- [Limitations](#limitations)
- [Roadmap](#roadmap)
- [Third-party components](#third-party-components)
- [License](#license)
- [Contact](#contact)
- [Thank you](#thank-you)

## Principles

- **The phone is the source of truth.** Core data lives in a local database.
- **Offline first.** Notes, tasks, reminders, search and local commands need no internet.
- **Cloud is optional.** AI and DevOps features work only if you configure them.
- **Allowlisted actions only.** Speech and AI output can't run arbitrary commands or code.

## Feature status

"Built" means the project owner reported a successful build containing the feature. It doesn't mean every behaviour was tested.

| Area | Features | Status |
|---|---|---|
| Notes | Create, edit, delete, search, categories, sort, pin, favorite | Built |
| Tasks | Priority, category, due date, overdue, completion | Built |
| Reminders | Notifications, snooze, done, restore after reboot | Built, device behaviour unverified |
| Knowledge | Tags, source, ranked keyword search | Built |
| Assistant | Typed and spoken commands | Built |
| Network | Online, offline and limited-connection status | Built |
| Cloud AI | OpenAI-compatible provider, encrypted key | Built |
| Automation | Event rules: create task or notify | Built |
| DevOps | Read-only GitHub and Jenkins views | Built |
| Monitoring | HTTP health checks and alerts | Unverified |
| Backup | Encrypted backup and restore | Unverified |
| Attachments | Images, PDFs and text files on notes | Unverified |
| Sync | Manual merge from a backup file | Unverified |
| Music | YouTube Music launch, controls, listening history, suggestions | Unverified |
| Wake word | Offline "Hey LifeOS" with Vosk | Unverified |
| TV | LG webOS remote, discovery, Wake-on-LAN, inputs | Unverified, not tried on a TV |
| Go engine | Rule matching on arm64 | Go tests pass, not run on a phone |

## Architecture

A single Android module, separated by package.

```mermaid
flowchart TD
    UI[Jetpack Compose screens] --> VM[ViewModels]
    VM --> UC[Use cases]
    UC --> REPO[Repository interfaces]
    REPO --> ROOM[(Room / SQLite)]
    VM --> INT[Integrations: AI, GitHub, Jenkins, Music, TV]
    VOICE[Wake word service] --> CMD[Command executor]
    VM --> CMD
    CMD --> UC
    CMD --> INT
    ROOM -- database triggers --> EV[Events]
    EV --> AUTO[Automation engine]
    AUTO --> GO[Go matcher, with Kotlin fallback]
```

Some simpler screens read a DAO or client directly rather than going through a ViewModel and use case.

**How automation works:** SQLite triggers record an event in the same transaction as the change. While the app is visible, the engine processes pending events. Actions and event completion are committed together, so a task isn't created twice. An event that keeps failing is parked after three attempts.

## Technology

| Component | Version |
|---|---|
| Android Gradle Plugin | 9.5.3 |
| Kotlin | 2.2.10 |
| Compose BOM | 2026.02.01 |
| Lifecycle | 2.11.1 |
| Navigation Compose | 2.9.8 |
| Room / KSP | 2.8.4 / 2.3.10 |
| WorkManager | 2.12.0 |
| Vosk Android | 0.3.75 |
| OkHttp | 4.12.0 |
| Go | 1.22 or later |
| SDK | minimum 26, compile and target 37 |

Exact versions are in `gradle/libs.versions.toml`. Native libraries are packaged for `arm64-v8a` and `x86_64`.

## Project structure

```text
LifeOSDev/
├── app/src/main/
│   ├── assets/
│   │   ├── model-en-us/          speech model (download, not in Git)
│   │   └── webos_register.json   TV pairing data
│   ├── java/com/lifeos/dev/
│   │   ├── app/navigation/       screens and routes
│   │   ├── core/                 database, security, backup, automation,
│   │   │                         monitoring, networking, notifications
│   │   ├── data/                 entities, DAOs, mappers, repositories
│   │   ├── domain/               models, repository contracts, use cases
│   │   ├── feature/              one package per screen
│   │   └── integrations/         ai, github, jenkins, music, tv, wake
│   ├── jniLibs/arm64-v8a/        compiled Go engine
│   ├── res/
│   └── AndroidManifest.xml
├── app/src/test/                 unit tests
├── app/src/androidTest/          database and migration tests
├── go-engine/                    Go source and tests
├── gradle/libs.versions.toml
└── docs/
```

## Getting started

### Requirements

- Android Studio with the Android SDK
- Git
- An Android 8.0+ phone with USB debugging, or an emulator
- Go 1.22+ only if you want to change the Go engine

The commands below are for Windows PowerShell.

### 1. Clone

```powershell
git clone https://github.com/YOUR_USERNAME/LifeOSDev.git
cd LifeOSDev
```

### 2. Download the speech model

Needed for the wake word only.

```powershell
Invoke-WebRequest https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip -OutFile model.zip
New-Item -ItemType Directory -Force app\src\main\assets
Expand-Archive model.zip -DestinationPath app\src\main\assets
Rename-Item app\src\main\assets\vosk-model-small-en-us-0.15 model-en-us
Set-Content app\src\main\assets\model-en-us\uuid "small-en-us-0.15"
Remove-Item model.zip
```

### 3. Open and sync

Open the folder in Android Studio and let Gradle sync. Make sure the root `build.gradle.kts` lists the KSP plugin:

```kotlin
alias(libs.plugins.ksp) apply false
```

## Android manifest

`app/src/main/AndroidManifest.xml` must contain the entries below. Keep the template's existing `<activity>`, icon, label and theme.

Above `<application>`:

```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
<uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
<uses-permission android:name="android.permission.SCHEDULE_EXACT_ALARM" />
<uses-permission android:name="android.permission.RECORD_AUDIO" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_MICROPHONE" />

<queries>
    <intent>
        <action android:name="android.speech.RecognitionService" />
    </intent>
    <package android:name="com.google.android.apps.youtube.music" />
</queries>
```

On the `<application>` tag:

```xml
android:allowBackup="false"
```

Add `android:usesCleartextTraffic="true"` **only** if you need `http://` for a Jenkins server, health check or older TV on your home network.

Inside `<application>`:

```xml
<receiver android:name=".core.notifications.ReminderReceiver" android:exported="false" />
<receiver android:name=".core.notifications.BootReceiver" android:exported="false">
    <intent-filter>
        <action android:name="android.intent.action.BOOT_COMPLETED" />
        <action android:name="android.intent.action.MY_PACKAGE_REPLACED" />
        <action android:name="android.intent.action.TIME_SET" />
        <action android:name="android.intent.action.TIMEZONE_CHANGED" />
    </intent-filter>
</receiver>

<service
    android:name=".integrations.music.MusicNotificationListener"
    android:exported="false"
    android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE">
    <intent-filter>
        <action android:name="android.service.notification.NotificationListenerService" />
    </intent-filter>
</service>

<service
    android:name=".integrations.wake.WakeWordService"
    android:exported="false"
    android:foregroundServiceType="microphone" />

<provider
    android:name="androidx.core.content.FileProvider"
    android:authorities="${applicationId}.files"
    android:exported="false"
    android:grantUriPermissions="true">
    <meta-data
        android:name="android.support.FILE_PROVIDER_PATHS"
        android:resource="@xml/attachment_paths" />
</provider>
```

## Building and testing

### Debug build

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
.\gradlew.bat installDebug
```

### Database tests

```powershell
.\gradlew.bat connectedDebugAndroidTest
```

> ⚠️ This normally **uninstalls the app and deletes its data** on every connected device. Use an emulator.

### Signed release build

1. Create a key once, outside the project:

```powershell
& "$env:ProgramFiles\Android\Android Studio\jbr\bin\keytool.exe" -genkeypair -v -keystore "$env:USERPROFILE\lifeos-release.jks" -alias lifeos -keyalg RSA -keysize 4096 -validity 10000
```

2. Create `keystore.properties` in the project root (never commit it):

```properties
storeFile=C:/Users/YOUR_NAME/lifeos-release.jks
storePassword=YOUR_PASSWORD
keyAlias=lifeos
keyPassword=YOUR_PASSWORD
```

3. Build and install:

```powershell
.\gradlew.bat testDebugUnitTest assembleRelease
adb install -r app\build\outputs\apk\release\app-release.apk
```

A release build can't replace a debug install. Back up your data before uninstalling. Keep the key file and password safe: without them you can't update the app.

A manual device checklist is in `docs/testing.md`.

## Using the app

### Assistant commands

| You say or type | Result |
|---|---|
| `create note about Jenkins` | New note |
| `show my notes` | Lists notes |
| `search Docker` | Searches notes and knowledge |
| `create task renew domain` | New task |
| `complete task renew domain` | Marks the task done |
| `show pending tasks` | Lists open tasks |
| `remind me to stretch in 10 minutes` | Sets a reminder |
| `show today's reminders` | Lists today's upcoming reminders |
| `check internet` | Network status |
| `play relaxing music` | Asks YouTube Music to play |
| `search music for Believer` | Opens a music search |
| `pause`, `resume`, `next song` | Media controls |
| `increase volume` | Phone volume, or asks phone or TV if a TV is saved |
| `mute the TV`, `go home on TV` | TV control |
| `confirm turn off the TV` | TV power off |

### Wake word

Go to **Settings → Wake word → Start listening**, say "Hey LifeOS", wait for "Yes?", then give a command. A notification shows while the microphone is on. It doesn't restart after a reboot. Music requests show a notification to tap.

### Automation

Choose a trigger (note created, task created, task completed, Jenkins build failed), an optional title filter and an action (create task or notify). Jenkins failures are detected when you open or refresh the job list.

### Music

Allow notification access on the **Music** screen for song details, controls and listening history. A song scores positively only when **more than 50%** is heard. Free YouTube Music behaviour and advertisements are unchanged.

### TV remote

1. Connect the phone and TV to the same network.
2. Open **TV remote**, search or enter the IP address, and save the TV.
3. Tap **Check TV** and accept the prompt on the television.

Power on uses Wake-on-LAN, so it needs the TV's MAC address and a TV setting that allows network wake-up.

## Connecting services

Enter secrets in the app. **Never commit them or paste them into issues.**

| Service | Credential | Where in the app |
|---|---|---|
| Groq or another OpenAI-compatible provider | API key | Settings → Cloud AI |
| GitHub | Fine-grained token with read-only Contents, Pull requests and Actions | DevOps → GitHub |
| Jenkins | API token of a read-only user | DevOps → Jenkins |

Cloud providers may apply usage limits or charges. The default AI model can be changed in Settings.

## Go rule engine

The engine decides which automation rules match an event. It stores nothing; Kotlin owns the database. On arm64 phones the app runs it as a short-lived process. Elsewhere, or if it fails, Kotlin matching is used.

Test it:

```powershell
cd go-engine
go fmt ./...
go vet ./...
go test ./...
```

Rebuild the binary used by the app:

```powershell
$env:GOOS="android"; $env:GOARCH="arm64"; $env:CGO_ENABLED="0"
go build -trimpath -ldflags="-s -w" -o ../app/src/main/jniLibs/arm64-v8a/libgoengine.so ./cmd/engine
Remove-Item Env:GOOS, Env:GOARCH, Env:CGO_ENABLED
cd ..
```

To confirm it ran, check **Automation → Recent events** for `(Go)`.

## Database

Room database `lifeos.db`, currently version 6. Migrations are explicit and never destructive.

| Version | Adds |
|---|---|
| 1 | `notes`, `tasks`, `reminders` |
| 2 | Note pin and favorite |
| 3 | `knowledge` |
| 4 | `events`, `rules` and event triggers |
| 5 | `endpoints`, `checks` |
| 6 | `music_tracks` |

For any schema change: raise the version, write a migration, register it and extend `MigrationTest`.

## Backup, restore and merge

Find these under **Settings → Backup**.

- **Create:** a `.losb` file encrypted with your passphrase (at least 10 characters), using PBKDF2 and AES-256-GCM.
- **Restore:** replaces current data with the backup.
- **Merge:** adds and updates from another device. If both edited an item since the last merge, both versions are kept. Deletions aren't copied.

**Included:** notes, tasks, reminders, knowledge, rules, monitored services.
**Not included:** attachments, listening history, event history, tokens, keys and connection settings.

If you lose the passphrase, the backup can't be recovered.

## Security and privacy

- Tokens and API keys are encrypted with Android Keystore-backed keys.
- Cloud AI receives only a question you choose to send.
- Wake word recognition runs on the phone and stores no audio.
- The separate "Speak" and hands-free modes use Android's speech service, which may send audio online.
- Notification access technically allows reading all notifications. The app uses it only for media sessions.
- TV certificates are pinned on first connection.
- The database relies on Android's storage encryption and has no app lock.
- `http://` connections are unencrypted, including any credentials sent over them.

This project hasn't had an independent security audit.

## Troubleshooting

| Problem | Check |
|---|---|
| `Migration didn't properly handle` | Source files are mixed versions. Update them together. Don't uninstall if you need the data. |
| Crash when opening an attachment | The `FileProvider` entry is missing from the manifest. |
| "Speech model is missing" | `app/src/main/assets/model-en-us` and its `uuid` file must exist. |
| Reminders late or missing | Allow notifications, auto-start and background activity for the app. |
| YouTube Music "not installed" | The `<package>` entry is missing from `<queries>`. |
| Music details don't appear | Turn notification access off and on again. |
| TV doesn't respond | Same network, TV mobile control enabled, and possibly cleartext for older models. |

To capture a crash:

```powershell
adb logcat -b crash -c
# reproduce the crash, then:
adb logcat -b crash -d
```

## Limitations

- Automation runs while the app is visible, not continuously.
- Health checks run at most about every 15 minutes and can be delayed by Android.
- GitHub and Jenkins views are read-only and show limited results. Jenkins folders aren't supported.
- The assistant understands a fixed set of English phrases.
- YouTube Music may not start the exact song requested.
- TV features vary by model and webOS version.

## Roadmap

- Verify the unverified features on a real phone and TV
- Performance and battery measurements
- App lock
- Attachments in backups
- Automatic sync with deletion handling
- Richer music recommendations (mood and genre)
- Full-text search

## Third-party components

- [Vosk](https://alphacephei.com/vosk/) speech recognition and models
- [OkHttp](https://square.github.io/okhttp/)
- TV registration data taken from [aiowebostv](https://pypi.org/project/aiowebostv/) (Apache-2.0)
- AndroidX and Jetpack libraries

Check each component's license before redistributing builds.

## License

Released under the [MIT License](LICENSE). Third-party components keep their own licenses, including the Apache-2.0 TV registration data.

## Contact

Questions, ideas or bug reports:

- **Email:** [nnair7598@gmail.com](mailto:nnair7598@gmail.com)
- **Issues:** use the repository's Issues tab

Please don't include passwords, tokens, API keys or private data.

## Thank you

<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 640 240" width="640" height="240" role="img" aria-label="Thank you for visiting LifeOS Dev" xmlns:c2pa="http://c2pa.org/manifest">
  <rect width="640" height="240" rx="20" fill="#004f51"/>
  <rect x="14" y="14" width="612" height="212" rx="12" fill="none" stroke="#80d4d6" stroke-width="2"/>
  <g font-family="Segoe UI, Helvetica, Arial, sans-serif" text-anchor="middle">
    <text x="320" y="100" font-size="52" font-weight="700" fill="#ffffff">Thank you!</text>
    <text x="320" y="145" font-size="20" fill="#9cf1f2">Thanks for visiting LifeOS Dev.</text>
    <text x="320" y="180" font-size="16" fill="#9cf1f2">Feedback, ideas and bug reports are welcome.</text>
  </g>
<metadata><c2pa:manifest>AAAWgmp1bWIAAAAeanVtZGMycGEAEQAQgAAAqgA4m3EDYzJwYQAAABZcanVtYgAAAEdqdW1kYzJtYQARABCAAACqADibcQN1cm46YzJwYTpjNDlkNDc1MC1hNTU5LTRhYmItYWExZi00ZTQ1OTczZDU4YjAAAAADl2p1bWIAAAApanVtZGMyYXMAEQAQgAAAqgA4m3EDYzJwYS5hc3NlcnRpb25zAAAAALxqdW1iAAAARGp1bWRjYm9yABEAEIAAAKoAOJtxE2MycGEuaW5ncmVkaWVudC52MwAAAAAYYzJzaFRgMjRyKF9Is/vOCpoMHg8AAABwY2JvcqNpZGM6Zm9ybWF0bWltYWdlL3N2Zyt4bWxqaW5zdGFuY2VJRHgseG1wOmlpZDpkOWJkYTg4MS02MjZhLTQ0MzQtYjU4Yy1mOTA1ZGU5M2RiNmNscmVsYXRpb25zaGlwaHBhcmVudE9mAAAB4mp1bWIAAABBanVtZGNib3IAEQAQgAAAqgA4m3ETYzJwYS5hY3Rpb25zLnYyAAAAABhjMnNo2/wJ5ZNyFAkhrdWpvv/3UwAAAZljYm9yomdhY3Rpb25zgqJmYWN0aW9ua2MycGEub3BlbmVkanBhcmFtZXRlcnOha2luZ3JlZGllbnRzgaJjdXJseC1zZWxmI2p1bWJmPWMycGEuYXNzZXJ0aW9ucy9jMnBhLmluZ3JlZGllbnQudjNkaGFzaFgg20ftrR0Za8tWxQzGDb31cN5yxognMazg5jiPksJhWLKkZmFjdGlvbngdY29tLmFudGhyb3BpYy5jbGF1ZGUucHJvdmlkZWRqcGFyYW1ldGVyc6F4H2NvbS5hbnRocm9waWMub3JpZ2luLWNvbmZpZGVuY2VndW5rbm93bmtkZXNjcmlwdGlvbnhmQ2xhdWRlIHByb3ZpZGVkIHRoaXMgZmlsZSBhdCB0aGUgcmVxdWVzdCBvZiBhIHVzZXIgYW5kIG1heSBoYXZlIGNyZWF0ZWQgb3IgbW9kaWZpZWQgdGhlIGZpbGUgY29udGVudHMubXNvZnR3YXJlQWdlbnShZG5hbWVmQ2xhdWRlcmFsbEFjdGlvbnNJbmNsdWRlZPUAAADIanVtYgAAAEBqdW1kY2JvcgARABCAAACqADibcRNjMnBhLmhhc2guZGF0YQAAAAAYYzJzaPk+ahnblV+7o0v04hZi7lwAAACAY2JvcqVjYWxnZnNoYTI1NmNwYWRMAAAAAAAAAAAAAAAAZGhhc2hYILTZEcweyan9BojKge6kNsIqRc1vzzNzLZ8pH5JU+0vlZG5hbWVuanVtYmYgbWFuaWZlc3RqZXhjbHVzaW9uc4GiZXN0YXJ0GQLwZmxlbmd0aBkeBAAAAj5qdW1iAAAAJ2p1bWRjMmNsABEAEIAAAKoAOJtxA2MycGEuY2xhaW0udjIAAAACD2Nib3KlY2FsZ2ZzaGEyNTZpc2lnbmF0dXJleE1zZWxmI2p1bWJmPS9jMnBhL3VybjpjMnBhOmM0OWQ0NzUwLWE1NTktNGFiYi1hYTFmLTRlNDU5NzNkNThiMC9jMnBhLnNpZ25hdHVyZWppbnN0YW5jZUlEeCx4bXA6aWlkOmJjNGJhYjA1LTZmMWEtNGQxMS1hOWEwLWY3ZjM2ZjgzMzZhMHJjcmVhdGVkX2Fzc2VydGlvbnODomN1cmx4LXNlbGYjanVtYmY9YzJwYS5hc3NlcnRpb25zL2MycGEuaW5ncmVkaWVudC52M2RoYXNoWCDbR+2tHRlry1bFDMYNvfVw3nLGiCcxrODmOI+SwmFYsqJjdXJseCpzZWxmI2p1bWJmPWMycGEuYXNzZXJ0aW9ucy9jMnBhLmFjdGlvbnMudjJkaGFzaFggZEYCkxVWzxnr7jqsQEAMuvc45lGTdoKA7y12mK5OH2CiY3VybHgpc2VsZiNqdW1iZj1jMnBhLmFzc2VydGlvbnMvYzJwYS5oYXNoLmRhdGFkaGFzaFggwc3Kb5wYZY/9nE4xv557Pd7Okkdng6WVXiWzaZOk2Cp0Y2xhaW1fZ2VuZXJhdG9yX2luZm+jZG5hbWVvQW50aHJvcGljIEZpbGVzZ3ZlcnNpb25lMS4wLjBrc3BlY1ZlcnNpb25lMi40LjAAABA4anVtYgAAAChqdW1kYzJjcwARABCAAACqADibcQNjMnBhLnNpZ25hdHVyZQAAABAIY2JvctKEWQISogEmGCFZAgowggIGMIIBjaADAgECAhRA5aAK7sI50L64g/oGQgU9Z1UTADAKBggqhkjOPQQDAzBJMRcwFQYDVQQKEw5BbnRocm9waWMsIFBCQzEuMCwGA1UEAxMlQW50aHJvcGljIENvbnRlbnQgQ3JlZGVudGlhbHMgUm9vdCBDQTAeFw0yNjA4MDcxODQzNTZaFw0yODA4MDYxOTQzNTZaMEQxFzAVBgNVBAoTDkFudGhyb3BpYywgUEJDMSkwJwYDVQQDEyBBbnRocm9waWMgQ2xhdWRlIENvbnRlbnQgU2lnbmluZzBZMBMGByqGSM49AgEGCCqGSM49AwEHA0IABJh6CmvLUBgFFNU0vUKlOVtE6djd17L5SuwX0LemFisBM3dkd/3cyjxFA3Qo5S46fX0/ihY0VZ7mfb9KF703t5OjWDBWMA4GA1UdDwEB/wQEAwIHgDAVBgNVHSUEDjAMBgorBgEEAYPoXgIBMAwGA1UdEwEB/wQCMAAwHwYDVR0jBBgwFoAUzlHiBIFOZFsj+OPEz5o+nMHXXMIwCgYIKoZIzj0EAwMDZwAwZAIwMXMdFJ4BetLLVY7ORuE9noqbbAZOZn/aArXyTwFAZfKrPzxF2vPoJNf1+UCdg1XGAjBwX1zd9WGqYkqmL5SFqw1QySjr1zJfpJM9+1rdDwSPLMOPOjKuiXjoU/pUUeG9RwmhY3BhZFkNngAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAPZYQA3Fns+1EoNLHNybzV5IpH2r0BT4fx4Lgj+A580D7116QrB6BkEbDa4/TflpSD2PRNeBC+xp4mvO+IGKy7hfZR4=</c2pa:manifest></metadata></svg>
