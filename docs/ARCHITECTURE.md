# Architecture and package layout

This app follows Google's UI/data separation and optional domain-layer guidance,
using the existing MVI ViewModels, StateFlow, Compose, coroutines, and Koin.
Google defines responsibilities and dependency boundaries rather than one required
package tree. The layout below makes those responsibilities visible in this project.

## Module packages

All prefixes start with `com.kumpello.whereiseveryone`.

| Module | Package layout |
| --- | --- |
| `:app` | `app` for startup, `app.logging` for release logging, and the existing Android activity packages. |
| `:core:common` | `core.model`, `core.util`, `core.navigation`. |
| `:core:ui` | `core.presentation`, `core.ui.{components,mapper,model,theme,util}`. |
| `:core:testing` | `core.testing` for local test helpers. |
| `:data` | `data.sharing`, `data.repository`, `data.repository.preferences`, `data.model`, `data.network.api`, `data.network.model`, `data.network.interceptor`, `data.local.database`, `data.local.preferences`, `data.device`, `data.session`, `data.logging`, and `data.di`. |
| `:feature:authentication` | `feature.authentication.ui.{login,signup,splash,components}`, `domain.{usecase,model}`, `navigation`, and `di`. |
| `:feature:map` | `feature.map.{ui,domain,permissions,location,di}`. |
| `:feature:friends` | `feature.friends.{ui,domain,nfc,di}`. |
| `:feature:settings` | `feature.settings.{ui,domain,di}`. |
| `:location` | `location` and `location.{di,navigation,notifications,proximity,upload}`. |

## Ownership

The application assembles Koin modules and navigation. It supplies the notification
intent factory and the friend display mapper shared by map and friends. Each feature
registers its own ViewModels. Shared stop, resume and paused-list operations live
with the sharing repository in data.

`FriendsStateRepository` owns polling and Room caching. Both sources produce
`FriendLocalData` for callers. The network repository handles wire fields and page
validation. Data also translates point-limit conflicts into a typed error and
saves sessions for both login and account creation. Credentials, Room entities,
network clients and DTOs stay inside data.

The foreground service uses `UserLocationRepository` and `LocationData`. Mapbox
observes the service via a provider owned by the map feature. Only the display
path uses corrected coordinates. Proximity checks use raw fixes and exclude
friends whose fixes are at least 30 minutes old. UI age labels can change
independently.

## Compatibility

App IDs, API paths, JSON field names, stored credentials, database tables, columns,
version, and filename remain unchanged. Room's generated schema identity is checked
after the package moves. Navigation routes have explicit serial names matching
their previous identifiers so route identities remain stable.

Android activities and the location/NFC services keep their existing component
class names for launcher, ADB, notification, and NFC compatibility. Those few
packages are intentional exceptions to the library prefix convention.

## References

- [Architecture overview](https://developer.android.com/topic/architecture)
- [Data layer and repository boundaries](https://developer.android.com/topic/architecture/data-layer)
- [Optional domain layer](https://developer.android.com/topic/architecture/domain-layer)
- [Module responsibilities and encapsulation](https://developer.android.com/topic/modularization/patterns)
