# InventorySense 1.0.2 family releases

> **Pickup issue resolved:** the rebuilt 26.x family JAR passes all 48 fully reserved inventory cases on 26.3, including the 12 cases that originally failed. See [the cause, fix and retest](verification/PICKUP-FIX-1.0.2.md); the original failing report is preserved separately.

> InventorySense 1.0.2 artifacts were built and staged locally on 1 December 2026. Both family builds and their automated tests passed. New 26.3 in-game checks are listed below; the older compatibility tables remain historical. Nothing has been published.


Install one JAR in the client's Fabric `mods` folder. Use Fabric Loader 0.19.5. On CurseForge, tag each family file with the individual Minecraft releases in its row.

| Installable file | Supported stable Minecraft releases | Java | SHA-256 |
| --- | --- | --- | --- |
| [InventorySense-1.0.2-mc1.21.x.jar](releases/1.0.2/fabric/InventorySense-1.0.2-mc1.21.x.jar) | 1.21 and 1.21.1 through 1.21.11 | 21 | `ad858c67ed9a6d4348cc11896373705179df1680586a4570fdb8de15ca258013` |
| [InventorySense-1.0.2-mc26.x.jar](releases/1.0.2/fabric/InventorySense-1.0.2-mc26.x.jar) | 26.1, 26.1.1, 26.1.2, 26.2, 26.3 | 25 | `2819088f08241fe1dad062034a415aee609e672652992afa053d79ce2944ab15` |

The main IntelliJ project targets **26.3 only**. Its standalone JAR declares an exact Minecraft 26.3 dependency and has SHA-256 `17f50aad23087a1ab5640e04030fa4d7bb3a33ab09fde00e0c05f9affee99ad3`. [26.3 development JAR](releases/1.0.2/InventorySense-1.0.2-mc26.3.jar)

## 1.0.2 verification

- All 14 component build configurations passed compilation and their automated suites (181–183 tests per configuration), covering the two families' 17 declared Minecraft releases. Shared components cover 1.21.9/1.21.10 and 26.1/26.1.1/26.1.2.
- The rebuilt 26.x family JAR passed all 48 full-inventory stress cases on 26.3: 16 scenarios repeated three times, including simultaneous mixed pickups, open inventory/chest screens, 41 reservations with equipment, overflow, partial merging, sorting, withdrawals and refill controls. Client/server destinations, counts and empty cursors were checked.
- The 26.3 production JAR passed the checked-in integration driver. Main-hand and offhand refill occurred in the same client callback as final use, before any inventory reply was processed. Both client and integrated-server counts were checked afterward.
- Rejected placement preserved all 24 blocks, placed no block, and synchronized the client with the server. Extra right-click, Off mode, pickup/refill overlap and a four-tool pickup burst also passed with correct item counts and an empty cursor.
- Archive inspection verified version 1.0.2, all declared Minecraft versions, updated refill classes in every component, bundled dependencies, and updated pickup/refill sources in both source ZIPs.
- The current in-game checks cover local 26.3 only. Older ports' in-game checks below are historical; remote multiplayer and other inventory-management mods remain unverified for 1.0.2. See [the integration driver](verification/README.md).

## Historical in-game verification (before the rename)

The tests launched a production Minecraft client for each game version. They used the distributed family JAR, exercised the mod in local survival, and checked item counts and destinations on the integrated server.

| Minecraft | Reservations | Sorting | Automatic refill | Multi-step crafting |
| --- | --- | --- | --- | --- |
| Every release from 1.21 through 1.21.8 | A ground pickup returned the shovel to its reserved slot. | 40 and 30 stone merged into 64 and 6. | Placing the last block refilled the hand from a spare stack. | A recipe-book craft produced a hopper from logs and an iron block and deposited it into the inventory. |
| 1.21.9, 1.21.10, 1.21.11, 26.1, 26.1.1, 26.1.2, 26.2 and 26.3 | R reserved two differently enchanted pickaxes. Reverse-order chest withdrawals returned each to its home. | K moved the Fortune pickaxe into its occupied reservation and merged 40 and 30 stone into 64 and 6. | Placing the last offhand torch refilled it to 23 and preserved the main-hand pickaxe. | Show Craftable previewed a hopper. Taking the result yielded a stored hopper and four spare ingots from two logs and one iron block. |

On 1.21.11, Shift-click also produced five hoppers, refill drew seven blocks from another hotbar slot, and a shovel pickup during an offhand refill preserved the reserved shovel, main-hand tool, 23 torches and empty cursor. Clean 1.21 and 1.21.11 profiles also entered survival with only the combined JAR installed.

## Historical compatibility checks (before the rename)

Fabric selected the expected port and its bundled libraries on all 17 releases. Each family explicitly declares its supported releases. The standalone development JAR accepted 26.3 and rejected the other 16. These tests cover local survival. Remote multiplayer and interactions with other inventory-management mods remain unverified for the combined downloads.

Mod Menu on 1.21.11 opened the settings screen under the original `inventorytweaks` mod ID with full Fabric API installed. An existing standalone-release profile retained its Fortune, Silk Touch and shovel reservations and its withdrawal-protection preference. A second 26.3 run with Fabric API 0.166.2+26.3 and Mod Menu 21.0.2 passed all four features. Mod Menu showed one top-level InventoryTweaks entry and opened its interactive settings screen.

## Editable source

Both InventorySense family JARs and source ZIPs were generated successfully. Byte-for-byte source-kit reproducibility was checked before the rename and has not been repeated for these archives.

Each source ZIP includes the relevant port projects, the family packager, a Gradle wrapper and build instructions. [1.21.x source](releases/1.0.2/fabric/InventorySense-1.0.2-mc1.21.x-source.zip) · [26.x source](releases/1.0.2/fabric/InventorySense-1.0.2-mc26.x-source.zip) · [Build in IntelliJ or from a terminal](distribution/README.md)

[SHA-256 checksums for all local InventorySense JARs and source ZIPs](releases/1.0.2/SHA256SUMS.txt).
