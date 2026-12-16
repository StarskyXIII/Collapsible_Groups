# Forge JEI smoke test

## Overview

This suite checks group expansion and collapse, search and clearing, and opening the group manager with populated and empty results. It uses a standalone HTTP probe and native Minecraft input. Each assertion requires three distinct frames and ticks.

## Compatibility

Use Minecraft 1.21.1, Collapsible Groups 2.0.0, and Forge. The probe compiles against JEI 19.69.0.456 from the root `gradle.properties`. The October run hit an upstream discovery error with that official Forge JAR. For gameplay smoke testing, use an official Forge JEI JAR such as 19.70.0.469, which passed the [November compatibility run](../clientdevbridge/history/2026-11-03.md). The run manifest records the selected artifact filename and hash.

The test listens on loopback port 25743. Use the [ClientDevBridge suite](../clientdevbridge/README.md) for Fabric and NeoForge.

## Getting started

Use Node.js 22 or newer, JDK 25 for Gradle, and Java 21 for Minecraft. From this suite directory, configure an ignored `local.json` using [local.example.json](local.example.json). Set the Prism executable (the Prism agent helper on Windows agents), its matching data directory, the Java 21 executable, and the Forge JEI JAR. Choose a fresh instance suffix.

Preparation refuses an existing instance name or occupied port. If your machine needs the Unix-domain socket workaround, add `-Djdk.net.unixdomain.tmpdir=<unused-directory>` to the dedicated instance's JVM arguments in Prism after preparation.

## Build and test

```powershell
../../gradlew.bat -p ../.. :forge:build
../../gradlew.bat -p . :forge:build
node --test runner/*.test.mjs
node runner/prepare.mjs forge
node runner/run.mjs forge
```

The Node tests cover free-port detection, launcher failures, and shutdown ownership without starting Minecraft.

## Reference

Evidence under `evidence/` includes screenshots, artifact hashes, session identity, and shutdown logs. A failing run returns a nonzero exit status. The runner requests shutdown only after verifying the test process. Use a fresh suffix to prepare an instance with changed artifacts.

See the [October 20, 2026 compatibility results](history/2026-10-20.md) and [November 3, 2026 JEI regression checks](../clientdevbridge/history/2026-11-03.md).
