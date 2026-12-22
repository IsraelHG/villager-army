# Changelog

All notable changes to this project are documented here.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/).

## [Unreleased]

## [1.2.0] - 2026-12-21

This one is about running a base. Upkeep used to be one chest per soldier, which got tedious as soon as
I had more than a handful of them, so I redid it: chests belong to the whole army, weapons and armor get
a block of their own, and a soldier can have the job of keeping everything stocked.

A supply soldier is only useful if it can cross a base without getting stuck, so movement got a lot of
work too. Most of the trouble came down to speed. Soldiers ran so fast that they overshot doors and
corners, so now they move at a pace that suits what they're doing.

### Upkeep
- Upkeep chests belong to the whole army instead of one soldier, and you can have any number of them.
  Soldiers use the nearest one that has what they need. Chests set with the old order carry over.
- Soldiers restock before they run out, and take enough to last: 16 meals and 64 arrows.
- Only two soldiers visit a chest at a time, so a wall doesn't empty out because everyone got hungry
  at once. If every chest is empty, someone tells you.
- Clear upkeep now works on the chest you look at. Both orders work with no soldiers around.
- Chests from other mods work, and double chests count as one.

### Armories
- New block: the Armory, six rows for weapons, shields and armor. The top row is yours alone, so you
  can keep your own gear there without a Private walking off in it.
- Soldiers draw better gear, replace what's lost or about to break, and leave what they had.
- Gear they don't need goes to the nearest armory with room. They now pick up armor nobody nearby
  would wear, like a zombie's chestplate, if there's an armory to bring it to.

### Supply duty
- New order: a soldier on Supply duty keeps upkeep chests and armories stocked, on foot. Quartermasters
  carry double.
- New order: Main supply chooses the chest and the armory the others are filled from, so you only have
  to fill one of each. Without one, the soldier evens them out.
- Labels over your chests and armories while the wheel is open, or when you look at one.
- `/recruits supplies` lists them all with what's in them.
- `supply` config section, and 61 new lines of dialogue.

### Movement
- An order to move is a brisk walk, or a jog to somewhere far. A charge at an enemy is a run that eases
  off for the last few blocks. Only a soldier left far behind you goes much faster than you can sprint.
  Before this, they raced to any post more than ten blocks away at several times a player's sprint.
- They slow down for doorways, stairs, steps, sharp corners and the last few blocks, so they no longer
  overshoot, clip corners or get stuck coming in too fast.
- They open fence gates as well as doors, a step before reaching them instead of after walking into
  them, and shut what they opened once they've moved on, unless someone is right behind.
- They walk straight across open ground instead of zigzagging block by block.
- A soldier sent to a spot goes to that spot. It used to stop a block short and settle for that.
- Better at getting unstuck: a jump only when walking into a block, then a new route, then giving up so
  its orders can plan again. A soldier waiting its turn at a narrow spot no longer jumps about.
- Routes are searched further, so the way round a big building or through rooms is found.
- Recorded patrol routes keep your own pace: a walk, a sprint, or a sneak.

### Fixes
- The game no longer crashes when a soldier swaps its weapon for a better one from a chest.
- About half of all soldiers never restocked from an upkeep chest at all. Now they all do.
- Soldiers no longer look for weapons in a chest you marked for upkeep.
- You can see soldiers swing their weapons now. They hit without moving an arm before.
- The quiver slot only shows up if the game has quivers. Without a mod that adds them it was a slot
  nothing fit in.
- A soldier from `/recruits spawn` no longer looks like it's holding gear of another class.

### Documentation
- The README had turned into one very long list, so the details moved into guides in `docs/`, along with
  some notes on why things work the way they do.

## [1.1.0] - 2026-12-20

Ranks were in 1.0.0, but they didn't mean enough. Soldiers climbed too quickly, and apart from
better gear and a few more hearts, a Sergeant wasn't much different from a Private. Now a rank has to be
earned, and it comes with something to do: leaders have units, pass on your orders and make the soldiers
under them better.

