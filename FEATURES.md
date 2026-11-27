# Inventory Tweaks features and acceptance criteria

Updated 27 November 2026 for InventoryTweaks 1.0.0 on Minecraft 1.21.6, 1.21.7 and 1.21.8. Earlier Minecraft verification reports are retained below.

This document records the agreed behavior, release scope and available verification evidence. Update the relevant criteria and evidence when a feature changes. The README contains installation and build instructions. The changelog records release changes.

## Minecraft 1.21.6, 1.21.7 and 1.21.8 survival verification

Each listed game release ran its own exact-version release JAR with Fabric Loader 0.19.5 and Java 21. A separate client test driver created an isolated survival world. The integrated server confirmed each inventory result.

| Feature | Result on each listed release |
| --- | --- |
| Slot reservation | Reserved hotbar slot 5 for a diamond shovel, removed it, then picked up a dropped shovel. It returned to slot 5. |
| Sorting | Two stone stacks of 40 and 30 became 64 and 6. The shovel stayed in its reserved slot and the cursor was empty. |
| Refill | Placed the last cobblestone from the main hand. All 11 backup blocks moved to the hand and the donor slot emptied. |
| Multi-step crafting | Selected the hopper recipe with two oak logs and one iron block. The preview left the ingredients in place. Clicking the result yielded one hopper, which the driver placed into the backpack. Four iron ingots remained. |

All 174 JVM tests passed for each listed release. This includes parsing a native recipe display with an ordinary ingredient and rejecting an ingredient with a crafting remainder. The in-game runs used the game's integrated server. Remote vanilla multiplayer, physical key rebinding and the visual appearance of the HUD were outside these runs.

## Minecraft 26.1-series survival verification

One client JAR supports Minecraft 26.1, 26.1.1 and 26.1.2 with Fabric Loader 0.19.5 and Java 25. The build uses the 26.1.2 development libraries. Fabric accepts the three named releases.

- **Sorting and crafting.** Each version ran a separate survival world with the same JAR. The integrated server confirmed the Fortune pickaxe occupied its exact reservation and stacks of 40 and 30 stone merged to 64 and 6. Single-then-Shift and direct Shift-click each yielded five hoppers. One Oak Boat recipe selection yielded three individually stored boats and one plank after an intervening server inventory change.
- **Reservations and refill.** On each patch, the reservation key set two enchanted pickaxe homes and a helmet home. Withdrawing from the chest filled all three. Offhand torches refilled to 23 in Instant mode and 19 after a fresh right-click while a shovel pickup went to its reserved slot. The main hand refilled with 7 blocks from another hotbar slot. Dropping the last torch by hand left 8 spares in place.
- **Armor on 26.1.2.** Reserving worn boots and a helmet with R, then withdrawing the helmet from a chest and picking up the boots with that chest open equipped both. The server confirmed the selected sword, offhand shield, chest stack of 17 stone and empty cursor.
- **Build and startup.** All 173 automated tests passed on 26.1.2, including a check that identifies only the four armor slots in the survival inventory and none in a double chest. A production 26.1.2 client using only the mod joined a disposable survival world.

## Minecraft 26.2 survival verification

Tested the packaged client mod with Minecraft 26.2, Fabric Loader 0.19.5 and Java 25 in fresh local survival worlds. In-game checks used inventory input and verified final items on the integrated server.

| Feature | Verified on 26.2 |
| --- | --- |
| Slot reservations | Tapping R reserved different hotbar slots for Fortune and Silk Touch. Withdrawing the two tools from a chest in reverse order sent each to its own slot. A dropped shovel reached its reserved slot during offhand refill. |
| Sorting | Sorting gave the Fortune pickaxe its exact reservation even though it already occupied a broader matching slot. Stacks of 40 and 30 stone became 64 and 6. |
| Hand refill | Using the last offhand torch refilled 23 in Instant mode. Extra right-click waited for another press and then refilled 19. Main-hand refill took 7 blocks from another hotbar slot. Manually dropping the last torch kept the 8 spares in place. The HUD showed a total of 12 for 5 held plus 7 in the backpack. |
| Multi-step crafting | Both single-then-Shift and direct Shift-click produced 5 hoppers from 12 logs and 3 iron blocks. Selecting Oak Boat once produced 3 individually stored boats and 1 leftover plank from 4 logs, even when another inventory slot changed between crafts. |

The 26.2 build passed 172 automated tests. Remote multiplayer playtesting of this port remains pending.

## Verification status

- **Automated passed** means a checked-in test exercises the behavior.
- **In-game passed** means an automated driver exercised the release JAR in a local survival world and checked the result. Server inventory assertions refer to the integrated server.
- **Pending** means the complete criterion needs a recorded verification run. Implemented behavior alone does not count as a passed test.
- The player reports testing each development release through 0.5.2 on their private Nitrado vanilla server. The version-specific notes below record the automated and local survival checks available at each release.
- The 26.1.2 automated suite passed 173 test cases. Its coverage includes multiple scenarios within individual tests.

## Platform and delivery

