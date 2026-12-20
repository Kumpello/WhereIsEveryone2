# WhereIsEveryone

WhereIsEveryone is a real-time location sharing Android application that allows users to see their friends' locations on a map, manage their friend list, and share their own profile using modern technologies like NFC and QR codes.

## 🚀 Features

- **Real-time Map**: Interactive map using Mapbox SDK to visualize friends' locations.
- **Location Tracking**: Foreground service for reliable background location updates.
- **Car mode**: Road-aware driving map, speed display, driver speed comparison,
  road-based interception and arrival estimates, and fastest GPS acquisition while charging. See
  [car mode and refresh behavior](docs/CAR_MODE.md).
- **Points of interest**: Save up to five named places, share them with accepted
  friends, and navigate with the in-app compass. See [points of interest](docs/POINTS_OF_INTEREST.md).
- **Friend Management**:
    - **NFC Sharing**: Share your profile by tapping devices.
    - **QR/URI Support**: Add friends via deep links or scanning.
- **Authentication**: Secure login and sign-up flows with encrypted data storage.
- **Remember password**: An optional checkbox on login and sign-up saves the
  username and password after successful authentication. Login restores the saved
  pair; sign-up starts with empty fields. Credentials use the existing encrypted
  DataStore, survive logout, and are removed immediately when the toggle is turned off.
- **Local Persistence**: Offline support and data caching using Room database.
- **Modern UI**: Fully built with Jetpack Compose following Material 3 guidelines.

## 🛠 Tech Stack

### UI & UX
- **Jetpack Compose**: Modern toolkit for building native UI.
- **Material 3**: Latest Android design system.
- **Compose Navigation**: Type-safe navigation between screens.
- **Splashscreen API**: For a smooth app startup experience.

### Architecture & DI
- **MVI / Layered Architecture**: UI, repositories, and reusable use cases with clear module boundaries.
- **Koin**: Lightweight dependency injection framework.
- **Kotlin Coroutines & Flow**: Asynchronous programming and reactive data streams.

### Networking & Data
- **Retrofit 2**: Type-safe HTTP client.
- **Moshi**: Modern JSON library for Android and Java.
- **Room Database**: SQLite object mapping library.
- **DataStore**: Modern data storage solution for preferences.

### Tools & Services
- **Mapbox Maps SDK**: High-performance map rendering.
- **Google Play Services**: Location and Code Scanner.
- **Timber**: Tree-based logging.
- **ZXing**: QR code generation and processing.
- **Tink**: Multi-platform, cross-language library for cryptographic tasks.

### Testing
- **JUnit 4**: Unit testing.
- **MockK**: Mocking library for Kotlin.
- **Turbine**: A small testing library for kotlinx.coroutines Flow.
- **Espresso / Compose UI Test**: Instrumented UI testing.

## 📂 Project Structure

The app uses ten Gradle modules with the existing MVI architecture.

| Module | Responsibility |
| --- | --- |
| `:app` | Activities, cross-feature navigation, Koin assembly, app variants, signing, and ADB tasks. |
| `:core:common` | Shared immutable models, coordinates, formatting, deep links and serialized route types. |
| `:core:ui` | Compose design system, screen state, BaseViewModel, friend display models and reusable UI. |
| `:core:testing` | Shared coroutine dispatcher rule for local tests. |
| `:data` | Network and Room adapters, repositories, friends polling, persisted sessions and sharing operations. |
| `:location` | Foreground service, acquisition, upload scheduling, motion, proximity and notifications. |
| `:feature:authentication` | Splash, login, sign-up, validation and remembered credentials. |
| `:feature:map` | Mapbox integration, driving controls, location permission UI, status and points of interest. |
| `:feature:friends` | Friend management, invitation links, QR codes and NFC sharing. |
| `:feature:settings` | Preferences, account actions and the open-source licenses screen. |

Features are independent of each other. See [module boundaries](docs/MODULARIZATION.md)
for the dependency graph, testing and build commands.

Packages follow module ownership and UI/data/domain responsibilities. See the
[architecture audit and package layout](docs/ARCHITECTURE.md) for the conventions
and compatibility decisions.

## Android Studio run configurations

Connect one authorized ADB device, select one of the profiles below, and click
**Run**. Each profile builds, installs, and launches that exact variant, regardless
of the variant selected in Android Studio.

| Flavor | Debug | Release |
| --- | --- | --- |
| Development | **Development Debug (ADB)** | **Development Release (ADB)** |
| Production | **Production Debug (ADB)** | **Production Release (ADB)** |
| Production Premium | **Production Premium Debug (ADB)** | **Production Premium Release (ADB)** |

**Production Release Vulkan (ADB)** builds and runs the production release with
`-PmapboxVulkan=true`. It requires an ARM64 device running Android 12 or newer.

These Gradle profiles select the device through ADB; the IDE's device selector shows
**not applicable**. If multiple devices are connected, set
`-PandroidRunSerial=SERIAL` in the profile's Gradle arguments. Release variants use
the existing release signing configuration. Installation preserves app data.

