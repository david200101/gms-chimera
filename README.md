# gms-MLkit — standalone Chimera dynamic-module-loading kernel

This project is a **faithful extraction of the Chimera dynamic-module-loading
mechanism** that sits behind GMS's `DocumentScanningActivity`
(`play-services-chimera-core`), repackaged as a self-contained Android app, plus
an **online module-delivery path** (Google account login + the signed Play
backend) so the real Google module APKs can be fetched on-device.

`DocumentScanningActivity` itself is only seven lines:

```kotlin
@Keep
class DocumentScanningActivity : ChimeraActivityProxy()
```

All of the behaviour lives in the **Chimera kernel** it extends. This repo lifts
that kernel out of GMS so the loading mechanism can be studied and run on its
own. The host here plays the "container" role that `GmsApplication` plays inside
GMS.

## What the mechanism does

The proxy Activity carries no implementation. The real screen lives inside a
separately-downloaded **module APK**. When the proxy is launched:

1. **`ChimeraActivityProxy.attachBaseContext()`** runs
   `ChimeraModuleBootstrap.ensureInitialized()`, which scans the chimera module
   directory and registers any APKs it finds into `ChimeraConfigManager`
   (a Wire/protobuf-backed config store, `chimera_manifest.pb`).
2. **`resolveDynamicComponent()`** looks up the proxy's class name in the config
   to find its route (`containerName → moduleChimeraName`) and owning module.
3. **`ChimeraModuleLdr.loadModule()` → `ChimeraApkLoader`** locates the module
   APK on disk, builds a dedicated `ClassLoader` for it
   (`DelegateLastClassLoader` / `PathClassLoader`), and creates a `ModuleContext`
   that bridges the module's resources and class loader.
4. The module's **`InstanceProvider`** is loaded reflectively, which yields the
   real `Activity` implementation (`DocumentScanningChimeraActivity`).
5. **`ChimeraComponentProxy.bindComponentProxy()`** wires that implementation
   behind the proxy. `BaseActivityProxy` then forwards every one of the ~300
   `Activity` lifecycle / `Context` calls to it, while bridging theme, resources,
   `ClassLoader`, and `Bundle`/`Intent` deserialization between the host
   ("container") and the module.

If no module is registered, `resolveDynamicComponent()` returns `false` and the
proxy falls back to `ChimeraFallbackActImpl`.

## Project layout

Three Gradle modules:

```
chimera/   ← the Chimera kernel, copied verbatim from play-services-chimera-core.
  src/main/java/com/google/android/chimera/**          the kernel
           com/google/android/gms/chimera/**            module APIs (Dynamite/GmsModuleApi)
           com/google/android/gms/common/app/**         AppContext / GCoreApplicationContext
           com/google/android/gms/mlkit/**              the proxy Activities (DocumentScanning, BarcodeScanning)
           org/chimera/common/Constants.java            trimmed support
  src/main/kotlin/org/chimera/{service,utils}/**        service loaders + PackageManagerWrapper
  src/main/proto/                                       chimera_manifest, module_manager, modulefile (proto3)

playdl/    ← online module source: Google account login + Play moduleDelivery.
  src/main/java/com/google/android/finsky/**            PlayModuleManager (moduleDelivery), DeviceSyncInfo (/fdfe/sync)
           com/google/android/finsky/zapp/**            AuthDataProvider (cached AuthData)
           com/android/vending/**                       X-PS-RH / X-DFE-* request headers
           org/chimera/gms/auth/**                      AuthRequest + LoginActivity (EmbeddedSetup WebView)
           org/chimera/gms/checkin/**                   device checkin (androidId / gsfId)
           org/chimera/gms/profile/**                   device profile
           org/chimera/vending/billing/core/HttpClient  Wire-over-HTTP client
  src/main/proto/                                        checkin, playstore, vending (proto3)

app/       ← the host ("container") application.
  src/main/kotlin/org/chimera/mlkit/host/**             HostApplication, LauncherActivity,
                                                        ModuleManagerActivity, ModuleDownloadActivity, ModuleInstaller
```

The kernel is a **library** so the host app and any loaded module link against the
*same* chimera types — the module's classes are loaded into the host process, so
their superclasses must be the host's, not a private copy. A module APK therefore
must treat the chimera framework types as **provided** (compiled against, but not
packaged), since they come from the host via the parent ClassLoader at runtime.

## Online module delivery (Google login → moduleDelivery)

GMS downloads modules from the **signed Play backend**
(`https://play-fe.googleapis.com/fdfe/moduleDelivery`), which requires a logged-in
Google account, an Android ID (checkin), and a GMS-signed caller. The `:playdl`
module reproduces that path so a standalone app can fetch the real module APKs:

1. **Sign in** (`LoginActivity`): the Google **EmbeddedSetup** WebView yields an
   `oauth_token`, exchanged via `AuthRequest` (`/auth`, service `ac2dm`) for a
   master ("aas") token, persisted in `AccountStore`.
2. **Checkin** (`CheckinManager`): registers the device to obtain a real
   `androidId` / `gsfId`.
3. **AuthData** (`AuthDataProvider`, gplayapi/Aurora-style): exchanges the master
   token for a scoped Play service token, **caches it with its expiry**, reuses it
   while valid, and refreshes-and-retries when moduleDelivery rejects it.
4. **moduleDelivery** (`PlayModuleManager`): syncs the device profile
   (`/fdfe/sync`) then requests the signed download URLs (+ sha256) for the
   requested modules.
5. **`ModuleInstaller`** downloads each APK to GMS's exact on-disk layout
   (`<dataDir>/app_chimera/m/<NNNNNNNN>/dl-<Name>_<ver>.apk`), verifies sha256,
   makes it world-readable, constructs `ModuleInfo`, and registers it via
   `ChimeraConfigManager.updateModuleDownload()` +
   `ChimeraModuleBootstrap.registerFeaturesForModules()`.

