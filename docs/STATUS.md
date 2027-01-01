# Haki project status (checkpoint, 1 January 2027)

## Where the code is
- Repository: https://github.com/dr4zzzz/Haki
- Newest work is on branch `alpha-69-balance` (built on `alpha-65-throw-timing`). `main` is still alpha.30.
- Platform: **Fabric** 1.21.1 (loader 0.16.14+, Fabric API 0.116.1), Yarn mappings, Java 21. The older handover mentions Forge/NeoForge; that is not what the code uses.

## Last verified build
- Version `0.1.0-alpha.75-bar-fix`: see the newest run for branch `alpha-69-balance`. It runs `checkMaceSpin` and `checkBalance`, then starts a server with the mod.
- https://github.com/dr4zzzz/Haki/actions?query=branch%3Aalpha-69-balance

## Momentum throw: implemented in alpha.64
- Release starts from the exact spin angle and angular velocity and accelerates into the projectile tumble.
- Shoulder load, orbit size, hand drag and follow-through scale with charge.
- Full-charge lightning burst fires once.
- Spin direction is reversed compared with alpha.63: head goes forward over the top. Needs the user's confirmation.

## alpha.65 (branch `alpha-65-throw-timing`; see its GitHub Actions run for the build result)
- Change: throw-time limits in `MaceSpin.duration` are now 9-12 ticks (no charge) to 4-7 ticks (full), previously 6-12 to 3-8.
- Reason: phase at release made some full-charge throws as slow as, or slower than, taps.
- `MaceSpinCheck` passes on the changed code (also run by the GitHub build). Damage, cooldown, networking and assets are unchanged.

## alpha.66 (same branch): first-person mace rig
- `MaceRig` now gives hand, forearm and mace angle from one function of time, for raise, spin, throw, follow-through and catch. `SkyView.hand` only draws it.
- Fixed: the mace plane was yawed right while the forearm pointed left; and `renderArm` inherited the third-person yaw, roll and pivot, pulling the fist off the handle.
- `MaceRigCheck` covers joins between stages, hand speed through release, head-to-arm clearance and the arm staying anchored off screen, for both hands.
- Previewed with an offline renderer only. Third-person pose, gameplay, sounds and networking unchanged.

## alpha.67 (same branch): brush ink frames, heavy swings, thrown mace leaves the slot
- **Impact frames** (all of them go through `TargetFrame` -> `InkFrame.outline`). Style reference from the user: torn dry-brush anime impact frames, black and white only.
  - First half: black body, bristled white light on the leading side. Second half: body burnt out to white with torn shadow. Background is black in both, so the screen does not strobe.
  - The body smears along one random lean per hit (`seed`); radial speed lines have torn edges and keep clear of the target.
  - Interior lines now come from the mask's depth buffer, not the skin. That removed the stray white texture detail; do not go back to colour-based creases.
  - "Outline only" in the options is unchanged. "Ink detail" is now called "Brush ink".
