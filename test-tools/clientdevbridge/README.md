# ClientDevBridge tests for Minecraft 26.1.2

Run Collapsible Groups in isolated Prism Launcher instances and check its UI, saved groups, and behavior after restarting the game. ClientDevBridge and the companion probe drive the tests; neither is included in the mod's release JARs.

Start with the two core JEI profiles. Add the KubeJS profiles after the core setup is working.

## Before you start

You need Windows, Node.js 22 or newer, JDK 25, and Prism Launcher with a signed-in account that can launch Minecraft. No npm packages need to be installed.

The setup uses these versions. Third-party mod downloads and hashes are pinned in [dependencies.json](dependencies.json):

| Component | Version |
| --- | --- |
| Minecraft / Collapsible Groups | 26.1.2 / 2.0.0 |
| JEI | 29.47.0.110 |
| NeoForge | 26.1.2.99 |
| Fabric Loader / Fabric API | 0.19.5 / 0.155.3+26.1.2 |
| ClientDevBridge | 1.0.0-unified.1 |

## 1. Configure your local paths

Open PowerShell at the repository root, then enter this directory:

```powershell
Set-Location test-tools/clientdevbridge
```

**Run all remaining commands from this directory.** Run the steps in order and stop if a command fails.

Copy [local.example.json](local.example.json) to `local.json` on first setup. If `local.json` already exists, edit it instead of replacing it. Set the following fields and point `JAVA_HOME` to JDK 25.

| Field | What to enter |
| --- | --- |
| `java` | The full path to JDK 25's `bin/javaw.exe`. |
| `prism` | The full path to the Windows `prism-agent-launch.exe` helper. |
| `prismData` | Your Prism data directory, which contains `instances`. |
| `packTemplate` | Optional override for [pack-template.json](pack-template.json). |
| `dependencyFiles` | Map `clientdevbridge` and `fabric_bridge` to the pinned local NeoForge and Fabric Bridge JARs. |

