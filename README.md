# InventorySense

Client-side slot reservations, sorting, hotbar and offhand refill, and multi-step crafting for Minecraft Java. Install InventorySense on the player's client. It uses standard inventory interactions with the server and bundles the Fabric components it needs.

## Rename and existing installations

The current source builds **InventorySense**, with mod ID `inventorysense` and Java package `dev.inventorysense`. Gradle and IntelliJ use the project name `InventorySense`. This active checkout's physical root remains `InventoryTweaks`; close tools using it before renaming the folder to `InventorySense` and reopening it.

Remove the old InventoryTweaks JAR when installing InventorySense, including any old compatibility bundle. The two mod IDs must not run together. The downloads below are rebuilt InventorySense JARs and source archives, staged locally under `releases/1.0.2/`. Nothing has been published. Original InventoryTweaks files remain available under their original names.

Reservations and preferences need **no migration**: InventorySense deliberately continues reading and writing `config/inventory-tweaks.json` and `config/inventory-tweaks/` (settings and ender-chest layouts). Keep those paths unchanged. No world/save format changes are introduced.

Custom keybinds use new translation keys and need rebinding under **Controls → Key Binds → InventorySense**. Alternatively, with Minecraft closed, back up `options.txt` and change only `key_key.inventorytweaks.toggle:` and `key_key.inventorytweaks.sort:` to `key_key.inventorysense.toggle:` and `key_key.inventorysense.sort:`. Keep their values unchanged. Default bindings remain R and K.

## Install and use

Choose one client JAR for your Minecraft version. Both release families use Fabric Loader **0.19.5**.

| Minecraft Java version | Java runtime | Installable JAR | Editable source |
| --- | --- | --- | --- |
| 1.21 through 1.21.11 | Java 21 | [InventorySense-1.0.2-mc1.21.x.jar](releases/1.0.2/fabric/InventorySense-1.0.2-mc1.21.x.jar) | [1.21.x source ZIP](releases/1.0.2/fabric/InventorySense-1.0.2-mc1.21.x-source.zip) |
| 26.1, 26.1.1, 26.1.2, 26.2 and 26.3 | Java 25 | [InventorySense-1.0.2-mc26.x.jar](releases/1.0.2/fabric/InventorySense-1.0.2-mc26.x.jar) | [26.x source ZIP](releases/1.0.2/fabric/InventorySense-1.0.2-mc26.x-source.zip) |

For development on **26.3 only**, open the main checkout in IntelliJ. Its standalone client JAR declares exactly Minecraft 26.3. [26.3 development JAR](releases/1.0.2/InventorySense-1.0.2-mc26.3.jar)

Each family JAR loads the implementation for the running game. Settings and reservations use their usual configuration files; custom keybinds need rebinding after the rename. [Family build instructions](distribution/README.md) · [Release verification](MINECRAFT-FAMILIES.md)

The 1.0.2 fully reserved pickup fix passes all 48 in-game stress cases on 26.3. [Cause and verification](verification/PICKUP-FIX-1.0.2.md)

In the CurseForge app, create a Fabric profile for your Minecraft version with Loader 0.19.5. Open its profile folder and put the matching JAR in `mods`. When upgrading, replace the old InventorySense JAR. Launch the profile.

Hover over one of your 36 player inventory slots in survival inventory or storage and press **R**. A gold corner mark indicates a reserved slot. When the slot is empty, a faded item shows its reservation. Press the same key over the slot to clear it. Change the binding under **Options → Controls → Key Binds → InventorySense → Toggle slot reservation**.

For example, reserve hotbar slot 2 for a Fortune pickaxe and slot 5 for Silk Touch. Shift-click both into a chest. Shift-click them back in either order. Each goes to its own available home. The reservation compares item type, custom name and enchantment levels, so tool wear and anvil repair cost do not affect it.

With your survival inventory open, shift-click transfers between the hotbar and the main inventory. With storage open, shift-clicking a player slot deposits into storage. By default, a withdrawal checks the matching home first, then ordinary slots, then other reserved slots as overflow. Manually placed items keep their slots. Compatible stacks merge up to the normal stack limit.

