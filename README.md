<h1 align="center">
  <a href="https://github.com/StarskyXIII/Collapsible_Groups"><img src=".github/assets/logo.png" alt="Collapsible Groups" width="200"></a>
  <p>Collapsible Groups</p>
</h1>

<p align="center">A <a href="https://www.minecraft.net/">Minecraft</a> client mod that organizes items, fluids, and other ingredients into collapsible groups in <a href="https://www.curseforge.com/minecraft/mc-mods/jei">JEI</a> and <a href="https://www.curseforge.com/minecraft/mc-mods/emi">EMI</a>.</p>

<p align="center">
  <a href="https://www.curseforge.com/minecraft/mc-mods/collapsible-groups"><img src="https://img.shields.io/curseforge/dt/1495382?style=for-the-badge&amp;logo=curseforge&amp;label=CurseForge&amp;color=%23F16436" alt="CurseForge Downloads"></a>
  <a href="https://github.com/StarskyXIII/Collapsible_Groups/blob/1.20.1/LICENSE"><img src="https://img.shields.io/github/license/StarskyXIII/Collapsible_Groups?style=for-the-badge&amp;label=License" alt="MIT License"></a>
  <a href="https://github.com/StarskyXIII/Collapsible_Groups/wiki"><img src="https://img.shields.io/badge/Wiki-Documentation-blue?style=for-the-badge&amp;logo=gitbook&amp;logoColor=white" alt="Wiki"></a>
</p>

## **📑 Information**

Collapsible Groups organizes items, fluids, and other ingredients into groups you can expand or collapse in JEI or EMI.

- Enable built-in groups in the group manager.
- Create and edit custom groups in-game.
- Share group definitions through JSON files and resource packs.

For full guides (Player Guide, Config Reference, KubeJS, and Java API), see the [Wiki][wiki].

### Compatibility (1.20.1)

Requires Java `17`.

| Loader | Minimum requirements | Supported viewers | Optional KubeJS integration |
| --- | --- | --- | --- |
| Fabric | Fabric Loader `0.19.5+` and Fabric API `0.92.11+1.20.1+` | JEI `15.74.0.225+` or EMI `1.1.24+1.20.1+` | Supported |
| Forge | Forge `47.4.10+` | JEI `15.74.0.225+` or EMI `1.1.24+1.20.1+` | Supported |

## **🔧 Manual Installation**

1. Download the [Collapsible Groups JAR][curseforge-files] for Minecraft 1.20.1 and your mod loader.
2. Install the dependencies listed for your loader above. Place the mod JAR and any required dependency JARs in your instance’s `mods` folder.
3. Launch Minecraft, open your inventory, and select **Groups** in your recipe viewer.

## **⏰ Changelog**

See the [changelog for Minecraft 1.20.1][changelog].

## **🛠️ Development**

Use JDK 25 to run the Gradle wrapper.

```powershell
./gradlew.bat :buildSrc:test :common:check :fabric:build :forge:build
```

See the [test tools guide][test-tools] for local testing.

## **🎓 License**

Collapsible Groups is released under the [MIT License][license].

[curseforge-files]: https://www.curseforge.com/minecraft/mc-mods/collapsible-groups/files
[changelog]: changelogs/1.20.1
[test-tools]: test-tools/README.md
[license]: LICENSE
[wiki]: https://github.com/StarskyXIII/Collapsible_Groups/wiki
