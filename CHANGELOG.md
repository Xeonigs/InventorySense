# InventorySense developer changelog

This file keeps the full development history, implementation details, compatibility notes and verification evidence. Player-facing notes for the current release are in [RELEASE-NOTES.md](RELEASE-NOTES.md); that whole file can be copied into CurseForge.

For each release, add the technical record here and update `RELEASE-NOTES.md` with the changes players will notice and any upgrade steps. Keep code paths, packet handling, test results and investigation details in this developer changelog. Historical entries below are retained.

## 1.0.2 — Faster pickups and refill

### Pickup routing

- Route independent, confirmed pickups to their reserved slots immediately, including multiple items in one update and new items arriving in a just-vacated slot.
- Reduce the fallback pickup batching delay to one tick without postponing it when more items arrive. Ambiguous server corrections still reconcile before retrying.
- Make delayed routing respect pending source and destination slots, and track whole-stack moves into empty backpack destinations as well as hotbar/equipment destinations.
- Use vanilla hotbar swaps for whole-stack backpack transfers and exchanges. Restore the temporary hotbar slot within the same call and keep the cursor empty at every intermediate step. Cursor-based merges return to their source to put away a remainder.
- Keep confirmed gains eligible for one final routing tick after pending moves expire, so blocked item cycles can finish. Unmatched pickup receipts retain their original expiry. Actual slot contents must still match the tracked stack; manual interaction cancels ownership.

The original failure was a client/server timing race: a locally empty destination could already contain another pickup on the server. Cursor clicks could then exchange that stack onto the cursor, while later moves reused unsettled slots. A second failure occurred when waiting gains expired on the same tick as the pending move blocking them. Successful vanilla clicks need not be echoed. Restricting the final routing tick to already-computable plans was insufficient for incomplete item cycles. See the [investigation, intermediate results and final retest](verification/PICKUP-FIX-1.0.2.md).

### Hand refill

- Instant refill now swaps in a matching spare as soon as a successful local use empties either hand, without waiting for the inventory reply. Uses that finish later are checked each client tick, with server inventory updates as a fallback.
- Extra right-click refill can act on the fresh press as soon as the hand is locally empty. Ordinary server corrections remain authoritative, including when a predicted placement is rejected.
- Keep existing donor selection, reservation protection, and manual-action cancellation rules.
- A rejected predicted placement can leave the unused last item in the donor slot after the refill swap; server corrections determine the final contents and quantities.

### Implementation and compatibility

- Main code: [PickupBatch.java](src/main/java/dev/inventorysense/PickupBatch.java), [HotbarRefill.java](src/main/java/dev/inventorysense/HotbarRefill.java) and [OffhandKeyMixin.java](src/main/java/dev/inventorysense/mixin/OffhandKeyMixin.java).
- [distribution/gameplay.gradle](distribution/gameplay.gradle) overlays the current pickup/refill behavior and regressions onto the historical port sources, adapting their Minecraft API differences.
- The main checkout targets Minecraft 26.3 and JDK 25. The two Fabric family JARs cover 1.21 through 1.21.11 with Java 21, and 26.1, 26.1.1, 26.1.2, 26.2 and 26.3 with Java 25. Fabric Loader is 0.19.5.
- Keep the legacy configuration paths from the 1.0.1 rename. No settings or reservation migration is required for this update. The custom-keybind rebind requirement still applies when upgrading from InventoryTweaks.

### Verification

- Main project: 181 unit tests passed. All 14 component build configurations passed their suites of 181–183 cases, covering 17 declared Minecraft releases.
- Fully reserved inventory: the original 36-pass/12-failure run is preserved as a baseline. The final 26.x family JAR passed all 48 in-game cases on 26.3: 16 scenarios, each repeated with three deterministic pickup orders/quantities.
- Coverage includes simultaneous and staggered pickups, inventory/chest screens, 36 reserved main slots, 41 reservations with equipment, occupied homes, overflow, partial merging, sorting, withdrawals and reserved/unreserved refill donors. Client/server destinations, exact stacks and counts, cursors, ground items and applicable chest contents were checked.
- The refill integration checks verified immediate main/offhand refill before a server reply, rejected placement preserving all 24 blocks, Extra right-click and Off modes, pickup/refill overlap and a four-tool pickup burst.
- In-game evidence for 1.0.2 is local Minecraft 26.3. Remote multiplayer, other inventory-management mods and fresh live tests on older ports remain unverified; older compatibility tables are historical.