Player inventory reservations are shared across worlds and servers within one Minecraft instance. They are saved immediately to `config/inventory-tweaks.json`, indexed by player inventory slot. Key bindings are saved by Minecraft in `options.txt`.

### Clicking while carrying a stack

- **Shift-click** sends the clicked stack to an available matching reservation and preserves the stack on your cursor. **Shift + double-left-click** applies those rules to matching stacks on the source side. Both gestures work with withdrawal protection on or off.
- **Double-left-click without Shift** gathers items onto the cursor up to its normal stack limit. The first click works normally, including exchanging a block on your cursor with the clicked item. The gather then uses compatible stacks from ordinary slots first, including full stacks. It takes from reserved slots only if more items are needed. Custom names and other components must match.
- If a packed inventory has no safe place to complete a partial transfer, the mod prompts you to set down the cursor stack.

## Inventory sorting

Tap **K** to sort immediately on release. Hover over your slots to sort your inventory, or over the container to sort storage. Each side uses its last saved order and defaults to **Item ID**. Hold **K** for about 0.45 seconds to open sort settings. Choose the side and order, then click **Sort** to apply them. **Cancel** returns to the inventory. Rebind **Sort inventory (hold for settings)** under **Controls → Key Binds → InventorySense**.

Sorting works in chests (including double chests), ender chests, barrels, hoppers, dispensers, droppers and shulker boxes. Player sorting covers the 27 backpack slots and nine hotbar slots. Equipment, the crafting grid and the other side of the screen stay in place.

- **Item ID** sorts by namespaced item ID, A to Z.
- **Name** sorts by the displayed name, including custom names, A to Z.
- **Custom** puts the item types you choose first. The rest follow in item-ID order.

Click **Sort by:** to cycle through **Item ID → Name → Custom**. An older Rarity selection opens as Item ID. Existing named orders still work.

For a custom order, click **Choose items**. Click item icons from the selected side, or use **Add storage contents** or **Add inventory contents** to start with its current slot order. Each item type appears once. **All items** lets you browse items you do not have, with an optional partial-name search. Select a priority row and use **Up**, **Down** or **Remove**. Choose **Done**, then **Save and sort**. Player inventory and storage remember their last choices separately.

Sort puts matching items into their reservations, even if something else occupies the slot. For example, if dirt is in your Fortune slot and the Fortune pickaxe is in your backpack, sorting moves the pickaxe home and sorts the dirt with your other items. If the only Fortune pickaxe is already in an “any diamond pickaxe” slot, Sort moves it to the exact Fortune reservation. A second matching pickaxe can fill the broader slot. An empty reservation with no matching item stays free.

Sort tops up matching reserved stacks first, then combines compatible stacks up to their normal limit. For example, 40 and 30 stone become 64 and 6. Different item components, such as custom names, keep stacks separate. The remaining stacks follow your chosen order, starting in the backpack for a player sort. Set down anything on your cursor before sorting. If the server changes the inventory while sorting, tap the key again to sort the updated contents.

## Protect reserved slots when withdrawing

Hold **R** over a player slot, choose **Settings**, and turn on **Protect reserved slots when withdrawing**. If you have Mod Menu installed, you can also open **Mods → InventorySense → Configure**. The switch defaults to off and saves immediately for this Minecraft instance, across worlds and servers.

With protection on, shift-clicking out of storage fills matching homes and ordinary slots. If only nonmatching reserved space is available, the item stays in storage and a brief message appears. If your ordinary cobblestone stack contains 60, four can merge and the rest stay in the source slot. A nonmatching reserved slot is protected even if you manually put a compatible stack there. With a stack on the cursor, **Shift + double-left-click** a storage stack to withdraw matching stacks into available homes and ordinary space. The cursor keeps its original item and count. In a packed inventory, the mod may ask you to set down the cursor if it cannot safely complete a remaining merge.

Protection applies to withdrawals from chests, barrels, ender chests, shulker boxes, hoppers, droppers and dispensers. Ground pickups and deposits can still use reserved slots as overflow. You can still place items by hand.

