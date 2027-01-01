# Haki project status (checkpoint, 1 January 2027)

## Where the code is
- Repository: https://github.com/dr4zzzz/Haki
- Newest work is on branch `alpha-65-throw-timing`. `main` is still alpha.30.
- Platform: **Fabric** 1.21.1 (loader 0.16.14+, Fabric API 0.116.1), Yarn mappings, Java 21. The older handover mentions Forge/NeoForge; that is not what the code uses.

## Last verified build
- `b241f23`, version `0.1.0-alpha.64-rope-test`, GitHub Actions run 72: success (`./gradlew build`, which includes `checkMaceSpin`).
- https://github.com/dr4zzzz/Haki/actions/runs/53172944991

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

## Still to check in game
- alpha.68: frame look on real mobs, and that frames do not hitch on slower graphics cards.
- Frames on armour, slimes, very large or very close targets. Swing loudness; slot empty in flight, back on catch; Q, F, number keys and shift-click on it; dying and disconnecting mid-throw (exactly one mace each time).
- Early, middle and full-charge releases at several points in the spin.
- Holding past 10 s: one extra lightning burst only, no duplicate throw.
- First and third person, both main hands, low and high frame rates.
- Hand-to-projectile handoff, catch and recovery.

## Known rough edge (not changed)
- Cancelling mid-spin (no target, weapon swap, screen opened) removes the animation at once, so the mace snaps to idle.

## Next action
User tests the alpha.68 JAR.
