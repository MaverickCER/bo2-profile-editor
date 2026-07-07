# Borderlands 2 Profile Editor

![CI Build](https://github.com/swimmesberger/bo2-profile-editor/workflows/CI%20Build/badge.svg)

Edit your Borderlands 2 profile — Golden Keys, Badass Rank, combat stats, all customizations, and more.

---

## Getting Started

### macOS

1. Download `BL2ProfileEditor-macos-arm64.zip` (Apple Silicon) or `BL2ProfileEditor-macos-x64.zip` (Intel) from the [Releases](../../releases) page.
2. Unzip it and double-click `BL2ProfileEditor.app`.
3. **First time only:** if macOS says the app can't be opened, right-click it → **Open** → **Open**.

A Terminal window opens showing your current profile stats. Type commands directly in that window.

### Windows

1. Download `bl2-windows-x64.exe` from the [Releases](../../releases) page.
2. Open a Command Prompt in the same folder and run:
   ```cmd
   bl2-windows-x64.exe get
   ```
   Optionally rename it to `bl2.exe` for shorter commands.

### Linux

1. Download `bl2-linux-x64-bin` from the [Releases](../../releases) page.
2. Make it executable and run it:
   ```bash
   chmod +x bl2-linux-x64-bin
   ./bl2-linux-x64-bin get
   ```

---

## What You'll See

When the app opens (or you run `bl2 get`), it shows your active profile:

```
============================================
   Borderlands 2 Profile Editor
============================================

Profile: 76561199125000821

GOLDEN_KEYS             = 52
BADASS_RANK             = 1,315
BADASS_TOKENS           = 10
MAXIMUM_HEALTH          = 0.0
SHIELD_CAPACITY         = 0.0
...
ALL_CUSTOMIZATIONS      = false

--------------------------------------------
Commands:
  bl2 backup                        back up your profile (do this first!)
  bl2 undo                          restore the latest backup
  bl2 get                           show all profile values
  bl2 set GOLDEN_KEYS max           change values ('bl2 set all max' maxes everything)
  bl2 change-profile                switch Steam profile
  bl2 convert                       profile.bin <-> JSON (advanced)

Claptrap's Stash (Gibbed codes):
  bl2 stash list                    show every slot and its code
  bl2 stash get <slot>              print one slot's code
  bl2 stash set <slot> 'BL2(...)'   put a code into a slot
  bl2 stash add 'BL2(...)'          add a code to the first empty slot
  bl2 stash clear <slot>            empty a slot
  bl2 stash inspect <slot|code>     decode an item: level, parts, manufacturer
  bl2 stash edit <slot|code> ...    change an item's level or swap parts
  bl2 stash create ...              build a new item from asset names
  bl2 stash assets <library> ...    search usable asset names

Run any command with --help for details.
Type 'exit' to close this window.
--------------------------------------------

Always run bl2 backup before editing.
```

`bl2 change-profile` only appears when more than one profile is detected.

---

## Commands

All examples use `bl2`. On macOS this is already on your PATH inside the Terminal window that opens from the app.

---

### Backup and restore

**Always create a backup before editing:**

```bash
bl2 backup
```

Creates a timestamped copy of your profile next to `profile.bin` (e.g. `profile.bin.1718650000000`) and prints the full path.

**Undo the last change:**

```bash
bl2 undo
```

Restores the most recent backup created by `bl2 backup`. Prints the date the backup was made so you know exactly what you're restoring.

---

### Read your profile

```bash
# Print all values for the active profile
bl2 get

# Print specific values only
bl2 get GOLDEN_KEYS BADASS_RANK
```

---

### Set values

`set` shows a before → after diff for every value that changed. Only changed values are printed; if nothing changed it says so.

Set a single stat:

```bash
bl2 set GOLDEN_KEYS 255
bl2 set GOLDEN_KEYS max
# Output:
# GOLDEN_KEYS  52 → 255
```

Set multiple stats in one write:

```bash
bl2 set GOLDEN_KEYS max BADASS_RANK max BADASS_TOKENS max
```

Set **everything** to the maximum safe value:

```bash
bl2 set all max
```

---

### Switch active profile

When you have multiple Steam accounts the editor will ask you to choose at first launch and remember your choice. The selection prompt shows Golden Keys and Badass Rank for each account so you can tell them apart:

```
  [1] 76561199125000821  —  Keys: 201  Rank: 36,150,155
  [2] 76561199125000822  —  Keys: 0    Rank: 1,200
```

To switch at any time:

```bash
# List all detected profiles and choose interactively
bl2 change-profile

# Switch by Steam ID
bl2 change-profile 76561199125000821

# Switch by providing a folder path directly
bl2 change-profile "/path/to/SaveData/76561199125000821"

# Switch by providing a direct path to profile.bin
bl2 change-profile "/path/to/profile.bin"
```

After switching, the editor immediately displays the new profile's stats.

---

### Point to a specific profile.bin

Use `-f` to bypass auto-detection entirely:

```bash
bl2 get -f /path/to/profile.bin
bl2 set -f /path/to/profile.bin GOLDEN_KEYS max
bl2 backup -f /path/to/profile.bin
```

---

### Claptrap's Stash — move items with Gibbed codes

The four stash slots you unlock in Claptrap's place are stored in your profile, so the editor can read and write them. Items travel as **Gibbed codes** — the `BL2(...)` strings used by Gibbed's save editor and sites like Lootlemon — which means you can copy items in and out of your stash as text.

```bash
# Show every stash slot and its code
bl2 stash list

# Print the code for one slot / put a code into a slot
bl2 stash get 1
bl2 stash set 1 "BL2(BwAAAADw4wATEVSgoxBarQGEBMQHRFXE/////////z9VxP9/WcQ=)"

# Add to the first empty slot / empty a slot
bl2 stash add "BL2(...)"
bl2 stash clear 1
```

**See what an item actually is** — works on a slot number or a pasted code:

```bash
bl2 stash inspect 1
bl2 stash inspect "BL2(...)"
```

```
Kind:          Weapon
Level:         90  (game stage 90)
Type:          GD_Weap_SMG.A_Weapons.WT_SMG_Bandit
Balance:       GD_Orchid_RaidWeapons.SMG.Tattler.Orchid_Seraph_Tattler_Balance
Manufacturer:  GD_Manufacturers.Manufacturers.Bandit
...
Parts:
  body         GD_Weap_SMG.Body.SMG_Body_Bandit_VarC
  grip         GD_Weap_SMG.Grip.SMG_Grip_Bandit
  ...
Code:          BL2(hwAAAABpwgFA6AAAA6HVxmIhwVIBEAELC5YHLBJY/v+7AYTBMgHw)
```

**Edit an item** — change the level, swap parts, or reroll anything. Editing a slot writes the change back; editing a pasted code just prints the new code:

```bash
# Level a slot's item to 90 (OP10)
bl2 stash edit 1 --level 90

# Swap a part, or remove one with 'none'
bl2 stash edit 1 --part barrel=GD_Weap_SMG.Barrel.SMG_Barrel_Dahl
bl2 stash edit 1 --part accessory1=none

# Rework a code without touching your profile
bl2 stash edit "BL2(...)" --level 90
```

**Create an item from scratch** — weapons, shields, class mods, relics, grenade mods. By default it prints the code; add `--slot N` or `--add` to also put it in the stash:

```bash
bl2 stash create \
  --type GD_Weap_SMG.A_Weapons.WT_SMG_Dahl \
  --balance GD_Weap_SMG.A_Weapons_Legendary.SMG_Dahl_5_Emperor \
  --manufacturer GD_Manufacturers.Manufacturers.Dahl \
  --level 90 \
  --part body=GD_Weap_SMG.Body.SMG_Body_Dahl \
  --add
```

Weapon part slots are `body, grip, barrel, sight, stock, element, accessory1, accessory2, material, prefix, title`; other items use `alpha`–`theta` plus `material, prefix, title`. Slots you don't specify stay empty.

Some code generators and forum pastes produce codes whose two checksum bytes are wrong — the item data itself is fine, but the game would silently delete the item on load. `stash set`, `stash add`, `stash edit` and `stash inspect` all detect this automatically and fix the checksum for you, printing a warning when they do — no separate step needed.

**Find valid asset names** with a case-insensitive search across the base game and all DLCs. The filter is a list of words — every word must appear somewhere in the asset path, and underscores count as word separators, so `shield body` (or `Shield_Body`) finds `GD_Shields.Body.Body5_Maliwan` as well as DLC parts that literally contain "Shield_Body":

```bash
bl2 stash assets balances Emperor
bl2 stash assets item-parts shield body
bl2 stash assets weapon-parts SMG_Barrel
bl2 stash assets manufacturers
```

Libraries: `weapon-types`, `item-types`, `weapon-parts`, `item-parts`, `manufacturers`, `balances`. DLC items are handled automatically — the editor refuses combinations that mix parts from two different DLCs, since the game cannot store them in one item.

---

## All Values You Can Get or Set

### Keys, Rank, and Customizations

| Value Type | What It Does | Type | `max` value |
|---|---|---|---|
| `GOLDEN_KEYS` | Golden Keys in your Shift menu | number | `255` |
| `BADASS_RANK` | Total Badass Rank on your profile | number | `2,000,000,000` |
| `BADASS_TOKENS` | Unspent Badass Tokens | number | `500` |
| `ALL_CUSTOMIZATIONS` | Unlock every skin, head, and customization | `true` / `false` | `true` |

### Badass Stat Bonuses

| Value Type | What It Does | `max` value |
|---|---|---|
| `MAXIMUM_HEALTH` | Bonus health | `9,975,792.3` |
| `SHIELD_CAPACITY` | Bonus shield capacity | `9,975,792.3` |
| `SHIELD_RECHARGE_DELAY` | Reduced shield recharge delay | `9,975,792.3` |
| `SHIELD_RECHARGE_RATE` | Bonus shield recharge rate | `9,975,792.3` |
| `MELEE_DAMAGE` | Bonus melee damage | `9,975,792.3` |
| `GRENADE_DAMAGE` | Bonus grenade damage | `9,975,792.3` |
| `GUN_ACCURACY` | Bonus gun accuracy | `9,975,792.3` |
| `GUN_DAMAGE` | Bonus gun damage | `9,975,792.3` |
| `FIRE_RATE` | Bonus fire rate | `9,975,792.3` |
| `RECOIL_REDUCTION` | Reduced recoil | `9,975,792.3` |
| `RELOAD_SPEED` | Bonus reload speed | `9,975,792.3` |
| `ELEMENTAL_EFFECT_CHANCE` | Bonus elemental effect chance | `9,975,792.3` |
| `ELEMENTAL_EFFECT_DAMAGE` | Bonus elemental effect damage | `9,975,792.3` |
| `CRITICAL_HIT_DAMAGE` | Bonus critical hit damage | `9,975,792.3` |

---

## Where Is My profile.bin?

The editor searches all of the following locations automatically. You only need to use `-f` or `change-profile` if your save is somewhere non-standard.

### macOS

| Launcher | Path |
|---|---|
| Steam | `~/Library/Application Support/Borderlands 2/WillowGame/SaveData/<SteamID>/profile.bin` |

### Windows

Steam, Epic Games, and GOG all write saves to the same Documents path.

| Launcher | Path |
|---|---|
| Steam / Epic / GOG | `%USERPROFILE%\Documents\My Games\Borderlands 2\WillowGame\SaveData\<SteamID>\profile.bin` |
| OneDrive-redirected Documents | `%OneDrive%\Documents\My Games\Borderlands 2\WillowGame\SaveData\<SteamID>\profile.bin` |

### Linux (Steam/Proton)

BL2 has no native Linux build; it runs via Proton. The editor checks all common Steam installation methods:

| Installation | Path |
|---|---|
| Standard Steam | `~/.local/share/Steam/steamapps/compatdata/49520/pfx/.../SaveData/<SteamID>/profile.bin` |
| Flatpak Steam | `~/.var/app/com.valvesoftware.Steam/.local/share/Steam/steamapps/compatdata/49520/pfx/.../SaveData/<SteamID>/profile.bin` |
| Snap Steam | `~/snap/steam/common/.local/share/Steam/steamapps/compatdata/49520/pfx/.../SaveData/<SteamID>/profile.bin` |

`<SteamID>` is the long number in your save folder name (e.g. `76561199125000821`).

---

## Settings file

The editor saves your active profile choice to a settings file so it's remembered across runs:

| Platform | Location |
|---|---|
| macOS | `~/Library/Application Support/bl2-profile-editor/bl2.config` |
| Windows | `%APPDATA%\bl2-profile-editor\bl2.config` |
| Linux | `~/.config/bl2-profile-editor/bl2.config` |

Run `bl2 change-profile` to update it.

---

## Troubleshooting

### macOS: "app cannot be opened because it is from an unidentified developer"

Right-click `BL2ProfileEditor.app` → **Open** → **Open**. You only need to do this once.

### The editor can't find my profile.bin

If auto-detection fails, point directly at the file:

```bash
bl2 get -f "/path/to/SaveData/76561199125000821/profile.bin"
```

Or run `bl2 change-profile` to pick from all detected folders.

### Advanced: Convert profile to JSON

```bash
# Export to JSON
bl2 convert profile.bin -of JSON_DATA -o profile.json

# Import back from JSON
bl2 convert profile.json -if JSON_DATA -of COMPRESSED_LZO -o profile.bin
```

---

## Changes in v1.1.0

- **Native binary distribution** — no Java install required, near-instant startup
- **macOS:** distributed as `BL2ProfileEditor.app` (drag to Applications, double-click to launch)
- **`backup` command** — create a timestamped checkpoint before editing; `undo` restores the most recent one
- **`set` shows a before → after diff** — only changed values are printed
- **`get` shows which profile is active** — the Steam ID appears above the stats
- **Formatted numbers** — large values display with commas (`36,150,155` not `36150155`)
- **Profile selection shows quick stats** — Golden Keys and Badass Rank shown per account when multiple profiles are detected
- **Multi-launcher detection** — auto-detects saves from Steam, Epic, GOG on Windows; standard, Flatpak, and Snap Steam on Linux
- **`change-profile`** replaces `change-folder`; accepts a Steam ID, folder path, or direct path to `profile.bin`
- **`get`** with no arguments prints all stats; one or more type names prints only those
- **`set`** supports multiple `TYPE value` pairs in one write; use `set all max` to set everything at once
- **Breaking:** `-f`/`--file` flag replaces the old positional file argument on `get` and `set`