## Custom reservations

Hover over an occupied or empty player slot and **hold R for about half a second**. The editor opens for the slot where you started holding the key. The same gesture works with a rebound reservation key and in your ender chest. A short tap still sets or clears an exact reservation.

- **Family** accepts every member of the selected group, across materials, names, enchantments and wear. Choose **Pickaxes**, **Axes**, **Shovels**, **Hoes**, **Swords**, **Spears** or **Maces**, for example. There are also armor groups and material families discovered from registered items, such as horse armor and doors. The picker starts on the hovered item's family when available.
- **Item type** accepts any copy of one item. For any diamond pickaxe, choose **Family → Pickaxes → Item type → Diamond Pickaxe → Save**. **All items** lets you search the full catalog directly. Minecraft 26.3 has one vanilla mace type.
- **Any weapon** in the family picker covers swords, axes, spears, maces, tridents, bows and crossbows. **Any mining or farming tool** covers pickaxes, axes, shovels and hoes.
- **Custom list** accepts any one of the entries you select. Use **Exact copies** to pick items visible in the inventory or storage screen. These entries remember item type, custom name and enchantments. Use **Item types** to search the catalog and include every variant of an item. **Selected** lets you review and remove entries, including items you no longer carry.

For example, add two differently enchanted netherite swords from **Exact copies** and add **Diamond Axe** from **Item types**. The slot now accepts either specific sword or any diamond axe. Hover over an item in the picker to see its details. **Save** applies the rule. **Cancel** or Escape discards your edits.

When several available slots match, an exact reservation comes first, followed by an exact entry in a custom list, a specific item type, a family such as **Pickaxes**, then a broader group such as **Any weapon**. Existing sword-family and sword-material reservations still load. A matching armor reservation still has equipment priority. The faded slot icon shows one representative item; hold the key again to inspect the whole rule.

## Offhand reservations

In your survival inventory, hover over the **offhand slot** and tap **R** to reserve the item in it. Tap again to clear the rule, even when the slot is empty. Hold **R** to choose a family, an item type or a custom list.

A matching shield, totem or other item can go straight to the empty offhand on a storage withdrawal or successful ground pickup. On a vanilla server, Minecraft still decides whether the player can pick up a drop. Stackable items such as torches and rockets can top up a compatible offhand stack to its normal limit. Any excess follows your normal inventory and withdrawal rules. Shift-clicking a matching item in your own inventory can also send it to the offhand.

**F** still swaps hands. If you put a torch in a shield's reserved offhand, the torch stays there and an incoming shield uses ordinary routing. Consuming a totem leaves the slot empty until a fresh matching pickup or a deliberate transfer. If an item matches several homes, a matching armor slot takes priority, followed by the offhand and then the normal player inventory.

**Removing equipment:** In your survival inventory, shift-click any worn armor piece or the item in your offhand to send it to a matching available hotbar or backpack slot. Its equipment reservation stays in place. For example, a shield can have both an offhand reservation and a backpack reservation: shift-clicking it out of your offhand sends it to its backpack home. Occupied slots keep their items, and compatible stacks can merge up to their normal limit.

## Armor reservations

Put on the helmet, chestplate, leggings or boots you want to reserve. In your survival inventory, hover over the **worn piece** and press **R**. You can take the piece off afterward. Press **R** over the same equipment slot to clear its reservation, even when empty.

Shift-click the matching piece out of a chest or pick it up from the ground to equip it. A free matching armor slot takes priority over a hotbar or backpack reservation for the same piece. Anything you are wearing stays equipped, and a spare follows the normal inventory rules. Names and enchantment levels distinguish your sets, and durability changes still match.

Chest withdrawals work with the chest open. The mod uses Minecraft’s normal equip-from-hand action and restores your selected stack. Manual dragging remains available when you want to place armor yourself.

## Ground pickups

If your shovel belongs in the selected hotbar slot, you can use it as soon as the client receives both the pickup notice and its inventory update. An isolated whole pickup can also equip in an empty matching armor or offhand slot on that same update, including while a chest is open. A whole stack of rockets can move to an empty offhand in one swap. Overlapping pickups, stack splits and offhand top-ups use the grouped pickup logic. Multiplayer latency still affects when the server processes the move and subsequent item use.

