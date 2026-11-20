# Inventory Tweaks changelog

## 0.1.1 — Ender chest reservations

- Press the reservation key (default **R**) over any of the 27 ender chest slots to reserve it for the item under the cursor. Press it again to clear the reservation, including when the slot is empty.
- Every ender chest you open on the same server uses your personal layout, across locations and dimensions. The layout is stored locally for your player UUID and server address. Singleplayer layouts use the world folder and player UUID.
- Shift-click a matching item into an ender chest to send it to its reserved slot. Shift-click it back to use its player inventory reservation. Occupied homes, overflow and stack limits follow the same rules in both directions.
- Ender chest slots show the same gold corner marker, faded empty-slot icon and brief toggle feedback as player slots.

## 0.1.0 — Player inventory reservations

- Added reservations for all nine hotbar slots and 27 main inventory slots, with a rebindable key, sound, marker, faded item icon and brief highlight.
- Added shift-click routing between hotbar and main inventory and when withdrawing from supported storage. Reservations distinguish item type, custom name and enchantment levels and survive tool wear.
- Added local persistence and a client-only Fabric build for Minecraft Java 26.3.
