# Test tools

These suites exercise Collapsible Groups 2.0.0 on Minecraft 1.20.1 with Java 17.

| Suite | Coverage |
| --- | --- |
| [ClientDevBridge](clientdevbridge/README.md) | Forge and Fabric profiles for JEI and EMI using ClientDevBridge 1.0.0-unified.1 |
| [JEI smoke](jei-smoke/README.md) | Existing Forge and Fabric JEI smoke checks retained while Bridge parity is pending |
| [KubeJS 6 runtime](runtime/kubejs6/README.md) | Manual publication, reload, and recovery checks on both loaders |
| [S7 NBT fixtures](runtime/kubejs6/s7/README.md) | Manual NBT semantics and builder rejection checks using EMI and KubeJS 6 |

Build the product and companions with JDK 25. Use a disposable Prism instance for live checks. On Windows, configure the Prism agent launch helper in the suite's local configuration. Each automated suite uses its own instances, ports, and evidence directory.
