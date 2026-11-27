# InventoryTweaks 1.0.0 for Minecraft Java 1.21

The current 1.21.x family JAR supports every release on this page. The files below are the individual ports included in that family. [Install the family JAR](releases/1.0.0/fabric/InventoryTweaks-1.0.0-mc1.21.x.jar) · [Family verification](MINECRAFT-FAMILIES.md)

All twelve stable releases passed the four core feature checks in local survival worlds running Java 21 and Fabric Loader 0.19.5. The test driver performed inventory actions on the client and checked the resulting items on the integrated server. The installable JARs contain only InventoryTweaks and its bundled Fabric modules.

## Individual port records

These filenames and commits identify the port used for each Minecraft release.

| Minecraft | Client JAR | Editable Java source | Git commit | Unit tests passed |
| --- | --- | --- | --- | ---: |
| 1.21 | [InventoryTweaks-1.0.0-mc1.21.jar](releases/1.0.0/minecraft-1.21/InventoryTweaks-1.0.0-mc1.21.jar) | [Source ZIP](releases/1.0.0/minecraft-1.21/InventoryTweaks-1.0.0-mc1.21-1.21.3-source.zip) | `ad150d3` | 173 |
| 1.21.1 | [InventoryTweaks-1.0.0-mc1.21.1.jar](releases/1.0.0/minecraft-1.21/InventoryTweaks-1.0.0-mc1.21.1.jar) | [Source ZIP](releases/1.0.0/minecraft-1.21/InventoryTweaks-1.0.0-mc1.21-1.21.3-source.zip) | `ad150d3` | 173 |
| 1.21.2 | [InventoryTweaks-1.0.0-mc1.21.2.jar](releases/1.0.0/minecraft-1.21/InventoryTweaks-1.0.0-mc1.21.2.jar) | [Source ZIP](releases/1.0.0/minecraft-1.21/InventoryTweaks-1.0.0-mc1.21-1.21.3-source.zip) | `ad150d3` | 173 |
| 1.21.3 | [InventoryTweaks-1.0.0-mc1.21.3.jar](releases/1.0.0/minecraft-1.21/InventoryTweaks-1.0.0-mc1.21.3.jar) | [Source ZIP](releases/1.0.0/minecraft-1.21/InventoryTweaks-1.0.0-mc1.21-1.21.3-source.zip) | `ad150d3` | 173 |
| 1.21.4 | [InventoryTweaks-1.0.0-mc1.21.4.jar](releases/1.0.0/minecraft-1.21/InventoryTweaks-1.0.0-mc1.21.4.jar) | [Source ZIP](releases/1.0.0/minecraft-1.21/InventoryTweaks-1.0.0-mc1.21.4-source.zip) | `9b05a08` | 173 |
| 1.21.5 | [InventoryTweaks-1.0.0-mc1.21.5.jar](releases/1.0.0/minecraft-1.21/InventoryTweaks-1.0.0-mc1.21.5.jar) | [Source ZIP](releases/1.0.0/minecraft-1.21/InventoryTweaks-1.0.0-mc1.21.5-source.zip) | `325cf5a` | 174 |
| 1.21.6 | [InventoryTweaks-1.0.0-mc1.21.6.jar](releases/1.0.0/minecraft-1.21/InventoryTweaks-1.0.0-mc1.21.6.jar) | [Source ZIP](releases/1.0.0/minecraft-1.21/InventoryTweaks-1.0.0-mc1.21.6-8-source.zip) | `8747f39` | 174 |
| 1.21.7 | [InventoryTweaks-1.0.0-mc1.21.7.jar](releases/1.0.0/minecraft-1.21/InventoryTweaks-1.0.0-mc1.21.7.jar) | [Source ZIP](releases/1.0.0/minecraft-1.21/InventoryTweaks-1.0.0-mc1.21.6-8-source.zip) | `8747f39` | 174 |
| 1.21.8 | [InventoryTweaks-1.0.0-mc1.21.8.jar](releases/1.0.0/minecraft-1.21/InventoryTweaks-1.0.0-mc1.21.8.jar) | [Source ZIP](releases/1.0.0/minecraft-1.21/InventoryTweaks-1.0.0-mc1.21.6-8-source.zip) | `8747f39` | 174 |
| 1.21.9 | [InventoryTweaks-1.0.0-mc1.21.9-10.jar](releases/1.0.0/minecraft-1.21/InventoryTweaks-1.0.0-mc1.21.9-10.jar) | [Source ZIP](releases/1.0.0/minecraft-1.21/InventoryTweaks-1.0.0-mc1.21.9-10-source.zip) | `ea3842e` | 174 |
| 1.21.10 | [InventoryTweaks-1.0.0-mc1.21.9-10.jar](releases/1.0.0/minecraft-1.21/InventoryTweaks-1.0.0-mc1.21.9-10.jar) | [Source ZIP](releases/1.0.0/minecraft-1.21/InventoryTweaks-1.0.0-mc1.21.9-10-source.zip) | `ea3842e` | 174 |
| 1.21.11 | [InventoryTweaks-1.0.0-mc1.21.11.jar](releases/1.0.0/minecraft-1.21/InventoryTweaks-1.0.0-mc1.21.11.jar) | [Source ZIP](releases/1.0.0/minecraft-1.21/InventoryTweaks-1.0.0-mc1.21.11-source.zip) | `a4ee3ac` | 174 |

## What was tested in-game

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
| `InventoryTweaks-1.0.0-mc1.21.1.jar` | `ab11080fd2fbeae0d26da9069fe1e18186587a798af1b42b840149ae52967fe6` |
| `InventoryTweaks-1.0.0-mc1.21.11.jar` | `f57697f25fd3a3eca2cf7ce81f776405a33f527ac86a7b59aa15344b9725e103` |
| `InventoryTweaks-1.0.0-mc1.21.2.jar` | `fcc089738d835e0f057083f54b992cbbd7e2e2a29043c89168a4f3cf997f342f` |
| `InventoryTweaks-1.0.0-mc1.21.3.jar` | `765fef48f689a9f52085d2a2884d5a5a0fb6c49134315addc5c8962db5af0728` |
| `InventoryTweaks-1.0.0-mc1.21.4.jar` | `00772031d2455d4e7fd452c86a5ba1538a309e24f36f163a0b75175862bc4441` |
| `InventoryTweaks-1.0.0-mc1.21.5.jar` | `175d63b4e4c79099050737ef7be79a79138e0104c2ef592b102dbf7eb4d5a8a7` |
| `InventoryTweaks-1.0.0-mc1.21.6.jar` | `cc7fd386b77f15313cb5a21408a84fcc38f5612ba1c92e950d2a1ca9e17b54e0` |
| `InventoryTweaks-1.0.0-mc1.21.7.jar` | `be982ac1a9e7975ad01b2fb8bc1e58466fbd925ce995310f3a603e4147bf2696` |
| `InventoryTweaks-1.0.0-mc1.21.8.jar` | `120780f12617ff44eeaa26563b2f6760e9a21dbc6122ea090b31edf5ddd43ad4` |
| `InventoryTweaks-1.0.0-mc1.21.9-10.jar` | `95c71a23a0002fecb71cf3dbd0dd49debf17b43821067cbd234e87b9d9b10d59` |
| `InventoryTweaks-1.0.0-mc1.21.jar` | `6f814e30e3e0fa2d05c40ab0cf01a0f4369eec72ab13dfcf5cdc3f6530fac800` |
