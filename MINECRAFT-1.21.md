# InventorySense 1.0.0 for Minecraft Java 1.21

> InventorySense artifacts were rebuilt and staged locally on 30 November 2026. Builds and automated tests passed; the filenames and checksums below describe those rebuilt files. In-game results below are historical InventoryTweaks results and have not been rerun for the rename.


The current 1.21.x family JAR supports every release on this page. The files below record the historical 1.0.0 individual ports; the current family release is 1.0.2. [Install the current 1.0.2 family JAR](releases/1.0.2/fabric/InventorySense-1.0.2-mc1.21.x.jar) · [Family verification](MINECRAFT-FAMILIES.md)

All twelve stable releases passed the four core feature checks in local survival worlds running Java 21 and Fabric Loader 0.19.5. The test driver performed inventory actions on the client and checked the resulting items on the integrated server. The installable JARs contain only InventorySense and its bundled Fabric modules.

## Individual port records

These filenames identify the rebuilt ports. The commits identify their original source revisions, to which the InventorySense rename is applied during export.

| Minecraft | Client JAR | Editable Java source | Git commit | Unit tests passed |
| --- | --- | --- | --- | ---: |
| 1.21 | [InventorySense-1.0.0-mc1.21.jar](releases/1.0.0/minecraft-1.21/InventorySense-1.0.0-mc1.21.jar) | [Source ZIP](releases/1.0.0/minecraft-1.21/InventorySense-1.0.0-mc1.21-1.21.3-source.zip) | `ad150d3` | 173 |
| 1.21.1 | [InventorySense-1.0.0-mc1.21.1.jar](releases/1.0.0/minecraft-1.21/InventorySense-1.0.0-mc1.21.1.jar) | [Source ZIP](releases/1.0.0/minecraft-1.21/InventorySense-1.0.0-mc1.21-1.21.3-source.zip) | `ad150d3` | 173 |
| 1.21.2 | [InventorySense-1.0.0-mc1.21.2.jar](releases/1.0.0/minecraft-1.21/InventorySense-1.0.0-mc1.21.2.jar) | [Source ZIP](releases/1.0.0/minecraft-1.21/InventorySense-1.0.0-mc1.21-1.21.3-source.zip) | `ad150d3` | 173 |
| 1.21.3 | [InventorySense-1.0.0-mc1.21.3.jar](releases/1.0.0/minecraft-1.21/InventorySense-1.0.0-mc1.21.3.jar) | [Source ZIP](releases/1.0.0/minecraft-1.21/InventorySense-1.0.0-mc1.21-1.21.3-source.zip) | `ad150d3` | 173 |
| 1.21.4 | [InventorySense-1.0.0-mc1.21.4.jar](releases/1.0.0/minecraft-1.21/InventorySense-1.0.0-mc1.21.4.jar) | [Source ZIP](releases/1.0.0/minecraft-1.21/InventorySense-1.0.0-mc1.21.4-source.zip) | `9b05a08` | 173 |
| 1.21.5 | [InventorySense-1.0.0-mc1.21.5.jar](releases/1.0.0/minecraft-1.21/InventorySense-1.0.0-mc1.21.5.jar) | [Source ZIP](releases/1.0.0/minecraft-1.21/InventorySense-1.0.0-mc1.21.5-source.zip) | `325cf5a` | 174 |
| 1.21.6 | [InventorySense-1.0.0-mc1.21.6.jar](releases/1.0.0/minecraft-1.21/InventorySense-1.0.0-mc1.21.6.jar) | [Source ZIP](releases/1.0.0/minecraft-1.21/InventorySense-1.0.0-mc1.21.6-8-source.zip) | `8747f39` | 174 |
| 1.21.7 | [InventorySense-1.0.0-mc1.21.7.jar](releases/1.0.0/minecraft-1.21/InventorySense-1.0.0-mc1.21.7.jar) | [Source ZIP](releases/1.0.0/minecraft-1.21/InventorySense-1.0.0-mc1.21.6-8-source.zip) | `8747f39` | 174 |
| 1.21.8 | [InventorySense-1.0.0-mc1.21.8.jar](releases/1.0.0/minecraft-1.21/InventorySense-1.0.0-mc1.21.8.jar) | [Source ZIP](releases/1.0.0/minecraft-1.21/InventorySense-1.0.0-mc1.21.6-8-source.zip) | `8747f39` | 174 |
| 1.21.9 | [InventorySense-1.0.0-mc1.21.9-10.jar](releases/1.0.0/minecraft-1.21/InventorySense-1.0.0-mc1.21.9-10.jar) | [Source ZIP](releases/1.0.0/minecraft-1.21/InventorySense-1.0.0-mc1.21.9-10-source.zip) | `ea3842e` | 174 |
| 1.21.10 | [InventorySense-1.0.0-mc1.21.9-10.jar](releases/1.0.0/minecraft-1.21/InventorySense-1.0.0-mc1.21.9-10.jar) | [Source ZIP](releases/1.0.0/minecraft-1.21/InventorySense-1.0.0-mc1.21.9-10-source.zip) | `ea3842e` | 174 |
| 1.21.11 | [InventorySense-1.0.0-mc1.21.11.jar](releases/1.0.0/minecraft-1.21/InventorySense-1.0.0-mc1.21.11.jar) | [Source ZIP](releases/1.0.0/minecraft-1.21/InventorySense-1.0.0-mc1.21.11-source.zip) | `a4ee3ac` | 174 |

