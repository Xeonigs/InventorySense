# Ideas and todo list

- [ ] Add an optional pick-block option.
- [ ] Add a sorting option to include or exclude the hotbar.
- [x] Make automatic refill faster. Implemented in 1.0.2.
- [x] Improve pickup routing when collecting multiple items in quick succession: items visibly land in the first available slot before moving to their reserved slots. Reduce this visible delay or intermediate movement. Implemented in 1.0.2; independent confirmed pickups route immediately, with a one-tick fallback for complex batches.
- [x] Fix the 1.0.2 fully reserved inventory stress-test failures. Corrected pickup reconciliation, cursor handling and expiry; the rebuilt 26.x family JAR passes all 48 cases on 26.3. See [the cause and retest](verification/PICKUP-FIX-1.0.2.md).
- [ ] Explore a simple chest view as a possible fifth feature that can be enabled or disabled.
  - Display multiple stacks of the same item (for example, cobblestone) as one visual stack showing the total item count.
  - Keep the actual chest contents and capacity unchanged. Hide the other occupied slots represented by the combined stack so the number of visible empty slots still reflects the chest's real free space.
  - Update the view after sorting: merging partial stacks may free real slots, which should then appear as empty slots.
  - Consider usability carefully: the simplified view may be inconvenient for some tasks.
  - Decide whether to disable this feature by default, provide a hold-to-show-normal-view hotkey, or both.
