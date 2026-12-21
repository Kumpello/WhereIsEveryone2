# WhereIsEveryone: Google Play beta setup

The workflow publishes two signed bundles for `com.kumpello.whereiseveryone` in the
same **internal testing** release. OpenGL ES supports Android 9+ (API 28).
Vulkan targets Android 12+ (API 31), ARM64, and Vulkan 1.1. Play serves the highest
compatible version code, so devices that cannot install the Vulkan bundle receive OpenGL.
Test Vulkan on representative hardware because Mapbox's preview has no runtime fallback.

## 1. Create the Play app

1. Open https://play.google.com/console/ and register/verify your developer account if needed.
2. Choose **Create app**, name it **WhereIsEveryone**, select its language, choose **App**,
   choose the intended pricing, and complete the declarations.
3. Open **Test and release → Testing → Internal testing**. This supports up to 100 testers.
   You can start an internal test before completing all store setup.
4. The first bundle fixes the package name: `com.kumpello.whereiseveryone`.

## 2. Configure Mapbox and signing

The existing ignored `keystore.properties` points to an existing release key. Back up that
key and its passwords securely. Reuse the correct registered upload key if the app already
exists in Play. Do not create a replacement key arbitrarily.

Create/copy a **public** Mapbox token starting with `pk.` from https://console.mapbox.com/.
Add `MAPBOX_PUBLIC_TOKEN=pk.…` to the local ignored `gradle.properties`. The separate
`MAPBOX_TOKEN` credential is used only for Maven downloads; never embed an `sk.` token
in the app. If previous APKs containing that download token have been shared, rotate it
in Mapbox and update local/CI download credentials.

For GitHub, open https://github.com/Kumpello/WhereIsEveryone2/settings/secrets/actions
and create these repository secrets (do not paste private values into chat):

| Secret | Value |
| --- | --- |
| `MAPBOX_TOKEN` | Mapbox Maven download credential |
| `MAPBOX_PUBLIC_TOKEN` | Public runtime map token beginning with `pk.` |
| `KEYSTORE_BASE64` | Base64 of the existing release/upload keystore |
| `KEYSTORE_PASSWORD` | Existing keystore password |
| `KEY_ALIAS` | Existing signing key alias |
| `KEY_PASSWORD` | Existing signing key password |
| `PLAY_SERVICE_ACCOUNT_JSON` | Complete service account key from section 5, as JSON or Base64 |

On Linux, base64 can be copied directly to a clipboard tool, if installed:

```sh
base64 -w 0 /path/to/existing-upload-key.jks | wl-copy
```

Otherwise generate it in a private temporary file and paste it into GitHub's secret field.
Base64 is not encryption. Remove any temporary copy afterwards. Do not commit it.

## 3. Build both renderer bundles

After setting the public Mapbox token, run from the Android repository. These commands
use example version codes. Choose two unused, consecutive codes above every code
already uploaded to Play and give Vulkan the higher code.

```sh
./gradlew :app:bundleProductionRelease -PmapboxVulkan=false -PversionCode=2000 --max-workers=2
cp app/build/outputs/bundle/productionRelease/app-production-release.aab /tmp/whereiseveryone-opengl.aab
./gradlew :app:bundleProductionRelease -PmapboxVulkan=true -PversionCode=2001 --max-workers=2
cp app/build/outputs/bundle/productionRelease/app-production-release.aab /tmp/whereiseveryone-vulkan.aab
```

Alternatively, after the workflow changes reach master and signing and Mapbox secrets are set,
open GitHub **Actions → Android CI/CD → Run workflow**, choose `master`, leave `publish`
unchecked, and download the `production-renderers-…` artifact. It contains both AABs
and their individual R8 mapping files.

Before releasing, exercise the OpenGL build on Android 9–11 and the Vulkan build on
an Android 12+ ARM64 device with Vulkan 1.1. Use the same test login on both builds.
Use `:app:runProductionRelease` with the respective renderer flag for local APK testing.

## 4. First manual Play release and friends

1. On Internal testing, create a release and configure **Play App Signing** when prompted.
   Let Google manage the app signing key unless you have a reason to supply your own.
   CI will continue signing bundles with your upload key.
2. Upload both signed AABs to the same release. The publishing action requires an initial manual upload.
3. Check device compatibility for both bundles in Play Console, add release notes, and roll out to internal testing.
   If Console says the app is still a draft, finish this initial rollout before enabling CI publishing.
4. Under **Testers**, create/select an email list containing your friends' Google-account addresses.
5. Save and copy the opt-in link. Share it with your friends; each must opt in with the listed
   account before installing. First-time links may take several hours to become available.
6. Friends already using a sideloaded release may need to uninstall it if its signing certificate
   differs from Google's app signing key. This can remove local data. Debug/development apps
   have different package names and do not become the Play app automatically.

## 5. Give CI access to Google Play

