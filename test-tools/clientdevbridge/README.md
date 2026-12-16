# ClientDevBridge test suite

The companion observes Collapsible Groups 2.0.0 on Minecraft 1.20.1.
It registers the client-thread RPCs `cgtest.observe` and `cgtest.history`
through `BridgeExtensions`. ClientDevBridge 1.0.0-unified.1 supplies
native input, frame and tick tracking, window checks, and screenshots.

## Compatibility

| Profile | Loader | Viewer | Port |
| --- | --- | --- | --- |
| `forge-jei` | Forge 47.4.23 | JEI 15.74.0.225 | 25821 |
| `forge-emi` | Forge 47.4.23 | EMI 1.1.24+1.20.1 | 25822 |
| `fabric-jei` | Fabric Loader 0.19.5 | JEI 15.74.0.225 | 25823 |
| `fabric-emi` | Fabric Loader 0.19.5 | EMI 1.1.24+1.20.1 | 25824 |

The Fabric profiles use Fabric API 0.92.12+1.20.1. Use Node.js 22 or newer,
JDK 25 for Gradle, and Java 17 for the game and companion toolchain.
`dependencies.json` pins the Bridge source revision and each runtime JAR
by SHA-256. Forge requires the Bridge production JAR.

## Build

Copy `local.example.json` to `local.json` and fill in the Java 17 executable,
launcher, isolated Prism data directory, instance suffix, and dependency
JAR paths. On Windows, set `prism` to `prism-agent-launch.exe`. Create the
Prism data directory and its `instances` directory before preparing a profile.
The included Forge pack template can be overridden with `packTemplate`.

From the repository root, build the product, verify and stage dependencies
for both loaders, and build the companions.

```powershell
.\gradlew.bat :forge:build :fabric:build
node test-tools/clientdevbridge/runner/stage.mjs forge-jei fabric-jei
.\gradlew.bat -p test-tools/clientdevbridge/companion-forge build
.\gradlew.bat -p test-tools/clientdevbridge/companion-fabric build
node --test test-tools/clientdevbridge/runner/*.test.mjs
```

Staging either viewer for a loader stages both viewer JARs for compilation.
Each prepared instance receives only its selected viewer.

## Run and review

From this directory, prepare fresh instances with a unique suffix and run
them sequentially.

```powershell
node runner/prepare.mjs forge-jei fabric-jei
node runner/run.mjs forge-jei fabric-jei
node runner/audit-evidence.mjs forge-jei fabric-jei
```

Use `--jei-smoke` with JEI profiles for the shorter smoke sequence.
The runner checks the loopback port before launch and verifies the session,
Bridge capabilities, PID, game directory, loader, and installed JAR hashes
before issuing inputs. Use `--attach` only for an already-running prepared
instance. Evidence includes observations, screenshots, logs, and shutdown
and restoration results in `evidence/`. To enable visual comparison after
reviewing captures, supply a local `baselines/<profile>/manifest.json` with
`captures` keyed by capture name. Each entry specifies `file`, `sha256`,
and `regions`.

Use `runner/deploy.mjs <profile>` to refresh product and companion JARs
with the owned client stopped. If shutdown verification blocks restoration,
retain the evidence directory and use `runner/recover.mjs <profile-evidence-folder>`
after the owned process has exited.

The [legacy JEI suite](../jei-smoke/README.md) remains available pending
live parity. The [KubeJS 6 runtime fixtures](../runtime/kubejs6/README.md)
cover KubeJS scenarios. The dated reports in `history/` describe source
suite runs on Minecraft 1.21.1.
