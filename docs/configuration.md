# Configuration

Everything is in `config/villagerarmy-common.toml`. The file explains each option too.

### hiring

| Option | Default | What it does |
|---|---|---|
| `costPerFourRecruits` | 1 | Extra emeralds on every price for each 4 soldiers you already lead |
| `maxRecruitsPerPlayer` | 50 | The most soldiers one player can lead. Raise it if you want to see a General |

### spawning

| Option | Default | What it does |
|---|---|---|
| `enabled` | true | Soldiers for hire appear in villages |
| `intervalTicks` | 1200 | Ticks between attempts near each player (20 is a second) |
| `chance` | 0.5 | Chance that an attempt adds a soldier, if the village has room |
| `minVillagers` | 6 | Villagers needed before a place counts as a village |
| `villagersPerRecruit` | 3 | One soldier for hire per this many villagers |
| `maxPerVillage` | 4 | The most soldiers for hire in one village |
| `villageRadius` | 48 | How far around the village center villagers and soldiers are counted |

### movement

| Option | Default | What it does |
|---|---|---|
| `roamRadius` | 6 | Size of the loop soldiers walk around you while you stand still |
| `patrolRadius` | 10 | Size of the loop for Patrol the area |
| `leashDistance` | 24 | How far a soldier chases an enemy before giving up |
| `holdRange` | 16 | How far a soldier holding a post goes after threats |
| `keepSoldiersActive` | true | Stops performance mods like ServerCore from slowing down soldiers far from you |

### recruits

| Option | Default | What it does |
|---|---|---|
| `ownerTitle` | Commander | What soldiers call you |
| `speechBubbles` | true | Speech bubbles above their heads |
| `speechInChat` | true | NCOs also speak in chat. Alerts always do |
| `battleReports` | true | A short report after each battle |
| `chatterSeconds` | 120 | Seconds between idle remarks. 0 turns them off |

### combat

| Option | Default | What it does |
|---|---|---|
| `creditKillsToOwner` | true | Soldiers' kills count as yours, so they drop XP and player-only loot |
| `friendlyFire` | false | Lets soldiers' arrows hurt you |

### commands

| Option | Default | What it does |
|---|---|---|
| `commandRadius` | 96 | How far away soldiers hear your orders |
| `followRadius` | 192 | How far away they hear Follow me, so you can call in soldiers you left behind |

### promotion

| Option | Default | What it does |
|---|---|---|
| `achievementWeights` | see the file | Merit for each achievement |
| `promotionsNeedApproval` | false | Every promotion waits for you |
| `seniorPromotionsNeedApproval` | true | Sergeant First Class and up, warrants and commissions wait for you |
| `warrantOfficers` | true | Soldiers can be appointed warrant officers |
| `requireBattles` | true | Ranks need battles fought |
| `requireTraining` | true | Every skill slot has to be filled |
| `requireLeadership` | true | Leadership ranks need days spent leading |
| `requireAwards` | true | Higher ranks need battle awards |
| `requireDangerousKills` | true | Senior ranks need dangerous enemies killed |
| `requireRecentForm` | true | Merit has to have been earned lately |
| `requireCleanRecord` | true | No recent demotion, or losses under its command |

### army

| Option | Default | What it does |
|---|---|---|
| `orderRelay` | true | Leaders pass your orders to soldiers out of your range |
| `rankAbilities` | true | Ranks give bonuses to the soldiers under them |

### supply

| Option | Default | What it does |
|---|---|---|
| `range` | 64 | How far a soldier goes to an upkeep chest or armory |
| `upkeepFood` | 64 | Meals a soldier on supply duty keeps in each upkeep chest |
| `upkeepArrows` | 128 | Arrows it keeps in each upkeep chest |
| `armoryStock` | 2 | Pieces of each kind of gear it keeps in each armory |
| `supplyDutyRange` | 128 | How far from its post it works |

## Making your own recruit classes

Drop a JSON file into `data/<namespace>/recruit_classes/` in a data pack:

```json
{
  "weight": 5,
  "cost": 12,
  "health_bonus": 6,
  "equipment": {
    "mainhand": ["minecraft:iron_sword"],
    "offhand": ["minecraft:shield"],
    "head": ["minecraft:iron_helmet"],
    "chest": ["minecraft:iron_chestplate"]
  },
  "backpack": [{ "item": "minecraft:bread", "count": 8 }]
}
```

`weight` is how often the class shows up in villages compared to the others. If a slot lists more
than one item, one gets picked at random. To give the class a name, add
`recruit_class.<namespace>.<file name>` to `assets/<namespace>/lang/en_us.json`.
