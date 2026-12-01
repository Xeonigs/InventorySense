# Pickup and refill integration checks (Minecraft 26.3)

Build the main project with JDK 25, then put its production JAR in a fresh test directory's `mods/` folder. From the repository root, run:

```powershell
.\gradlew.bat build
New-Item -ItemType Directory -Force verification/game/mods
Copy-Item build/libs/InventorySense-1.0.2-mc26.3.jar verification/game/mods/
.\gradlew.bat -p verification runClient
```

The driver creates a disposable survival world, exercises the real mod and packet handlers, checks both client and integrated-server inventories, writes `pass.txt` or `fail.txt` in the test directory, and closes Minecraft. Use `-PtestWorld=<fresh-absolute-directory>` for another run; copy the JAR into that directory's `mods/` first. Do not use an existing player profile.

Checks cover immediate main/offhand refill before a server reply, server rejection of a predicted placement, Extra right-click and Off modes, pickup/refill overlap, and a four-item pickup burst. The root JUnit suite covers pickup packet ordering, multiple independent reservations, reused source slots, delayed merges, and donor selection. Remote multiplayer latency remains a separate playtest.

## Fully reserved inventory stress checks

Use a fresh directory with the 1.0.2 **26.x family JAR** in its `mods/` folder, then run:

```powershell
.\gradlew.bat -p verification runClient -PfullInventory=true -PtestWorld=C:/absolute/path/to/fresh/test-directory
```

`FullInventoryTest` runs 16 scenarios three times with different deterministic pickup orders and quantities (48 cases). It covers all 36 main-inventory slots reserved, inventory/chest screens open, staggered and simultaneous pickups, mixed stacks, occupied homes, overflow, partial merges, full-inventory sorting, chest withdrawals, and 41 reservations including armor/offhand. Main/offhand refill is checked with all donor slots reserved and with an unreserved-donor control. Reserved donors should remain untouched; only the controls are expected to refill.

Each case compares all 41 client and server slots, stack identities and counts, ground leftovers, the cursor, and chest contents where applicable, then checks that the result stays stable. The driver configures reservations through the mod's persisted reservation API and performs pickups/placement/storage/sorting through the real game and production mod. It writes `full-inventory-results.tsv`, per-failure inventory dumps, and `pass.txt` or `fail.txt`. A successful Gradle exit alone does **not** mean all gameplay checks passed; inspect those files.

Fixture setup retries transient reservation-save file locks, waits for both sides to close the previous menu, resets carried items with a full server snapshot, removes unrelated terrain drops, and verifies the initial state before testing. Gameplay gets 12 seconds to converge, followed by a stability check. These resets apply only to the disposable test world.

Use `-PcaseFilter=shuffled-36-mixed-stacks` to repeat one scenario, or another full-match regular expression to select several. `-PsortRecovery=true` tries one ordinary sort after recording a failure; the original case remains failed regardless of recovery. To summarize results and compare item-type totals (including cursor and ground items) in failure dumps:

```powershell
.\verification\summarize-full-inventory.ps1 -RunDirectory C:/absolute/path/to/test-directory
```

For diagnosis, `-PtracePickups=true` logs client/server click states and pickup-batch bookkeeping through test-only mixins. Logging can affect timing; run acceptance checks with tracing disabled. Fresh test directories automatically skip the accessibility onboarding screen.