1. Create/select a Google Cloud project at https://console.cloud.google.com/.
2. Enable **Google Play Android Developer API** (Android Publisher API).
3. Create a service account for CI. It does not need broad Cloud project Owner/Editor roles.
4. In Play Console **Users and permissions → Invite new users**, enter the service account email.
   Restrict app access to WhereIsEveryone. Grant app visibility and **Release apps to testing tracks**.
   Do not grant production release or financial permissions for this workflow.
5. Create a JSON key for that service account. In [Actions secrets](https://github.com/Kumpello/WhereIsEveryone2/settings/secrets/actions),
   set `PLAY_SERVICE_ACCOUNT_JSON` to the full contents of the downloaded file, including
   the outer braces. Base64 encoding of the entire file is also accepted. Keep the
   original newline escapes in `private_key`. Remove the downloaded copy from shared
   locations and protect the key.

If **Prepare Google Play service account** fails, check that you updated the
repository secret `PLAY_SERVICE_ACCOUNT_JSON`. Only the separate Actions variable
`PLAY_PUBLISH_ENABLED` takes the value `true`. A token, email address, file path,
or private key alone cannot authenticate the upload.

To avoid clipboard or quoting errors, you can use the authenticated GitHub CLI
to read the original key file directly. Replace the example path with your own.

```sh
gh secret set PLAY_SERVICE_ACCOUNT_JSON --repo Kumpello/WhereIsEveryone2 < /path/to/service-account.json
```

Start a new run on `master` with `publish` checked after updating the secret.
Build-only runs skip credential validation.

## 6. Enable automatic releases

In GitHub **Settings → Secrets and variables → Actions → Variables**, set:

| Variable | Value |
| --- | --- |
| `PLAY_PUBLISH_ENABLED` | `true`, only after the first Play rollout and secret setup |
| `PLAY_VERSION_CODE_BASE` | Optional; defaults to `1000` |

For workflow run number `R`, OpenGL uses `base + 2 * R` and Vulkan uses the next code.
Choose a base so the next pair exceeds every previously uploaded code. Preserve the sequence
when renaming or replacing the workflow. The upper limit is 2,100,000,000.
A rerun uses the same pair. Start a **new** workflow run to recover from an upload
that already succeeded or to roll back to an older build.

Every push to `master` and every manual run on `master` builds both signed bundles and
saves their R8 mappings after tests and lint pass. These builds require the signing
and Mapbox secrets even when Play publishing is disabled. Pull requests only run checks.

| Event on `master` | Signed artifacts | Upload to internal testing |
| --- | --- | --- |
| Push | Yes | When `PLAY_PUBLISH_ENABLED` is `true` |
| Manual run with `publish` checked | Yes | When `PLAY_PUBLISH_ENABLED` is `true` |
| Manual run with `publish` unchecked | Yes | No |

Set `PLAY_PUBLISH_ENABLED` under **Actions → Variables**. A secret with the same name
does not enable publishing. If the variable is unset or false, the run summary
explains why the upload was skipped. When enabled, both bundles go into one
completed internal release. Play reads the matching mapping from each AAB.

Inside the serialized release job, a final guard skips uploading if master has
advanced or a newer master push/manual run exists, including a newer run for the
same commit. Stale runs can still finish their build and retain the artifact.
A newer manual run with `publish` unchecked also supersedes older pending
publishers; start a fresh manual run with `publish` checked when ready to release.
If the guard cannot verify run history, publication fails closed. External/manual
Play uploads still require choosing a sufficiently high version-code base.

For fork PRs, secret-dependent Mapbox dependency downloads require a separate trusted validation
strategy; never expose download/signing credentials by switching to pull_request_target.

## 7. Before expanding beyond internal testing

The app declares background location and a location foreground service. Before requesting
background access, the app explains how it uses location for sharing and nearby-friend
alerts. For Play review, record the disclosure, the Android permission screen, and location
sharing while the app is in the background. Prepare the permissions declarations, a hosted
privacy policy linked inside the app, account-deletion support, a Data safety form, and
reviewer access if requested.
Internal-only apps are exempt from the Data safety section, but that is not a general exemption
from user-data obligations. Fill out only statements verified against the actual app/backend/SDKs.

For personal accounts created after November 13, 2023, production access requires a **closed**
test with at least 12 testers opted in continuously for at least 14 days, followed by an application
for production access. Internal testing does not count toward that requirement. If public launch
is your next goal, plan a closed testing track after this initial friends beta.

## References

- Testing setup: https://support.google.com/googleplay/android-developer/answer/9845334
- Personal-account testing: https://support.google.com/googleplay/android-developer/answer/14151465
- API access: https://developers.google.com/android-publisher/getting_started
- Publishing action and first manual upload: https://github.com/r0adkll/upload-google-play
- Mapbox public token: https://docs.mapbox.com/android/maps/guides/install/
- Vulkan preview limitations: https://docs.mapbox.com/android/maps/guides/
- Background location: https://support.google.com/googleplay/android-developer/answer/9799150
