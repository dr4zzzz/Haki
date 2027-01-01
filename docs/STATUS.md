# Haki project status (checkpoint, 1 January 2027)

## Where the code is
- Repository: https://github.com/dr4zzzz/Haki
- Newest work is on branch `test/three-knot-animations`. `main` is still alpha.30.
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

## Still to check in game
- Early, middle and full-charge releases at several points in the spin.
- Holding past 10 s: one extra lightning burst only, no duplicate throw.
- First and third person, both main hands, low and high frame rates.
- Hand-to-projectile handoff, catch and recovery.
- Swing sounds (source file `rope_swing.wav` is not in the repository, so its use is unverified).

## Known rough edge (not changed)
- Cancelling mid-spin (no target, weapon swap, screen opened) removes the animation at once, so the mace snaps to idle.

## Next action
User tests the alpha.66 JAR in first person.