| ID | Acceptance criterion | Verification |
| --- | --- | --- |
| D1 | Run on Minecraft Java 26.3 with Fabric Loader 0.19.5 and Java 25. | In-game passed with the release JAR. |
| D2 | Install on the client and play survival on a vanilla multiplayer server with reservations and routing working. | Client environment declared in metadata. Local survival passed. The player also reports using the mod on their private vanilla server. |
| D3 | Supply an installable JAR, matching editable Java source and short IntelliJ/Gradle build instructions suitable for a CurseForge Fabric profile. | Delivered. Exported source rebuilt a byte-identical JAR. |
| D4 | Maintain the editable project in Git. | Local Git history exists. |
| D5 | Report automated checks, in-game checks and remaining verification separately for releases. | Recorded here and in release delivery messages. |

## 0.1.0 player reservations

| ID | Acceptance criterion | Verification |
| --- | --- | --- |
| P1 | Hover over an occupied slot among the nine hotbar or 27 main inventory slots and press R to reserve it, both in survival inventory and the player section of storage screens. | In-game reservation setup exercised. Exhaustive slot and screen coverage pending. |
| P2 | Match item type, custom name and enchantments with their levels. Fortune and Silk Touch pickaxes have distinct homes. Tool wear and repair preserve matching. | Automated passed for signatures, changed damage and enchantment levels. Distinct enchanted tool pickups passed in-game. Actual anvil repair workflow pending. |
| P3 | Moving an item away leaves its reservation. The reservation key clears an occupied or empty reserved slot. | Automated passed for persistence and empty clearing. Complete UI toggle matrix pending. |
| P4 | Reservations survive closing inventory, reconnecting and restarting Minecraft. | Automated save/reload passed. Complete player reconnect/restart workflow pending. |
| P5 | Shift-click Fortune and Silk Touch picks from storage into reserved hotbar slots 2 and 5 in either order. Cover chests, double chests, barrels, ender chests, shulkers, hoppers, droppers and dispensers. | Automated passed using each applicable menu type. Complete in-game block matrix pending. |
| P6 | In survival inventory, shift-click a tool from main inventory into its available matching hotbar home even when an earlier ordinary slot is empty. | Automated passed. |
| P7 | In survival inventory, shift-click a tool from hotbar into its exact reserved main inventory slot. | Automated passed. |
| P8 | A tool already in its home can leave by shift-click. With a chest open, it can leave for the chest and return to its player home. Its reservation persists. | Automated passed. |
| P9 | By default, unrelated items prefer ordinary slots and use empty reserved slots as overflow. An unrelated occupant stays in place and an incoming matching tool uses another available slot. | Automated passed. Occupied-home ground pickup also passed in-game. |
| P10 | Compatible stacks merge up to normal limits and untransferred quantities stay available. | Automated passed. |
| P11 | Controls shows category Inventory Tweaks and action Toggle slot reservation, default R. Rebinding takes effect immediately and persists after restart. | Implemented. Complete rebind and restart acceptance run pending. |
| P12 | Reserved slots have a persistent small marker and show a faded item icon when empty. | Implemented. Prediction rendering tests confirmed absence of an overlapping ghost on a displayed pickup. Complete visual acceptance run pending. |
| P13 | Reserving or clearing plays one quiet sound and highlights the hovered slot for about 0.2 seconds. Highlight alignment survives resizing and GUI scale changes. | Implemented. Sound count, duration and resize/scale matrix pending. |

Player reservations currently use one layout shared across worlds and servers within the same Minecraft instance. This is an implementation choice documented in the README.

## 0.1.1 personal ender chest reservations

| ID | Acceptance criterion | Verification |
| --- | --- | --- |
| E1 | Reserve and clear any of the 27 ender chest slots with the reservation key, including clearing an empty slot. | Automated persistence coverage for all slots. Full UI matrix pending. |
| E2 | All ender chest blocks for the same player and server use the same layout, including across dimensions. Layout persists after closing and restarting. | Automated scope and persistence passed. Earlier local ender chest test runs recorded passes. Complete dimension and remote-server matrix pending. |
| E3 | Different players and different servers/worlds have separate ender chest layouts. | Automated passed. |
| E4 | Shift-click deposits prefer the matching ender chest home. Withdrawals prefer the matching player home. Occupied slots, overflow and stack limits follow reservation rules. | Automated passed. |
| E5 | Ender chest slots use the same marker, faded icon and toggle feedback as player slots. | Implemented. Full visual and sound acceptance run pending. |

Ender chest identity uses player UUID and server address, or singleplayer world folder. Connecting through another server address can select another layout.

## 0.1.2 ground pickups

| ID | Acceptance criterion | Verification |
| --- | --- | --- |
| G1 | Picking up a matching item fills its available player inventory reservation using the same item signature as shift-click. | Automated and in-game passed, including distinct enchanted picks. |
| G2 | As of 0.5.0, ground pickups that merge into an existing stack stay in that slot. Any remainder that lands in an empty slot follows reservation routing. | Automated and in-game passed. |
| G3 | Respect stack limits, prefer ordinary slots for unrelated pickups, allow reserved overflow when necessary, and preserve manually parked occupants. | Automated passed. Occupied-home and partial-stack cases passed in-game. |
| G4 | Pickup routing works while walking and with storage open, targeting the player's 36 inventory slots. | Automated and in-game passed with a chest open. |
| G5 | Preserve items held on the inventory cursor and respect manual inventory actions. | Automated busy-cursor checks passed. Manual number-key swap passed in-game. |

