# 1.0.2 pickup-routing failure investigation

## Cause

The original [fully reserved inventory run](FULL-INVENTORY-1.0.2.md) finished with 36 passes and 12 failures. The problem is a race between the client's predicted inventory moves and the server's newer pickup state. It is not merely a delayed visual update.

The paired [client/server trace](results/1.0.2-pickup-fix/packet-race.txt) shows the client putting 50 iron ingots into menu slot 12, which looks empty locally. The server already has 63 bread there. The same click therefore exchanges the bread onto the server's cursor. The following client move assumes an empty cursor while the server still holds the bread. Later routing also reused slots belonging to earlier, unreconciled moves.

A further regression was found while fixing that overlap: successful vanilla clicks need not be echoed. A new pickup waiting for a pending move could expire on exactly the same tick that the pending move released its slot. That left a small cycle of misplaced items with no remaining routing ownership. A focused unit test reproduced this expiry boundary.

## Changes

- Delayed routing respects pending source and destination slots, just like immediate routing.
- All whole-stack moves into empty destinations are tracked, including backpack destinations.
- Whole-stack backpack transfers and exchanges use vanilla hotbar swaps and restore the temporary hotbar slot within the same call. The cursor stays empty at every intermediate step, including when the server has a different destination occupant.
- Remaining cursor-based merges return to the source to put away any remainder.
- Confirmed pickups retain one final routing tick after pending moves expire, including cycles that cannot yet form a complete plan. Unmatched receipts still expire at the original deadline. Actual contents must still match the tracked stack, and manual interaction still cancels ownership.

Independent confirmed pickups retain their immediate path. Complex batches retain the one-tick scheduling delay; reconciliation can require longer when server state is uncertain. Refill behavior and reserved-donor protection are unchanged by this fix.

## Validation

**Final result on 1 December 2026: 48 passed, 0 failed** using the rebuilt 26.x family JAR on Minecraft 26.3. All 16 scenarios passed all three rounds, including the four scenarios that originally failed every round. The original failing results remain preserved separately.

- [Final 48-case results](results/1.0.2-pickup-fix/final-family-results.tsv) and [scenario summary](results/1.0.2-pickup-fix/final-family-summary.txt).
- [All 14 component test tasks](results/1.0.2-pickup-fix/family-test-tasks.txt) passed, covering 17 declared Minecraft releases. [JUnit reports](results/1.0.2-pickup-fix/family-unit-reports.csv) contain 181–183 tests per suite, with no failures or errors. Some version configurations share a report directory; the task log records every execution.
- The main project passes [181 unit tests](results/1.0.2-pickup-fix/unit-results.txt).
- An earlier fresh-world run also passed 48/48 with [identical pickup-routing bytecode](results/1.0.2-pickup-fix/prototype-bytecode-comparison.txt). The final packaged run repeats those checks against the actual family JAR.

The final run is retained locally in `work/full-inventory-102-family-final/`. Both family JARs, the standalone 26.3 JAR, source archives and checksums are staged under `releases/1.0.2/`; nothing has been published.

The first two intermediate fixes each passed 47/48 in-game cases, leaving the same shuffled mixed-stack case unresolved. They are diagnostic evidence, not passing acceptance runs:

- [Initial reconciliation change](results/1.0.2-pickup-fix/intermediate-results.tsv)
- [Cursor-free whole-stack change](results/1.0.2-pickup-fix/intermediate-cursor-free-results.tsv)

The [expiry prototype](results/1.0.2-pickup-fix/expiry-prototype-results.tsv) passed 48/48. Restricting that final tick to already-computable waiting plans [reintroduced the same failure](results/1.0.2-pickup-fix/narrow-expiry-results.tsv), because a blocked cycle can be incomplete while slots await reconciliation. The final implementation retains the grace for confirmed gains and checks that stale or manually changed contents cannot be moved during that tick.

Regression tests reproduce a destination occupied only on the server, verify empty cursors throughout whole-stack transfers, preserve the temporary hotbar item, prevent reuse of unsettled slots, cover missing server echoes, and exercise full 36-slot cycles with three shuffle seeds. The failing regressions were run before their corresponding fixes.

In-game checks use the actual mod in a fresh local survival world, without diagnostic tracing. They compare client and server slots, exact stack identities and quantities, cursor contents, ground leftovers, and applicable chest contents. See [the driver instructions](README.md).

These tests do not establish remote-multiplayer behavior or repeat live gameplay on every older Minecraft version.

Final tested 26.x family JAR SHA-256: `2819088f08241fe1dad062034a415aee609e672652992afa053d79ce2944ab15`.