The hotbar and inventory show a confirmed pickup at its expected destination while the move completes. This also applies to the player slots in a storage screen. An occupied home keeps showing its occupant. Manual inventory clicks cancel the preview, and a server correction restores the actual layout.

Reserve a hotbar or main inventory slot with **R**, move the item out, then walk over a matching dropped item. If Minecraft places the pickup in an empty slot, the mod routes it to an available matching home. If Minecraft adds it to an existing stack, the whole stack stays there, even in a slot reserved for a different item. For example, 12 cobblestone in a pickaxe slot becomes 17 when you collect 5. If that slot holds 62, two fill it to 64 and the three that land in an empty slot follow the usual reservation rules. A full or occupied home falls back to ordinary inventory space.

Pickup routing works while walking and while a storage screen is open. It routes into your player inventory, including an available matching armor reservation. For a pickup that arrives while you are holding items on the inventory cursor or actively moving them, vanilla placement takes precedence.

When you walk over several stacks, Minecraft can put a second pickup in the slot the mod just chose for the first. The mod checks the server's slot updates and the quantities you collected before using another open slot. Dropping a stack from a separate inventory slot lets the pickup continue.

When you collect several tools together, the mod tracks each pickup individually. If the shovel briefly lands in the axe’s slot, the mod can move the shovel home and then bring the axe back. An item you placed there yourself stays put. A whole tool moving into an empty hotbar slot uses one vanilla swap and leaves your inventory cursor empty.

## Ender chest reservations

Open an ender chest, hover over an item in its top three rows, and press **R**. Take the item out and close the screen. Open a different ender chest on the same server and shift-click that item from your inventory. It returns to the same reserved ender chest slot. Press **R** over the empty slot to clear it.

Every ender chest on the same server, including those in other dimensions, uses your personal layout. Ender chest layouts are saved under `config/inventory-tweaks/` by server address (or singleplayer world folder) and player UUID. Joining through a different server address can select a separate layout. Your original player slot reservations continue to use their 0.1.0 file.

## Crafting Tweaks

At a crafting table, open the recipe book with an empty grid and cursor. With **two oak logs and one iron block**, click **Hopper**. Faded icons show the materials in the grid and a hopper in the result slot. Your stacks stay in your inventory. Hover over the hopper to see the materials and quantities.

Click the previewed hopper once per hopper you want. Each click adds one recipe batch to your cursor and refreshes the grid preview using the remaining supplies. When your cursor stack is full, place it in your inventory and keep clicking. Repeated crafting with items on the cursor uses an unused, empty, unreserved player slot temporarily. If none is available, place the cursor stack in your inventory to continue. **Hold Shift over the result** to calculate how many you can store and the total materials needed. The book reuses that calculation for the current preview. **Shift-click** to craft that quantity. For example, 12 oak logs and 3 iron blocks yield **5 hoppers**, with 2 logs and 2 ingots left over. You can browse or close the screen before confirming. After the first normal craft, the recipe stays selected when you put the result in your inventory. For example, select Oak Boat once, click the result, put the boat away, and click again for another. The preview updates when your supplies change and shows a result only while you can make another batch.

Confirming a multi-step recipe sends the whole sequence of ordinary crafting clicks in order. You can immediately pick up or move the output. The client predicts the intermediate results from your unlocked recipes, and the server computes the actual results. If the server has different inventory contents or recipe behavior, its corrections take effect. Closing the screen after confirmation cannot recall clicks already sent.

Directly craftable recipes appear first. Blue multi-step recipes follow them across pages and search results. When a vanilla tile has both kinds of variant, each kind gets a separate tile.

Hold **R** over a player slot and open **Settings → Multi-step recipes**. You can also reach Settings through Mod Menu. Click the button to cycle through **Always show** (default), **Search only**, and **Off**. In **Search only**, typing a search term enables multi-step recipes and clearing it returns to the vanilla list. **Off** uses vanilla recipe browsing and placement, including the usual unavailable entries under **Show All**. The setting saves immediately.

