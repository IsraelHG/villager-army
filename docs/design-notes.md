# Design notes

Why things work the way they do. I write these down mostly so I remember what I was thinking, but if
you're wondering why something isn't simpler, or want to send me a change, start here.

The rule I keep coming back to: **a soldier should do what a sensible person would do in its place.**
Whenever I wasn't sure how something should work, that settled it.

## Ranks (1.1.0)

**Promotions are slow on purpose.** With the first numbers I tried, soldiers climbed so quickly that a
rank didn't tell you anything about them. So I raised the merit and the time for every rank, but more
merit alone only means more waiting. What I wanted was a record, so a promotion also asks for battles,
training, time in charge and awards. If you see a Master Sergeant, you know what it has been through.

**Senior promotions wait for you.** The lower ranks can look after themselves. Making someone a senior
NCO or an officer is a decision about your army, and those are more fun to make than to read about in
chat. If you disagree, there's an option for it either way.

**A career counts, not a good week (1.11.1).** Taking over a full rank used to go by form, which fades every day. A
veteran who had a quiet week could lose its rank to someone I hired days ago. Now it goes by merit, everything
they've done since they joined. Form only decides whether a soldier is active enough to move up at all.

**Warrant officers don't lead.** Before them, the only way past Specialist was to take charge of more people. That's
wrong for a soldier who is simply very good at its job, so warrant officers give up the command and
get stronger skills instead.

**The chain of command does work.** I didn't want ranks to be only a badge over someone's head. Leaders
pass your orders on to soldiers who are too far away to hear you, and each rank gives something to the
soldiers under it. Losing a good sergeant should hurt.

## Patrols (1.1.0)

**You record a route by walking it.** Placing points one by one works, and you can do that too, but
showing a soldier the way is quicker and carries more: where you ran, where you sneaked, where you
stopped to look over the wall. A guard that does all that looks like it knows the place.

**A fight doesn't end a patrol.** A guard that ignores a zombie is useless, and so is one that chases it
and never comes back. Soldiers deal with it and pick the route up where they left it.

## Supplies (1.2.0)

**Chests belong to the army, not to one soldier.** The first version tied a chest to each soldier, which
meant setting it again for everyone you hired. Now you mark a chest once. Soldiers go to the nearest one
that has what they need, and if it's empty they try the next.

**Every post keeps its own (1.12.0).** Going to the nearest chest sounded right, but with a crowd at one chest the
rest went on to the next, and the food in a guard tower fed the whole base. Now a soldier's chest is the one at
its post, and it waits its turn there. Someone else's chest is for when it has nothing left. You don't have to set
anything up for that. If you do want a chest that's only for your archers, you can assign it to them.

**Food and arrows are apart from gear.** Upkeep is something every soldier does all the time without
thinking about it. Choosing a sword isn't, so weapons and armor have their own block, with rules about
who gets first pick and one row that's only for you.

**Somebody carries it.** Items could have moved between chests by themselves. I'd rather see a soldier
with a barrel on its back walk across the yard. It also means supply lines are real: the route has to be
walkable, and a soldier that gets killed on the way drops its load.

**One main store.** With several chests to fill, it's easier to fill one and let the supply soldier handle
the rest. If you don't choose one, it evens them out, because that's what you'd do yourself.

**What goes out has to come back (1.6.0).** Soldiers pick things up all day, and it used to pile up in their
packs: one with 200 bread, another with four slots of arrows. Now the extras go in the chests. Comrades come
before the chest, since they're standing right there. Archers put special arrows away first, because
those are the ones I'd want to save for a real fight.

**Fair enough is enough (1.10.1).** Soldiers used to keep their food exactly even, so every meal set off another round
of trading. Nobody needs that. What matters is that no one goes hungry while the soldier next to them has a full pack.

**Rank eats first (1.11.0).** Food follows the same rule as weapons and armor: the best goes up. Bread is the exception.
Everyone gets it, whatever their rank. With only two kinds each, packs stay tidy, and there's a reason to throw something
out. Golden apples are left out of it because I'd rather decide myself who gets those.

## Movement (1.2.0)

**Speed was the reason they got stuck.** Soldiers used to race to wherever I sent them, several times
faster than a player can sprint. They overshot doorways, clipped corners and got caught on stairs. Better
pathfinding on its own wouldn't have helped, because a soldier moving that fast can't follow a good path
either, so the two had to change together.

**Then they were too slow.** My first fix brought them down to a stroll, which was safe but painful to
watch when you needed them somewhere. What's in now is the middle: a brisk walk to a post nearby, a jog
to a far one, a run at an enemy. They only slow down where it matters, at doors, stairs and sharp turns.

| Pace | Blocks a second | When |
|---|---|---|
| Patrol | 3.0 | Walking a round |
| Loaded | 4.0 | Carrying supplies |
| Walk | 4.9 | Sent to a post nearby (a player walks at about 4.3) |
| Jog | 5.8 | Sent somewhere far (a player sprints at about 5.6) |
| Run | 6.4 | Going after an enemy |
| Catching up | up to 10.5 | Left far behind you |

**Following is the exception.** You can sprint-jump, and being left behind is worse than looking hurried,
so a soldier runs faster the further back it is.

## The wounded (1.3.0)

**Losing a soldier was too quick.** You can put days into a Sergeant, and then a creeper you didn't see
takes it away in half a second. There was nothing to do about it either, except hire someone new. Now there
are two minutes in which you can still do something, and I think that's a better story however it ends.

**It can't make them immortal.** If going down cost nothing, nobody would ever die and none of it would
matter. So the time is short, it gets shorter when a soldier falls again soon, whoever gets up is weak, and
a really heavy blow still kills.

