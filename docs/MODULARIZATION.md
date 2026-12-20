# Module boundaries

The app has ten modules with source code. The Gradle projects `:core` and
`:feature` group the libraries below them. They contain no code.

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

```mermaid
flowchart TD
    app[":app"] --> auth[":feature:authentication"]
    app --> map[":feature:map"]
    app --> friends[":feature:friends"]
    app --> settings[":feature:settings"]
    app --> location[":location"]
    app --> data[":data"]
    app --> ui[":core:ui"]
    app --> common[":core:common"]
    map & friends & settings --> location
    map & friends & settings & auth --> ui
    map & friends & settings & auth --> data
    map & friends & settings --> common
    location --> data
    location & data & ui --> common
```

## Rules for future changes

- Features never depend on one another or on the application. The app owns the
  navigation host and supplies the main activity intent factory for notifications.
- Only the map feature uses the Mapbox SDK. The foreground service publishes raw
  fixes and a separate display correction. The map applies eligible corrections
  when rendering. Proximity, storage and uploads keep using acquired locations.
- Core has no dependency on data or features. Data and location have no Compose
  dependency. Keep wire formats, Retrofit responses and Room entities inside data.
- The app passes `BuildConfig.BASE_URL` to `networkModule(baseUrl)` and its version
  name to settings. Libraries share the Android library defaults in the root build.
- Resources live with the module using them. Shared labels go in core UI or,
  when also used in notifications, core common. Keep English and Polish together.
- Use `implementation` for internal dependencies and declare what each consumer
  uses. Test helpers are available via `testImplementation(project(":core:testing"))`.
- Keep unit tests beside the code they exercise. Device tests live in data, map,
  friends and app. See [the architecture guide](ARCHITECTURE.md) for package names.

## Tests and builds

Run `./gradlew test lint assembleDebug` from the root. The app retains all three
debug flavors and all six flavor and build type combinations.
Existing ADB profiles still use the app's `run<Variant>` tasks. Use `:app:assembleProductionRelease` and
`:app:assembleProductionPremiumRelease` to check signed, optimized production APKs.
