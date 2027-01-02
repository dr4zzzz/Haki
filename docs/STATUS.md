# Haki project status (checkpoint, 1 January 2027)

## Where the code is
- Repository: https://github.com/dr4zzzz/Haki
- Newest work is on branch `alpha-76-iron-squire` (built on `alpha-69-balance`). `main` is still alpha.30.
- Platform: **Fabric** 1.21.1 (loader 0.16.14+, Fabric API 0.116.1), Yarn mappings, Java 21. The older handover mentions Forge/NeoForge; that is not what the code uses.

## Last verified build
- Version `0.1.0-alpha.81-treasure`: see the newest run for branch `alpha-76-iron-squire`.
- Every run now also **plays the game**: `src/demo` starts a real client, crafts, places and left-clicks the Iron Squire, checks what the server saved and photographs the coating, the whole punch with both impact drawings, and all four looks at the hand. If that test fails, its pictures go to a branch called `test-failure` and the last good JAR stays put. None of it goes into the JAR. The pictures are in `test-shots` on the `builds` branch, next to the JAR. Use them to see a visual change before the user does.
- https://github.com/dr4zzzz/Haki/actions?query=branch%3Aalpha-76-iron-squire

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
- **How it is earned**: four steps, see alpha.76. Only the first exists, so nothing in survival grants it yet. The Training Knot includes it. `/haki advanced` (operators) toggles it on an awakened player, to test real costs. Call `Willpower.setAdvanced(p,true)` from the eventual unlock.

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

## alpha.76 (branch `alpha-76-iron-squire`): the Iron Squire, step 1 of 4 to Advanced Armament
Designed with the user in chat and approved there.
- **Iron Squire**: a training dummy, based on real medieval pells. Item, recipe (string, iron, string / stick, hay bale, stick / leather, any log, leather), entity `Squire`, renderer `SquireRenderer`. Its boxes in `SquireShape` were exported from the approved design. Not a living entity on purpose: hits on it neither cost nor charge Haki. Sneak + hit picks it up.
- **Trigger**: Armament on and at 100%, standing on the ground, then hit it. Anything else is an ordinary thump.
- **Punch**: `PunchPose` holds all timing, poses and camera shots as plain numbers (`PunchCheck` tests them); `PunchScene` draws it. 69 ticks: pull out, wind-up, silent hold, haymaker, freeze, bass and shockwaves, aftermath, back to first person. The player cannot move or be hurt. Camera angle, distance, helm, ring break-up and pitch vary a little each time.
- **Shockwaves**: the mace's `PressureRing` grid in black and muted purple, three in a row **out of the Squire's back**. The user wants stepped edges, no roundness, nothing 3D, no cubes breaking off and no lightning here. Rejected on the way: red lightning, a phantom fist, smoke, a fine-grained ring.
- **Progress**: `Trial.STEPS` (attachment `haki:advanced_steps`), one bit per step, saved with the player and kept after death. Saved when the punch lands, which also empties the meter. It can be replayed at 100%, without a pop-up or progress. All four bits call `Willpower.setAdvanced`.
- **Pop-up**: replaced in alpha.78 by a small bar inside the look at the hand.
- **Testing**: with the Training Knot the punch and the look at the hand play every time and nothing is saved. `/haki reset` (operators) forgets the steps.
- **Normal Armament is now black with muted dark purple and no lightning**: arm sheets `haki_normal_arm_ink.png` and `haki_normal_slim_ink.png`, whole skin pixels, same timing. The red look with lightning belongs to Advanced and is drawn only for players who have really earned it (`Willpower.mastered`), not for Training Knot carriers. Its art is untouched; see `HAKI_VFX.md`.
- Its generated sounds were replaced in alpha.78.

### Decided but not built
- The other three steps are **suggestions the user has seen, not yet approved**: 2/4 take a Ravager's hit with Armament on and kill it before the meter runs out; 3/4 beat 10 hostile mobs on one full meter; 4/4 fall 10+ blocks and land a mace smash with full Haki on an enemy with 100+ health.
- Suggested extra reward: fully charged hits reach one block further. Also not approved yet.
- Normal hits (cuts, punches, criticals, guards) still use the red lightning. The user wants them redone later, without lightning.

## alpha.77 (same branch): after the user's first play of alpha.76
- Removed for good, at the user's request: the glint on the fist, the glint on the chest and the knuckle print on the Squire. Do not bring them back. The helm still stays crooked after a punch (`Squire.struck`).
- The close-up at the moment of impact is gone. It lasted three ticks and read as a stray frame. Swing, hit and shockwaves are now one unbroken shot; `PunchCheck` fails if the camera ever cuts around the hit again.
- Fixed: at a high field of view the player turned invisible in the middle of the scene. `PunchScene.hidden` now only acts at the very start and end.
- The scene brings its own field of view (`LensMixin`), so it is framed the same for every setting.

