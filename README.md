# gms-MLkit — standalone Chimera dynamic-module-loading kernel

This project is a **faithful extraction of the Chimera dynamic-module-loading
mechanism** that sits behind GMS's `DocumentScanningActivity`
(`play-services-chimera-core`), repackaged as a self-contained Android app.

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
   APK on disk (or fetches it across processes via the GMS chimera
   `ContentProvider`), builds a dedicated `ClassLoader` for it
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

Two Gradle modules:

```
chimera/         ← the Chimera kernel, copied verbatim from play-services-chimera-core.
  src/main/java/com/google/android/chimera/**          the kernel
           com/google/android/gms/chimera/**            module APIs (Dynamite/GmsModuleApi)
           com/google/android/gms/common/app/**         AppContext / GCoreApplicationContext
           com/google/android/gms/mlkit/**              the proxy Activities (incl. DocumentScanningActivity)
           org/chimera/common/Constants.java            trimmed support
  src/main/kotlin/org/chimera/{service,utils}/**        service loaders + PackageManagerWrapper
  src/main/proto/                                       chimera_manifest, module_manager, modulefile

app/             ← the host ("container") application.
  src/main/kotlin/org/chimera/mlkit/host/**          HostApplication, LauncherActivity,
                                                        ModuleDownloadActivity, ModuleInstaller
  src/main/assets/chimera_src/MlkitDocscanUi.optional.apk   ← the bundled demo module (offline)
```

The bundled `MlkitDocscanUi.optional.apk` is a prebuilt Chimera module shipped as a
binary asset, so the offline demo works without rebuilding anything.

The kernel is a **library** so the host app and any loaded module link against the
*same* chimera types — the module's classes are loaded into the host process, so
their superclasses must be the host's, not a private copy. A module APK therefore
must treat the chimera framework types as **provided** (compiled against, but not
packaged), since they come from the host via the parent ClassLoader at runtime.

## End-to-end download → load flow (the real entry point)

The proxy is declared exactly as in GMS — launched by
`com.google.android.gms.mlkit.ACTION_SCAN_DOCUMENT` and tagged with
`<meta-data android:name="chimera.requested_features" android:value="mlkit.docscan.ui"/>`.
That meta-data drives the automatic download-then-load loop:

1. **Launch** `ACTION_SCAN_DOCUMENT` → the proxy's `attachBaseContext()` finds no
   module installed → binds `ChimeraFallbackActImpl`.
2. The fallback reads `chimera.requested_features`, asks `ModuleManager` whether
   `mlkit.docscan.ui` is available (it isn't) → fires
   `Intent("com.google.android.chimera.container.REQUEST_FEATURES_WITH_UI")`.
   In GMS this targets `com.google.android.gms`; here it is retargeted to the
   host app's own package.
3. **`ModuleDownloadActivity`** (this repo) receives it, decodes the
   `chimera.FEATURE_LIST` proto, maps the feature → module(s) via
   `DynamicModuleRegistry` (`MlkitDocscanUi.optional` + its deps `MlkitDocscan`,
   `TfliteDynamiteDynamite`), installs each APK with `ModuleInstaller`, registers
   them via `ChimeraConfigManager.updateModuleDownload()` +
   `ChimeraModuleBootstrap.registerFeaturesForModules()`, then returns `RESULT_OK`.
4. The fallback re-checks the feature (now **SUCCESS**) and calls `recreate()`.
5. The recreated proxy now resolves the route, loads the module APK through a
   dedicated `ClassLoader`, and runs the real `DocumentScanningChimeraActivity`.

`ModuleInstaller` is a faithful re-implementation of GMS's
`RequestModule.processDownloads()` — identical on-disk layout
(`<dataDir>/app_chimera/m/<NNNNNNNN>/dl-<Name>_<ver>.apk`), world-readable perms,
`ModuleInfo` construction, and registration. **The only difference is where the
bytes come from.**

### Offline demo (works out of the box)

This repo ships a **prebuilt bundled demo module** at
`app/src/main/assets/chimera_src/MlkitDocscanUi.optional.apk`. It is a genuine
Chimera module — it carries an `assets/ChimeraManifest.pb` (activity binding +
`mlkit.docscan.ui` feature), the `GmsModuleInitializer`/`AppContextProvider` hooks
the loader requires, and a `DocumentScanningChimeraActivity` that extends the host's
chimera `Activity`. So with **no network and no Google account**, launching the proxy
runs the full path and shows the module's screen (which states it was loaded
dynamically from a separate APK). This proves the loading mechanism; it is not
Google's real document scanner.