## 0.1.3 overlapping pickups and display prediction

| ID | Acceptance criterion | Verification |
| --- | --- | --- |
| B1 | Collect a sword, pickaxe, axe and shovel together. Each reaches its reserved hotbar home regardless of arrival order, including when shovel temporarily occupies the axe's home. | Automated overlapping-notification test passed for all 24 arrival orders. In-game passed for all 24 spawn orders. |
| B2 | Track independent pickup notifications until their matching updates arrive. Same-item receipts account for each collected unit once and expire independently. | Automated passed. |
| B3 | Briefly retain a confirmed blocked pickup so it can reach home when another inventory update frees that slot. | Automated passed. |
| B4 | Moving a whole pickup into an empty hotbar home can use one vanilla number-key swap. Exchanges between newly collected tools preserve manually parked items. | Automated passed. In-game pile and occupied-home checks passed. |
| B5 | Manual clicks and hover-and-number-key swaps cancel pending pickup moves. As of 0.1.9 a slot drop cancels tracking for the affected slot. | Automated and in-game passed. |
| V1 | Show a confirmed pickup at its expected destination immediately while its inventory move is pending, hiding the temporary vanilla placement in the hotbar, survival inventory and player section of storage screens. | In-game passed for an axe routed from slot 1 to slot 3 across 69 measured intermediate frames, with zero wrong icons. |
| V2 | Prediction uses the same placement rules as routing, including overlapping tools, partial stacks, occupied homes and fallback slots. Display calculation leaves actual inventory contents intact. | Automated passed. |
| V3 | A predicted occupied reserved slot shows its item without an overlapping faded reservation icon. Stack counts reflect the predicted quantities. | In-game ghost check and automated quantity checks passed. |
| V4 | Tooltips, selected item name and first-person held-item display follow the predicted contents. | Implemented and loaded in-game. Dedicated assertions for these displays remain pending. |
| V5 | Manual interaction cancels prediction. Server corrections and session/menu changes restore the applicable actual layout. | Automated cancellation passed. Manual swap passed in-game. Dedicated correction, reconnect and menu-change display tests pending. |

Prediction begins after a matching inventory increase confirms a pickup. It uses the current available destination. A full server inventory correction clears pending pickup tracking. Receipt and blocked-pickup tracking have a bounded lifetime.

## 0.1.4 armor reservations

| ID | Acceptance criterion | Verification |
| --- | --- | --- |
| A1 | Press R over a worn helmet, chestplate, leggings or boots to reserve that equipment slot. Press R again to clear it, including when empty. | All four reservations and clearing the empty helmet slot passed in-game. Save and reload passed automatically. |
| A2 | Shift-click matching armor out of a chest to equip it while the chest remains open, including when all 36 inventory slots are full. Restore the held stack and preserve the offhand and cursor. | All four pieces passed in local survival with a full inventory, a held stack of 37 dirt and a shield in the offhand. The server confirmed the equipped pieces and inventory contents. Other storage blocks share the withdrawal code. Their armor-specific in-game matrix is pending. |
| A3 | An eligible ground pickup equips into its free matching armor slot with the inventory closed or with storage open. The armor reservation takes priority over another matching inventory home. | Both pickup contexts passed in-game for all four pieces. The priority rule, predicted destination and damage-insensitive matching passed automatically. Armor-specific intermediate render frames remain unmeasured. |
| A4 | Keep worn armor in place and handle a spare normally. An empty slot with a cleared reservation leaves ground pickups in ordinary inventory. | Occupied helmet withdrawal and pickup after clearing passed in-game. An unrelated named occupant and mismatched incoming pieces passed automatically. |
| A5 | Keep armor reservations and cleared slots across a Minecraft restart. | In-game passed after a fresh client launch. Three reserved pieces equipped again, and the helmet whose reservation had been cleared went into ordinary inventory. |
| A6 | The selected sword stays visible after a helmet withdrawal without clicking the sword or closing the chest. | In a full-inventory survival test, the original build missed the sword in 262 of 264 frames. The patched build drew it in all 264 frames over 2.2 seconds. Client and server both retained the sword. Automated checks cover later manual moves, unrelated corrections and expired equip predictions. |

## 0.1.5 custom reservations

| ID | Acceptance criterion | Verification |
| --- | --- | --- |
| C1 | Tap the binding to reserve an item exactly or clear an existing rule. Hold it for 450 ms to configure the original hovered slot, including an empty slot. Save commits the draft and Cancel discards it. | Passed in local survival for R, a rebound G key and a right mouse binding. Editing and clearing a saved list passed. The editor also returned to the same open chest. |
| C2 | Choose a family, a specific item type across names and enchantments, or a mixed list of exact copies and item types. Previous sword rules still work. | Automated checks passed for loading the original SWORDS and MATERIAL formats, all seven sword types, exact signatures, mace priority and horse-armor variants. Local survival exercised the tool, weapon and material pickers. |
| C3 | Prioritize matching armor, exact homes, exact list entries, individual item types, individual families and finally broad groups. | Local survival passed for nine overlapping homes on chest withdrawal and ground pickup after restart. Both client and server agreed on the positions of the iron and enchanted diamond pickaxes, spear, mace, axe, shovel, hoe, bow and sword. Automated pickup prediction and shift-click tests passed. |
| C4 | Keep personal ender chest rules in their existing per-player and per-world or server layout. Limit armor slot choices to compatible items. | Local survival passed for a family reservation inside an ender chest, an axe deposited into it, a named axe withdrawn into a custom-list slot, and a named diamond helmet equipped through a saved item-type rule. Remote multiplayer verification is pending. |

