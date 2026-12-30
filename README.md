# Haki
Minecraft Haki Mod – Fabric 1.21.1

## First test

Use a crafting table. Place four strings above, below, left and right of the empty centre. The Empty Knot currently uses the vanilla lead texture. You can also use `/give @s haki:knot` with cheats enabled.

Willpower collection, Armament and combat effects are planned.

## Windows development

Install JDK 21. Open this folder in IntelliJ as a Gradle project and select JDK 21 for Gradle. In PowerShell from the repository root, run `.\gradlew.bat runClient` for a separate development instance or `.\gradlew.bat build` to build the JAR in `build/libs`.

## Prism Launcher

Use Minecraft 1.21.1 with Fabric Loader 0.16.14 or newer and Fabric API for 1.21.1. Download the artifact from a successful GitHub Actions build, extract the ZIP and add the JAR to the instance's Mods tab. Remove older Haki builds first.
