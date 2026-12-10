# Stratos Launcher

**Stratos Launcher** is a modular, production-grade Android launcher for **Minecraft: Java Edition** built with Kotlin, Jetpack Compose (Material 3), Hilt, Room, WorkManager, and a native C++ JNI runtime bridge.

## Architecture & Modules

| Module | Responsibility |
|---|---|
| `:core` | Domain models, Room database & DAOs, DataStore preferences, SHA-1 verifier, device capability detection, crash log store |
| `:auth` | Microsoft OAuth 2.0 Device Code & PKCE browser flow → Xbox Live → XSTS → Minecraft Services token, entitlement verification, Android Keystore `EncryptedSharedPreferences`, Skin/Cape API |
| `:downloader` | Mojang `version_manifest_v2.json` parser, SHA-1 verified parallel resumable downloader, Fabric/Quilt/Forge/NeoForge installers, Modrinth + CurseForge browser with dependency resolution, TCP Server List Ping (SLP), WorkManager background jobs |
| `:launcher` | Native C++ JNI JVM loader (`dlopen` `libjvm.so`), ARM64/ARMv7 Java 8/17/21 runtime manager, GL4ES / Zink (Vulkan) / MobileGlues renderer configuration, launch argument builder (`--quickPlayMultiplayer`), crash analyzer, foreground `GameLaunchService` |
| `:controls` | Customizable on-screen touch HUD (drag, resize, opacity, per-instance layouts, JSON import/export), gyroscope aiming, mouse emulation, physical keyboard/mouse/gamepad input routing |
| `:ui` | Landscape-first Material 3 Compose UI, dark theme with custom accent picker, interactive 3D-projected skin viewer, Splash, Home, Instances, Servers, Mods Browser, Accounts, Settings, Logs |
| `:app` | Application entry point, `MainActivity`, immersive `GameActivity`, adaptive launcher icons & splash assets |

## Build Instructions

### Android Studio
1. Install **Android Studio Ladybug (2024.2+)** with **JDK 17**, **Android SDK 35**, **NDK 26.3+**, and **CMake 3.22.1**.
2. Clone the repository and open it in Android Studio:
   ```bash
   git clone https://github.com/Xrezt-Hub/Stratos-Launcher.git
   ```
3. Run **Build → Build Bundle(s) / APK(s) → Build APK(s)** or from terminal:
   ```bash
   ./gradlew assembleDebug
   ```

### GitHub Actions
Copy `ci/android-build.yml` to `.github/workflows/android-build.yml` (GitHub OAuth requires manual workflow activation) to automatically build Debug and unsigned Release APKs on every push to `main`.

## Compliance
Stratos Launcher does not ship Minecraft game files, Mojang assets, or authentication bypasses. Users must sign in with a Microsoft account that owns Minecraft: Java Edition (or play official demo mode). Respects the Minecraft EULA and Microsoft identity terms.
