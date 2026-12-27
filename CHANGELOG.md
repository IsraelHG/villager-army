# Changelog

All notable changes to this project are documented here.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/).

## [Unreleased]

## [1.12.0] - 2026-12-27

My guard tower needed its own food and arrows, and everyone else kept eating them.

### Added
- The Assign chest order, on the wheel's Logistics page: pick a group or a kind of soldier, look at a chest, and only
  they use it. The Upkeep order opens it to everyone again.
- Look at an upkeep chest to see how many soldiers use it and how much food and how many arrows are in it. The command
  wheel shows it over all your chests, and `/recruits supplies` lists it too.

### Changed
- Soldiers use the upkeep chest closest to their post, not the one closest to where they happen to stand. Chests right
  beside each other count as one.
- When a chest is busy, they wait for a place instead of emptying the next one.
- If their own chest is out of something they go to the main one. They only take from another post's chest with no food
  or no arrows left at all.
- What they don't need goes in their own chest, or the main one if it's full.

### Fixed
- A soldier who couldn't reach the nearest upkeep chest kept trying it and never went to another.

## [1.11.1] - 2026-12-25

### Changed
- When a rank is full, soldiers are compared by everything they've done since they were hired. It used to be only what
  they did lately, so a new recruit with one good battle could take a rank from a veteran. A soldier needs at least 10%
  more merit than the one holding the rank, along with everything else the rank asks for.
- When there's one free place and more than one soldier is ready for it, the one with the most merit gets it.
- The message about a soldier losing its rank shows how much merit both have.

## [1.11.0] - 2026-12-25

My soldiers walked past chests full of food, and their packs were a mess of five different snacks. Now they eat by rank.

### Food
- Soldiers following you take food from the chests you pass while exploring, the same ones they check for weapons. Golden
  apples and other rare food stay in the chest for you.
- Everyone carries two kinds of food: bread, and one other kind. Soldiers with plenty give some to whoever is missing one.
- The most filling food goes to the highest rank, the next best to the next rank, and so on down to the Privates.
- Food nobody wants goes in an upkeep chest if there's one around, and on the ground if not. Nobody throws food away if it
  would leave them with fewer than 8 meals.
- Upkeep chests hand out half bread and half the best other food in them.
- 88 new lines for finding food, passing it up and down the ranks, and throwing it out.
- Which items count as bread is up to the `villagerarmy:bread` tag.

### Changed
- Soldiers only pick food up off the ground if they or a comrade would eat it, or if there's an upkeep chest to put it in.

### Fixed
- A soldier eating its only stack of food looked like it had none, so its comrades kept handing it more.

## [1.10.1] - 2026-12-25

With more Sergeants and officers around, their small talk buried everything I needed to read in chat.

### Changed
- Chat only gets what you need to know: soldiers who are badly hurt, stuck or out of something, empty supply chests,
  a new skill to choose, someone taking command, promotions and reports. It's the same for every rank.
- Everything else soldiers say stays in their speech bubbles, including the bragging after a report.
- Answers to a right-click order show above your hotbar instead of in chat.
- `smallTalkInChat` replaces `speechInChat` in the config and is off by default. Turn it on to read what your NCOs and
  officers say in chat like before.
- Soldiers don't split their food after every bite any more. They share when one has at least 8 more meals than a
  comrade, then both wait 2 minutes before sharing food again. A soldier with no food left still gets some right away.
  `foodShareMargin` and `foodShareWait` in the config change that.

### Fixed
- Soldiers backing away from a creeper could slide off a ledge, the quick ones most of all. They stop earlier now.

## [1.10.0] - 2026-12-25

Checking on my army meant opening every soldier's inventory one by one. Now there's one screen with everyone on it.

### Army list
- Press ; or click Army list on the command wheel to see your whole army at once, with live numbers.
- Pick one or more ranks on the left to see only them, search by name, class, weapon, specialty or leader, and sort by
  any column.
- Six pages: overview, combat, gear, supplies, skills and grades, and career.
- A ! marks soldiers who need something: hurt, hungry, out of arrows, gear about to break, ready for promotion or free
  to learn a skill. One button shows only them.
- Click a soldier to see its stats, gear, backpack, orders, unit and service record. Its training, buffs, unit and
  promotion are one click away, without walking over.
- Lost someone? The spyglass makes a soldier glow and says how far it is and which way.
- Soldiers in parts of the world that aren't loaded are listed with where they were last seen.

### Changed
- Training, promoting and choosing a leader's soldiers no longer need you to stand next to the soldier when you do it
  from the list. Trading gear and dismissing still do.

### Fixed
- What a soldier was saying, and health bars from other mods, no longer spill out of its picture on the screens.

## [1.9.0] - 2026-12-25