The other big addition is patrol routes. I wanted guards for a town who walk the walls the way I would,
so you can record your own walk and hand it to them.

### Ranks
- Warrant officers, Warrant Officer 1 (W-1) to Chief Warrant Officer 5 (W-5). A Sergeant or higher
  with two skills in its specialty can be appointed one. They lead no unit, keep their specialty,
  hold three skills, and their skills grow 15% stronger per warrant grade.
- Generals: Brigadier General (O-7), Major General (O-8), Lieutenant General (O-9) and General
  (O-10), one of each, for armies of 150 soldiers and more.
- New insignia for all nine ranks.
- `promotionsNeedApproval` config option: the board only tells you who is ready, and you promote
  them yourself.
- `warrantOfficers` config option.
- Demoting a Warrant Officer 1 or Second Lieutenant makes it a Sergeant First Class.

### Specialties and skills
- Eight specialties (Infantry, Marksman, Medic, Scout, Quartermaster, Signal, Cavalry, Engineer)
  with three skills each, 24 in all.
- Skill slots come with rank: one at Private First Class, two from Specialist up and for officers,
  three for warrant officers. A second specialty from Specialist up, with one skill from it.
- A training screen, opened from the soldier's screen, to pick specialties and learn or forget
  skills. Soldiers tell you when they have a slot to fill.

### Chain of command
- Soldiers sort themselves into fire teams, squads, platoons, companies, battalions and brigades by
  rank, with platoon sergeants, first sergeants and sergeants major beside their officers.
- Leaders pass orders on to their soldiers beyond your command range (`orderRelay` config option).
- The command wheel offers the unit of the leader you're looking at.
- When a leader falls, the next in line takes command.
- `/recruits units` shows the whole chain of command.

### Promotions
- Promotion is much harder: about three times the merit and twice the time in service and at the
  rank below, for every rank.
- Merit alone only makes for a longer wait, so there are new requirements on top: battles fought, every
  skill slot filled, days spent leading a unit, battle awards, dangerous enemies killed, recent form,
  and a clean record (no demotion in the last 10 days, fewer than 3 soldiers lost under its command
  this week). Each can be turned off in the config.
- New achievement: killing a dangerous enemy (5 merit). The `villagerarmy:dangerous_enemies` entity
  tag lists them, and anything hostile with 80 or more health counts too.
- Promotions to Sergeant First Class and above, and every warrant and commission, wait for your
  approval (`seniorPromotionsNeedApproval`).
- The service record on the soldier's screen shows the whole checklist for the next rank, including
  a warrant or commission it has earned.
- Merit above 32,767 now shows correctly on the soldier's screen.

### Patrol routes
- Patrol Orders (paper, an ink sac and a feather): record your own walk, running, sneaking, jumping
  and stops included, or mark waypoints and guard posts block by block.
- Soldiers walk the route the way you did, crouching where you sneaked and stopping to keep watch
  where you stopped. They fight anything that comes near and then pick the route up again.
- Routes loop, go there and back, or end with the soldier holding the last point, and can be
  walked always, by day or by night, with soldiers standing guard at the start off shift.
- The route screen names a route and changes its settings; holding the orders draws it on the
  ground.
- Walk route on the command wheel gives the route to several soldiers at once, spread out along a
  loop or in file.

### Rank abilities
- Each rank brings something to the soldiers under it: a Corporal's fire team hits harder, a
  Sergeant rallies the wounded, a Staff Sergeant's squad fights as one, a Sergeant Major's soldiers
  take less damage, a Major widens area attacks, a General strengthens the whole army, and more
  (`rankAbilities` config option).

### Dialogue
- Over 450 new lines: every new rank leads, arrives and answers in its own voice, and soldiers
  rally, heal, mend, sound the horn, take command, talk about their training and report from patrol.

### Fixes
- Soldiers no longer stutter when you're a few chunks away in packs with ServerCore, which slows distant
  mobs down to one update a second. Hired soldiers and their mounts always run at full speed now
  (`keepSoldiersActive`).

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