## 0.1.6 withdrawal protection

| ID | Acceptance criterion | Verification |
| --- | --- | --- |
| W1 | Keep nonmatching items in storage when only protected slots have capacity. Allow matching homes, ordinary space and partial merges. | Automated checks passed for all supported storage menu types, an occupied nonmatching reserved stack, returning remainders and sending zero clicks on a fully blocked withdrawal. |
| W2 | Keep the setting off by default and apply it only to storage withdrawals. | Automated checks passed for both persisted values, ender chest deposits, transfers between player inventory rows and protecting a stack held on the cursor. Local survival confirmed a ground pickup could use a reserved overflow slot with protection on. |
| W3 | Offer the same setting through the reservation editor and optional Mod Menu integration. Preserve the open storage menu and persist changes immediately. | Local Minecraft 26.3 passed without Mod Menu and with Mod Menu 21.0.1 after restart. The chest stayed open, a matching pickaxe withdrew, four cobblestone merged, twelve stayed in the chest and the blocked notice was set. Turning protection off restored overflow on the integrated server. |
| W4 | Shift-double-click with an item on the cursor to withdraw all matching stacks that fit. Keep the held stack and skip nonmatching reserved slots. | Local survival passed for 97 cobblestone across three stacks with a named emerald on the cursor. With four units of room, four transferred and fourteen stayed behind. A second partial withdrawal preserved a 13-cobblestone cursor. The integrated server confirmed counts and the protected slot. Automated checks cover all supported storage menu types, same-type cursor splits, backpack targets, matching homes and restoring an occupied offhand. |

## 0.1.7 offhand reservations

| ID | Acceptance criterion | Verification |
| --- | --- | --- |
| O1 | Tap the binding over the survival offhand to reserve or clear it. Hold to edit a custom rule. Persist the rule through restart. | Local survival passed for an exact shield, a custom torch item type, a restart and clearing the rule. The marker and ghost use the same slot renderer as player reservations. Their offhand appearance across GUI scales is pending. |
| O2 | Return matching withdrawals and freshly picked-up items to an available offhand, preserving a manual choice and respecting normal stack limits. | Local survival passed for shield withdrawal, shield pickup, an F-key swap, a torch kept in the offhand and a 60-to-64 torch merge. A protected shift-double-click with a named emerald on the cursor left fourteen excess torches in storage. Automated checks passed for the supported storage types, exact signature matching, occupied offhand, pickup preview, partial merges and cursor preservation. |
| O3 | Move only the newly collected quantity. Consuming or removing an offhand item must leave spares in the backpack. | Automated checks passed for a consumed totem, offhand pickup receipts, predicted quantities and older inventory stacks. Local survival confirmed a backpack spare stayed put while idle, including after restart. |

## 0.1.8 returning equipment to inventory

| ID | Acceptance criterion | Verification |
| --- | --- | --- |
| U1 | Shift-click worn armor or an offhand item into a matching hotbar or backpack slot. Preserve the source reservation and use the next available destination if its home is occupied. | Automated checks passed for all four armor slots and the offhand, exact versus item-type priority, occupied homes and held cursor items. Local survival passed for all five sources, reserved hotbar and backpack destinations, a held emerald stack, the retained helmet reservation and fallback when dirt occupied the helmet’s home. |
| U2 | Respect offhand stack limits, leave excess in the source, and honor vanilla restrictions on removing worn items. | Automated checks passed for partial and full inventory transfers, a held cursor, Curse of Binding and excluding crafting slots. |

## Deferred features

- Reservations inside ordinary chests, barrels, hoppers, droppers and dispensers. The requested future behavior is a separate layout for each container, erased when that container is destroyed.
- Reservations inside shulker boxes. The requested future behavior follows each individual shulker through breaking, carrying and replacing it. Reliable identity on a vanilla server remains unresolved.

Withdrawing items from every supported storage type into player reservations remains part of the current scope.

## Evidence and next verification

The checked-in tests are in `src/test/java/dev/inventorytweaks/ReservationTest.java`. The latest local test report is `build/test-results/test/TEST-dev.inventorytweaks.ReservationTest.xml`.

Development evidence retained beside the project includes `../../work/display-check/run/first-pass.ok` for the 69 measured display frames and `../../work/display-pile-check/run-hover/first-pass.ok` for the 24 tool piles, enchanted picks, merged quantities, open chest, occupied home and manual swap. These development fixtures are outside the source ZIP.

The 0.1.4 armor checks are recorded in `../../work/armor-check/run-release/first-pass.ok` and `../../work/armor-check/run-release/restart.ok`.

The expanded family editor checks are recorded in `../../work/family-check/release/first-pass.ok` and `../../work/family-check/release/restart.ok`. The ender chest, armor and mixed-list checks are in `../../work/family-check/release/ender-list.ok`.

Withdrawal protection runs are recorded in `../../work/withdrawal-check/verified/first-pass.ok` and `../../work/withdrawal-check/verified/restart.ok`.