## Historical in-game checks (before the rename)

| Minecraft | Reservations | Sorting | Refill | Multi-step crafting |
| --- | --- | --- | --- | --- |
| 1.21 through 1.21.8 | Picking up a shovel routed it into its reserved player slot. | Two stone stacks of 40 and 30 merged to 64 and 6. | Placing the last block refilled the hand from a spare stack. | The recipe book prepared a hopper from logs and an iron block. Taking the result produced a hopper the server accepted into the inventory. |
| 1.21.9, 1.21.10 and 1.21.11 | The R key set distinct homes for Fortune III and Silk Touch I pickaxes. Withdrawing them from a chest in reverse order sent both home. | K displaced dirt from the Fortune slot, restored the pickaxe and merged 40 and 30 stone into 64 and 6. | Placing the last offhand torch refilled it with 23 and preserved the main-hand pickaxe. | Show Craftable listed a hopper. Selecting it preserved the ingredients until the result click. The server confirmed one stored hopper and four spare ingots from two logs and one iron block. |

An additional 1.21.11 run confirmed that Shift-click crafted five hoppers from twelve logs and three iron blocks. A main-hand refill drew seven blocks from another hotbar slot. A shovel pickup overlapping the last offhand torch placement returned the shovel to its reserved slot and refilled the offhand with 23 torches. The main hand and cursor kept their expected contents.

## Other checks and scope

Clean Minecraft profiles also entered survival with only the release JAR installed on 1.21.11 and 1.21.

The release checks matched each distributed JAR by SHA-256 to the copy loaded in its passing world, checked the embedded Fabric modules and confirmed Java 21 bytecode. The source ZIPs include the Gradle wrapper, editable Java sources and build instructions. Remote multiplayer, interactions with additional mods and a complete replay of every historical acceptance criterion remain unverified on these ports.

## Build in IntelliJ

Extract the matching source ZIP and open its Gradle project in IntelliJ. Select JDK 25 for the Gradle JVM and have JDK 21 available. Run the included wrapper `build` task. For the shared early and middle source ZIPs, pass the exact target on the command line, for example `.\gradlew.bat "-Pminecraft_version=1.21.7" build`. The installable JAR is written to `build/libs`. The 1.21.9–1.21.10 source builds their shared release with its default settings.

## SHA-256

| Installable file | SHA-256 |
| --- | --- |
| `InventorySense-1.0.0-mc1.21.1.jar` | `0b58f6263063962a289ae1eee634990bf0b2b25e5e887a8b0d3cacc2d1120ac9` |
| `InventorySense-1.0.0-mc1.21.11.jar` | `35609e618e146d12bd1cc12894cbf01f948a34a5d6214192b595b30a6f05987e` |
| `InventorySense-1.0.0-mc1.21.2.jar` | `53d7582e3a7e83eaca360a4e0bc534734859359692104e6f4f024bfeca834a63` |
| `InventorySense-1.0.0-mc1.21.3.jar` | `49d9719d71364992c2efacfdb8eb31119bd8505a76158523c5675c313ef8d065` |
| `InventorySense-1.0.0-mc1.21.4.jar` | `bd775eed0869c3e6be7e4dfd7e652cb07b6f142ba29230a143b8f3dd0cea2b3a` |
| `InventorySense-1.0.0-mc1.21.5.jar` | `99c2ef4590dea4aecdfb25942230d99fcf61b1b56bd82b1b1879203b430b8578` |
| `InventorySense-1.0.0-mc1.21.6.jar` | `4e6ab589ac799b49602972d5cdb89eb6327ac1f1af14317989d7f0659c8a2758` |
| `InventorySense-1.0.0-mc1.21.7.jar` | `443054d3d6f910b900f2cafd0644df879f7bcb6ab49a9560dccfc6d9e7814bd9` |
| `InventorySense-1.0.0-mc1.21.8.jar` | `823d7ca3ea7a0d50e79146c0d7f3fdf8735774e50614110bbb20e988a87351f5` |
| `InventorySense-1.0.0-mc1.21.9-10.jar` | `3cbc4633920d14ce57921496d9bcf3615598d828435dba4e768f53198471d2c3` |
| `InventorySense-1.0.0-mc1.21.jar` | `f4ac80d8efa871c7a6b945c618e8902491dd10aa06e975e2513187d7d883cc3d` |

[SHA-256 checksums for all local InventorySense JARs and source ZIPs](releases/1.0.0/SHA256SUMS.txt).
