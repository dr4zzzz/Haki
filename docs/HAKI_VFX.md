# Haki effects • Alpha 60 reference

> Use the Alpha 60 knot style. Show tension, hit with a tiny ivory glint, then send stepped near-black lightning with burgundy edges along the action. Break the forks into sparse square embers and clear the centre quickly.

The visual reference is the [outward knot awakening at Alpha 60](https://github.com/dr4zzzz/Haki/commit/311208e476f1bf617d91ed122694b29ce833cd51). Start with [KnotView.java](../src/main/java/io/github/dr4zzzz/haki/KnotView.java) and [the burst sheet](../src/main/resources/assets/haki/textures/room/haki_awakening.png). The player's 16×16 knot and the six closing frames remain their own art.

## Why the knot reads clearly

At 20 ticks per second the pull takes 1.2 seconds. In the first seven ticks the hands rise to the two rope ends. At tick 9 they begin taking up slack. They cover 40% of the pull over seven ticks, brace through another 7% in three ticks, then snap through the last 53% in five ticks. Each segment uses smoothstep. The hands move apart while the knot contracts. The half-span of the hands changes from 0.322 to 0.712 model units. The centre shrinks from 0.322 to 0.152. A repeating braid stays anchored in each grip and reveals more texels as the hands separate.

The loop drawings change at ticks 12, 15, 18, 21.5 and 24. From tick 15, two forks run inward from the fists. The client holds the last open frame if the server has yet to confirm the unlock. At closure the HUD appears, the bass hit and chime land and the hands recoil. The initial spark sits behind the closed knot for one tick. The next cell breaks out in front of it. This lets the eye see what released the energy.

The 128×80 burst lasts ten ticks. The first four cells expose about 22%, 53%, 79% and 96% of the main paths. The short branches arrive after the spine. The bright centre peaks early, the outline reaches farther, then the roots disappear first. By the last cell only five coloured pixels remain. A brief camera kick belongs to the awakening. Ordinary melee hits keep the player's aim steady.

## Drawing rules

| Swatch | Role |
| --- | --- |
| `#100A19` | Near-black spine and the silhouette of the contact star |
| `#330D20` | Dark remnant as a branch dies |
| `#96112D` | One-pixel burgundy rim |
| `#C61938` | Ruby edge during the loudest part of the hit |
| `#EC5649` | Very short hot accents at the root |
| `#FFF3CC` | Tiny ivory contact glint and occasional flecks |

1. Draw on an integer grid with only fully opaque or fully transparent texels. Keep a clear silhouette at native resolution. No bloom, soft falloff, rounded tubes or extruded edges.
2. Choose the action axis first. Draw several uneven bends, short plateaus and branching paths by hand. Grow the same paths across frames. Randomising every cell makes the effect flicker.
3. Draw all rims first, then the dark cores over them. This keeps crossings connected. Concentrate the ivory pixels at contact and leave large gaps between the branches.
4. Give the hit a direction. A chop should lose height. A sweep travels across the target. A punch starts at a single point and opens into short pressure ticks. Reserve the largest shapes for moments that deserve them.
5. Animate the position and scale with partial ticks. Sample one crisp sprite cell at a time. Use the attack or terrain to orient the effect. Moving the camera should only change the viewpoint.
6. Clear the centre first. Separate the outer tips into small clusters and isolated square flecks, leaving the target readable for the next action.

## Armament timing

| Event | Sheet | Cell size | Cells | Ticks |
| --- | --- | --- | --- | --- |
| Diagonal sword cut | chop | 96×64 | 8 | 6 |
| Horizontal sword sweep | sweep | 96×40 | 8 | 6 |
| Punch or other non-sword hit | punch | 80×56 | 8 | 7 |
| Non-sword critical | awakening | 128×80 | 10 | 9 |
| Guard contact | guard | 72×56 | 8 | 7 |
| Coating sets | temper | 96×64 | 8 | 8 |
| Coating releases | shed | 80×64 | 8 | 8 |
| Optional lightning at the feet | fault_crit | 96×96 | 8 | 8 |

Melee hits start on the damage signal. The short draw-in is built into the opening cells so the strike never waits for a wind-up. The server picks one of four sword directions. Each direction pair mirrors its own sheet. The forward plane is frozen on receipt. Sword criticals have a slightly wider cut. The independent one-in-ten ground roll sends a separate pattern across the collision surfaces under the target. The monochrome impact-frame roll is unchanged.

The slash colour setting applies to chop and sweep. The lightning colour setting applies to the other effects. Test both overrides separately and reset them to see the source colours. Leave the dark core and the ivory glint intact.

## Reproduce the art

The checked-in PNGs are game assets. Only artists regenerating the sheets need Node.js and `@napi-rs/canvas` 0.1.100. Run these from the repository root in a development checkout.

```sh
npm install --prefix tools/vfx --no-save --package-lock=false @napi-rs/canvas@0.1.100
node tools/vfx/knot.cjs build/vfx-preview
node tools/vfx/combat.cjs build/vfx-preview
node tools/vfx/check.cjs build/vfx-preview
```

[Pixel helpers](../tools/vfx/pixels.cjs) hold the palette and drawing tools. [Knot](../tools/vfx/knot.cjs) contains the reference paths. [Combat](../tools/vfx/combat.cjs) contains the seven Armament sheets. The checker verifies dimensions, palette, hard alpha, nonempty frames and the size of the last fragments. Inspect the staged images before copying changed sheets to `src/main/resources/assets/haki/textures/room/`. The braid `cord.png` lives in `textures/entity/`.

In Minecraft, check both main hands, both slash axes, a punch on a small mob and an iron golem, a shield block, activation, release and a ground proc on stairs. Turn away during a hit, observe from a second client and check fast consecutive hits. The effect should stay where it started, the ground mark should stay on the floor, and the player should be able to read the next target.