The bulk withdrawal hotfix runs are recorded in `../../work/bulk-check/verified/first-pass.ok` and `../../work/bulk-check/verified/same-cursor.ok`.

Offhand survival and restart checks are recorded in `../../work/offhand-check/live/first-pass.ok` and `../../work/offhand-check/live/restart.ok`. The protected bulk check is in `../../work/offhand-check/live/bulk.ok`.

Next verification should cover a remote vanilla server, the remaining control and persistence workflows, visual feedback across GUI scales, and the display cases marked pending above.

## 0.1.9 overlapping ground pickups

| ID | Acceptance criterion | Verification |
| --- | --- | --- |
| G6 | If a second pickup reaches the destination before the server processes an automatic hotbar swap, route the confirmed items to available slots and leave the unrelated reservation free. | Local survival passed with two stacks of 64 stone and with 64 stone plus 64 iron ingots. The test delivered the second real pickup immediately before the integrated server applied the swap. Both client and server had the expected stacks and an empty hotbar slot 4. |
| G7 | Match pickup notices with slot increases in either order, retry a confirmed rollback, and limit moves to the collected quantities. | Automated tests passed for both update orders, rejected swaps, late partial receipts, and correction messages without a matching new pickup. |
| G8 | Preserve manual placements and allow an unrelated inventory slot drop during pickup reconciliation. | Manual placement passed in local survival and automated tests. The unrelated drop passed automatically. |

Remote vanilla multiplayer verification remains pending.

## 0.2.1 inventory sorting

| Behavior | Verification |
| --- | --- |
| Sort player hotbar and backpack or the storage side separately. | Local survival passed in player inventory and physical chests, ender chests, barrels, hoppers, dispensers, droppers and shulker boxes. Double-chest menu passed automatically. |
| Fill matching empty homes and skip unmatched empty homes. Version 0.2.5 revised how sorting treats misplaced occupants. | Player and ender chest homes passed in local survival. Overlapping custom rules, specific versus broad rules and full-container protection passed automatically. |
| Item ID, displayed name and named custom item orders. Rarity was available through 0.2.6. | ID, Name and creation and use of a custom order passed in local survival. Reloading multiple named orders passed automatically. |
| Preserve stack quantities, bundle contents, offhand, worn armor and held cursor. Stop stale moves when the section changes. | Automated checks passed. Remote vanilla multiplayer remains pending. |

## 0.2.2 immediate sorting

| Behavior | Verification |
| --- | --- |
| Apply the full reservation-aware sort within the Sort button action. | Automated and local survival tests passed for a packed 54-slot chest requiring 53 swaps. The client showed all stacks sorted before the button handler returned. The integrated server confirmed every item name and count and an empty cursor. Remote multiplayer timing remains pending. |

## 0.2.3 immediate ground pickups

| Behavior | Verification |
| --- | --- |
| Once the client receives both the pickup notice and the slot contents, immediately send a single hotbar swap for an isolated whole stack with an empty matching home. | Automated tests passed with both packet orders. In local survival, a shovel landed in hotbar slot 1 and moved to the selected slot 4. The driver used it before the confirming packet returned, and the integrated server turned the grass block into a dirt path. |
| Keep overlapping pickups, partial stacks, occupied homes and manual inventory interactions safe. | Automated tests passed for pending pickups, merged quantities, occupied homes, a held cursor and a second tool appearing in the vacated slot. Local survival passed for two stacks of stone and for stone plus iron arriving during a swap, including a subsequent manual placement. |
| Route tool piles while respecting occupied homes and manual hotbar swaps. | Local survival passed for all 24 pickup orders of four tools, distinct enchanted pickaxes, a partial-stack pickup, a pickup with a chest open, an occupied home and a manual number-key swap. The integrated server confirmed the resulting inventories. |

Remote vanilla multiplayer timing remains pending.

## 0.2.4 immediate equipment pickups

| Behavior | Verification |
| --- | --- |
| Equip one confirmed whole pickup in an empty matching armor or offhand reservation on the confirming client update. | Local survival passed for boots, leggings, chestplate, helmet and shield with the inventory closed and again with a chest open. The driver inspected the equipment before the packet handler returned. The integrated server confirmed the equipped item, emptied source, selected sword and empty cursor for each pickup. |
| Preserve equipment priority, stack counts and prior offhand eligibility during server corrections. | Automated checks passed for armor ahead of a matching offhand reservation, full-stack offhand swaps from a backpack, retries after rejected equipment moves, ordinary offhand top-ups and a spare totem picked up before the equipped one was consumed. |

Timing on a remote vanilla multiplayer server remains pending.

## 0.2.5 sorting corrections and controls

| Behavior | Verification |
| --- | --- |
| Put a matching stack into a wrongly occupied reservation. | Local survival passed in player inventory and an ender chest. Automated tests cover a three-way cycle in a full container and an exact reservation sharing candidates with a broader rule. |
| Combine compatible stacks while preserving item counts, stack limits and correctly filled homes. | Local survival passed for full and partial stone stacks. Automated tests cover 16-item limits, named variants, bundle contents, two reserved stacks and 150 seeded layouts with repeat-sort and quantity checks. |
| Tap the sort key to execute the saved order for the selected side. Hold to open details. | Local survival exercised the default keyboard binding, checked that holding alone preserved contents, and verified immediate tap sorting. Mouse rebinding and remote multiplayer remain pending in-game. |

