# InventorySense 1.0.2 — fully reserved inventory tests

**Historical failing build:** these results are preserved as the baseline. The subsequent fix passes all 48 cases; see [the cause, changes and retest](PICKUP-FIX-1.0.2.md).

Tested on 1 December 2026: **36 passed, 12 failed**, across 16 scenarios repeated three times (48 completed in-game cases). The run contains 42 cases with every main-inventory slot reserved and six refill controls with only the donor unreserved.

**Finding:** large simultaneous mixed-item pickups can leave items in the wrong reserved slots, sometimes with an item left on the cursor. This is an actual inventory-routing problem, not just a display delay. Fix these failures before treating 1.0.2 pickup routing as fully verified.

## Results

| Scenario | Passed | Failed |
| --- | ---: | ---: |
| 36 distinct named stacks, reverse pickup order | 3/3 | 0/3 |
| 36 mixed stacks/tools, simultaneous shuffled pickup | 0/3 | 3/3 |
| 36 mixed stacks/tools, staggered pickup | 3/3 | 0/3 |
| 36 simultaneous mixed pickups with inventory open | 0/3 | 3/3 |
| 36 simultaneous mixed pickups with chest open | 0/3 | 3/3 |
| 18 correctly occupied homes + 18 new pickups | 3/3 | 0/3 |
| Manually blocked home; pickup uses reserved overflow | 3/3 | 0/3 |
| All slots full; unmatched drop remains on ground | 3/3 | 0/3 |
| All slots occupied; 60 + 7 merges to 64, leaving 3 on ground | 3/3 | 0/3 |
| Full inventory cyclically misplaced; sort to reservations | 3/3 | 0/3 |
| 27 chest withdrawals with 9 occupied homes | 3/3 | 0/3 |
| 36 main slots + armor/offhand reserved; simultaneous pickup | 0/3 | 3/3 |
| Main-hand refill with every donor reserved | 3/3 | 0/3 |
| Offhand refill with every donor reserved | 3/3 | 0/3 |
| Main-hand control: only donor unreserved | 3/3 | 0/3 |
| Offhand control: only donor unreserved | 3/3 | 0/3 |

## What failed

All three rounds failed each of these: 36 simultaneous shuffled mixed pickups, the same with inventory open, the same with a chest open, and the 41-reservation equipment variant. The inventory did not reach the expected state within 12 seconds. Client and server agreed on the failed state.

Mixed stacks included distinct custom names, quantities from 1 to 64, and unstackable pickaxes. Captures include a pickaxe or a stack of arrows left on the cursor, plus several stacks in the wrong homes. With 41 reservations, the example captured all armor and the shield correctly equipped, but several ordinary inventory stacks were misplaced.

The inventory audit found matching item-type totals in every captured failure when inventory, cursor, and ground items were counted together. No item-count loss or duplication was observed. This does not make the incorrect destinations or occupied cursor a pass.

An ordinary sort was attempted after saving each failure. Some cases recovered, particularly the equipment cases. Others did not; a carried item can prevent sorting. Recovery does not change the original failure result, and it is recorded separately in the raw results.

## What passed

Reverse-order single-item pickups, staggered mixed pickups, half-occupied inventories, reserved-slot overflow, full-inventory rejection, partial merging, sorting, and chest withdrawals passed all three rounds.

Both refill modes tested here are Instant. Main-hand and offhand refill correctly left reserved donor stacks untouched. With only the donor unreserved, each hand refilled immediately while another reserved item was picked up. These are expected policy differences, not refill failures.

## Setup and scope

- Minecraft Java 26.3, Fabric Loader 0.19.5, Java 25; local survival with an integrated server.
- Actual production `InventorySense-1.0.2-mc26.x.jar`, SHA-256 `a0f35e6103347994e458028aedefa650de44e93d9c9b07c64efd16fc3aa1e1dd`, plus the test driver. Gameplay code and release JARs were not changed for these tests.
- Three deterministic shuffle seeds (1, 2, 3), varying stack quantities. All reservations were configured through the mod's persisted API; pickups, placement, Shift-click withdrawals, and sorting used real game behavior.
- Exact client/server slot contents, empty cursor, ground leftovers, and applicable chest contents were checked. Successful convergence was followed by a 350 ms stability check.
- The final controlled run verifies a clean initial state for every case. Preliminary runs used to correct bulk-save file locks, previous-case cursor state, and unrelated terrain drops are excluded from the 48-case results.
- These results do not establish behavior on a remote multiplayer server or another Minecraft release, and do not establish whether the failures predate 1.0.2.

## Evidence and reproduction

- [All 48 results](results/1.0.2-full-inventory/results.tsv)
- [Client/server agreement and quantity audit](results/1.0.2-full-inventory/inventory-audit.txt)
- [Representative mixed-pickup failure](results/1.0.2-full-inventory/1-shuffled-36-mixed-stacks-failure.txt)
- [Representative equipment-variant failure](results/1.0.2-full-inventory/1-41-reservations-with-equipment-failure.txt)
- [Driver and run instructions](README.md#fully-reserved-inventory-stress-checks)

The complete per-failure dumps and world are retained locally in `work/full-inventory-102-controlled/`.
