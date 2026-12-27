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
| `alwaysShowNames` | true | Name and insignia over every soldier you can see. When off, the name only shows while you look at it |
| `speechBubbles` | true | Speech bubbles above their heads |
| `smallTalkInChat` | false | Everything NCOs and officers say near you also goes to chat. Alerts always do |
| `battleReports` | true | A short report after each battle |
| `chatterSeconds` | 120 | Seconds between idle remarks. 0 turns them off |

### combat

| Option | Default | What it does |
|---|---|---|
| `creditKillsToOwner` | true | Soldiers' kills count as yours, so they drop XP and player-only loot |
| `friendlyFire` | false | Lets soldiers' arrows hurt you |
| `shieldBlockChance` | 35 | Chance (in percent) that a soldier with a shield blocks a melee hit from the front |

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
| `leaderBonds` | true | Soldiers fight better near a leader they have served under for a while |

### supply

| Option | Default | What it does |
|---|---|---|
| `range` | 64 | How far a soldier goes to an upkeep chest or armory |
| `upkeepFood` | 64 | Meals a soldier on supply duty keeps in each upkeep chest |
| `upkeepArrows` | 128 | Arrows it keeps in each upkeep chest |
| `armoryStock` | 2 | Pieces of each kind of gear it keeps in each armory |
| `supplyDutyRange` | 128 | How far from its post it works |
| `foodShareMargin` | 8 | How many more meals than a comrade a soldier carries before it shares them. It only does if it can hand over at least half of this |
| `foodShareWait` | 120 | Seconds before two soldiers who shared food do so again |

### leveling

| Option | Default | What it does |
|---|---|---|
| `xpMultiplier` | 1.0 | How much XP soldiers get. 2 is twice as much |
| `healthPerLevel` | 1.0 | Health each level adds with average Vitality (2 is a heart) |
| `rankHealthPercent` | 4.0 | How much more of its health each rank adds, in percent |
| `rankDamage` | 0.25 | Damage each rank adds |
| `rankArmorPercent` | 4.0 | How much more each rank gets out of the armor it wears, in percent |
| `rankKnockbackPercent` | 2.0 | Knockback resistance each rank adds, in percent |
| `classBonuses` | true | Classes get better at their own trade with every rank |

Soldiers you already have follow these as soon as their chunk loads again.

### wounded

| Option | Default | What it does |
|---|---|---|
| `enabled` | true | Hired soldiers go down wounded instead of dying. Off, they die straight away |
| `bleedOutSeconds` | 120 | How long a wounded soldier has. Going down again within 10 minutes halves it |
| `soldiersGiveFirstAid` | true | Soldiers who aren't Medics help too, once the fighting is over |

## Making your own recruit classes

Drop a JSON file into `data/<namespace>/recruit_classes/` in a data pack:

```json
{
  "weight": 5,
  "cost": 12,
  "health_bonus": 6,
  "rank_bonus": { "knockback_resistance": 2, "armor": 1 },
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
than one item, one gets picked at random.

`rank_bonus` is what the class gets better at with every rank, and you can leave it out. There's `attack_speed`,
`knockback_resistance`, `armor`, `accuracy`, `draw_speed` (bows and crossbows) and `healing`, all in percent, and
`toughness` in points. Some mods that change how armor works ignore toughness, so I'd go for `armor`.

Add
`"specialty": "medic"` (or any other specialty) for a class that comes already trained. To give the class a name, add
`recruit_class.<namespace>.<file name>` to `assets/<namespace>/lang/en_us.json`.
