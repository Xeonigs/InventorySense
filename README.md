# Inventory Tweaks

Client-side slot reservations for Minecraft Java **26.3**, Fabric Loader **0.19.5** and **Java 25**. The mod works through standard inventory clicks and installs on the player's client. A vanilla server can handle those clicks. The JAR bundles the Fabric components it needs. Install just this JAR alongside Fabric Loader.

## Install and use

In the CurseForge app, create a Minecraft 26.3 Fabric profile with Loader 0.19.5. Open its profile folder and put `inventory-tweaks-0.1.4.jar` in `mods`. When upgrading, replace the old Inventory Tweaks JAR. Launch the profile.

Hover over one of your 36 player inventory slots in survival inventory or storage and press **R**. A gold corner mark indicates a reserved slot. When the slot is empty, a faded item shows its reservation. Press the same key over the slot to clear it. Change the binding under **Options → Controls → Key Binds → Inventory Tweaks → Toggle slot reservation**.

For example, reserve hotbar slot 2 for a Fortune pickaxe and slot 5 for Silk Touch. Shift-click both into a chest. Shift-click them back in either order. Each goes to its own available home. The reservation compares item type, custom name and enchantment levels, so tool wear and anvil repair cost do not affect it.

With your survival inventory open, shift-click transfers between the hotbar and the main inventory. With storage open, shift-clicking a player slot deposits into storage. A withdrawal checks the matching home first, then ordinary slots, then other reserved slots as overflow. Manually placed items keep their slots. Compatible stacks merge up to the normal stack limit.

Player inventory reservations are shared across worlds and servers within one Minecraft instance. They are saved immediately to `config/inventory-tweaks.json`, indexed by player inventory slot. Key bindings are saved by Minecraft in `options.txt`.

## Armor reservations

Put on the helmet, chestplate, leggings or boots you want to reserve. In your survival inventory, hover over the **worn piece** and press **R**. You can take the piece off afterward. Press **R** over the same equipment slot to clear its reservation, even when empty.

Shift-click the matching piece out of a chest or pick it up from the ground to equip it. A free matching armor slot takes priority over a hotbar or backpack reservation for the same piece. Anything you are wearing stays equipped, and a spare follows the normal inventory rules. Names and enchantment levels distinguish your sets, and durability changes still match.

Chest withdrawals work with the chest open. The mod uses Minecraft’s normal equip-from-hand action and restores your selected stack. Manual dragging remains available when you want to place armor yourself.

## Ground pickups

The hotbar and inventory show a confirmed pickup at its expected destination while the move completes. This also applies to the player slots in a storage screen. An occupied home keeps showing its occupant. Manual inventory clicks cancel the preview, and a server correction restores the actual layout.

Reserve a hotbar or main inventory slot with **R**, move the item out, then walk over a matching dropped item. It goes to an available matching player slot automatically. For example, if you already have 12 cobblestone elsewhere and pick up 5 more, the reserved slot receives 5 and the original stack keeps 12. A full or occupied home falls back to ordinary inventory space.

Pickup routing works while walking and while a storage screen is open. It routes into your player inventory, including an available matching armor reservation. For a pickup that arrives while you are holding items on the inventory cursor or actively moving them, vanilla placement takes precedence.

When you collect several tools together, the mod tracks each pickup individually. If the shovel briefly lands in the axe’s slot, the mod can move the shovel home and then bring the axe back. An item you placed there yourself stays put. A whole tool moving into an empty hotbar slot uses one vanilla swap and leaves your inventory cursor empty.

## Ender chest reservations

Open an ender chest, hover over an item in its top three rows, and press **R**. Take the item out and close the screen. Open a different ender chest on the same server and shift-click that item from your inventory. It returns to the same reserved ender chest slot. Press **R** over the empty slot to clear it.

Every ender chest on the same server, including those in other dimensions, uses your personal layout. Ender chest layouts are saved under `config/inventory-tweaks/` by server address (or singleplayer world folder) and player UUID. Joining through a different server address can select a separate layout. Your original player slot reservations continue to use their 0.1.0 file.

See [features and acceptance criteria](FEATURES.md) for scope and verification status, and [the changelog](CHANGELOG.md) for version history.

## Build in IntelliJ

1. Open this folder (the one containing `settings.gradle`) as a Gradle project.
2. Set **Project SDK** and **Gradle JVM** to **JDK 25** and use the included Gradle wrapper. Sync the project.
3. Run **build** in the Gradle tool window. The JAR is created at `build/libs/inventory-tweaks-0.1.4.jar`. Run **runClient** to launch the development game.

From PowerShell with JDK 25 selected, use `.\gradlew.bat build`. On macOS or Linux, use `./gradlew build`. The build runs the automated inventory tests. The editable source is under `src/main/java`. The menu and persistence tests are under `src/test/java`.

The project has local Git history. In IntelliJ, use the **Commit** window to save your edits. For a CurseForge upload, select Minecraft **26.3**, the **Fabric** loader and the **Client** environment.