Regression coverage is in [ReservationTest.java](src/test/java/dev/inventorysense/ReservationTest.java). Reproduction commands and the disposable-world driver are documented in [verification/README.md](verification/README.md). The [family verification report](MINECRAFT-FAMILIES.md) records artifact checks and hashes; [distribution/README.md](distribution/README.md) explains family builds and source exports.

### Release documentation

- `RELEASE-NOTES.md` contains only the current version's player-facing notes and upgrade instructions. The local `releases/1.0.2/RELEASE-NOTES.md` is a copy of that text.
- Editable family source exports include both this developer changelog and the player release notes at the top level.
- Built JARs, source ZIPs and checksums are stored locally under `releases/1.0.2/` and are excluded from Git. The source repository is public; no GitHub release has been published by this workflow.

## 1.0.1 — InventorySense name and logo

- Updated the Mod Menu description and added Xeonigs as the author.
- Renamed the project, Java package, Fabric mod ID, assets, mixins and translation keys to InventorySense / `inventorysense`.
- Family builds rebrand historical port sources before compiling and exporting them.
- Kept legacy configuration paths to preserve settings and reservations. Custom keybinds need rebinding; see the README upgrade instructions.
- Added the new inventory-grid and green-sparkle mod icon across all supported Minecraft versions.

## 1.0.0 family JARs

