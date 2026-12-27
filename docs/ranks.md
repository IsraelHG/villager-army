# Ranks and promotions

## The ranks

There are three ladders: enlisted from Private (E-1) up to Command Sergeant Major (E-9), warrant
officers from Warrant Officer 1 (W-1) to Chief Warrant Officer 5 (W-5), and officers from Second
Lieutenant (O-1) to General (O-10). E-4 has both ranks, Specialist and Corporal. The insignia shows
beside your soldiers' names, on their screen and on the hire screen. You can read both from up to 64 blocks
away, as long as nothing is in between.

Every rank makes a soldier stronger: 0.25 more damage with any weapon, 4% more out of all the health it has
and the armor it wears, and 2% knockback resistance. No armor means no armor bonus, so dress your officers
well. On top of that, each [class](soldiers.md#classes) gets better at its own trade.

A soldier keeps its [level](soldiers.md#levels) through a promotion, so the same step up is worth more to a
veteran. Warrant officers and officers both start one step above Command Sergeant Major.

| Rank | Damage | Health and armor | Knockback resistance |
|---|---|---|---|
| Private First Class | +0.5 | +8% | 4% |
| Sergeant | +1.25 | +20% | 10% |
| Sergeant First Class | +1.75 | +28% | 14% |
| Command Sergeant Major | +2.75 | +44% | 22% |
| Second Lieutenant, Warrant Officer 1 | +3 | +48% | 24% |
| Colonel | +4.25 | +68% | 34% |
| General | +5.25 | +84% | 42% |

Full iron is 15 points, so a Sergeant gets 18 out of it and a General 27.6. The game itself stops counting
armor at 30 points unless you have a mod that changes that.

A demotion takes the rank's share away again, but never the level.

## Promotions

Promotion is earned, and slowly. A promotion board sits once a minute and needs all of:

- Merit from achievements, each weighed differently (see [Merit](#merit)).
- The [level](soldiers.md#levels) for it, from 3 for PV2 to 80 for a General.
- Time in service and time at the current rank, both counted in in-game days, the same days as the
  day counter (a night slept through counts).
- Battles fought, so rank means combat experience and not one lucky fight.
- Its training done: a soldier with an empty skill slot isn't promoted.
- Time leading a unit, for Sergeant and up: days spent at the head of a fire team, squad or larger
  unit, or as its senior NCO.
- Battle awards (most kills, most damage, most crits, bodyguard), from Staff Sergeant up.
- Dangerous enemies killed, from Master Sergeant up: ravagers, evokers, illusioners, witches, piglin
  brutes, elder guardians, the Warden, the Wither and the Ender Dragon, plus anything hostile with
  80 or more health, so bosses from other mods count. Data packs can add to the
  `villagerarmy:dangerous_enemies` entity tag.
- Recent form: merit earned lately, so a soldier that has only stood guard for weeks doesn't coast
  up.
- A clean record: no demotion in the last 10 days, and for a leadership rank, fewer than 3 soldiers
  lost under its command in the last 7 days.
- A free place. An army only has so many of each rank: one specialist per 3 soldiers, one sergeant
  per 6, one master sergeant per 20, and a single Command Sergeant Major once you lead 50.

| Rank | Level | Merit | Days in service | Days at rank below | Battles | Days leading | Awards | Dangerous kills |
|---|---|---|---|---|---|---|---|---|
| Private (PV2) | 3 | 100 | 2 | 1 | 1 | | | |
| Private First Class | 6 | 450 | 8 | 4 | 3 | | | |
| Specialist / Corporal | 9 / 12 | 1,200 / 2,400 | 16 / 24 | 6 | 6 / 8 | | | |
| Sergeant | 15 | 4,500 | 36 | 8 | 12 | 2 | | |
| Staff Sergeant | 20 | 7,500 | 55 | 10 | 18 | 4 | 1 | |
| Sergeant First Class | 25 | 12,000 | 75 | 12 | 25 | 6 | 2 | |
| Master / First Sergeant | 30 / 33 | 18,000 / 25,000 | 100 / 120 | 16 | 35 / 45 | 8 / 10 | 3 / 4 | 1 / 2 |
| Sergeant Major / Command Sergeant Major | 36 / 40 | 36,000 / 48,000 | 150 / 180 | 20 / 24 | 60 / 80 | 14 / 18 | 6 / 8 | 3 / 5 |
| Warrant Officer 1 to Chief Warrant Officer 5 | 26 to 45 | 7,500 to 60,000 | 32 to 190 | 10 to 28 | 12 to 55 | | 1 to 6 | up to 3 |
| Second Lieutenant to Colonel | 28 to 55 | 9,000 to 90,000 | 40 to 220 | 12 to 30 | 15 to 80 | 3 to 26 | 1 to 8 | up to 6 |
| Brigadier General to General | 60 to 80 | 120,000 to 250,000 | 260 to 400 | 36 to 60 | 100 to 160 | 30 to 50 | 10 to 16 | 10 to 25 |

- Officers: a Sergeant or higher with the record for it can be commissioned as a Second Lieutenant
  instead of moving up the enlisted ranks, one per 10 soldiers. From there it's Lieutenant, Captain,
  Major, Lieutenant Colonel and Colonel, each harder to reach and with fewer places.
- Warrant officers: a Sergeant or higher with two skills in its specialty (see [Specialties](#specialties-and-skills)) and the record
  for it can be appointed Warrant Officer 1, one per 12 soldiers. A warrant comes a little sooner
  than a commission. Warrant officers are masters of their trade: they lead no unit, keep their
  specialty, hold three skills instead of two, and their skills are 15% stronger per warrant grade.
- Generals: Brigadier General, Major General, Lieutenant General and General, one of each, and only
  in a big army: a Brigadier General needs 150 soldiers and a General 400, so raise
  `maxRecruitsPerPlayer` (50 by default) if you want to see one.

When a rank is full, a soldier who qualifies for it can take it from the holder with the least merit, who steps
down a rank. It needs at least 10% more merit than the holder. Merit counts everything both have done since they
were hired, so one good battle doesn't beat weeks of work. Promotions to Sergeant First
Class and above, and every warrant and commission, wait for you: the board tells you who's ready and
you promote them from their screen (`seniorPromotionsNeedApproval`). Set `promotionsNeedApproval`
and every promotion waits for you. Hover over a soldier's merit to see the whole checklist for its
next rank, ticked off as it goes.

As commander you can promote a soldier yourself from its screen (half the merit, but every other
requirement and a free place) or demote one. Hover over its merit to see its full service record and
what the next rank still needs. Village squad leaders top out at Sergeant First Class: E-8, E-9 and
the officer ranks are only earned in your service.

## Merit

Merit comes from achievements. Each counts once per occurrence unless noted, and some
are capped per battle so one lucky fight can't carry a career. Server owners can change any weight
with `achievementWeights` in the config.

| Achievement | Merit | Cap per battle |
|---|---|---|
| Shielding you: blocking an arrow aimed at you, or taking it | 4 | 12 |
| Getting a wounded comrade back on its feet (also 10 XP) | 4 | 12 |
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
| Killing a dangerous enemy (see [Promotions](#promotions)) | 5 | |
| Award: most damage in the battle (at least 10) | 5 | |
| Award: most kills in the battle (at least 2) | 5 | |
| Award: bodyguard, most arrows stopped for you | 5 | |
| Award: most critical hits in the battle (at least 2) | 3 | |

New achievements are one entry in `Achievement.java`; its javadoc lists the steps.

After each battle you get a battle report: how long it lasted, enemies down, and who did the most
damage, got the most kills and crits, and shielded you. The best get awards worth extra merit.

## Specialties and skills

From Private First Class on, a soldier can train in one of eight specialties
and learn its skills: one skill at PFC, two from Specialist up and for officers, three for warrant
officers. From Specialist up it can take a second specialty and learn one skill from it. Open its
training with the button left of the XP bar on its screen (a gold `!` means it has a slot to fill,
and it'll tell you so too).

| Specialty | Skills |
|---|---|
| Infantry | Shield Wall (20% less damage beside another shield), Cleave (hits splash onto enemies next to the target), Charge (first hit on each enemy +50%) |
| Marksman | Long Shot (faster, truer arrows), Headshot (one shot in five is a +50% critical), Thrifty (a third of shots cost no arrow) |
| Medic | Field Dressing (heals the most hurt comrade nearby), Splash Healing (Regeneration for everyone around a badly hurt comrade), Triage (further reach, double healing on the badly hurt, patches up the wounded half again as fast) |
| Scout | Keen Eyes (enemies within 24 blocks glow), Quiet Step (noticed from half as far), Pathfinder (15% faster) |
| Quartermaster | Rationing (comrades nearby get hungry 25% slower), Supply Run (shares from twice as far, twice as often), Field Repair (mends comrades' armor) |
| Signal | Relay (passes orders to everyone within 48 blocks), Horn Call (Speed for everyone nearby when a fight starts), Long Line (passes orders to the whole army) |
| Cavalry | Mounted Charge (+40% damage on horseback), Steady Horse (its mount takes 40% less damage), Rider (its mount runs 20% faster) |
| Engineer | Sapper (half damage from explosions, +50% against creepers), Lamplighter (puts down torches from its pack in the dark), Armorer (mends comrades' weapons and shields) |

## The chain of command

Your army sorts itself into units by rank: a Corporal leads a fire team of four,
a Sergeant or Staff Sergeant a squad of two fire teams, a Lieutenant a platoon of up to three squads
with a Sergeant First Class as platoon sergeant, a Captain a company, a Major or Lieutenant Colonel
a battalion, a Colonel a brigade, and the senior General the whole army. Senior NCOs serve beside
their officer and take over if there isn't one; warrant officers serve on the senior leader's staff.
Units work at any size, and the soldier's screen shows which one it's in.

- Orders pass down the chain: leaders hand them on to their soldiers further away than you can reach
  (NCOs 24 blocks, officers 32, a Colonel 64).
- Look at a leader while the wheel is open and a button for its unit appears, like "SGT Harold's
  squad (9)". Pick it and your orders go to that unit only.
- When a leader falls, its platoon sergeant (or its most senior soldier) takes over and says so.

### Picking a leader's soldiers

If you'd rather decide yourself, crouch and right-click a leader and click the helmet at the right end
of its XP bar. The list shows every soldier it could lead: rank and name, what it fights with, and who
it's with now (gold means you picked it for that leader). Click a soldier to put it in the unit, and
click it again to take it out. The search box looks through names, ranks, unit types and leaders.

- The soldiers you pick stay with that leader for good, wherever they are. While one of them is far
  away or in another dimension the pick waits, and the soldier helps out in another unit until then.
- A leader you've picked soldiers for takes only those. Everyone else still finds a unit on their own,
  or answers straight to you if no leader has room.
- A leader you pick brings its own soldiers. Put two Sergeants under a Lieutenant, pick a squad for each,
  and you have a platoon put together by hand. Sergeants Major and other senior NCOs can lead their own
  unit this way too, instead of serving beside an officer.
- A leader can only have soldiers who lead a smaller unit than it does, or who rank below it if they
  lead the same kind.
- **Keep current soldiers** picks everyone who serves directly under the leader now. **Back to
  automatic** lets them all go.
- If the leader falls or is dismissed, the next in line gets the soldiers you picked, the most senior
  first if it can't lead that many. If nobody there can lead, they find a unit on their own again.

| Leader | Soldiers you can pick |
|---|---|
| Corporal | 4 |
| Sergeant, Staff Sergeant | 10 |
| Sergeant First Class, Lieutenants | 30 |
| Master Sergeant and Captain, and up | No limit |
| Privates, Specialists, warrant officers | None, they don't lead a unit |

## Rank abilities

A Corporal's fire team hits 5% harder near it. A Sergeant rallies its soldiers when
one is badly hurt (Resistance and Regeneration, once a minute), and from Staff Sergeant up its squad
joins in on whatever it attacks and learns 10% faster. Soldiers near a Master Sergeant get hungry
slower, near a First Sergeant heal faster, and near a Sergeant Major take 10% less damage; a Command
Sergeant Major cuts the merit needed for promotions up to Sergeant by 15%. Soldiers under a Captain
guard a wider area around their post, a Major doubles the area an Attack order covers, soldiers
under a Lieutenant Colonel defend villagers nearby, a Colonel's brigade hits 5% harder, and the
senior General gives the whole army 3% more damage and 3% less damage taken per star. Turn them off
with `rankAbilities` in the config.

The damage bonuses count for arrows and bolts as well as for melee. To see what a soldier is getting at the
moment, open its [buff list](soldiers.md#buffs).

## Bonds

Soldiers who stay with one leader learn to fight beside it. For every 2 days a soldier serves under the
same leader it does 1% more damage and takes 1% less, up to 5% of each after 10 days. The leader has to be
within 32 blocks.

- It counts for the leader the soldier answers to directly. Its leader's leader doesn't count.
- A day here is 20 minutes with the soldier loaded and you in the world. Sleeping through the night doesn't
  speed it up.
- Under a new leader it starts from nothing, but the old bond isn't lost. Send the soldier back and it picks
  up where it left off. A soldier remembers eight leaders.
- Units that sort themselves build bonds too. They just get shuffled more, so
  [picking the soldiers](#picking-a-leaders-soldiers) is the surest way to a strong one.

Turn it off with `leaderBonds` in the config.