My Shieldmen carried their shields around more than they used them. They held them up between swings, but with a sword
the next swing came before the shield could stop anything.

### Combat
- Soldiers with a shield watch for arrows, bolts and fireballs. When one is about to hit, they turn to it, raise the
  shield and hold their swing. Once it's blocked or has missed, the shield comes down and they go back to their fight.
- They block about a third of melee hits from the front, from any mob. `shieldBlockChance` in the config changes that.
- They don't see what comes from behind, can't catch a melee hit right after their own swing, and always get a swing in
  after a block, so a group of archers can't pin them in place.
- Shields stay down the rest of the time, unless you order Shields up or a creeper is about to blow.
- Swordsmen and Shieldmen attack creepers now instead of leaving them to the archers. They hit, step back out of its
  range and wait for the next swing, so it rarely gets to blow up. If it lights up anyway they get clear, and if
  there's a wall behind them they try to kill it first.
- Soldiers protecting someone go after any creeper that comes close, whatever they fight with.
- Defensive soldiers no longer let a creeper walk up to you. If it's after you, one of your soldiers or someone they
  protect, they deal with it. Creepers that aren't after anyone are still left alone.
- A soldier busy with something else notices a hissing creeper next to it, backs away with its shield up, then goes
  back to its fight. Archers and riders do too, and Passive soldiers.

### Fixed
- An archer holding a shield could shoot too early, because raising the shield counted as drawing the bow. Archers keep
  their shield down while they fight.
- Soldiers backing away near a wall or a ledge could walk forward instead, right into whatever they were backing away
  from. The game checks the wrong side, so they do their own checking now.
- The report your soldiers give when you come back was lost if you closed the game first, and could turn up in another
  world. It's saved with the world now, and a battle still going when you quit counts.
- Logging off in the middle of a fight doesn't get you a report about the fight you were in.
- Soldiers stopped picking up food, arrows and gear with the `mobGriefing` game rule off.

## [1.8.0] - 2026-12-25

Picking a squad by hand should pay off, so soldiers who stay with a leader now get better at fighting beside it. I also
lost track of everything that makes a soldier stronger, so there's a screen for that.

### Units
- Soldiers build a bond with the leader they serve under: 1% more damage and 1% less damage taken for every 2 days
  together, up to 5% of each after 10 days. It works within 32 blocks of that leader.
- A soldier remembers its old leaders. If it goes back to one, the bond is as strong as when it left.
- The list on a leader's screen shows how many days each soldier has served with it.
- `leaderBonds` in the config turns bonds off.

### Soldiers
- New Buffs button on every soldier's screen, the star beside its grades. It lists what the soldier gets from its level,
  rank, class, stats, skills, leaders, comrades nearby, the army and potion effects, with the total at the top.
- Buffs that aren't working right now are grey and say why, like a Corporal who is too far away.

### Fixed
- Leaders' and Generals' damage bonuses only counted for melee. Arrows and bolts get them too now.

## [1.7.0] - 2026-12-25

Units used to sort themselves by rank and by who stood closest, so a Sergeant could end up with different soldiers
after every fight. Now I can decide who serves under whom.

### Units
- Every leader, Corporal and up, has a helmet button on its screen. It opens a list of the soldiers it could lead,
  with their rank, what they fight with and who they're with now. Click a soldier to put it in the unit or take it out.
- Soldiers you pick stay with that leader. Distance, restarts and trips to other dimensions don't change it.
- A leader you've picked soldiers for gets nobody else. Leaders you leave alone still fill up on their own.
- Pick a leader and its own soldiers come along, so a Captain or a Sergeant Major can be given whole squads.
- A Corporal can have 4 soldiers picked for it, a Sergeant or Staff Sergeant 10, and a Lieutenant or Sergeant First
  Class 30. From a company up there's no limit.
- If the leader falls or is dismissed, the next in line takes over the soldiers you picked.
- "Keep current soldiers" picks everyone a leader has right now, and "Back to automatic" lets them all go.

### Fixed
- The training screen, the hire screen and the command wheel's button for a leader's unit left out the soldier's name.

## [1.6.1] - 2026-12-25

### Fixed
- Soldiers' names and rank insignia didn't show with Mob Health Bar installed. It blanks out the names of all mobs to
  draw its own bars. Soldiers now have the last word on their own name tag.

## [1.6.0] - 2026-12-25

My soldiers were turning into pack mules. A few of them carried all the food and arrows while the chests
stood empty, so now they put back what they don't need.

### Supplies
- Soldiers put extra arrows in the nearest upkeep chest. One slot of arrows stays in the pack and the rest goes,
  special arrows first. An archer always keeps at least 64.