**Enemies leave them alone.** I thought about letting monsters finish the wounded off. That would mean
hardly anyone got saved, because the monster that knocked a soldier down is standing right there. The
clock is enough of an enemy.

**Medics go in, the rest finish the fight.** If every soldier dropped its sword to help, one wounded
Private could lose you the battle. A Medic is the one whose job it is to run in, and dragging someone out
before treating them is what you'd do too.

**Everybody can help.** An army without a Medic shouldn't have to stand and watch, so any soldier can do it.
It's just slow and not very good at it, which is a reason to bring a Medic.

## Levels (1.4.0)

**A promotion used to make soldiers weaker.** Levels started again at 1 with every rank, and took their
health and damage with them. So a Corporal I'd been bringing up for days became a Sergeant and was worse at
its job than the day before. Now a soldier keeps its level, and a promotion only ever adds.

**Levels and ranks do different things.** Levels are what a soldier has lived through, so they make it harder
to kill. Rank is what it has been trusted with, so it makes it hit harder and stand firmer. When both gave a
bit of everything, neither meant much.

**Rank makes good armor better, it doesn't replace it.** I first had every rank add half a point, and a General
in nothing but a shirt was as well protected as someone in chainmail. As a share of what it wears, rank is
worth more the better I equip a soldier, and armor going up the ranks makes sense.

**Classes should feel different later on, too.** A Shieldman and a Bowman started out different and then grew
the same way. Now each gets better at what it was hired for. The amounts are small per rank and sit in the
class files, so a data pack can give its own classes a trade.

**There's no last level, but there is a slope.** I didn't want a number where a soldier is finished. If every
level cost the same, though, a mob farm would turn out giants. Each one costs more than the last, so
you always get the next one, just not soon.

**Vitality had to grow with them.** Three extra hearts are a lot on a Private and nothing on a Colonel. Now a
good recruit pulls further ahead the longer you keep it, which makes it worth being picky in a village.

## Protecting someone (1.5.0)

**Guards who wait for the first hit are bad guards.** The order was there from the start, but soldiers only did
something once their charge was already bleeding. A villager doesn't survive many first hits. Now they look
at who's hunting it and at what's getting close.

**It works on anything alive.** I'd like to add workers one day, and they'll need guards. So the order knows
nothing about what it's guarding, only that it's a living thing, and it'll work on creatures I haven't
thought of yet.

**Losing sight of someone isn't the same as losing them.** Guards used to drop everything and walk back to me as
soon as their charge left the loaded chunks. Now they wait where they last saw it.

## Units (1.7.0)

**You pick, or they sort themselves, but never both in one unit.** I thought about filling the open places
next to the soldiers you picked. Then you'd never be sure who is in a squad, which was the whole problem.
A leader you've picked soldiers for has those soldiers and nobody else.

**A Lieutenant picks Sergeants, not thirty Privates.** A leader you pick brings its own soldiers along, so a
big unit is built the way a real one is: a few leaders, each with their own people. You can still give an
officer Privates directly if you want to.

**Small leaders have small units.** A Corporal in charge of forty soldiers would make every rank above it
pointless. The limits are a little higher than the units that form on their own, and there are none for
a company and up.

## Bonds and buffs (1.8.0)

**Staying together is worth something, but not everything.** At 5% you'll notice a squad that has been together
for ten days. You won't feel forced to keep a bad squad for the sake of it.

**Old bonds aren't lost.** I didn't want lending a soldier to another squad for an afternoon to cost ten days of
work. It starts over with the new leader and keeps what it had with the old one.

**The buff list shows what isn't working.** A list of active bonuses would be shorter, but then you'd never know
that the Sergeant Major is ten blocks too far away to help. Seeing the grey line is how you learn where to put
people.

## Shields and creepers (1.9.0)

**A shield is a reaction, not a pose.** Soldiers used to hold it up whenever they weren't swinging. It looked
busy and hardly blocked anything. Now it goes up because something is coming, and you can tell what they're
reacting to.

**Arrows are skill, melee is luck.** You can see an arrow coming, so a soldier who's facing it nearly always blocks it.
A sword at arm's length is another matter. If they blocked every hit, a Shieldman would never lose to a zombie.

**Creepers are everyone's job.** I used to have swordsmen ignore creepers, because walking up to one is how you
blow up your own squad. But that left an army without archers standing around while a creeper walked up to them.
Teaching them to hit and step back works better than looking the other way. It's also the one thing Defensive soldiers
don't wait for. Every other mob gives you a chance to answer the first hit.

**They can still be beaten.** Get behind them, catch them after a swing, or wear the shield out.

## The army list (1.10.0)

**One soldier's screen doesn't scale.** With five soldiers I knew who was hungry. With thirty I was opening thirty
inventories to find the one without arrows. The list exists to answer "who needs me?" first and everything else after.

**Pages instead of one giant table.** Everything at once would be twenty columns that fit no one's screen. Each page answers
one question, and the names stay where they are when you switch.

**Look from anywhere, touch from up close.** Reading, training and promoting are decisions, so they work from the list.
Taking a sword out of someone's hands isn't, so for that you walk over.

**The missing are part of the army.** A soldier in an unloaded chunk can't tell the game anything, but dropping it from
the list would make you think it's dead. So the last sighting is written down, with the place.

## Other mods

I play this in a medieval modpack, but the mod has to be complete without one. Anything that touches
another mod is optional, and the game tests run on plain Forge. If the game has no quivers, for example,
you don't get an empty quiver slot that nothing fits in.

The ServerCore option came from my own world. Soldiers stuttered as soon as I was a few chunks away, and
it turned out the pack slows distant mobs down to one update a second to save performance. That's a good
idea for cows and a bad one for a soldier on patrol, so hired soldiers opt out.