Source resolution order for a module `Name:rawVersion`:

1. already on disk at `app_chimera/m/*/dl-<Name>_<ver>.apk` → reused (no
   duplicate downloads across features).
2. Google **moduleDelivery** signed download URL (+ sha256 verify) — primary.
3. `<baseUrl>/<Name>_<rawVer>.apk` (then `<Name>.apk`) — optional HTTP base URL.

There is no bundled-asset / local-dir fallback: a fresh device downloads the
modules online after signing in. (Note: moduleDelivery returns no files when the
device's official GMS already has the module provisioned to the account — exercise
the real download on a GMS-less device or account.)

The real module additionally needs GMS runtime services / native libs to *fully*
function (e.g. the scan itself), which are outside this project's scope: the real
module loads and renders, but live scanning needs the real GMS runtime.

## The faithful proxy entry point (ACTION_SCAN_DOCUMENT)

The proxy is declared exactly as in GMS — launched by
`com.google.android.gms.mlkit.ACTION_SCAN_DOCUMENT` and tagged with
`<meta-data android:name="chimera.requested_features" android:value="mlkit.docscan.ui"/>`.
That meta-data drives the automatic download-then-load loop:

1. **Launch** `ACTION_SCAN_DOCUMENT` → the proxy's `attachBaseContext()` finds no
   module installed → binds `ChimeraFallbackActImpl`.
2. The fallback reads `chimera.requested_features`, asks `ModuleManager` whether
   `mlkit.docscan.ui` is available (it isn't) → fires
   `Intent("com.google.android.chimera.container.REQUEST_FEATURES_WITH_UI")`,
   retargeted to the host app's own package.
3. **`ModuleDownloadActivity`** decodes the `chimera.FEATURE_LIST` proto, maps the
   feature → module(s) via `DynamicModuleRegistry`, installs each APK with
   `ModuleInstaller`, then returns `RESULT_OK`.
4. The fallback re-checks the feature (now **SUCCESS**) and calls `recreate()`.
5. The recreated proxy resolves the route, loads the module APK through a
   dedicated `ClassLoader`, and runs the real `DocumentScanningChimeraActivity`.

## App UI (LauncherActivity)

- **Sign in with Google** — the EmbeddedSetup WebView login above.
- **Sign out** — clears `AccountStore`.
- **Load & run (Document Scanning module)** — installs+registers `mlkit.docscan.ui`
  and launches the proxy directly (no fallback round-trip).
- **GMS dynamic module manager (download / export)** — opens `ModuleManagerActivity`.

### Module manager (ModuleManagerActivity)

- **GMS version** selector (currently 26.14.34; structured for more).
- A list of the **primary feature** of every registered module (all 29 from the
  `DynamicModuleRegistry`). Each row:
  - **Expand** → its dependency modules (moduleId + `dl-*.apk`).
  - **Download** with a progress bar (reflects "Downloaded / Re-download" state on
    open and resume).
  - **Load & run** — launches the feature's proxy when it has one
    (`mlkit.docscan.ui`, `mlkit.barcode.ui`); others just install + register.
  - a checkbox to select features for **export**.
- **Export selected as .mods** — writes a `.mods` zip via the system save dialog
  (SAF) containing `mapping.json` (feature → moduleId → APK list) and the APK
  files under `apks/`.

## What was trimmed vs. GMS (and why)

The Activity-loading kernel was copied **verbatim**. Only files whose sole purpose
was a non-Activity consumer with deep GMS coupling were dropped, none of which
are on the Activity-loading path:

| Dropped | Reason |
|---|---|
| `gms/chimera/GmsApiService.kt`, `PersistentApiService.kt`, `PersistentDirectBootAwareApiService.kt` | Bound-**service** entry point; pulls the GMS BaseService → GMS AIDL broker stack. Service routes are still registered (as strings) and resolvable; only the host-side service classes are absent. |
| `gms/dynamite/DynamiteModuleData.java`, `RequestStats.java` | SafeParcelable data shims, unreferenced by the kernel. |

Support shims:

- `org.chimera.common.Constants` — copied but trimmed of its generated
  `BuildConfig` reference (`GMS_VERSION_CODE` is now a literal). Only
  `GMS_PACKAGE_NAME` is consumed by the kernel.
- `org.chimera.utils.PackageManagerWrapper` — copied verbatim (pure Android
  wrapper, no further deps).
- `com.google.android.gms.chimera.ModuleInfo` — regenerated from `modulefile.proto`
  (copied from `play-services-core-proto`).

Not included: **`play-services-chimeraresources`** (the container resource APK).
The kernel references it only reflectively (`ChimeraResource` loads
`com.google.android.chimeraresources.R$id`) with a graceful null fallback, so
container-side resource-id mapping (theme/anim) degrades gracefully. Add that
module if you need container resource mapping.

## Build configuration

Gradle 9.2.1, AGP 9.0.1, Kotlin 2.3.10, Wire 5.3.0, compileSdk 36, minSdk 30,
targetSdk 36. AGP 9's built-in Kotlin is opted out (`android.builtInKotlin=false`,
`android.newDsl=false` in `gradle.properties`) so the `kotlin-android` + Wire
plugins keep working. `gradle.properties` pins `org.gradle.java.home` to the
Android Studio JBR (JDK 21); adjust it (and `local.properties` `sdk.dir`) for your
machine.

Status: `./gradlew :app:assembleDebug` → **BUILD SUCCESSFUL**, produces
`app/build/outputs/apk/debug/app-debug.apk`.