A blue recipe tile means the mod found a way to craft that item through intermediate recipes using your current supplies. Hovering it shows **Multi-step recipe**. The tile returns to its usual shade when you have the direct ingredients. You can split a stack and keep browsing. The book counts the ingredients remaining in your inventory while you hold the split stack. Set the stack down before preparing a multi-step craft.

The inventory's 2×2 grid works the same way for recipes that fit, such as making sticks from a log. Keep **Show craftable** on to see supported multi-step recipes in blue. Longer chains can take a moment to appear while the book checks your ingredients. For a recipe you can make directly, clicking the book places the actual ingredients in the grid as usual.

All steps must be unlocked crafting recipes that fit the open grid. The planner uses ordinary, unmodified ingredients outside reserved slots and checks room for the entire chain before starting. Named gear, recipes with special ingredient data, container returns and furnace steps are outside this version. Minecraft handles any items left in the grid or on the cursor if you close the screen during crafting.

## Hotbar refill

Place the last torch from your offhand, use your last main-hand block, or finish another stack in either hand. **Instant** (the default) refills the same hand as soon as a successful local use empties it, without waiting for the server's inventory reply. Uses that finish later are checked each client tick; server updates also trigger refill when depletion was not predicted locally. A ground pickup moving to its reservation lets a pending refill continue, including in Extra right-click mode. Refill first looks for the largest identical stack in an unreserved backpack slot. If none is available, it takes the largest identical stack from another unreserved hotbar slot. Your selected slot stays selected, and refilling your offhand leaves the stack in your main hand alone. Item names and other stack data must match. Any reservation on the destination slot must accept the item.

The server still determines the real inventory contents. If it rejects a predicted placement, its corrections reconcile the refill; the unused last item may end up in the donor slot after the swap.

Open **InventorySense → Settings → Hotbar refill** to cycle modes. **Extra right-click** leaves your hand empty until you press Use again. That press retrieves the stack. **Off** leaves refilling to you. Dropping or moving a stack by hand leaves its slot alone, and a leftover item such as a glass bottle keeps its place.

See [features and acceptance criteria](FEATURES.md) for scope and verification status. The [developer changelog](CHANGELOG.md) keeps the full history, implementation details and test evidence. The [current release notes](RELEASE-NOTES.md) are written for players; copy that whole file into CurseForge's changelog field.

## Hotbar supply and arrow counts

Blocks, food, rockets and other consumables show a small blue total when you have more of the same item type in your backpack. For example, 20 torches on the hotbar, 53 in the backpack and 17 in the offhand show **90** in both torch slots. Move all the torches onto the hotbar or into the offhand and only the usual stack sizes remain. The total includes reserved stacks and groups variants by item type, such as rockets of different flight durations.

Bows show how many regular, spectral and tipped arrows you carry across your hotbar, backpack and offhand. The number measures your physical ammunition, including when using Infinity. An empty supply shows **0**. These counters work in all three refill modes.

## Build in IntelliJ

For a family build, follow the [distribution project instructions](distribution/README.md). For the standalone 26.3 build, use the following steps.

1. Open this folder (the one containing `settings.gradle`) as a Gradle project.
2. Set **Project SDK** and **Gradle JVM** to **JDK 25** and use the included Gradle wrapper. Sync the project.
3. Run **build** in the Gradle tool window. The JAR is created at `build/libs/InventorySense-1.0.2-mc26.3.jar`. Run **runClient** to launch the development game.

From PowerShell with JDK 25 selected, use `.\gradlew.bat build`. On macOS or Linux, use `./gradlew build`. The build runs the automated inventory tests. The editable source is under `src/main/java`. The menu and persistence tests are under `src/test/java`.

The project has local Git history. In IntelliJ, use the **Commit** window to save your edits. For a CurseForge upload, select the Minecraft version or versions listed for that file in the table above, the **Fabric** loader and the **Client** environment.

[SHA-256 checksums for all local InventorySense JARs and source ZIPs](releases/1.0.2/SHA256SUMS.txt).
