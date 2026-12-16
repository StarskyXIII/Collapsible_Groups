# Collapsible Groups

## Overview

Collapsible Groups organizes items, fluids, and other ingredients into collapsible groups in Minecraft's recipe viewers. Use the group manager to browse built-in groups, create groups in the editor, or share group definitions through JSON files and resource packs.

## Compatibility

Collapsible Groups 2.0.0 for Minecraft 1.20.1 requires Java 17.

| Loader | Minimum loader version | Supported viewers |
| --- | --- | --- |
| Fabric | Fabric Loader 0.19.5 and Fabric API 0.92.11+1.20.1 | JEI or EMI |
| Forge | Forge 47.4.10 | JEI or EMI |

Use JEI 15.74.0.225 or newer, or EMI 1.1.24+1.20.1 or newer on a supported loader. Both loaders support optional KubeJS 6 group definitions.

## Getting started

Install the Collapsible Groups JAR for your loader alongside a supported viewer. Open your inventory and select the Groups button to enable built-in groups or create your own.

## Build and test

Run the Gradle wrapper with JDK 25. The build targets Java 17 for Minecraft.

```powershell
.\gradlew.bat :buildSrc:test :common:check :fabric:build :forge:build
```

See the [test tools guide](test-tools/README.md) for the isolated UI suites.

## Reference

- [Collapsible Groups 2.0.0 release notes](changelogs/1.20.1/2.0.0.md)
- [Issue tracker](https://github.com/StarskyXIII/Collapsible_Groups/issues)
- [MIT license](LICENSE)
