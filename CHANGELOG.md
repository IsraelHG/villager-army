# Changelog

All notable changes to this project are documented here.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/).

## [Unreleased]

## [1.0.0] - 2026-12-20

First release.

### Hiring
- Soldiers for hire in villages, or anywhere with enough villagers. They turn up alone, in small
  groups, or as a squad under an NCO leader (up to Sergeant First Class). Higher ranks are rarer, cost
  more and have more health.
- Hire screen showing the soldier, class, health, attack, armor, traits, gear and price.
- Village life for soldiers for hire: strolling, visiting houses, workshops and the bell, patrolling
  the village edge, chatting, standing guard or turning in at night, and defending villagers.
- Four classes from data packs (`data/<namespace>/recruit_classes/*.json`): Soldier, Shieldman, Bowman
  and Crossbowman, each with its own gear, backpack, health bonus and price.
- Traits (Brave, Sturdy, Nimble, Hawkeyed and more) and potential in Vitality, Strength, Agility and
  Aim, graded S+ to F-.

### Commanding
- Command wheel (hold X): Movement, Stance, Combat, Formation and Logistics pages. Orders go to
  everyone, one unit type, all melee, all ranged, or one of your own groups.
- Unit types sorted from gear: Infantry, Shieldmen, Bowmen, Crossbowmen and Cavalry.
- Custom groups, up to 64, made from the wheel or with `/recruits group`.
- Orders: move here (and hold), follow, wander, hold, patrol, forward and backward, area attack,
  protect, fire at will or hold fire, shields up or down, strategic fire, formations (line, column,
  square, wedge, circle), upkeep chest, rest area and mounts.
- Stances: Passive, Defensive, Aggressive and Raid.
- Right-click a soldier to switch it between Follow, Hold and Patrol; crouch and right-click for its
  inventory.
- `/recruits <order> [unit or group]`, `/recruits group ...`, `/recruits list`, and the operator
  commands `/recruits spawn` and `/recruits rank`.

### Ranks
- Army ranks from Private (E-1) to Command Sergeant Major (E-9), with Specialist and Corporal at E-4,
  and officers from Second Lieutenant (O-1) to Colonel (O-6). Insignia over heads and on screens.
- Levels 1 to 10 within each rank, earned from kills.
- Promotion boards that weigh merit from sixteen achievements, a level at the current rank, time in
  service, time at the rank, and free places that depend on army size. A soldier in better form can
  take the rank of one in worse form. Sergeants and up can be commissioned as officers.
- Battle tracking and reports, service records, and promote and demote buttons for the commander.

### Combat
- Melee with a player's reach, full-charge swings, shields between swings, jumping crits and backing
  away from creepers.
- Bowmen and crossbowmen look for a clear shot, keep moving while shooting and back away from close
  enemies. Crossbow enchantments work.
- Soldiers can't hurt each other, and you can't hurt your own soldiers.
- Soldiers holding a post go after nearby threats and walk back afterwards.

### Movement
- Jogging and running to keep up, gap jumping, ladder and vine climbing, and single file through
  doors, narrow bridges and stairs, by rank.

### Gear and supplies
- Soldiers eat like players, carry a backpack, and their gear wears and mends.
- Food and arrows even out across a group; plain arrows are used first.
- Quiver slot for bowmen and crossbowmen, reloading from the pack.
- Weapons and armor move up the ranks by quality, so the highest rank gets the best. Gear you put on
  a soldier stays on it.
- Spare gear goes to you, or onto the ground if you have no room.
- Soldiers draw a spare when a weapon breaks and check loot chests for a better one.

### Dialogue
- Over 2,200 lines: everyday remarks, conversations by rank, leadership lines, arrivals, reports after
  fights you missed, bragging, and comments on shared food, arrows and gear. Speech bubbles and chat,
  configurable with `speechBubbles`, `speechInChat` and `chatterSeconds`.
