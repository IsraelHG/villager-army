# Villager Army

A Forge mod for Minecraft 1.20.1 where you hire soldiers in villages with emeralds and lead them
as your own army. They wear armor, fight with swords, shields, bows and crossbows, earn Army ranks,
and take your orders through a command wheel.

I play a lot of modded medieval packs and always wanted an army that felt like real soldiers
instead of pets, so I started building one. It's still young, so expect a few bugs and expect
things to change between versions.

It only needs Forge. If you also have a mod with quivers or a performance mod like ServerCore, it
works with them, but nothing depends on them.

## Installing

1. Install [Minecraft Forge](https://files.minecraftforge.net/) for Minecraft 1.20.1 (47 or newer).
2. Download the jar from [Releases](https://github.com/IsraelHG/villager-army/releases).
3. Put it in your `mods` folder. It's needed on both the client and the server.

## Getting started

1. Find a village. Soldiers for hire live there alongside the villagers.
2. Right-click one to open the hire screen, check its stats and price, and hire it for emeralds.
3. Your soldier follows you. Look at a spot or a mob, hold X, and let go over an order.
4. Crouch and right-click a soldier to give it armor, weapons, food and arrows.
5. Once a soldier makes Private First Class, press the button left of the XP bar on its screen to
   choose a specialty and skills for it.
6. To guard a town, craft Patrol Orders, record a walk around it, and right-click a soldier with them.
7. To keep a base fed and armed, mark a chest with Upkeep on the wheel's Logistics page, place an
   Armory, and put a soldier on Supply duty.
8. When a soldier goes down, hold right-click on it to patch it up, or bring a Medic along who'll do it.
9. Press ; to see your whole army in a list: how everyone is doing, what they carry and what they need.

## What's in it

- Soldiers worth picking. Each one has its own trait and its own potential in health, strength,
  speed and aim, so it pays to look around a village before you spend your emeralds.
- Bodyguards for anyone. Look at a player, a villager or any other mob, and your soldiers go with it and keep it safe.
- Levels with no end. A soldier keeps its level for life and gets tougher with every one.
- A command wheel. Move, hold, follow, attack, form up, change stance. Give an order to everyone,
  to one kind of soldier, to a group you made, or to one leader's unit.
- Real ranks. Private to General, with warrant officers in between. Promotion is slow and has to
  be earned in battle.
- A chain of command. Soldiers sort themselves into fire teams, squads and platoons, or you pick who
  serves under each leader. Leaders pass your orders on.
- Your whole army on one screen. Live stats, gear, supplies, skills and careers, sorted and filtered however you
  like, with a mark on everyone who needs you.
- Buffs you can look up. Every soldier has a list of what makes it stronger, where that comes from, and what
  it's missing out on.
- Wounded, not dead. A soldier that falls can be dragged out and patched up by a Medic, a comrade or
  you, if somebody gets there in time.
- Specialties. Eight of them, from Medic to Engineer, with 24 skills to choose from.
- Patrol routes. Walk a route once and your soldiers walk it the way you did.
- Supplies that run themselves. Shared food and arrow chests, armories for gear, and soldiers who
  keep them all stocked and put back what they don't need. Every post uses its own chest.
- Soldiers who look after each other. They share food and arrows, and pass better weapons and
  armor up the ranks.
- Something to say. Over 2,600 lines of dialogue that change with rank and with what's going on.

## Guides

| Guide | What's in it |
|---|---|
| [Soldiers](docs/soldiers.md) | Hiring, classes, traits, gear, sharing, fighting, dialogue |
| [Orders and movement](docs/orders.md) | The command wheel, stances, groups, formations, how soldiers get around |
| [The army list](docs/army-list.md) | Your whole army on one screen, what it shows and what you can do from it |
| [Patrol routes](docs/patrols.md) | Recording a route, waypoints, guard posts and shifts |
| [Ranks and promotions](docs/ranks.md) | Every rank and what it takes, specialties, the chain of command, merit |
| [Wounded and Medics](docs/wounded.md) | Going down, first aid, Medics and bandages |
| [Supplies](docs/supplies.md) | Upkeep chests, armories and supply duty |
| [Configuration](docs/configuration.md) | Every config option, and adding your own classes |
| [Design notes](docs/design-notes.md) | Why things work the way they do |

What changed in each version is in the [changelog](CHANGELOG.md).

## Commands

| Command | What it does |
|---|---|
| `/recruits <order> [unit]` | Gives any order from the wheel, like `/recruits follow`, `/recruits hold bowmen`, `/recruits follow melee` or `/recruits follow "Night Watch"` |
| `/recruits group create <name>` | Makes a group |
| `/recruits group add <group>` / `remove` | Puts the soldier you're looking at in a group, or takes it out |
| `/recruits group rename <group> <name>` / `delete <group>` | Renames or deletes a group (its soldiers stay in your army) |
| `/recruits group list` | Lists your groups and how many of each are nearby |
| `/recruits list` | Lists your recruits nearby with their health, food and orders |
| `/recruits supplies` | Lists your upkeep chests and armories in this dimension, where they are and what's in them |
| `/recruits units` | Shows your chain of command: every leader, its unit and the soldiers under it |
| `/recruits spawn <class> [count] [hired]` | Operators only. Spawns recruits, like `/recruits spawn villagerarmy:bowman 3 true` |
| `/recruits rank <rank>` | Operators only. Sets the rank of the recruit you're looking at, like `/recruits rank sergeant` |

## Building it yourself

You'll need JDK 17.

```
./gradlew build              # the jar ends up in build/libs
./gradlew runClient          # launches a dev client to test in
./gradlew runGameTestServer  # runs the in-game tests
```

## Releasing (notes for myself)

1. Bump `mod_version` in `gradle.properties`, add a section to `CHANGELOG.md` and update `update.json`.
2. Tag it: `git tag v1.0.0` then `git push origin v1.0.0`.
3. The release workflow builds and tests it, then attaches the jar to a GitHub release. The
   Modrinth and CurseForge steps are in `.github/workflows/release.yml`.

## Credits

Made by IsraelHG. The idea came from playing *Villager Recruits* by talhanation. Everything in this
repo is my own code and assets.

## License

[MIT](LICENSE)