### Loading the REAL Google module instead

GMS downloads modules from the **signed Play backend**
(`https://play-fe.googleapis.com/fdfe/moduleDelivery`), which requires the caller
to be signed as GMS, a logged-in Google account, an Android ID, and the vending
`PlayModuleService` running in another process. **An unsigned standalone app
cannot use that endpoint**, so `ModuleInstaller` sources the APK from somewhere you
can actually provide, in order:

1. `<externalFilesDir>/chimera_src/<Name>_<rawVer>.apk` (then `<Name>.apk`)
   — e.g. `/sdcard/Android/data/org.chimera.mlkit/files/chimera_src/MlkitDocscanUi.optional.apk`
   — **recommended**: this dir is always readable by the app without storage permissions.
2. `/sdcard/chimera_modules/<Name>_<rawVer>.apk` (then `<Name>.apk`)
   — note: under scoped storage (targetSdk 30+) this public dir is owned by `media_rw`
   and reading it throws `EACCES` unless the file is world-readable; prefer option 1.
3. bundled asset `assets/chimera_src/<Name>.apk`  ← the offline demo above
4. `<baseUrl>/<Name>_<rawVer>.apk` (then `<Name>.apk`) — base URL set in the UI

To run the real scanner, extract `MlkitDocscanUi.optional.apk` (and its dependency
APKs) from a device that has them
(`/data/user_de/0/com.google.android.gms/app_chimera/m/*/dl-*.apk`), drop them into
one of the local dirs (or host them and set the base URL) so they take priority
over the bundled demo. Only the feature's **primary** module is required to load;
dependency modules (TfliteDynamite, …) are best-effort. The real module additionally
needs GMS runtime services/native libs to actually scan, which are outside this
project's scope.

## Manual controls (LauncherActivity)

- **Launch via ACTION_SCAN_DOCUMENT (full flow)** — the automatic path above.
- **Save module source URL** — set the optional HTTP base URL.
- **Install docscan module now (test installer)** — runs `ModuleInstaller` for
  `mlkit.docscan.ui` directly (bypasses the proxy) to verify your source is found.
- **Register module APK from path** — point at one APK and register it directly via
  `ChimeraConfigManager.updateModuleDownload()`.
- **Dump Chimera config** — prints the resolved route / module / class prefix.

## What was trimmed vs. GMS (and why)

The Activity-loading kernel was copied **verbatim**. Only files whose sole purpose
was a non-Activity consumer with deep GMS coupling were dropped, none of which
are on the Activity-loading path:

| Dropped | Reason |
|---|---|
| `gms/chimera/GmsApiService.kt`, `PersistentApiService.kt`, `PersistentDirectBootAwareApiService.kt` | Bound-**service** entry point; pulls `the GMS BaseService` → GMS AIDL broker stack. Service routes are still registered (as strings) and resolvable; only the host-side service classes are absent. |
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

Versions mirror the source GMS repo so the copied kernel compiles unchanged:
AGP 8.2.2, Gradle 8.11.1, Kotlin 1.9.22, Wire 4.9.9, compileSdk 36, minSdk 30, targetSdk 36.
`gradle.properties` pins `org.gradle.java.home` to the Android Studio JBR (JDK 21);
adjust it (and `local.properties` `sdk.dir`) for your machine.

Status: `./gradlew :app:assembleDebug` → **BUILD SUCCESSFUL**, produces
`app/build/outputs/apk/debug/app-debug.apk`.
