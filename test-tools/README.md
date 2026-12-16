# Minecraft 1.21.1 test tools

## Overview

Choose the suite for your loader and viewer. Both suites build standalone probes for Collapsible Groups 2.0.0.

## Compatibility

| Suite | Loader and viewer | Ports |
| --- | --- | --- |
| [ClientDevBridge](clientdevbridge/README.md) | NeoForge and Fabric with JEI or EMI, with additional NeoForge scenarios | 25831–25840 |
| [JEI smoke](jei-smoke/README.md) | Forge with JEI | 25743 |

## Getting started

Use Node.js 22 or newer, JDK 25 for Gradle, and Java 21 for Minecraft. Configure the launcher, game Java, and JAR paths in each suite's ignored `local.json`. Use fresh, dedicated Prism instances.

## Build and test

Build the product and the matching probe, verify the dependencies, and prepare the selected profiles using the linked suite guide. Node unit tests can run without starting Minecraft.

## Reference

Each suite guide describes reruns, recovery, and evidence. The dated history files identify the exact artifacts covered by earlier runs.
