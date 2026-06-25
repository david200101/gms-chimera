# gms-MLkit — standalone Chimera dynamic-module-loading kernel

This project is a **faithful extraction of the Chimera dynamic-module-loading
mechanism** that sits behind GMS's `DocumentScanningActivity`
(`play-services-chimera-core`), repackaged as a self-contained Android app. The
module APKs are sourced **by copying them out of the device's own installed
GMS** — there is no account login and no network download.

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
separately-loaded **module APK**. When the proxy is launched:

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

Two Gradle modules:

```
chimera/   ← the Chimera kernel, copied verbatim from play-services-chimera-core.
  src/main/java/com/google/android/chimera/**          the kernel
           com/google/android/gms/chimera/**            module APIs (Dynamite/GmsModuleApi)
           com/google/android/gms/common/app/**         AppContext / GCoreApplicationContext
           com/google/android/gms/mlkit/**              the proxy Activities (DocumentScanning, BarcodeScanning)
           org/chimera/common/Constants.java            trimmed support
  src/main/kotlin/org/chimera/{service,utils}/**        service loaders + PackageManagerWrapper
  src/main/proto/                                       chimera_manifest, module_manager, modulefile (proto3)

app/       ← the host ("container") application.
  src/main/kotlin/org/chimera/mlkit/host/**             HostApplication, LauncherActivity,
                                                        ModuleManagerActivity, ModuleDownloadActivity,
                                                        ModuleInstaller, ViewExt
```

The kernel is a **library** so the host app and any loaded module link against the
*same* chimera types — the module's classes are loaded into the host process, so
their superclasses must be the host's, not a private copy. A module APK therefore
must treat the chimera framework types as **provided** (compiled against, but not
packaged), since they come from the host via the parent ClassLoader at runtime.

## Module sourcing (copy from the installed GMS)

`ModuleInstaller` resolves each requested module `Name:rawVersion` to an on-disk
APK in this order:

1. **Already on disk** at `app_chimera/m/*/dl-<Name>_<ver>.apk` → reused (no
   duplicate copies across features).
2. **Copied from the device's installed GMS** —
   `<dataDir>/../com.google.android.gms/app_chimera/m/<NNNNNNNN>/dl-<Name>_<ver>.apk`.
   GMS makes its `app_chimera` module APKs world-readable, so the host process
   can read and copy them. The GMS module dir is traversable but usually not
   listable, so `ModuleInstaller` probes the numbered index dirs by exact path.

There is no online / network source: the requested module **must already be
provisioned on this device's GMS**. Once copied, the APK is written to GMS's exact
on-disk layout (`<dataDir>/app_chimera/m/<NNNNNNNN>/dl-<Name>_<ver>.apk`), made
world-readable, wrapped in a `ModuleInfo`, and registered via
`ChimeraConfigManager.updateModuleDownload()` +
`ChimeraModuleBootstrap.registerFeaturesForModules()`.

The real module additionally needs GMS runtime services / native libs to *fully*
function (e.g. the scan itself); on a device with real GMS those are present, so
the copied module loads, renders, and runs end-to-end.

## The faithful proxy entry point (ACTION_SCAN_DOCUMENT)

The proxy is declared exactly as in GMS — launched by
`com.google.android.gms.mlkit.ACTION_SCAN_DOCUMENT` and tagged with
`<meta-data android:name="chimera.requested_features" android:value="mlkit.docscan.ui"/>`.
That meta-data drives the automatic load loop:

1. **Launch** `ACTION_SCAN_DOCUMENT` → the proxy's `attachBaseContext()` finds no
   module installed → binds `ChimeraFallbackActImpl`.
2. The fallback reads `chimera.requested_features`, asks `ModuleManager` whether
   `mlkit.docscan.ui` is available (it isn't) → fires
   `Intent("com.google.android.chimera.container.REQUEST_FEATURES_WITH_UI")`,
   retargeted to the host app's own package.
3. **`ModuleDownloadActivity`** decodes the `chimera.FEATURE_LIST` proto, maps the
   feature → module(s) via `DynamicModuleRegistry`, copies each APK from the
   installed GMS with `ModuleInstaller`, then returns `RESULT_OK`.
4. The fallback re-checks the feature (now **SUCCESS**) and calls `recreate()`.
5. The recreated proxy resolves the route, loads the module APK through a
   dedicated `ClassLoader`, and runs the real `DocumentScanningChimeraActivity`.

## App UI (LauncherActivity)

- **Load & run (Document Scanning module)** — copies + registers `mlkit.docscan.ui`
  from the installed GMS and launches the proxy directly (no fallback round-trip).
- **GMS dynamic module manager (copy / export)** — opens `ModuleManagerActivity`.

### Module manager (ModuleManagerActivity)

- **GMS version** selector (currently 26.14.34; structured for more).
- A list of the **primary feature** of every registered module (all from the
  `DynamicModuleRegistry`). Each row:
  - **Expand** → its dependency modules (moduleId + `dl-*.apk`).
  - **Download** (copy from installed GMS) with a progress bar, shown only when a
    copy is actually needed (reflects "Downloaded / Re-download" state on open).
  - **Load & run** — launches the feature's proxy when it has one
    (`mlkit.docscan.ui`, `mlkit.barcode.ui`); others just copy + register.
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

The **online module-delivery path** (a separate `:playdl` module: Google account
login via the EmbeddedSetup WebView, device checkin, Aurora-style auth, and the
signed Play `moduleDelivery` / `/fdfe/sync` backend) was **removed** — this host
now sources modules only by copying them from the device's installed GMS. The
online path remains in git history if needed.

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
targetSdk 36, Java/Kotlin target 21. AGP 9's built-in Kotlin is opted out
(`android.builtInKotlin=false`, `android.newDsl=false` in `gradle.properties`) so
the `kotlin-android` + Wire plugins keep working. `gradle.properties` pins
`org.gradle.java.home` to the Android Studio JBR (JDK 21) — Gradle 9 needs JDK
17+, so adjust it (and `local.properties` `sdk.dir`) for your machine, or override
via `JAVA_HOME`. Release builds enable R8 + resource shrinking
(`minifyEnabled`/`shrinkResources`, keep rules in `app/proguard-rules.pro`);
`configuration-cache`, `caching`, and `parallel` are on.

Status: `./gradlew :app:assembleDebug` and `:app:assembleRelease` →
**BUILD SUCCESSFUL** (release APK ≈ 1.2 MB).