- **Swing sounds**: rebuilt by `tools/sfx/swings.py` from the alpha.66 cuts (`git show 7fa5fe1:...`; never feed it its own output). Centre of energy 0.3-3.8 kHz -> about 130-220 Hz, louder and heavier per speed bank. Peaks stay aligned with `MaceSpin.PEAK_TICKS`.
- **Thrown mace**: the real stack never leaves its slot. `Skyfall.locked` (server cast, or the client's track) blocks clicks, number keys, dropping and offhand swap from launch to the end of the catch. `SkyView.away` hides it in the hotbar, inventory screens and item name until the catch starts.
  - Selecting another hotbar slot mid-flight still recalls the mace early, as before.
- Frames were previewed by running the real shader on box mobs offline; sounds by measurement only. Neither has been checked in game.

## alpha.68 (same branch): impact frames after the user's in-game feedback
- User likes: lots of bold brush detail on the mob itself. User dislikes: long directional streaks (they imply motion that is not happening) and spikes or speed lines around the outside. Do not bring either back.
- Removed the directional smear and the radial lines. This replaces the alpha.67 notes on both.
- Body: torn light and shadow per limb plus loose strokes inside each plane, with an unbroken outline.
- Around it: one broken brush ring that follows the silhouette and opens outward as the frame plays.
- Nothing picks a random direction now. Lightning and the falling mace light the body from above; melee hits use a fixed light from the upper left. `seed` only varies the brush texture.

## alpha.69 (branch `alpha-69-balance`): balance pass approved by the user
All gameplay numbers are in `Balance.java`; `BalanceCheck` tests them. `Foes.java` decides who is an enemy, what charges Haki, and boss credit.
- **Unlocking**: knot needs 400 damage (4 damage = 1 point). It awakens Armament and the mace. Conqueror's awakens by helping beat a Warden, Wither, Elder Guardian or Ender Dragon. Players awakened before alpha.69 keep it. Boss credit is held in memory, so it is lost if the server restarts mid-fight (landing the last hit still counts).
- **Charging**: 4 damage = 1 s Armament or 1 point. At most 1 s and 2 points per second, averaged over 5 s. Hostile 100%, neutral 50%, others nothing.
- **Armament**: 60 s meter, 2 s start cost, 1 s between toggles.
- **Conqueror's**: hits enemies in the open or in the caster's sight, so it works in caves and the Nether. No target: cancelled, charge kept (not with the Training Knot). Enemies with 40 health or less are frozen for 5 s, and lit creepers stop. The root after release no longer depends on the scene setting.
- **Mace**: needs awakened Haki, costs 5-15 s of Armament at launch. Too little reserve lowers the damage, not the animation. Own damage type `haki:mace`, so **armour applies** (user request). One third damage to players, before armour.
- **Mace enchantments** (user request, on the slam; a tap gets a quarter of the bonus): Density +2 per level, Smite and Bane of Arthropods as vanilla, Breach through vanilla armour rules, Fire Aspect 4 s per level, Wind Burst launches nearby enemies.
- **Shield** (user request): face the thrower for the first hit; look up within 45 degrees of the falling mace for the second. They are separate blocks.
- **Right-click**: doors, chests and villagers come before the throw. Sneaking uses the offhand item. Offhand blocks can be placed normally.
- **HUD**: plates under the sword (seconds, or throw cost) and crown (percent, or cooldown), shaded crown while recovering or locked, cost slice on the Armament bar.
- **Armament kneeling scene is off for now** (user request): `Coating.KNEEL`. Arm and blade coating remain.
- The Training Knot and Knot Testers are unchanged on purpose. The user develops with them.
- Not done: the other numbered ideas from the review (among them half meters on death, bosses taking all four strikes, incoming-mace warning, cooldown surviving a restart).

## alpha.70 (same branch): the mace throw belongs to Advanced Armament
- User decision: the **whole** mace throw works only with Advanced Armament. There is no basic throw. This replaces "needs awakened Haki" in alpha.69.
- It needs `Willpower.advanced` and Armament switched on from the start of the charge until release. Losing Armament mid-charge cancels the throw at no extra cost. Without Advanced Armament a mace is a plain vanilla mace.
- Armament drains while charging, on top of the 5-15 s launch cost.
- Throws ignore Protection enchantments (`bypasses_enchantments`). Armour, Resistance and shields still work. One third damage to players is unchanged, and so is damage to mobs.
- **How it is earned is undecided**: nothing in survival grants it. The Training Knot includes it. `/haki advanced` (operators) toggles it on an awakened player, to test real costs. Call `Willpower.setAdvanced(p,true)` from the eventual unlock.

## alpha.71 (same branch): mace badge on the HUD
- Design approved by the user: 10x10 badge on the bottom-right corner of the sword frame, in the frame's own colours. An earlier, larger version with bright red and yellow borders was rejected.
- Hidden without Advanced Armament; rope-coloured when Armament is off or under 5 s; steel when a throw is possible; the head pulses red at full charge. Drawn by `HakiHud.badge`.

## alpha.72 (same branch): new crown on the HUD
- `textures/gui/crown.png` holds the user's own gold and less saturated icons. Do not redraw them.
- The crown is unsaturated at 0% and gains colour from the bottom with the Conqueror's meter, held back by any cooldown, so it is fully gold only when charged and off cooldown. No jewels and no shading. Replaces the old crown in `status.png`, which is no longer drawn.
- User rule: always send a reference image and wait for a yes before publishing any visual change.

## alpha.73 (same branch): animated knot marks Advanced Armament
- User decision: the HUD knot (`knot_flow.png`) animates all the time once Advanced Armament is unlocked and never before. Full meters no longer trigger it. This replaces the alpha.71 mace badge, which is removed.

## alpha.74 (same branch): Armament is a hit meter, not a countdown
- User decision, replacing every "seconds of Armament" rule above. Time never drains it. Landing a melee hit costs 3% and so does being hurt by an attacker (each at most once per tick, so a sweep is one hit). Arrows you fire, falls, fire, thorns and fully blocked hits are free. No start cost; the 1 s toggle wait stays.
- Throws: 25% needed to start charging (user's number), nothing drains while charging, 10% for a tap to 25% at full charge, paid at launch. Hits taken while charging still cost 3% but never cancel it; if less than the price is left, the throw takes the rest at full power.
- HUD plate shows percent. Saved meters keep their proportion.
- CI now puts the newest JAR on the `builds` branch (one commit, overwritten each time), so it can be sent to the user in chat. **Always send the JAR in chat**, not only a GitHub link.

## alpha.75 (same branch)
- Fixed: the right edge of the Conqueror's bar (columns 66-67 of `status.png`) was missing since the alpha.72 crown.

## Still to check in game
- alpha.74: meter dropping once per hit, and a throw surviving hits while charging.
- alpha.72: the crown filling smoothly, emptying after a cast, and staying grey while locked.
- alpha.70: throw refused with Armament off, cancelled when it runs out mid-charge, and damage against Protection IV.
- alpha.69: everything above; none of it has been played. Especially shield timing and offhand use.
- alpha.68: frame look on real mobs, and that frames do not hitch on slower graphics cards.
- Frames on armour, slimes, very large or very close targets. Swing loudness; slot empty in flight, back on catch; Q, F, number keys and shift-click on it; dying and disconnecting mid-throw (exactly one mace each time).
- Early, middle and full-charge releases at several points in the spin.
- Holding past 10 s: one extra lightning burst only, no duplicate throw.
- First and third person, both main hands, low and high frame rates.
- Hand-to-projectile handoff, catch and recovery.

## Known rough edge (not changed)
- Cancelling mid-spin (no target, weapon swap, screen opened) removes the animation at once, so the mace snaps to idle.

## Next action
User tests the alpha.75 JAR, then decides how Advanced Armament is earned.
