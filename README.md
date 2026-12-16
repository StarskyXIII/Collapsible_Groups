# Collapsible Groups

## Overview

Organize items, fluids, and other ingredients into collapsible groups in Minecraft 26.1.2. Use built-in groups or create your own with the in-game editor, JSON files, resource packs, or KubeJS.

## Compatibility

JEI 29.47.0.110 or newer is the supported ingredient viewer on Minecraft 26.1.2. This branch requires Java 25 and one of these loader setups.

| Loader | Minimum requirements |
| --- | --- |
| Fabric | Fabric Loader 0.19.5 and Fabric API 0.155.3+26.1.2 |
| NeoForge | NeoForge 26.1.2.99 |

## Getting started

Install Collapsible Groups and JEI for your loader, then open your inventory and select **Groups** in JEI. Use the manager to create, search, edit, and enable groups. Click a group header in the ingredient list to expand or collapse it.

## Build and test

Use JDK 25 to run the Gradle wrapper.

```powershell
./gradlew.bat :buildSrc:test :common:check :neoforge:check :fabric:build :neoforge:build
```

See [test tools](test-tools/README.md) for the optional ClientDevBridge harness and offline Node tests.

## Reference

- [Release notes](changelogs/26.1.2)
- [Issue tracker](https://github.com/StarskyXIII/Collapsible_Groups/issues)
- [MIT license](LICENSE)