InventorySense now ships as one client JAR for Minecraft 1.21 through 1.21.11 and one for 26.1, 26.1.1, 26.1.2, 26.2 and 26.3. Fabric chooses the matching port at launch. The main IntelliJ project continues to produce a standalone JAR exclusively for development on Minecraft 26.3. [Downloads](README.md#install-and-use)

## 1.0.0 for the Minecraft Java 1.21 series

Ported reservations, sorting, hotbar and offhand refill, and multi-step crafting to Java 21 and Fabric Loader 0.19.5. The client JARs use the inventory, rendering and recipe-book APIs for their target releases. Minecraft 1.21.9 and 1.21.10 share a JAR. Each other 1.21 release has a dedicated file. The [1.21 compatibility report](MINECRAFT-1.21.md) lists the downloads and survival checks for each version.

## 1.0.0 — First stable release

This release promotes the gameplay from 0.5.2 to stable for Minecraft Java 26.3, Fabric Loader 0.19.5 and Java 25. Install InventorySense on the client to use it on a vanilla server.

- Reserve player and personal ender chest slots for exact items, item families or custom lists. Matching pickups and withdrawals can also fill reserved armor and offhand slots.
- Sort your inventory or a storage container by item ID, name or a custom order. Sorting fills exact reservations first and combines compatible stacks.
- Refill either hand when its stack runs out. Choose instant refill, refill on an extra right-click, or off.
- Use the recipe book to craft through intermediate steps. Click once per batch, put the result away and click again, or Shift-click to craft as many as your ingredients and space allow.

## 0.5.2 — Keep crafting after storing the result

- Putting a multi-step result in your inventory keeps the recipe selected, even if the server updated another slot while you held the result. You can craft boats and other unstackable items one at a time without selecting the recipe again.

## 0.5.1 — Sorting, crafting and refill polish

- Sort gives a scarce item to its exact reservation even when it already occupies a broader matching slot. Equally specific homes prefer to keep their occupants.
- Selecting a multi-step recipe or clicking its result normally plans one batch. Holding Shift over the result or Shift-clicking it calculates the bulk plan on demand. Further Shift hovers and the Shift-click share that plan until the preview changes.
- Picking up a tool that moves to its reservation preserves a pending hand refill, including a refill waiting for an extra right-click.

## 0.5.0 — Keep ground pickups in existing stacks

- When a pickup adds to an existing stack, all of it stays in place, including in an ordinary slot or a slot reserved for another item.
- If the stack fills, any excess that lands in an empty slot follows the usual reservation rules. The pickup display follows the same rule.

## 0.4.6 — Repeat a selected multi-step craft

- Select a blue recipe once and click its result for each batch you want. The preview updates to use leftover ingredients and clears when the next batch is unavailable.
- Place a full cursor stack or an unstackable result in your inventory to continue. Shift-clicking after a normal click crafts the remaining quantity into your inventory and preserves the stack on your cursor.

## 0.4.5 — Recipe book order and visibility

- Directly craftable recipes appear ahead of blue multi-step recipes in the book and search results. A group with both kinds of recipe shows a separate tile for each kind.
- Added an InventorySense setting to show multi-step recipes always, only during a text search, or never. Always show is the default.

## 0.4.4 — Deep recipes in Show Craftable

- The recipe book continues checking longer crafting chains while it is open. A craftable deep recipe appears in blue under **Show Craftable**, including Waxed Chiseled Copper from copper nuggets and honeycomb.

## 0.4.3 — Whole-sequence crafting

- Confirming a multi-step craft sends the planned clicks in one sequence. You can move the output immediately, including the whole stack from a Shift-click craft.
- Splitting an ingredient stack keeps multi-step recipes visible whenever the ingredients remaining in inventory suffice.
- Craftable multi-step recipes have a blue background and a tooltip label. In a group of recipe variants, each displayed recipe uses its own shade.

## 0.4.2 — Bulk multi-step crafting

- Shift-click a previewed result to craft as many as the available ingredients and inventory space permit. Hold Shift over the result to see the total output and material cost. A normal click still crafts one recipe batch onto the cursor.
- The inventory shows the planned outcome immediately. Matching crafts share a grid and send their result clicks together. The server confirms the output before the mod uses it for a later step.

## 0.4.1 — Preview multi-step recipes

- Selecting a multi-step recipe in the book previews the raw materials and finished item. You can browse recipes or close the screen with your supplies still in your inventory.
- Click the previewed result to craft one batch onto your cursor, or Shift-click it to store that batch in your inventory. The result tooltip lists the materials and quantities.

## 0.4.0 — Crafting Tweaks

- Click a recipe in the vanilla crafting book to craft missing intermediates and collect one finished batch. Two logs can become a chest at a crafting table, or one log can become sticks in the inventory grid.
- Chains use unlocked recipes, skip reserved ingredient stacks and check the required material quantities and storage space before starting.

## 0.3.3 — Refill from another hotbar slot

- Instant and Extra right-click can refill either hand from another hotbar slot when the backpack has no eligible stack. Refill takes the largest identical unreserved stack and keeps the selected main-hand slot in place.

## 0.3.2 — Supply and arrow counts

- Block totals disappear when all stacks of that block are on the hotbar or in the offhand. Moving a stack into the backpack brings the total back.
- Food, rockets, potions, throwable items and other use-up supplies follow the same rule. Carried totals group stacks by item type.
- A bow displays the physical arrows you carry, including regular, spectral and tipped arrows. Its counter reaches zero when you run out and leaves room for the durability bar.

## 0.3.1 — Offhand refill and hotbar block counts

- Using the last offhand item can refill the offhand from the backpack. Instant, Extra right-click and Off apply to both hands. Offhand refill preserves the main-hand item and respects reservations.
- Each hotbar or offhand slot displaying a block shows its carried total in small blue digits at the bottom left. The total includes stacks in the backpack, hotbar and offhand.

## 0.3.0 — Hotbar refill

- Use the last item in your main hand to bring a matching backpack stack into that hotbar slot. Instant refill is the default. Settings also offers refill on an extra press of Use, or Off.
- Refill preserves reserved backpack slots, matches item variants and custom names, and prefers the largest available stack. Manual drops and inventory moves leave the slot as you arranged it.

## 0.2.7 — Sort settings and custom item picker

- One **Sort by:** button cycles through Item ID, Name and Custom. Old Rarity selections fall back to Item ID.
- Build custom orders by clicking item icons or importing the contents of the selected inventory or storage. Browse all available item types, filter by part of a displayed name, reorder entries, or remove them before saving.
- Existing named profiles use the same saved format and open in the visual editor.

## 0.2.6 — Reservations while carrying a stack

- Shift-clicks and Shift + double-clicks now route through reservations while you carry a stack on the cursor, including with withdrawal protection off. Player-row bulk moves keep their original direction.
- A plain double-click gathers matching items onto the cursor from ordinary slots first, then uses reserved stacks for any remaining capacity.
- Held-cursor moves support reserved armor, offhand and ender chest destinations. The transfer restores the cursor and selected stack.

## 0.2.5 — Sorting reservations, stacks and controls

- Sorting replaces a misplaced occupant when a matching stack is available in the same section. It can repair crossed reservations in a full inventory.
- Sorting tops up reserved stacks and consolidates compatible items to their normal stack limits. Item components such as custom names and bundle contents are preserved.
- Tap the sort binding (default **K**) for an immediate sort using the saved order for the side under the pointer. Hold it for about 0.45 seconds to open sort settings.

## 0.2.4 — Faster armor and offhand pickups

- An isolated ground pickup now equips into an empty matching armor or offhand reservation on the update that confirms the pickup. This works while walking and with a storage screen open. A whole stack can move to an empty offhand in one swap.
- Overlapping pickups, split stacks and top-ups of an occupied offhand still use the grouped pickup checks.

## 0.2.3 — Faster reserved-slot pickups

- A single confirmed ground pickup can move into its empty reserved slot on the same client update. When one vanilla hotbar swap can complete the move, a tool in the selected slot is ready for use immediately.
- Overlapping pickups and partial stacks keep their existing quantity and slot checks. Items you placed in an occupied home stay there.

## 0.2.2 — Faster inventory sorting

- Clicking **Sort** now applies the planned moves in one client update. Large inventories no longer take one game tick per stack move. The client uses ordinary inventory clicks and checks the expected contents before each move.

## 0.2.1 — Inventory sorting

- Press **K** to sort the hotbar and backpack or the storage side of a supported container. Choose item ID, displayed name, rarity or a saved custom item order.
- Sort fills matching empty reservations and keeps occupied homes in place. Unmatched reserved slots stay empty. Ender chest sorting uses that player's ender chest reservations.
- Sorting keeps stacks intact and checks the selected section between moves.

## 0.1.9 — Overlapping ground pickups

- Collecting a pile can fill a backpack slot while a hotbar swap is still on its way to the server. The mod now compares the two slots with the expected result and uses confirmed pickup quantities to route any displaced items.
- Pickup notices and inventory updates can arrive in either order. Dropping a stack from a separate inventory slot preserves pending pickup corrections.

## 0.1.8 — Returning equipment to inventory

- Shift-clicking from any worn armor slot or the offhand now checks all 36 normal player slots for matching reservations. Exact and custom rules use the same priorities as other transfers.
- Equipment reservations stay in place when you take the item off. Stackable offhand items merge into available space and keep any excess in the offhand when the inventory is full.

## 0.1.7 — Offhand reservations

- Reserve or clear the offhand with the reservation binding in the survival inventory. Holding the binding opens the custom rule editor.
- Route matching storage withdrawals and new pickups into an empty offhand. Top up compatible stacks while respecting stack limits, exact signatures and manually equipped items.
- Show the offhand in pickup prediction and keep manual hand swaps in control. A consumed totem does not trigger a search for spares in the backpack.

## 0.1.6 — Withdrawal protection

- Fixed protected bulk withdrawals with a stack on the cursor. Shift-double-click now checks the available room for each matching stack and leaves excess in storage.

- Added **Protect reserved slots when withdrawing**, off by default. Shift-clicks from storage can now leave excess items in the source slot when the only available player slots are reserved for something else.
- Added a brief in-inventory message when protection limits a withdrawal. Matching reservations and normal stack merges still work.
- Open the global setting through the reservation editor or through the optional Mod Menu integration. The choice persists across restarts.

## 0.1.5 — Custom reservations

- Hold the reservation binding over a slot for 450 milliseconds to edit its rule. Tapping still sets or clears an exact reservation.
- Reserve a tool or weapon family across materials, a specific item type regardless of name and enchantments, or a custom list of individual items and types. Supported families include swords, pickaxes, axes, shovels, hoes, spears, maces, armor and other registered material variants. Choose **Any weapon** for a mixed weapon slot.
- Existing sword-family and sword-material rules load automatically. A material-specific pickaxe takes priority over a general pickaxe slot. A specific weapon family takes priority over the mixed weapon slot.
- Shift-clicks, ground pickups and pickup prediction use the same rule priorities. Existing exact reservations load from the original files. Ender chest layouts keep their existing player and server scope.

## 0.1.4 — Armor slot reservations

- Fixed the held sword fading to its reservation icon after shift-clicking armor out of a chest. The client now keeps later slot moves when Minecraft confirms the intermediate equip state.

- Press **R** over a worn helmet, chestplate, leggings or boots to reserve its equipment slot. Clear the reservation with the same key, including when empty.
- Shift-clicking matching armor out of storage or picking it up from the ground equips it when its reserved equipment slot is free. Worn gear stays in place. An available matching equipment reservation takes priority over a matching inventory reservation.
- Ground pickup prediction includes the armor destination. Existing reservations retain their original slot numbers and save files.

## 0.1.3 — Picking up several tools together

- The hotbar and inventory now draw confirmed ground pickups in their expected slots while the move is pending. Stack counts, faded reservation icons, tooltips and the selected item display follow the same placement.

- Fixed a case where picking up a pile of tools could leave the axe in an ordinary hotbar slot while its reserved slot was empty. The mod now tracks each pickup until its inventory update arrives and briefly keeps track of confirmed tools whose homes are blocked.
- A whole tool moving to or from a hotbar slot uses a single vanilla number-key swap when its destination is empty. Two newly collected tools can also swap if one is in the other’s home. Items you had already placed keep their slots.
- Manual inventory clicks cancel pending pickup moves. Partial-stack pickups still move only the newly collected quantity.

## 0.1.2 — Ground pickups

- Picking up a dropped item in survival now fills its available reserved hotbar or main inventory slot. The same custom name and enchantment matching applies as for shift-click.
- If vanilla first adds the pickup to an existing stack, only the newly collected quantity moves. Matching reserved stacks fill up to their normal limits.
- Unrelated pickups use ordinary player slots when possible. An occupied home keeps its contents. When the inventory is full, a pickup can use another reserved slot as overflow.
- Routing uses the client’s normal inventory clicks after the server confirms the pickup. It leaves manual cursor operations alone and works with a storage screen open.

## 0.1.1 — Ender chest reservations

- Press the reservation key (default **R**) over any of the 27 ender chest slots to reserve it for the item under the cursor. Press it again to clear the reservation, including when the slot is empty.
- Every ender chest you open on the same server uses your personal layout, across locations and dimensions. The layout is stored locally for your player UUID and server address. Singleplayer layouts use the world folder and player UUID.
- Shift-click a matching item into an ender chest to send it to its reserved slot. Shift-click it back to use its player inventory reservation. Occupied homes, overflow and stack limits follow the same rules in both directions.
- Ender chest slots show the same gold corner marker, faded empty-slot icon and brief toggle feedback as player slots.

## 0.1.0 — Player inventory reservations

- Added reservations for all nine hotbar slots and 27 main inventory slots, with a rebindable key, sound, marker, faded item icon and brief highlight.
- Added shift-click routing between hotbar and main inventory and when withdrawing from supported storage. Reservations distinguish item type, custom name and enchantment levels and survive tool wear.
- Added local persistence and a client-only Fabric build for Minecraft Java 26.3.