## alpha.78 (same branch): the overhand, the impact frame, the look at the hand, real sounds
Every part was previewed in chat and approved by the user before it was built.
- **Punch** (`PunchPose`): a leaping overhand right onto the collar, right under the helm. The user's rules: one solid Minecraft arm, **no visible elbow bend**; loaded like a punch (fist by the chin, other hand in guard), never swung out like a slap; the fist speeds up until it lands; nobody ever stands still after contact. Modern boxing references only. `PunchCheck` guards all of this.
- **Squire**: goes with the fist. It spins on its post, is thrown over sideways, the iron foot lifts and slams down, and the helm whips round further than the body.
- **Impact frame** (`Duel`, and the `duel` branch of `InkFrame`): 75 ms, two drawings. Black puncher against a white Squire, lit out of the fist, then swapped. The scene stands still underneath (`PunchScene.time`), so each drawing is made once and then shown again. Black background in both, no speed lines or spikes outside. It follows the "Frames off" option; with frames off the scene simply runs through. `Duel.warm` prepares the shader on joining a world: without it the first punch hitched exactly on impact. A finished drawing is shown again with a plain copy, never by running the shader twice.
- **No dimming** anywhere in the scene. It read as flicker. Do not bring it back.
- **Look at the hand** (`HandPose` for the numbers, `HandLook` draws it): replaces the pop-up. In first person, straight after the scene. The arm is **bare**, because the punch spent everything. Steps 1 to 3: the red of Advanced tries to catch, gets further each time and dies. Step 4: it dies like step 3, one silent beat, then red and coat take the whole arm. It uses the original red sheets, untouched, and shows only some of their cells. This is the **only** red allowed before the unlock. Attacking or using an item ends it early.
- **Bar**: four small quarters above the hotbar during the look, no panel and no text. The newest one fills as the red peaks.
- **Commands** (operators): `/haki look 1` to `/haki look 4` plays any of the four looks and earns nothing.
- **Sounds**: generated tones sounded like a cartoon to the user, so everything is now layered from CC0 recordings by `tools/sfx/punch.py`; sources in `tools/sfx/SOURCES.md`. The user picked each one: "Movie haymaker" and "Cannon" combined for the punch, "Heavy current" for the red, "Something waking up" for the unlock, "Pressure" for the wind-up. **Do not go back to generated sounds, and let the user hear options before building new ones.** One file holds a whole scene, so its parts cannot drift apart. They are never repitched.

## alpha.79 (same branch): testing all four looks
No visual change.
- User report: every punch showed look 1 and filled the first quarter only. Cause: the Training Knot always previewed look 1. Now each punch with the knot shows the next look (1, 2, 3, 4, round again). It still saves nothing.
- Without the knot the Iron Squire is worth one step, once. **Steps 2 to 4 still do not exist**, so real play stops at 1/4 until the user decides what they are.
- New commands (operators): `/haki full` fills Armament to 100% (and awakens Haki if needed). `/haki step` really completes the next step, saves it and plays its look; the fourth unlocks Advanced Armament. `/haki reset` now takes Advanced Armament back as well.

## alpha.80 (same branch): four punches
- User decision, for now: **punching the Iron Squire four times with full Armament unlocks Advanced**. Each punch is the next step and shows the next look at the hand. The fifth and later ones play the scene and earn nothing. The older ideas for steps 2 to 4 are dropped until the user brings them up.

## alpha.81 (same branch): the treasure chest and the Gold rings fist
Approved by the user from previews in chat.
- **Treasure chest** (`ChestArt` draws it, `ChestView` shows it and plays `chest.ogg`): comes up above the hotbar on tick 60 of the fourth look, when the red has taken the whole arm. The bar's four quarters become four brass padlocks. They give way at ticks 21, 32, 43 and 61 after it appears; the lid strains six times against the last one with gold light in the crack; five ticks of quiet; at 66 the lid flies open with coins, gems, light, the burst from the rope animation and ADVANCED ARMAMENT on the red plate. Gone at 161. Another punch or death ends it early.
- `ChestArt` has no Minecraft types and draws into a plain 480x270 picture. It was compared with the approved preview: 405 frames, no pixel different. Parts in `gui/chest.png`.
- **Look, from the user's own reference**: front-on, dark iron frame, warm planks, thick outline, heap of coins. It must stay **chunky**: everything but the lettering sits on a 240x135 grid and is doubled, three tones per material. Rejected on the way: a slot machine, wood grain and rivets, 3D-style chests, anything finely detailed.
- **Sound**: "Treasure chest", picked by the user out of three; recipe in `tools/sfx/chest.py`.
- **HUD**: the sword is replaced by the **Gold rings fist** (`gui/fist.png`): bare when Armament is off, black and purple when on, and with Advanced the red **Heartbeat**, a 42 tick loop in step with the rope. Normal Armament stays still. The HUD keeps Advanced secret until the lid opens (`HakiHud.revealed`); while the chest is open the fist beats even though Armament has just run out.
- `/haki look 4` and the Training Knot show the chest too, without earning anything.

## Still to check in game
- alpha.81: loudness of the chest against the hand before it, the chest at GUI scales other than Auto, and small windows.
- alpha.78: loudness of the punch and the hand against other game sounds, left-handed players, slim skins with sleeves, a second player watching, the impact frame on slower graphics cards, and tight spaces.
- alpha.76: how the punch feels at full speed, its loudness, left-handed players, a second player watching, and the scene in tight spaces.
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
User plays the alpha.81 JAR, above all the fourth look at the hand with the chest, and its loudness. Then: redo the normal hit effects without lightning.
