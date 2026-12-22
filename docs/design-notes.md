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

**Food and arrows are apart from gear.** Upkeep is something every soldier does all the time without
thinking about it. Choosing a sword isn't, so weapons and armor have their own block, with rules about
who gets first pick and one row that's only for you.

**Somebody carries it.** Items could have moved between chests by themselves. I'd rather see a soldier
with a barrel on its back walk across the yard. It also means supply lines are real: the route has to be
walkable, and a soldier that gets killed on the way drops its load.

**One main store.** With several chests to fill, it's easier to fill one and let the supply soldier handle
the rest. If you don't choose one, it evens them out, because that's what you'd do yourself.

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

## Other mods

I play this in a medieval modpack, but the mod has to be complete without one. Anything that touches
another mod is optional, and the game tests run on plain Forge. If the game has no quivers, for example,
you don't get an empty quiver slot that nothing fits in.

The ServerCore option came from my own world. Soldiers stuttered as soon as I was a few chunks away, and
it turned out the pack slows distant mobs down to one update a second to save performance. That's a good
idea for cows and a bad one for a soldier on patrol, so hired soldiers opt out.