- Archers swap special arrows for plain ones at a chest that has them, and take plain ones first.
- Nobody carries more than 64 food. They stop picking it up at that point, and extra food goes to comrades first and
  then in the chest.
- Food is split evenly. Before, some could end up with two more than others.
- Quivers fill up with plain arrows only. Special ones already in there make room for plain ones.
- With plain arrows in the pack, soldiers no longer shoot the special ones in their quiver first.

### Fixed
- Next to a cliff or a hill, a Medic often couldn't find a safe place to drag a wounded soldier to and treated it
  right beside the enemy, or moved it only a few steps.

## [1.5.0] - 2026-12-25

I want to be able to send a villager or a friend off with an escort and not worry about it. There was a Protect
order for that, but the soldiers only stepped in after the damage was done, so I built it again.

### Follow and protect
- The Protect order on the Combat page is now called Follow and protect. It works on any living thing you look at,
  players and mobs from other mods included.
- Guards go after anything that's hunting the one they protect, and any hostile mob that gets close, before it
  lands a hit.
- They spread out around it instead of crowding it.
- Nobody in your army attacks it anymore, or shoots through it.
- Medics bandage it.
- If it's out of reach for a while, guards wait where they last saw it and tell you, instead of giving up.
- Passive soldiers turn Defensive when you give the order.
- A soldier's screen shows who it's protecting.
- Other mods can give the order with `RecruitEntity.protect`.

## [1.4.0] - 2026-12-25

Levels never felt right to me. They stopped at 10 and started over with every promotion, so a new Sergeant was
weaker than the Corporal it had been a minute before. I took them apart: a level is now for life and makes a
soldier tougher, and a rank makes it stronger.

### Levels
- Levels have no end, and a soldier keeps its level through promotions and demotions.
- Every level adds health, from 0.75 to 1.25 depending on Vitality. Before, it was half a point for everyone.
- Each level takes more XP than the last, whatever the rank.
- Levels no longer add damage. That comes with rank.
- Soldiers for hire start at a level that suits their rank.

### Ranks
- Every rank adds 0.25 damage, 4% more health, 4% more from the armor a soldier wears and 2% knockback
  resistance, instead of half a heart. The damage counts for bows and crossbows too.
- The level a rank asks for has changed to match, from 3 for PV2 to 80 for a General.

### Classes
- Every class gets better at its own trade with each rank: Soldiers swing faster, Shieldmen are harder to push
  back and get more out of their armor, Bowmen aim better and draw faster, Crossbowmen load faster, and Medics heal
  more and work quicker.
- Data packs can give their own classes a `rank_bonus`.

### Healing
- Soldiers with more than 20 hearts get more out of food, bandages, potions and Medics, so they don't take ten
  times as long to recover.

### Screens
- A health bar with numbers instead of rows of hearts. Hover over it to see what level and rank add.
- Hover over the rank for what it gives, and over Vitality for the health it adds per level.
- The hire screen shows the soldier's level. Hover over the class for what it gets better at.

### Names
- A soldier's name and rank insignia show whenever you can see it, not only when you look straight at it. You can
  turn that off with `alwaysShowNames`.
- The picture of a soldier on its screen no longer has a second, tiny insignia over its head.

### Your old soldiers
- Soldiers you already have get a level from all the XP they ever earned, or the one their rank asks for if
  that's higher.

### Other
- `leveling` config section for all the numbers, and a switch for the class bonuses.

## [1.3.0] - 2026-12-22

I kept losing soldiers I'd had for days to one bad moment, with nothing I could do about it. So now they go
down instead of dying, and somebody has to get to them in time. That needed someone whose job it is, and
Medics went from a specialty to soldiers you can hire.

### Wounded soldiers
- A hired soldier that takes a killing blow goes down and bleeds out in two minutes. Its name, place and
  time left show in chat and over its head. Enemies leave it alone.
- Hold right-click on it to patch it up. A bandage does it in half the time, and healing potions work too.
- Falling again soon after halves the time, a hit while it's down costs some of it, and a very heavy blow
  still kills outright.
- Soldiers help each other once the fighting is over, and earn merit for every comrade they save.
- Battle reports say how many went down and how many were saved.

### Medics
- New class for hire: the Medic, with an armband and 8 bandages. Any soldier with the Medic specialty counts
  as one.
- They go to the wounded in the middle of a fight, drag them away from enemies, and treat them quicker and
  better than anyone else.
- They bandage soldiers under half health, and you.
- Medics are a unit of their own on the command wheel and in commands (`/recruits follow medics`).
- The Triage skill also speeds up patching the wounded.

### Bandages
- New item: one wool and one string make four. They heal soldiers and you, and Medics restock them from
  upkeep chests.

### Other
- Classes in data packs can come with a specialty.
- `wounded` config section, and over 100 new lines of dialogue.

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
