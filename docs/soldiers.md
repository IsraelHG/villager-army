# Soldiers

How soldiers are hired, what makes one different from the next, and how they behave once they're yours.
For ranks and promotions, see [Ranks and promotions](ranks.md).

## Finding them

Soldiers for hire live in villages, including ones you build yourself. Bigger villages have more of them.
They turn up alone, in pairs and threes, or as a squad under a corporal or sergeant; the higher the
rank, the rarer (and pricier) the soldier. Regular villagers are left alone.

Village soldiers live in the village. They stroll around, drop in at houses, workshops and the bell,
patrol the edge of town, chat with villagers and each other, and stand guard or turn in at night.
They fight off monsters and go after anyone who attacks a villager.

## Classes

There are five classes to start with: Soldier, Shieldman, Bowman, Crossbowman and Medic. Each one has its own gear
and price. Classes come from data packs, so you can
[add your own](configuration.md#making-your-own-recruit-classes).

Every class also gets better at its own trade with each rank:

| Class | Each rank | As a Sergeant | As a General |
|---|---|---|---|
| Soldier | 1% attack speed | 5% | 21% |
| Shieldman | 2% knockback resistance, 1% more from its armor | 10%, 5% | 42%, 21% |
| Bowman | 1.5% accuracy, 1% draw speed | 7.5%, 5% | 31.5%, 21% |
| Crossbowman | 1.5% loading speed | 7.5% | 31.5% |
| Medic | 2% healing: quicker first aid, and more from bandages and Field Dressing | 10% | 42% |

All of it comes on top of what the [rank](ranks.md) gives everyone.

It goes by the class a soldier was hired as, not by what it's holding. A Bowman with a sword is still a Bowman,
only a wasted one. Hover over the class on the hire screen, or over the rank on a soldier's screen, to see it.

Recruits sort themselves into Infantry, Shieldmen, Bowmen, Crossbowmen and Cavalry by
their gear, so you can order just your archers, or just your riders.

## Traits and potential

Every recruit is a little different. Each is born with a trait, like Brave or Nimble, and a
potential in Vitality, Strength, Agility and Aim that adds health, damage, speed and accuracy. Each
potential is graded from S+ down to F- (S, A, B, C, D and F, each with a plus and a minus). An S+
turns up in about one stat in thirty, so it's worth checking a few before you pay.

| Stat | What a perfect score gives |
|---|---|
| Vitality | 6 more health (3 hearts), and a quarter more health from every [level](#levels) |
| Strength | 2 more attack damage |
| Agility | 10% more speed |
| Aim | Arrows and bolts spread half as much |

A trait raises one of these and lowers another by a quarter of that bonus. Potential never changes, so
give your bows to soldiers with good Aim and put the ones with Strength and Vitality in front.

## Levels

A level says how much a soldier has been through. It gains XP from its own kills, and tougher enemies are
worth more (a zombie about 9, an enderman 17, a ravager 37, a warden over 150, animals 1). There's no last
level, and a soldier keeps its level for life, promoted or demoted.

Every level adds health, and Vitality decides how much:

| Vitality | Health per level |
|---|---|
| S+ | 1.25 |
| A | 1.19 |
| B | 1.10 |
| C | 1.01 |
| D | 0.91 |
| F- | 0.75 |

A trait that raises Vitality adds about 0.12 to that, and one that lowers it takes as much away. At level 1
that's nothing you'd notice. At level 50 it's more than ten hearts between the best and the worst.

Each level takes more XP than the last, so nobody runs off to level 100 in an afternoon:

| Level | XP in total | That many zombies |
|---|---|---|
| 10 | 744 | 80 |
| 20 | 4,199 | 470 |
| 30 | 12,354 | 1,400 |
| 50 | 50,764 | 5,600 |
| 100 | 369,039 | 41,000 |

Damage and armor don't come from levels but from [rank](ranks.md). Soldiers for hire with a rank come with a
level to match, a Sergeant at 15 for example.

Hover over the health bar on a soldier's screen to see what its level and its rank add. Soldiers with more
than 20 hearts heal faster to make up for it: food, bandages and potions give them the same share of their
health as they'd give someone with 20.

## Everyday life

Recruits work a lot like players. Mending repairs their gear, Looting works on their kills, they
carry a backpack, eat like you do (never mid-fight, never on a full hunger bar, and a bite after a
fight to heal; better food heals more, and saturation heals fast), get hungry from running and
jumping, and their armor and weapons wear down over time.

They only pick up what's useful: good food (never rotten flesh, spider eyes and the like), arrows,
weapons, and armor that they or a comrade nearby would wear, or any armor if there's an armory close
by to put it in. Blocks and other loot stay on the ground. With a full pack, a better weapon takes
the place of the weakest (or most worn) one.

Your soldiers are all on one side. They never hurt each other, hired or not and whoever they serve, and you can't hurt
your own soldiers by accident: swings, sweeps and arrows pass them by.

The inventory screen stays open while the recruit walks away from you.

## Sharing gear

Soldiers look after each other. Every few seconds they even out their food, so a group where one has
30 bread, one 14 and one 4 ends up with 16 each. Nobody carries more than 64, and anything over that goes
in an [upkeep chest](supplies.md#putting-extras-away). Soldiers without a bow
pass the arrows they picked up to the archers, and archers even out among themselves the same way,
handing over plain arrows before special ones. They thank each other for it.

Weapons find the right hands. A sword an archer picks up goes to a swordsman, a crossbow a swordsman
picks up goes to a crossbowman, even a worn one, to whoever of that kind carries the fewest. The
best weapons go up the chain of command: if a Private carries a diamond sword and the Sergeant a
stone one, they trade, so the highest rank ends up with the best weapon of its kind, the next rank
the next best, and so on. "Best" means better enchantments first, then more durability left. Every
hand-over gets a line that fits the ranks involved.

Armor trickles down the ranks the same way, slot by slot. A soldier wearing better armor than a
higher rank swaps with them, and a spare piece goes to whoever it's an upgrade for, highest rank
first; the piece they take off goes on down the line. In the end the highest rank wears the best
armor (protection, toughness and enchantments first, then durability) and the lowest rank wears
what's left, and is likely to say so ("Aww, you guys give me the worst of everything, huh?"), while
the top rank may remind everyone that rank has its privileges. Armor you put on a soldier yourself
stays on it, and armor with the Curse of Binding never moves.

When a weapon breaks, a soldier draws a spare of the same kind from its pack. Without one it tells
you in chat, and keeps reminding you until you give it one.

Gear nobody has room for comes to you. A soldier with a full pack hands the leftover weapon or armor
to you if you're within 24 blocks and have room ("Pack's full. This one's yours now."). If you
don't, it's thrown on the ground, and no soldier picks it up again.

While following you, soldiers check the chests you pass on your travels (dungeons, mineshafts,
villages, temples) for a better weapon of their kind, and swap theirs for it. A weapon you put in a
soldier's hand yourself is never swapped, and they leave chests you placed alone.

They also use armories if you build one. See [Supplies](supplies.md).

## Quivers

If you have a mod with quivers, bowmen and crossbowmen get a slot for one under the armor. Put a
quiver in it, like the Supplementaries quiver, and the soldier shoots from it before using the
arrows in its pack. Quivers are for plain arrows: the ones it picks up go in there first, and as the
quiver empties it reloads from the pack ("Reloading quiver."). Tipped and spectral arrows stay in the pack
until the plain ones run out. If there are special arrows in the quiver, they make room for plain ones. Any quiver that stores its arrows
the standard Forge way works; the `villagerarmy:quivers` tag lists the ones it knows by name.

## How they fight

Melee fighters fight like a good player. They hit from arm's length instead of standing on top of
the enemy, with a player's reach of three blocks in any direction, so a spider on a ledge above is
no safer, swing only when the weapon is fully charged (so a sword swings faster than an axe), circle
and step back while it charges, keep a shield up between swings if they carry one, jump for critical
hits, and back away from a creeper that's about to blow.

Bowmen and crossbowmen stick to their bows. They shoot the moment the weapon is fully charged, keep
moving while they shoot, walk backwards when enemies close in, and step to one side to find a clear
shot when a wall, a tree or a friend is in the way.

A soldier that takes a killing blow goes down wounded instead of dying, and can be saved. See
[Wounded soldiers and Medics](wounded.md).

## What they say

They use speech bubbles when idle, patrolling, fighting, eating, hurt and more, and they chat with
each other: short back-and-forth conversations, and a word whenever they share food or arrows. Only
NCOs (Corporal and up) also speak in chat, along with anything you need to know whatever the rank:
low health, being stuck, a promotion or demotion, a broken weapon, no food, or no arrows.

Rank shows in how they talk. Soldiers address each other by rank ("Sergeant", "First Sergeant",
"Sergeant Major"), and the conversation depends on who's talking to whom: two Privates joke around,
a Private is careful with a Staff Sergeant, a Sergeant looks after a Private, and old senior NCOs
trade dry remarks. When you walk up, someone notices, from a Private's "Here comes the Commander!"
to a First Sergeant reporting the troops squared away.

Someone's always in charge. The highest-ranking soldier in each group now and then says what a
leader of its rank would (a new Private First Class nervously, a Staff Sergeant by the book, a
Colonel like a Colonel), and one of the lower ranks answers. When it's no longer the highest rank
present, the new senior soldier takes over the talking.

Reports when you've been away. If your soldiers fight while you're more than 24 blocks off (still
within range for them to fight), the highest rank near you reports when you get back: how many
fights, how many enemies and of what kind, who killed the most, who did the most damage, the best
critical hits and shield blocks, and who fell. Then whoever did best has something to say: a junior
soldier brags to its sergeant, or a senior soldier who topped the list itself says it's no surprise
and gets called a bragger. Over 2,600 lines of dialogue in all.
