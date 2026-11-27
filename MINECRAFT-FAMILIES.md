# InventoryTweaks 1.0.0 family releases

Install one JAR in the client's Fabric `mods` folder. Use Fabric Loader 0.19.5. On CurseForge, tag each family file with the individual Minecraft releases in its row.

| Installable file | Supported stable Minecraft releases | Java | SHA-256 |
| --- | --- | --- | --- |
| [InventoryTweaks-1.0.0-mc1.21.x.jar](releases/1.0.0/fabric/InventoryTweaks-1.0.0-mc1.21.x.jar) | 1.21 and 1.21.1 through 1.21.11 | 21 | `68a7e994df7938ac2554fd1f1fe187b2218ca032238b9d8f9f4b279e8b277d80` |
| [InventoryTweaks-1.0.0-mc26.x.jar](releases/1.0.0/fabric/InventoryTweaks-1.0.0-mc26.x.jar) | 26.1, 26.1.1, 26.1.2, 26.2, 26.3 | 25 | `2b5591f78d8e6598bbb1cc831b8ff33348cbb50fce0a8e7918c2ed28a34ba211` |

The main IntelliJ project targets **26.3 only**. Its standalone JAR declares an exact Minecraft 26.3 dependency and has SHA-256 `a3f6539074574d8b0ad14aa9a9f2e820659f7a9d7cf61fb7367d12efa0291f77`. [26.3 development JAR](releases/1.0.0/InventoryTweaks-1.0.0-mc26.3.jar)

## In-game verification

The tests launched a production Minecraft client for each game version. They used the distributed family JAR, exercised the mod in local survival, and checked item counts and destinations on the integrated server.

| Minecraft | Reservations | Sorting | Automatic refill | Multi-step crafting |
| --- | --- | --- | --- | --- |
| Every release from 1.21 through 1.21.8 | A ground pickup returned the shovel to its reserved slot. | 40 and 30 stone merged into 64 and 6. | Placing the last block refilled the hand from a spare stack. | A recipe-book craft produced a hopper from logs and an iron block and deposited it into the inventory. |
| 1.21.9, 1.21.10, 1.21.11, 26.1, 26.1.1, 26.1.2, 26.2 and 26.3 | R reserved two differently enchanted pickaxes. Reverse-order chest withdrawals returned each to its home. | K moved the Fortune pickaxe into its occupied reservation and merged 40 and 30 stone into 64 and 6. | Placing the last offhand torch refilled it to 23 and preserved the main-hand pickaxe. | Show Craftable previewed a hopper. Taking the result yielded a stored hopper and four spare ingots from two logs and one iron block. |

On 1.21.11, Shift-click also produced five hoppers, refill drew seven blocks from another hotbar slot, and a shovel pickup during an offhand refill preserved the reserved shovel, main-hand tool, 23 torches and empty cursor. Clean 1.21 and 1.21.11 profiles also entered survival with only the combined JAR installed.

## Compatibility checks

Fabric selected the expected port and its bundled libraries on all 17 releases. Each family explicitly declares its supported releases. The standalone development JAR accepted 26.3 and rejected the other 16. These tests cover local survival. Remote multiplayer and interactions with other inventory-management mods remain unverified for the combined downloads.

Mod Menu on 1.21.11 opened the settings screen under the original `inventorytweaks` mod ID with full Fabric API installed. An existing standalone-release profile retained its Fortune, Silk Touch and shovel reservations and its withdrawal-protection preference. A second 26.3 run with Fabric API 0.166.2+26.3 and Mod Menu 21.0.1 passed all four features. Mod Menu showed one top-level InventoryTweaks entry and opened its interactive settings screen.

## Editable source

Clean builds from the editable port sources reproduced both installable JARs byte-for-byte. A fresh local clone containing only the main branch could also export every pinned port and package both release files.

Each source ZIP includes the relevant port projects, the family packager, a Gradle wrapper and build instructions. [1.21.x source](releases/1.0.0/fabric/InventoryTweaks-1.0.0-mc1.21.x-source.zip) · [26.x source](releases/1.0.0/fabric/InventoryTweaks-1.0.0-mc26.x-source.zip) · [Build in IntelliJ or from a terminal](distribution/README.md)