Obtain both `1.0.0-unified.1` development JARs. [dependencies.json](dependencies.json) lists their exact filenames, SHA-256 hashes, and the [pinned Bridge source](https://github.com/StarskyXIII/ClientDevBridge/tree/8a1311b5cd2829bf6531d0556289948d643d80c7) on `custom/26.1.2`.

## 2. Build the mod and test probes

```powershell
../../gradlew.bat -p ../.. :common:check :neoforge:build :fabric:build
node runner/fetch.mjs neo-jei fabric-jei
node runner/stage.mjs neo-jei fabric-jei
../../gradlew.bat -p companion-neoforge build
../../gradlew.bat -p companion-fabric build
```

`fetch` copies the custom Bridge JARs from `dependencyFiles` and downloads the other pinned dependencies. `stage` verifies the inputs again and copies the built product JARs into the companion build directories. Both scripts check the dependency hashes.

If all pinned JARs are already available locally, map their dependency IDs in `dependencyFiles` and run `stage` directly. Both companion builds read the Collapsible Groups dependency version from root `gradle.properties` when generating loader metadata.

## 3. Create the test instances

```powershell
node runner/prepare.mjs neo-jei fabric-jei
```

This creates separate Prism instances and saves their details under `profiles/`. It does not copy your personal worlds or settings. Preparation stops if an instance with the same name already exists or its port is in use.

| Profile | Loader | Port | Checks per run |
| --- | --- | --- | --- |
| `neo-jei` | NeoForge | 25931 | 49 game checks and 3 image comparisons |
| `fabric-jei` | Fabric | 25932 | 49 game checks and 3 image comparisons |

Use `prepare` once per profile. To update an existing instance, follow **Rebuild and rerun** below.

## 4. Run the core tests

```powershell
node --test
node runner/run.mjs neo-jei fabric-jei
node runner/audit-evidence.mjs neo-jei fabric-jei
```

The first command checks the runner without launching Minecraft. The second runs each game profile in sequence, including a cold restart. Keep the active game window in focus and avoid using the mouse or keyboard during the run.

The instances use 1280 × 800, GUI scale 2, a 60 FPS limit, and English (`en_us`). Keep these settings for image comparisons.

A successful run reports `passed`. The audit then checks the latest recorded run for each profile: all checks must pass, the deployed JARs must match, the clients must have exited, and the original configuration must have been restored. It writes a summary to `evidence/final-verification.json`.

Each run keeps its reports, screenshots, logs, and configuration backups in `evidence/suite-<timestamp>/`. Core checks cover group editing, item and fluid membership, search, drag input, batch actions, categories, invalid rules, and persistence. Image comparisons cover selected controls and text regions, not the whole screen; changes to the baseline images require manual review.

## Optional: test KubeJS

After completing the core setup, add either or both of these NeoForge profiles:

| Profile | KubeJS | Rhino | Port |
| --- | --- | --- | --- |
| `neo-jei-kube` | 26.1.2-8.0.3 | 2101.2.7-build.85 | 25933 |
| `neo-jei-kube-latest` | 26.1.2-8.0.6 | 2101.2.8-build.91 | 25934 |

Both use Better Advanced Tooltips 2601.1.0-build.9. Keep these combinations: KubeJS 8.0.3 is incompatible with Rhino 2.8, and its bundled tooltip mod needs the build 9 override. The dependency scripts handle the pinned files.

```powershell
node runner/fetch.mjs neo-jei-kube neo-jei-kube-latest
node runner/stage.mjs neo-jei-kube neo-jei-kube-latest
node runner/prepare.mjs neo-jei-kube neo-jei-kube-latest
node runner/run.mjs neo-jei-kube neo-jei-kube-latest
node runner/audit-evidence.mjs neo-jei-kube neo-jei-kube-latest
```

Each profile runs 22 checks covering script reloads, changed and removed groups, tag and mod filters, recovery from script errors, world reentry, and cold restarts. The runner restores both the original group configuration and its test script after a verified shutdown. KubeJS screenshots are saved for manual review; these profiles have no image comparison baselines.

To audit all four profiles together:

```powershell
node runner/audit-evidence.mjs neo-jei fabric-jei neo-jei-kube neo-jei-kube-latest
```

## Rebuild and rerun

When mod or probe code changes, close the test instances, repeat step 2, and deploy the rebuilt JARs to the profiles you want to test:

```powershell
node runner/deploy.mjs neo-jei fabric-jei
node runner/run.mjs neo-jei fabric-jei
node runner/audit-evidence.mjs neo-jei fabric-jei
```

Use the KubeJS profile names in these commands to update those instances instead. `deploy` updates the mod and probe JARs and records their new hashes; it does not update loader or third-party dependency versions.

For a loader or dependency version change, finish any pending recovery, remove only the generated test instance in Prism, and repeat setup for that profile. Rebuild both the mod and the probe after a Collapsible Groups version change.

## If something fails

Read `result.json` and the logs in the failed profile's evidence directory first. An audit rejects a failed latest run even if an older run passed, and rejects evidence from different deployed JARs.

**A client is still running:** after the runner has stopped, use `node runner/quit.mjs <profile>` if the Bridge connection still works. The helper checks the instance identity and exits through the game's Quit button.

**Core configuration was not restored:** once the client has exited, run the following with the failed core profile's evidence directory:

```powershell
node runner/recover.mjs "evidence/<suite>/<profile>"
```

This helper requires a previously verified client identity, all recorded client processes to have exited, and a closed port.

**KubeJS recovery:** `recover.mjs` does not support these profiles. Restore the saved group configuration and restore `kubejs/client_scripts/cg_bridge_groups.js` from `kube-script-before.js`, or remove the test script if no original existed.

**Startup failed before identity verification:** inspect the instance's process and port before restoring files manually. Keep the backups until recovery is complete.

## Files and scope

Keep `local.json`, generated profiles, downloaded JARs, evidence, and internal test reports local. Their paths are ignored by Git. Test source, example configuration, dependency pins, and reviewed baseline images belong in the repository.

These profiles cover local single-player JEI testing on Fabric and NeoForge. They do not cover EMI, multiplayer, other resolutions, or performance measurements. See [dated results](history/) for earlier runs.

### Focused JEI compatibility smoke check

Run `node runner/run.mjs neo-jei --jei-smoke` to check native clicks, expand/collapse, manager entry with empty search results, and search/clear behavior. This mode runs 14 checks, saves screenshots, skips drag operations and cold restart, and restores fixtures after normal shutdown. It does not replace the full suite.