## 0.2.6 held-cursor clicks

| Behavior | Verification |
| --- | --- |
| Shift-click and Shift + double-click route matching stacks with the cursor occupied. | Local survival passed for player-row bulk movement, chest withdrawals with protection off and on, reserved armor and offhand, and partial withdrawals with a same-type cursor stack. The integrated server confirmed the cursor item and count. Both player-row directions and ender chest deposit indices passed automatically. |
| A plain double-click fills the cursor from ordinary matching stacks before drawing on reserved stacks. | Local survival passed with a previous cursor block left in the clicked slot, a full ordinary stack and a partial reserved stack. A second gather exhausted the ordinary supply and took only the needed reserved items. Automated tests also covered named variants, 16-item limits, ender chest reservations and a packed menu. |

Remote vanilla multiplayer remains pending.

## 0.2.7 sort settings and custom orders

| Behavior | Verification |
| --- | --- |
| Cycle through Item ID, Name and Custom with one button. Load an older Rarity preference as Item ID. | Automated checks and local survival passed, including returning from Custom to Item ID. |
| Build a named order from visible items or the catalog. Reorder, remove and save selections. | Local survival passed for opening an older profile, finding Piston with a partial name, importing a chest with duplicate stacks, moving Carrot above Stone, discarding a draft edit and reusing the saved order with a tap. The integrated server confirmed the resulting chest contents. |

Remote multiplayer and the picker at different GUI scales remain unverified.

## 0.3.0 hotbar refill

| Behavior | Verification |
| --- | --- |
| Instant refill brings an identical backpack stack into the selected hand after the server confirms the last item was used. | Local survival passed for a single placement, three placements in a burst, throwing the last snowball, and eating the last bread. The integrated server confirmed the hand and donor counts. |
| Extra right-click waits for a fresh press of Use. Off disables refill. | Cycled the actual settings button through all three modes in-game. Holding Use left the hand empty in Extra right-click mode. A fresh press retrieved the full stack. Off left the backup in place after placement. |
| Preserve other slots and deliberate actions. | Local survival passed for manually dropping the last block and keeping the glass bottle after drinking honey. Automated tests cover exact item data, largest-stack selection, reserved supplies, incompatible hotbar reservations, occupied slots, the inventory cursor after the swap and settings persistence. |

In 0.3.0, refill applied to the selected main-hand slot. Remote multiplayer timing still needs a playtest.

## 0.3.1 offhand refill and HUD counts

| Behavior | Verification |
| --- | --- |
| Refill the hand that used the last item, including the offhand. | In local survival, placed the last offhand torch while holding a pickaxe. Instant returned the backup to the offhand, Extra right-click waited through held Use and refilled on a fresh press, and Off left the backup in the backpack. The main-hand refill scenarios also passed. Automated tests check offhand reservations, reserved backup stacks, and the single swap. |
| Show the carried total for each visible block type in its hotbar and offhand slots. | Automated tests check multiple slots, named variants, changes to totals and excluding tools. Local survival screenshots at GUI scales 1 and 2, with opposite main-hand settings, showed 90 on both torch slots and 1088 on stone. The individual stack sizes were also visible. |

Offhand refill timing on a remote vanilla server remains pending.

## 0.3.2 supply and arrow counts

| Behavior | Verification |
| --- | --- |
| Hide extra totals for supplies held entirely in hotbar and offhand slots. Include matching stacks in the backpack when present. | Local survival screenshots showed separate cobblestone stacks without an extra number, bread with a total of 25, torches with 52, and a single apple without a total. Moving the bread and torches out of the backpack hid both totals. |
| Count rockets and other consumables. | In survival, launching a rocket changed its carried total from 67 to 66. A pair of drinkable potions showed 2 and the last potion had no extra number. Automated tests also cover pearls, snowballs, wind charges, splash potions, experience bottles, eggs, bone meal and totems. |
| Show available arrows on the bow, including zero. | Local survival combined 5 regular, 12 tipped and 3 offhand spectral arrows into 20. Firing reduced the counter to 19. Removing the remaining arrows showed 0 with rockets still carried. Screenshots verified the bow's durability bar remained visible. |

Remote multiplayer has not been playtested for this release.

## 0.3.3 refill from another hotbar slot

| Behavior | Verification |
| --- | --- |
| Prefer an eligible backpack stack, then the largest identical stack in an unreserved, unselected hotbar slot. | Local survival confirmed a backpack stack of 3 took priority over 63 in the hotbar. Automated checks cover mismatching custom names, reserved slots, largest-stack selection, and ties in hotbar order. |
| Refill into the hand that used the item in Instant and Extra right-click modes. | Local survival confirmed main-hand swaps from hotbar slots 1, 2 and 9 and offhand torch refill while holding a pickaxe. The selected slot stayed selected. Held Use waited for a fresh press in Extra right-click mode. Off left the backup in place. |

Remote multiplayer timing remains unverified.

## 0.4.0 Crafting Tweaks

Version 0.4.1 changes when a selected recipe starts crafting. See the preview checks below for current behavior.

