# InventoryTweaks family builds

| Gradle task | Output | Minecraft Java releases | Game runtime |
| --- | --- | --- | --- |
| `family121Jar` | `InventoryTweaks-1.0.0-mc1.21.x.jar` | 1.21 through 1.21.11 | Java 21 |
| `family26Jar` | `InventoryTweaks-1.0.0-mc26.x.jar` | 26.1, 26.1.1, 26.1.2, 26.2, 26.3 | Java 25 |

Install one family JAR in the matching Fabric profile, using Fabric Loader 0.19.5. The filename describes a release family. The file metadata lists the exact supported releases so a future patch requires an explicit compatibility check.

## Build or edit a family

Use JDK 25 to run Gradle and install JDK 21 for the ports that compile with a Java 21 toolchain. From the repository root or the extracted family source ZIP, run the task for your family.

```powershell
.\gradlew.bat -p distribution family121Jar
.\gradlew.bat -p distribution family26Jar
```

On macOS or Linux, use `sh gradlew` in place of `.\gradlew.bat`. The family JAR is written to `distribution/build/libs/`. Each source ZIP includes the ports for its family. Open an individual folder under `ports/` as a Gradle project in IntelliJ to edit or launch it. Then rerun the family task from the top folder.

In the Git checkout, the family build reads the port commits recorded in `distribution/ports.json`. The 26.3 component comes from the current main checkout, including edits to the working tree. To work on a different port, edit its branch, commit it and update the revision in `ports.json`. Run `family121Sources` or `family26Sources` to export an editable family source ZIP.

Release packaging can reuse previously built components. Supply `-PcomponentDir=<absolute-directory>` to the family task with the version-labelled production JARs together in that directory. The packager checks the mod ID, mod version, Minecraft and Java requirements, client entrypoint, mixins and bundled Fabric modules before writing the family JAR.

## Develop exclusively on 26.3

Open the main repository in IntelliJ with JDK 25. Run the root Gradle tasks `runClient` and `build` to launch 26.3 and produce `build/libs/InventoryTweaks-1.0.0-mc26.3.jar`. In the 26.x source ZIP, the same standalone project is under `ports/mc26.3/`.

## How Fabric selects a port

The outer JAR requires the InventoryTweaks mod and includes the original port JARs as nested Fabric mods. Each port declares its supported games. Fabric selects a compatible port and its bundled libraries. That port owns the client entrypoint, mixins, Mod Menu settings and the `inventorytweaks` mod ID used by existing installations. The outer package contributes a descriptor and icon.
