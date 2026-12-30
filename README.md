<h1 align="center"><a href="https://www.curseforge.com/minecraft/mc-mods/pack-updates"><img src="media/banner.png" alt="Pack Updates"></a></h1>

<p align="center">For modpack authors. Tells players when a newer version of your pack is out, and where to get it.</p>

<p align="center">
<a href="https://www.curseforge.com/minecraft/mc-mods/pack-updates"><img src="https://img.shields.io/curseforge/dt/1855776?style=flat-square&label=downloads&labelColor=0f1113&color=C9A800" alt="Downloads on CurseForge"></a>
<a href="https://www.curseforge.com/minecraft/mc-mods/pack-updates/files"><img src="https://img.shields.io/badge/Minecraft-26.4.1-C9A800?style=flat-square&labelColor=0f1113" alt="Minecraft 26.4.1"></a>
<a href="LICENSE"><img src="https://img.shields.io/badge/licence-MIT-C9A800?style=flat-square&labelColor=0f1113" alt="MIT licence"></a>
<a href="https://discord.gg/2vVK69Byt2"><img src="https://img.shields.io/badge/Discord-join-C9A800?style=flat-square&labelColor=0f1113" alt="Join the Discord"></a>
</p>

## What you get

- An `Update available` button in the top left of the title screen. It opens the download page, after asking.
- One chat line with a link, the first time the player is in a world after the update was found.

  ![The chat line](media/chat-line.png)

- Checks Modrinth, CurseForge, or a small text or JSON file you host. CurseForge needs no API key.
- Understands version numbers: `1.10.0` is newer than `1.9.2`, and `2.1.5b` is newer than `2.1.5`.
- One check per launch, in the background. It sends no player data. Without a connection nothing is shown.

## Setting it up in a pack

1. Add the jar and start the game once. The mod writes `config/packupdates.json`.
2. Set `currentVersion` and one source:
   - Modrinth: `modrinthProject`.
   - CurseForge: `source` to `"curseforge"`, and `curseforgeProject`.
   - Your own file: `source` to `"url"`, and `versionUrl`.
3. Ship the config in the pack, and raise `currentVersion` in every release.

## Config

Edit `config/packupdates.json`, then restart the game. If the file cannot be read, or a setting the check needs is missing or wrong, the check is off for that launch and the log says why. An empty `modrinthProject` gives no warning, because that is how the file is first written.

| Option | Default | What it does |
| --- | --- | --- |
| `enabled` | `true` | Master switch. |
| `currentVersion` | `"1.0.0"` | The version this copy of the pack is. Raise it in every release. |
| `packName` | `""` | Name used in the chat line. Empty means "the modpack". |
| `source` | `"modrinth"` | Where to look: `modrinth`, `curseforge` or `url`. |
| `modrinthProject` | `""` | Slug or id of the pack on Modrinth. |
| `curseforgeProject` | `""` | Slug or project id of the pack on CurseForge. |
| `versionPattern` | `""` | CurseForge only: a regular expression that finds the version in the file name, 200 characters at most. If it has a group, the first group is the version. Empty means the built-in rule below. |
| `versionUrl` | `""` | Address of your own version file. Has to start with `http://` or `https://`. |
| `downloadUrl` | `""` | Page the button and the chat link open. Empty means the pack's page on Modrinth or CurseForge. If there is no page, the button is greyed out and the chat line has no link. |
| `includeBeta` | `false` | Modrinth and CurseForge: also count beta and alpha versions. |
| `showOnTitleScreen` | `true` | The button on the title screen. |
| `chatOnJoin` | `true` | The chat line. |
| `timeoutSeconds` | `10` | How long to wait for an answer, from 1 to 60. |

<details>
<summary><b>How the newest version is found</b></summary>

**Modrinth and CurseForge.** The file uploaded last counts, whatever Minecraft version it is for.

**CurseForge file names.** The version is the last number in the file's display name that is not one of the Minecraft versions the file is marked for, so `My Pack 1.21.1 - v1.5.0` gives `1.5.0`. If the display name holds none, the real file name is tried. Set `versionPattern` if your names do not fit. If a project is new to cfwidget the mod waits and asks again, up to three times.

**Your own file.** Either text with the version on the first line, or JSON:

    {"version": "1.5.0", "url": "https://example.com/my-pack"}

`url` is optional. If it is there, it is used instead of `downloadUrl`.

**Comparing.** Versions are compared part by part. `1.2` equals `1.2.0`, a leading `v` is ignored, and `alpha`, `beta`, `pre`, `rc`, `snapshot` and `dev` come before the plain version. If either version has no number in it, any difference counts as an update.

</details>

## Download

Get it from [CurseForge](https://www.curseforge.com/minecraft/mc-mods/pack-updates/files). It is client-side only. No other mods are needed.

| Minecraft | Fabric | NeoForge | Forge |
| --- | :---: | :---: | :---: |
| 26.4.1 | Yes | Yes | |
| 26.4 | Yes | Yes | |
| 26.3 | Yes | Yes | Yes |
| 26.2 | Yes | Yes | Yes |
| 26.1.2 | Yes | Yes | Yes |
| 1.21.1 | Yes | Yes | Yes |

This repository holds the source of the 26.4.1 jars, version 1.0.0.

## Building

Needs JDK 25. The Minecraft and NeoForge versions are set in `gradle.properties`.

    ./gradlew build
    ./gradlew -p ports/26.4.1-fabric build

The jars are written to `build/libs` and `ports/26.4.1-fabric/build/libs`.

## Licence

[MIT](LICENSE). Use it in any modpack.