| Behavior | Verification |
| --- | --- |
| Click a known, indirect crafting recipe once to collect one output batch. | Local survival with the vanilla recipe book and its craftable-only filter produced one chest from two oak logs, and one hopper from two logs and five iron ingots. The server confirmed the output, empty grid and empty cursor. |
| Use existing ingredients, alternative materials and the current grid size. | Local survival made a chest from five oak planks and one birch log with a birch plank left over. One log produced four sticks and two spare planks in the 2×2 inventory. A directly craftable chest still used vanilla recipe placement. Automated tests cover shared intermediate batches, alternatives, shortages and conversion cycles. |
| Check ingredients and inventory space before taking anything. | Local survival left materials untouched when only one log was available, the logs were reserved, or a full inventory had no room for the intermediate planks. |
| Stop a chain when its crafting screen closes. | Closed the table while ingredients were in the grid for a hopper chain. The server confirmed that the wood and iron were accounted for and no hopper was made after closing. |

The recipe book uses a bounded search to stay responsive. Normal clicks in the unfiltered book search further than the craftable-only preview. Custom server recipes and remote multiplayer latency still need verification.

## 0.4.1 Multi-step crafting preview

| Behavior | Verification |
| --- | --- |
| Selecting Hopper previews its raw materials and output. | In local survival the preview showed two oak logs, one iron block and one hopper. The server retained both ingredient stacks and confirmed an empty grid, result slot and cursor while the preview was open. An automated test covers a recipe that uses both existing and newly crafted planks from one stack. |
| The result click confirms one batch. | In local survival a normal click delivered one hopper to the cursor and Shift-click delivered one hopper to the inventory. Each left four iron ingots. A repeated result click during crafting did not take an intermediate or start a second batch. |
| Changing or closing the preview leaves the materials available. | Selected Chest after previewing Hopper, then closed and reopened the table. The ingredients remained available. Removing the iron block before confirmation cleared a fresh hopper preview. |
| Direct recipes and the 2×2 grid follow the appropriate placement behavior. | With eight planks available, selecting Chest placed the planks in the table and waited for a result click. In the inventory grid, selecting Sticks from logs previewed the recipe, and taking it delivered four sticks to the cursor. |

Remote vanilla multiplayer timing remains unverified.


## 0.4.2 Bulk multi-step crafting

| Behavior | Verification |
| --- | --- |
| Shift-click calculates the material-limited quantity and normal click collects one recipe batch. | In local survival, 12 logs and three iron blocks yielded five hoppers, two leftover logs and two ingots. Four logs with four blocks yielded two hoppers, and a larger run produced 32 hoppers. Normal click still took one hopper onto the cursor. |
| Show the planned outcome on the click while the server processes grouped recipes. | A local test paused server processing. The rendered inventory already showed five hoppers and the leftovers with an empty crafting grid. After processing resumed, the server confirmed those same amounts. On the final local run, five hoppers took about half a second to confirm. |
| Respect available space and reservations. | A full inventory with two stacks of 62 sticks accepted four newly crafted sticks and stopped. The server retained the unused logs and planks. Automated tests also verified a 67-chest plan across multiple stacks, a reserved ingredient stack, a reserved output slot and rollback of an incomplete final craft. |
| Preserve other recipe-book actions. | Local survival verified direct chest placement, normal-click sticks in the 2×2 grid and clearing a preview after its ingredients changed. |

Timing on a remote vanilla multiplayer server remains unverified.

## 0.4.3 Whole-sequence crafting and recipe-book colors

| Behavior | Verification |
| --- | --- |
| Move a multi-step result immediately after confirming. | In five local survival trials per release, the driver Shift-clicked Hopper with 12 logs and 3 iron blocks, then picked up all five hoppers and put them in inventory slot index 25. Median time from confirmation to the successful client move was 577.5 ms on 0.4.2 and 3.3 ms on 0.4.3. All five 0.4.3 moves succeeded in the same client callback. The server confirmed the destination, two leftover logs, two ingots and an empty cursor and grid each time. |
| Allow a follow-up move while the server is delayed and accept authoritative corrections. | A local test held the server thread, confirmed the recipe and moved the hoppers 150 ms later while the server was still held. After release, the server confirmed the move. A separate test removed the supplies on the server immediately before the batch, and the client converged to the server's empty inventory. |
| Retain normal click, bulk crafting and grid-size behavior. | Local survival verified one hopper onto the cursor followed by immediate placement, a 32-hopper bulk craft and 16 sticks from two logs in the 2×2 grid. A checked-in test executes a whole chain and immediately moves five chests from their reserved slot. |
| Keep recipes available after splitting a stack. | Reproduced Hopper disappearing in 0.4.2 when four of eight iron blocks were on the cursor. With the same split in 0.4.3, Hopper remained in the craftable list and the cursor retained its four blocks. |
| Distinguish currently craftable multi-step recipes. | Compared the Hopper tile with logs and iron blocks (blue) and then with a chest and ingots (vanilla gray). The expanded Sticks picker showed the indirect plank recipe in blue alongside the directly craftable bamboo recipe in gray. |

Timings include the client pickup and placement clicks. The older release was polled every 5 ms after the initial attempt. These are local survival measurements. Remote server latency, server-specific packet limits and custom recipe behavior remain unverified.

## 0.4.4 Deep recipes under Show Craftable

