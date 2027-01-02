# Haki
Minecraft Haki Mod – Fabric 1.21.1

## First test

Use a crafting table. Place four strings above, below, left and right of the empty centre. You can also use `/give @s haki:knot` with cheats enabled.

Carry the knot in any inventory slot and damage hostile mobs. It needs 400 damage in total, about 20 zombies. Neutral mobs count half. Passive mobs, villagers, tamed pets and golems you built count for nothing. At 100, hold the knot and right-click to awaken Haki.

- **Armament (H):** a meter that only drops when you land a melee hit or take one, 3% each. It refills from damage while it is off.
- **Mace throw (hold right-click with Armament on):** needs Advanced Armament, which cannot be earned in survival yet. You need 25% Armament to start charging. A throw costs 10% to 25%. Sneak to use an offhand item instead.
- **Conqueror's (hold J with a sword):** awakens when you help defeat a Warden, Wither, Elder Guardian or Ender Dragon. Then it needs a full meter.

To test without charging, use `/give @s haki:test_knot`. It gives unlimited Haki while carried. To test the real costs, use `/give @s haki:knot[haki:willpower=99,minecraft:custom_model_data=2]` and hit a zombie. Once awakened, operators can toggle Advanced Armament with `/haki advanced`. `/haki full` fills Armament, `/haki step` completes the next of the four steps, `/haki look 1` to `/haki look 4` only shows one, and `/haki reset` starts over.

## Windows development

Install JDK 21. Open this folder in IntelliJ as a Gradle project and select JDK 21 for Gradle. In PowerShell from the repository root, run `.\gradlew.bat runClient` for a separate development instance or `.\gradlew.bat build` to build the JAR in `build/libs`.

## Prism Launcher

Use Minecraft 1.21.1 with Fabric Loader 0.16.14 or newer and Fabric API for 1.21.1. Download the artifact from a successful GitHub Actions build, extract the ZIP and add the JAR to the instance's Mods tab. Remove older Haki builds first.
