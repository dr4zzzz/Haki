# Haki
Minecraft Haki Mod – Fabric 1.21.1

## First test

Use a crafting table. Place four strings above, below, left and right of the empty centre. You can also use `/give @s haki:knot` with cheats enabled.

Carry the knot in any player inventory slot. Killing a hostile mob adds 10 willpower and other mobs give 5. The fullest incomplete knot gets the charge. Check its tooltip for progress. At 100, hold it and right-click to spend the charge on 30 seconds of Strength I and Resistance I. The knot can recharge during its cooldown.

For a quick test, give yourself a nearly full knot with `/give @s haki:knot[haki:willpower=95,minecraft:custom_model_data=2]`. Kill a cow, check the gold meter and activate the knot. Try saving and reloading with a partial charge.

## Windows development

Install JDK 21. Open this folder in IntelliJ as a Gradle project and select JDK 21 for Gradle. In PowerShell from the repository root, run `.\gradlew.bat runClient` for a separate development instance or `.\gradlew.bat build` to build the JAR in `build/libs`.

## Prism Launcher

Use Minecraft 1.21.1 with Fabric Loader 0.16.14 or newer and Fabric API for 1.21.1. Download the artifact from a successful GitHub Actions build, extract the ZIP and add the JAR to the instance's Mods tab. Remove older Haki builds first.
