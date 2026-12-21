# Villager Army

A Forge mod for Minecraft 1.20.1 where you hire soldiers in villages with emeralds and lead them
as your own army. They wear armor, fight with swords, shields, bows and crossbows, level up, earn
Army ranks, and take your orders through a command wheel.

I play a lot of modded medieval packs and always wanted an army that felt like real soldiers
instead of pets, so I started building one. This is the first release, so expect a few bugs and
expect things to change between versions.

## Installing

1. Install [Minecraft Forge](https://files.minecraftforge.net/) for Minecraft 1.20.1 (47 or newer).
2. Download the jar from [Releases](https://github.com/IsraelHG/villager-army/releases).
3. Put it in your `mods` folder. It's needed on both the client and the server.

## Getting started

1. Find a village. Soldiers for hire live there alongside the villagers.
2. Right-click one to open the hire screen, check its stats and price, and hire it for emeralds.
3. Your soldier follows you. Look at a spot or a mob, hold X, and let go over an order.
4. Crouch and right-click a soldier to give it armor, weapons, food and arrows.

## Features

- Soldiers for hire in villages, including ones you build yourself. Bigger villages have more of
  them. They turn up alone, in pairs and threes, or as a squad under a corporal or sergeant; the
  higher the rank, the rarer (and pricier) the soldier. Regular villagers are left alone.
- Village soldiers live in the village. They stroll around, drop in at houses, workshops and the
  bell, patrol the edge of town, chat with villagers and each other, and stand guard or turn in at
  night. They fight off monsters and go after anyone who attacks a villager.
- Four classes to start with: Soldier, Shieldman, Bowman and Crossbowman. Each one has its own gear
  and price. Classes come from data packs, so you can add your own (see below).
- Command wheel. Look at a spot or a mob first, then hold X. The pointer starts in the middle: move it toward a
  command and let go of X to give it. Let go without pointing at anything and the wheel stays open
  for clicking. Pages are tabs along the top (or
  scroll), and the wheel shows what the order will target. Along the bottom you pick who listens:
  everyone, one unit type, all melee, all ranged, or one of your own groups (digits pick them too).

  | Page | Orders |
  |---|---|
  | Movement | Move here, Follow me, Wander, Hold position, Forward, Backward, Back to position, Patrol the area, Roam when idle |
  | Stance | Passive, Defensive, Aggressive, Raid (see below) |
  | Combat | Attack, Forget targets, Protect, Fire at will, Hold fire, Shields up/down, Strategic fire |
  | Formation | Loose, Line, Column, Square, Wedge, Circle |
  | Logistics | Upkeep chest, Rest area, Mount, Dismount, Back to mount |

- Right-click one of your recruits to switch it between Follow, Hold and Patrol. It answers you
  in chat, whatever its rank. Crouch + right-click opens its inventory.
- One side. Soldiers never hurt each other, hired or not and whoever they serve, and you can't hurt
  your own soldiers by accident: swings, sweeps and arrows pass them by.
- Every recruit is a little different. Each is born with a trait, like Brave or Nimble, and a potential
  in Vitality, Strength, Agility and Aim that adds health, damage, speed and accuracy. Each potential
  is graded from S+ down to F- (S, A, B, C, D and F, each with a plus and a minus). An S+ turns up in
  about one stat in thirty, so it's worth checking a few before you pay.
- Unit types. Recruits sort themselves into Infantry, Shieldmen, Bowmen, Crossbowmen
  and Cavalry by their gear, so you can order just your archers, or just your riders.
- Four stances:
  - Passive: never attack anything, even when hit.
  - Defensive: only fight when you or they get attacked.
  - Aggressive: attack any threat on sight (hostile mobs, or anything after you or your army) and join your fights.
  - Raid: attack every living thing in sight that isn't on your side, villagers included.
- Recruits work a lot like players. Mending repairs their gear,
  Looting works on their kills, they carry a backpack, eat like you do (never mid-fight, never on a full hunger bar, and a bite after a fight to heal;
  better food heals more, and saturation heals fast), get hungry from running and jumping, and
  their armor and weapons wear down over time.
- They only pick up what's useful: good food (never rotten flesh, spider eyes and the like), arrows,
  weapons, and armor that they or a comrade nearby would wear. Blocks and other loot stay on the
  ground. With a full pack, a better weapon takes the place of the weakest (or most worn) one.
- Gear nobody has room for comes to you. A soldier with a full pack hands the leftover weapon or
  armor to you if you're within 24 blocks and have room ("Pack's full. This one's yours now."). If
  you don't, it's thrown on the ground, and no soldier picks it up again.
- Levels, earned within each rank. Every soldier starts at level 1 and gains XP from its own kills:
  tougher enemies are worth more (a zombie about 9, an enderman 17, a ravager 37, a warden over 150,
  animals 1). Each level adds half a point of health and 2% damage, up to level 10. A promotion
  starts the levels again at 1, and higher ranks level up slower: each level costs half as much
  again per rank above Private.
- Formations put the right soldiers up front: fighters first, the highest rank in the middle of the
  front rank, then the most health, then the best Vitality. Archers and crossbowmen fill in right
  behind the last fighters, the higher ranks nearer the front.
- Groups of your own. Click the + at the end of the wheel's bottom row to make a group, named
  however you like, and put the soldiers selected right then in it (say, all your crossbowmen). Make
  as many as you want (up to 64). Right-click a group on the wheel to rename or delete it, and click
  the unit box on a soldier's screen to move it between groups. Give an order to a group and only
  that group obeys: call your scouts to follow you and the rest stay put. The highest rank in a group
  you call answers for it, the way its rank would, and when you bring the group back to the rest of the
  army, it announces the return and the main body's senior soldier answers.
- A quiver slot under the armor, for bowmen and crossbowmen (melee soldiers don't have one). Put a
  quiver in it, like the Supplementaries quiver, and the soldier shoots from it before using the
  arrows in its pack. Arrows it picks up go into the quiver first, and as the quiver empties it reloads
  from the pack ("Reloading quiver."). Plain arrows are kept at the front and shot first; tipped and
  spectral arrows wait for when the plain ones run out.
  Any quiver that stores its arrows the standard Forge way works; the `villagerarmy:quivers` tag lists
  the ones it knows by name.
- Soldiers look after each other. Every few seconds they even out their food, so a group where one
  has 30 bread, one 14 and one 4 ends up with about 16 each, within a loaf or two. Soldiers without a
  bow pass the arrows they picked up to the archers, and archers even out among themselves the same
  way, handing over plain arrows before special ones. They thank each other for it.
- Weapons find the right hands. A sword an archer picks up goes to a swordsman, a crossbow a swordsman
  picks up goes to a crossbowman, even a worn one, to whoever of that kind carries the fewest. The
  best weapons go up the chain of command: if a Private carries a diamond sword and the Sergeant a
  stone one, they trade, so the highest rank ends up with the best weapon of its kind, the next rank
  the next best, and so on. "Best" means better enchantments first, then more durability left. Every
  hand-over gets a line that fits the ranks involved.
- Armor trickles down the ranks the same way, slot by slot. A soldier wearing better armor than a
  higher rank swaps with them, and a spare piece goes to whoever it's an upgrade for, highest rank
  first; the piece they take off goes on down the line. In the end the highest rank wears the best
  armor (protection, toughness and enchantments first, then durability) and the lowest rank wears
  what's left, and is likely to say so ("Aww, you guys give me the worst of everything, huh?"),
  while the top rank may remind everyone that rank has its privileges. Armor you put on a soldier
  yourself stays on it, and armor with the Curse of Binding never moves.
- When a weapon breaks, a soldier draws a spare of the same kind from its pack. Without one it tells
  you in chat, and keeps reminding you until you give it one.
- While following you, soldiers check the chests you pass on your travels (dungeons, mineshafts,
  villages, temples) for a better weapon of their kind, and swap theirs for it. A weapon you put in
  a soldier's hand yourself is never swapped, and they leave chests you placed alone.
- Melee fighters fight like a good player. They hit from arm's length instead of standing on top of
  the enemy, with a player's reach of three blocks in any direction, so a spider on a ledge above is
  no safer, swing only when the weapon is fully charged (so a sword swings faster than an axe),
  circle and step back while it charges, keep a shield up between swings if they carry one, jump for
  critical hits, and back away from a creeper that's about to blow.
- Bowmen and crossbowmen stick to their bows. They shoot the moment the weapon is fully charged,
  keep moving while they shoot, walk backwards when enemies close in, and step to one side to find a
  clear shot when a wall, a tree or a friend is in the way.
- They talk. Speech bubbles when idle, patrolling, fighting, eating, hurt and more, and they chat with
  each other: short back-and-forth conversations, and a word whenever they share food or arrows. Only
  NCOs (Corporal and up) also speak in chat, along with anything you need to know whatever the rank:
  low health, being stuck, a promotion or demotion, a broken weapon, no food, or no arrows.
- Rank shows in how they talk. Soldiers address each other by rank ("Sergeant", "First Sergeant",
  "Sergeant Major"), and the conversation depends on who's talking to whom: two Privates joke around,
  a Private is careful with a Staff Sergeant, a Sergeant looks after a Private, and old senior NCOs
  trade dry remarks. When you walk up, someone notices, from a Private's "Here comes the Commander!"
  to a First Sergeant reporting the troops squared away.
- Someone's always in charge. The highest-ranking soldier in each group now and then says what a
  leader of its rank would (a new Private First Class nervously, a Staff Sergeant by the book, a
  Colonel like a Colonel), and one of the lower ranks answers. When it's no longer the highest rank
  present, the new senior soldier takes over the talking.
- Reports when you've been away. If your soldiers fight while you're more than 24 blocks off (still
  within range for them to fight), the highest rank near you reports when you get back: how many
  fights, how many enemies and of what kind, who killed the most, who did the most damage, the best
  critical hits and shield blocks, and who fell. Then whoever did best has something to say: a junior
  soldier brags to its sergeant, or a senior soldier who topped the list itself says it's no surprise
  and gets called a bragger. Over 2,200 lines of dialogue in all.
- Army ranks for every enlisted grade, from Private (E-1) up to Command Sergeant Major (E-9), and
  officers from Second Lieutenant (O-1) to Colonel (O-6). E-4 has both ranks, Specialist and
  Corporal. Every pay grade adds a heart (officers start at nine extra hearts), and the insignia
  floats above your soldiers' heads and shows on their screen and the hire screen.
- Promotion is earned, slowly. A promotion board sits once a minute and needs all of:
  - Merit from achievements, each weighed differently (see the table below).
  - A level at the current rank: level 3 to make PV2, one more for every rank after, and level 10
    from Master Sergeant up.
  - Time in service and time at the current rank, both counted in in-game days, the same days as
  the day counter (a night slept through counts). Command Sergeant
    Major takes 90 days in service and 16,000 merit.
  - A free place. An army only has so many of each rank: one specialist per 3 soldiers, one sergeant
    per 6, one master sergeant per 20, and a single Command Sergeant Major once you lead 50.
  - Officers: a Sergeant or higher with 3,000 merit, level 10, 20 days in service and 6 at its rank
    can be commissioned as a Second Lieutenant instead of moving up the enlisted ranks, one per 10
    soldiers. From there it's Lieutenant, Captain, Major, Lieutenant Colonel and Colonel, each harder
    to reach and with fewer places.
  When a rank is full, a soldier in clearly better recent form (merit earned lately, which fades
  every day) takes it from the holder in the worst form, who steps down a rank.
- Achievements and what they're worth in merit. Each counts once per occurrence unless noted, and
  some are capped per battle so one lucky fight can't carry a career. Server owners can change any
  weight with `achievementWeights` in the config.

  | Achievement | Merit | Cap per battle |
  |---|---|---|
  | Shielding you: blocking an arrow aimed at you, or taking it | 4 | 12 |
  | Killing something that was attacking you | 3 | 9 |
  | Fighting through a battle that lasts a minute or more | 2 | |
  | Coming through a battle alive on a quarter health or less | 2 | |
  | Each in-game day served | 2 | |
  | Each kill | 1 | |
  | Strength of the foe: per 20 max health of whatever it killed (a ravager is 5) | 1 | |
  | Killing something that was attacking a comrade | 1 | 4 |
  | Taking part in a battle | 1 | |
  | Each critical hit | 0.5 | 8 |
  | Each attack blocked with a shield | 0.25 | 3 |
  | Each point of damage dealt | 0.05 (1 per 20) | 15 |
  | Award: most damage in the battle (at least 10) | 5 | |
  | Award: most kills in the battle (at least 2) | 5 | |
  | Award: bodyguard, most arrows stopped for you | 5 | |
  | Award: most critical hits in the battle (at least 2) | 3 | |

  New achievements are one entry in `Achievement.java`; its javadoc lists the steps.
- After each battle you get a battle report: how long it lasted, enemies down, and who did the most
  damage, got the most kills and crits, and shielded you. The best get awards worth extra merit.
- As commander you can promote a soldier yourself from its screen (half the merit, but the same time
  and free place) or demote one. Hover over its merit to see its full service record and what the
  next rank still needs. Village squad leaders top out at Sergeant First Class: E-8, E-9 and the
  officer ranks are only earned in your service.
- Better movement. Recruits never teleport: they walk briskly, and the further behind they fall the
  faster they run, so they never fall behind a sprint-jumping player, without racing ahead of you. When you stop, they wait a few
  seconds, then patrol around you at an unhurried walk with only short stops. They stay out of fire.
- Move here means hold. Recruits sent somewhere stay there until you call them back. If the exact
  spot can't be reached, they take the nearest spot they can.
- Holding a position doesn't mean standing still in a fight. A soldier holding a post goes after
  threats within 16 blocks of it, and walks back to the post once the fight is over.
- They jump gaps. A hole in the way or a gap between two platforms gets jumped instead of walked
  around: up to four blocks on the level, three onto a block one higher.
- They climb ladders and vines, up and down, to follow you or reach a post.
- Single file through tight spots. Doors, one-block bridges, narrow stairs and gaps in walls are
  taken one at a time instead of in a shoving crowd: whoever is in charge first, then the melee
  soldiers by rank, then the ranged ones by rank and level. Nobody waits more than three seconds.
- A soldier that ends up trapped somewhere it can't get out of tells you, and reminds you every two
  minutes until you get it out.
- Attack an area. Aim the Attack order at the ground and a red circle shows the area. Hostile mobs
  inside it are attacked first, then your soldiers go back to fighting whatever they see.
- The inventory screen stays open while the recruit walks away from you.

## Commands

| Command | What it does |
|---|---|
| `/recruits <order> [unit]` | Gives any order from the wheel, like `/recruits follow`, `/recruits hold bowmen`, `/recruits follow melee` or `/recruits follow "Night Watch"` |
| `/recruits group create <name>` | Makes a group |
| `/recruits group add <group>` / `remove` | Puts the soldier you're looking at in a group, or takes it out |
| `/recruits group rename <group> <name>` / `delete <group>` | Renames or deletes a group (its soldiers stay in your army) |
| `/recruits group list` | Lists your groups and how many of each are nearby |
| `/recruits list` | Lists your recruits nearby with their health, food and orders |
| `/recruits spawn <class> [count] [hired]` | Operators only. Spawns recruits, like `/recruits spawn villagerarmy:bowman 3 true` |
| `/recruits rank <rank>` | Operators only. Sets the rank of the recruit you're looking at, like `/recruits rank sergeant` |

## Config

Everything is in `config/villagerarmy-common.toml`: hiring costs, how big your army can get, village
spawning, movement (roam radius, leash, how far soldiers holding a post go after threats), friendly fire and command range (96 blocks for most orders, 192 for Follow me, so you can call in
soldiers you left behind).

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
