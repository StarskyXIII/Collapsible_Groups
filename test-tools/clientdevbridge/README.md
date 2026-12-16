# ClientDevBridge tests for Minecraft 1.21.1

## Overview

This suite checks Collapsible Groups 2.0.0 in dedicated Prism instances. Unified ClientDevBridge supplies native input, screenshots, and runtime identity. The companion supplies Collapsible Groups UI observations and KubeJS publication history.

## Compatibility

Use Node.js 22 or newer, JDK 25 for Gradle, Java 21 for Minecraft, and a configured Prism account. The suite pins ClientDevBridge 1.0.0-unified.1, NeoForge 21.1.249, Fabric Loader 0.16.14, JEI 19.69.0.456, and EMI 1.1.24+1.21.1. Exact JAR names, hashes, source revision, and optional dependencies are in [dependencies.json](dependencies.json).

| Profile | Scenario | Port |
| --- | --- | --- |
| `neo-jei` | JEI core | 25831 |
| `neo-emi` | EMI core | 25832 |
| `neo-kube-jei` | KubeJS with JEI | 25833 |
| `neo-kube-emi` | KubeJS with EMI | 25834 |
| `neo-both` | EMI and JEI together | 25835 |
| `neo-tmrv` | EMI with TooManyRecipeViewers | 25836 |
| `fabric-jei` | Fabric with JEI | 25837 |
| `fabric-emi` | Fabric with EMI | 25838 |
| `neo-zh` | Traditional Chinese locale with JEI | 25839 |
| `neo-generic` | Mekanism ingredients with JEI | 25840 |

## Getting started

Work from this suite directory. Create an ignored `local.json` from [local.example.json](local.example.json), or edit your existing file. Set `prism` to the launch executable (the Prism agent helper on Windows agents), `prismData` to its data directory, `java` to the Java 21 executable, and `packTemplate` to this suite's template. Use a fresh `instanceSuffix`. Point `dependencyFiles` to the exact pinned JARs. Build the custom Bridge from the revision in the dependency manifest or obtain matching artifacts.

Preparation refuses existing instance names and occupied ports. If your machine needs the Unix-domain socket workaround, add `-Djdk.net.unixdomain.tmpdir=<unused-directory>` to the dedicated instance's JVM arguments in Prism after preparation.

## Build and test

```powershell
../../gradlew.bat -p ../.. :common:check :neoforge:build :fabric:build
node runner/stage.mjs neo-jei neo-emi fabric-jei fabric-emi
../../gradlew.bat -p companion-neoforge build
../../gradlew.bat -p companion-fabric build
node --test runner/*.test.mjs
```

Staging verifies dependency hashes and copies the product JAR into each loader's companion build directory. Stage additional profile IDs before preparing those profiles. The builds and Node tests run offline from the game.

Run the two NeoForge core profiles sequentially with the game window focused. Keep mouse and keyboard input clear during the suite.

```powershell
node runner/prepare.mjs neo-jei neo-emi
node runner/run.mjs neo-jei neo-emi
node runner/audit-evidence.mjs neo-jei neo-emi
```

Core profiles cover editing, search, modifiers and dragging, rules, batch operations, categories, and persistence after a cold restart. The focused `node runner/run.mjs neo-jei --jei-smoke` mode runs 14 UI checks and saves screenshots. Visual comparisons use reviewed regions at 1280 × 800 with GUI scale 2.

## Reference

The runner verifies ownership, the hello capabilities, the running game directory, mod origins and hashes, and normal shutdown. Reports, screenshots, logs, and configuration backups appear under `evidence/suite-<timestamp>/`. The audit selects the latest regular result for each profile and checks restoration and shutdown evidence.

After rebuilding the product or probe at the same versions, use `node runner/deploy.mjs neo-jei neo-emi` with both test clients stopped. For a loader, version, or dependency change, prepare replacement instances with a fresh suffix. Keep dependency JARs, local configuration, generated profiles, and evidence out of Git.

If a client remains open, `node runner/quit.mjs <profile>` verifies its identity before requesting normal shutdown. Once shutdown is verified, use `node runner/recover.mjs "evidence/<suite>/<profile>"` for interrupted restoration.

Historical runs cover [September 30, 2026](history/2026-09-30.md) and [November 3, 2026](history/2026-11-03.md). Each reports the artifacts and scenarios tested at the time.
