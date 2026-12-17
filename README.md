# Kotori

A lightweight semi-root (`uid=2000` / ADB shell) daemon and API for Android.
Run privileged shell commands (`pm install`, `cp`, `rm`, etc.) directly from companion apps without full root access.

---

## Features

- **Privileged Shell Execution (`uid=2000`)** — Powered by ADB wireless debugging.
- **Simple Local API (`KotoriApi`)** — Easy ping and command execution from any authorized Android app.
- **Ecosystem Ready** — Built to power package management and system-level utilities.

---

## Ecosystem

| Project | Description |
| :--- | :--- |
| **[Kotori](https://github.com/Blshu/Kotori)** | Privileged background daemon (`uid=2000`) |
| **[Hanayo](https://github.com/Blshu/Hanayo)** | Sileo-style package manager powered by Kotori |
| **[kotori-repo](https://github.com/Blshu/kotori-repo)** | Official GitHub-based repository (`repo.json` & Releases) |
| **APKADB** | GUI APK installer utility using `KotoriApi` |

---

## Requirements

- Android device with **Wireless Debugging** enabled (Android 11+ recommended)
- `INTERNET` permission in client apps communicating with `KotoriApi`

> **Tip:** When passing APKs or files between a client app and Kotori, store them in `context.getExternalFilesDir(null)` instead of `cacheDir` so the `shell` (`uid=2000`) user can read them without SELinux permission errors.

---

## Installation (JitPack)

[![](https://jitpack.io/v/Blshu/Kotori.svg)](https://jitpack.io/#Blshu/Kotori)

Add JitPack to your `settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("[https://jitpack.io](https://jitpack.io)") }
    }
}
```

Then add the dependency to your app's build.gradle.kts:
```kotlin
dependencies {
    implementation("com.github.Blshu:Kotori:v1.0.0") // Replace Tag with the latest release (e.g. v1.0.0)
}
```

## Usage (Client App)

```kotlin
// Check daemon connection
val ping = KotoriApi.ping()
if (ping.ok) {
    // Expected: PONG uid=2000
    println("Connected: ${ping.output}")
}

// Execute a shell command
val res = KotoriApi.exec("pm install -r /data/local/tmp/app.apk")
println(res.output)
```
## License
This project is licensed under the [MIT License](LICENSE).