For IDE debugging, use **app**, choose the variant in **Build > Select Build
Variant**, and select your phone in the IDE. Debug variants support **Debug**.

## UI design system

The UI foundations, reusable components, accessibility rules, and design audit are
documented in [the design system](docs/DESIGN_SYSTEM.md).

Map rendering optimizations, optional Vulkan builds, and device profiling are
documented in [the map performance guide](docs/MAP_PERFORMANCE.md).

## Coroutine dispatchers

- ViewModel reducers, UI actions, and `SideEffect.AsyncWork` start on Main via
  `viewModelScope`. `trigger` accepts events from any thread and dispatches reduction
  and state assignment to Main. Async work should call main-safe suspend APIs.
- Map and friends view-state calculations run on an injectable `Default` dispatcher.
  The initial view state uses the cheap, empty constructor state; the latest populated
  state is mapped asynchronously when collected. Keep `toViewState` pure: it computes
  an immutable snapshot on Default, then returns to Main for publication. API friend-list
  conversion also runs on Default before sending a result event to the reducer.
- Initialization launches independent operations on Main; suspending I/O releases Main
  while waiting. Username loading must not gate location observation. Reducers only
  return state and side-effect descriptions; they must not launch requests themselves.
- Encrypted preferences initialize the keyset and encrypt/decrypt on an injectable
  `IO` dispatcher. Device-ID settings fallback and synchronous database clearing also
  use `IO`. Proximity distance calculations use `Default`.
- Retrofit suspend calls, Room suspend DAOs, and DataStore manage their own I/O.
  Thin use cases and lightweight validation/mapping functions inherit the caller's
  context; they don't need an extra I/O switch.
- `PreferencesManager.getCached` may block on a cache miss and is reserved for
  OkHttp's synchronous worker-thread interceptor. Coroutine callers use `get` or `observe`.
- Rethrow `CancellationException`; cancellation must not become a failure toast,
  authentication fallback, or retry. Tests can supply dispatchers through constructors.

## Logging

Logging follows the build type (`BuildConfig.DEBUG`), independently of the server flavor.
All debug variants use Timber's `DebugTree`; all release variants use `ProductionTree`.
Release logs go to Android Logcat. They are not uploaded or persisted to an app log file.

| Level | Use | Release output |
|-------|-----|----------------|
| Verbose / Debug | UI and service lifecycle, polling, successful operations, intermediate retries, NFC protocol negotiation | No |
| Info | Optional routine milestones | No |
| Warn | Recoverable failures, HTTP 4xx, exhausted network retries, device capability fallbacks | Yes |
| Error / Assert | HTTP 5xx, unexpected failures, permission failures preventing location updates, encrypted storage failures | Yes |

Log HTTP failures once in the repository via `Timber.tag(TAG).httpFailure("Operation", statusCode)`.
Callers may log debug context or exceptions that bypass the repository's response handling.
Use stable tags and operation names. Never log credentials, tokens, usernames, coordinates,
user messages, full URLs/deep links, HTTP bodies, or NFC payloads, even at debug level.
Pass exceptions as the throwable argument with a safe message, e.g.
`Timber.tag(TAG).w(error, "Unable to update status")`; never interpolate `error.message`.
Debug builds retain full exception details for diagnosis. Release logs retain only the
safe context and exception type; throwable messages, causes, and stack traces are removed.
Coroutine cancellation is omitted from release logs.

Koin's direct Android logger is disabled in release builds so it cannot bypass this
policy with arbitrary dependency messages. Third-party SDK and Android system logs
are outside the Timber policy.

To inspect production diagnostics, select the installed app process in Android Studio
Logcat and filter with `level:WARN`, or use `adb logcat --pid=<app-pid> '*:W'`.
Production logging does not require a server or dependency change.

## 📄 Licenses

### Project License
Copyright (c) 2026 Michał Kukulski. Licensed under the **Apache License, Version 2.0**. See the [LICENSE](LICENSE) file for details.

### Dependency Licenses
This project uses several open-source libraries. Below is a list of their respective licenses:

| Dependency | License |
|------------|---------|
| AndroidX Libraries | Apache License 2.0 |
| Jetpack Compose | Apache License 2.0 |
| Kotlin Coroutines / Serialization | Apache License 2.0 |
| Koin | Apache License 2.0 |
| Retrofit / OkHttp / Moshi | Apache License 2.0 |
| Room Persistence | Apache License 2.0 |
| Mapbox Maps SDK | Mapbox Terms of Service |
| Timber | Apache License 2.0 |
| ZXing (Core) | Apache License 2.0 |
| Tink (Cryptography) | Apache License 2.0 |
| MockK | Apache License 2.0 |
| Turbine | Apache License 2.0 |
| JUnit 4 | Eclipse Public License 1.0 |

## Google Play beta releases

See [Google Play beta setup](docs/GOOGLE_PLAY_BETA.md) for the first internal release,
signing and service-account secrets, and automatic OpenGL and Vulkan bundle uploads from master.