At a crafting table in local survival, with all relevant recipes unlocked and the book set to **Show Craftable**, 0.4.3 omitted Waxed Chiseled Copper with 324 copper nuggets and one honeycomb. On 0.4.4 the tile appeared with its multi-step color, disappeared after removing one nugget, and returned after restoring it. Selecting it previewed the result and left the supplies intact. Shift-clicking the result produced one Waxed Chiseled Copper, one leftover Cut Copper and four Cut Copper Slabs. The integrated server confirmed those counts and an empty grid and cursor.

A regression test checks that the quick search defers this six-layer recipe, that the full search finds its 44 crafting operations, and that 323 nuggets are insufficient.

## 0.4.5 Recipe book order and multi-step visibility

- **In-game passed.** The local survival driver checked the full list used for pagination under Show Craftable and Show All. Direct recipes came first, followed by blue multi-step recipes and then unavailable recipes under Show All. Searching for sticks with bamboo and oak logs kept both variants in their respective sections.
- **In-game passed.** The Settings button cycled through Always show, Search only, Off and back. In Search only, the Waxed Chiseled Copper search showed a blue tile and opened its preview. Clearing the search removed both the multi-step listing and preview. In Off, the recipe stayed out of Show Craftable and its ordinary Show All tile used vanilla behavior. Restoring Always show allowed the copper craft to complete on the integrated server.
- **Automated passed.** Settings reload preserves each mode and the independent withdrawal setting. A blank or whitespace-only query keeps Search only inactive. Older configurations default to Always show.

## 0.4.6 Repeated result clicks

- **In-game passed.** At a crafting table, one selection and five result clicks made five hoppers from 12 oak logs and three iron blocks. The server confirmed five hoppers, two remaining logs, two iron ingots, and an empty grid and cursor after placing the stack. In a second run, one normal click followed by a Shift-click left one hopper on the cursor and placed four in inventory.
- **In-game passed.** The survival inventory produced 80 sticks from ten logs, using leftover planks on successive clicks. Clicking with 64 sticks on the cursor spent no materials. Placing the stack allowed crafting the final 16 without selecting Sticks again. Unstackable minecarts could also be placed and crafted again.
- **In-game passed.** The Hopper selection survived an unrelated recipe-book update. When the server removed ingredients or revoked the selected recipe, the preview disappeared and clicking the slot produced no additional items.
- **Automated passed.** Repeated clicks added chest outputs to the cursor and left reserved slots free. When the cursor was full or there was no spare unreserved slot, the tests verified that the mod sent no clicks and retained the materials.

## 0.5.0 Ground pickups and existing stacks

- **In-game passed.** The player placed 12 cobblestone in hotbar slot 1, reserved for a Silk Touch pickaxe. Picking up five left 17 in that slot and the cobblestone reservation empty. With a chest open, collecting another 49 filled the stack to 64 and sent the two excess blocks to the cobblestone reservation. The integrated server confirmed the counts and that the chest stayed empty.
- **In-game passed.** Five cobblestone merged into an ordinary backpack stack of 12 and stayed there. With an empty inventory, a fresh pickup of five went to the cobblestone reservation. The pickaxe still returned to its original reservation.
- **Automated passed.** Tests cover either order of pickup notices and slot updates, a receipt split across a merge and an empty slot, delayed notices for multiple stacks of the same item, unchanged pickup display for merged units, and a matching offhand reservation.

## 0.5.1 Exact reservations, Shift crafting and refill timing

- **Sorting.** The local survival driver pressed the sort key with a Fortune pickaxe occupying an “any diamond pickaxe” slot. The server confirmed the sole tool moved to its exact reservation. Automated tests cover either slot order, equal-priority occupied homes and filling both reservations with two different picks.
- **Crafting.** A test driver counted planning calls while using the release JAR. Recipe selection and the next normal result click each planned one batch. Shift-hovering the result calculated the remaining four hoppers once. Repeated Shift hovers and the subsequent Shift-click reused that calculation. In a separate selection, Shift-clicking directly calculated the bulk quantity on that click. The integrated server confirmed five hoppers in both trials.
- **Offhand refill.** Local survival reproduced the interruption on 0.5.0 in Instant and Extra right-click. In both runs the shovel reached its reservation and the offhand stayed empty. On 0.5.1 the same tests confirmed the placed torch, shovel in its reserved slot, unchanged main-hand pickaxe, empty backpack donor and empty cursor. Instant put 23 torches in the offhand. Extra right-click waited for the press and put 19 torches there. Remote multiplayer timing remains unverified.

## 0.5.2 Storing individual multi-step results

- **In-game passed.** With four oak logs, the local survival driver selected Oak Boat once, crafted a boat, placed it in the backpack, and immediately crafted another. While the second boat was on the cursor, the server added seven cobblestone to another inventory slot. Placing the second boat cleared the recipe on 0.5.1. On 0.5.2 the third boat remained available through the result slot. After three normal clicks and deposits the server confirmed three boats, one plank, all seven cobblestone, and an empty grid and cursor. The result slot showed no fourth boat.
- **In-game regression checks passed.** The same JAR also passed repeated hopper and minecart crafts, depositing a full stack of sticks from the 2×2 grid, Shift-clicking after a single craft, removing supplies, and revoking a recipe.
