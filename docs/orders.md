# Orders and movement

## The command wheel

Look at a spot or a mob first, then hold X. The pointer starts in the middle: move it
toward a command and let go of X to give it. Let go without pointing at anything and the wheel stays
open for clicking. Pages are tabs along the top (or scroll), and the wheel shows what the order will
target. Along the bottom you pick who listens: everyone, one unit type, all melee, all ranged, your Medics, or
one of your own groups (digits pick them too).

The Army list button in the top right corner opens [the army list](army-list.md).

| Page | Orders |
|---|---|
| Movement | Move here, Follow me, Wander, Hold position, Forward, Backward, Back to position, Patrol the area, Roam when idle |
| Stance | Passive, Defensive, Aggressive, Raid (see [Stances](#stances)) |
| Combat | Attack, Forget targets, Follow and protect (see [Protecting someone](#protecting-someone)), Fire at will, Hold fire, Shields up/down, Strategic fire |
| Formation | Loose, Line, Column, Square, Wedge, Circle |
| Logistics | Upkeep, Assign chest, Clear upkeep, Main supply, Supply duty, Rest area, Mount, Dismount, Back to mount |

Right-click one of your recruits to switch it between Follow, Hold and Patrol. It answers you in
chat, whatever its rank. Crouch + right-click opens its inventory.

To attack an area, aim the Attack order at the ground and a red circle shows the area. Hostile mobs
inside it are attacked first, then your soldiers go back to fighting whatever they see.

## Stances

There are four:

- Passive: never attack anything, even when hit. They do step away from a creeper that's about to blow.
- Defensive: only fight when you or they get attacked, or when a creeper is after you, them or anyone else on
  your side. Waiting for a creeper to strike first is one hit too late.
- Aggressive: attack any threat on sight (hostile mobs, or anything after you or your army) and join
  your fights.
- Raid: attack every living thing in sight that isn't on your side, villagers included.

## Protecting someone

Look at whoever needs guarding, hold X and pick Follow and protect on the Combat page. It works on any living
thing: another player, a villager, your horse, one of your own soldiers, or a mob from another mod. Pick a
group along the bottom first if only some of your soldiers should go.

- They go where it goes, each with a place of its own around it.
- They don't wait for the first hit. Anything that's after it gets attacked within 24 blocks, and so does any
  hostile mob that comes within 12 blocks in plain sight. Whatever hurts it comes first.
- That includes creepers. They go out to meet one, so it's dealt with before it gets to the one they guard.
- Nobody in your army attacks it, whatever their stance. You can protect a zombie if you like, but nobody has
  told the zombie.
- Medics bandage it when it's under half health.
- If they lose sight of it (it's too far off to be loaded, in another dimension, or logged off), they wait where they
  last saw it and tell you where that is. If it dies, they go back to following you.

Passive soldiers turn Defensive when you give this order, since they couldn't protect anyone otherwise. Hover over
the movement button on a soldier's screen to see who it's protecting. Any other movement order ends it.

If you make mods: call `protect(LivingEntity)` on a `RecruitEntity`, on the server, and it's the same as the order.

## Groups

Click the + at the end of the wheel's bottom row to make a group, named however
you like, and put the soldiers selected right then in it (say, all your crossbowmen). Make as many
as you want (up to 64). Right-click a group on the wheel to rename or delete it, and click the unit
box on a soldier's screen to move it between groups. Give an order to a group and only that group
obeys: call your scouts to follow you and the rest stay put. The highest rank in a group you call
answers for it, the way its rank would, and when you bring the group back to the rest of the army,
it announces the return and the main body's senior soldier answers.

## Formations

Formations put the right soldiers up front: fighters first, the highest rank in the middle of the
front rank, then the most health, then the best Vitality. Archers and crossbowmen fill in right
behind the last fighters, the higher ranks nearer the front.

## Following, moving and holding

Recruits never teleport, and they move like soldiers: a brisk walk a little quicker
than yours, and a run a little faster than your sprint. Sent to a post, they march there at a walk,
or a jog if it's far, and stop on the spot. Going after an enemy, they run, ease to a jog as they
close in and walk the last few blocks so they arrive ready to swing. Following you, the further
behind they fall the faster they run, so they never fall behind a sprint-jumping player, without
racing ahead of you. When you stop, they wait a few seconds, then patrol around you at an unhurried
walk with only short stops. They stay out of fire.

Move here means hold. Recruits sent somewhere stay there until you call them back. If the exact spot
can't be reached, they take the nearest spot they can.

Holding a position doesn't mean standing still in a fight. A soldier holding a post goes after
threats within 16 blocks of it, and walks back to the post once the fight is over.

## Getting around

They find their way like people do. They open wooden doors and fence gates a step before reaching
them and shut them again once they've moved on, unless someone is right behind them, and they leave
open whatever was standing open. They slow down for doorways, stairs, steps and sharp corners, walk
straight across open ground instead of zigzagging, climb stairs, jump up one-block steps, and
squeeze along one-wide passages. A soldier that gets caught on something jumps, then tries another
way.

They jump gaps. A hole in the way or a gap between two platforms gets jumped instead of walked
around: up to four blocks on the level, three onto a block one higher.

They climb ladders and vines, up and down, to follow you or reach a post.

Single file through tight spots. Doors, one-block bridges, narrow stairs and gaps in walls are taken
one at a time instead of in a shoving crowd: whoever is in charge first, then the melee soldiers by
rank, then the ranged ones by rank and level. Nobody waits more than three seconds.

A soldier that ends up trapped somewhere it can't get out of tells you, and reminds you every two
minutes until you get it out.

To have soldiers walk a set round, see [Patrol routes](patrols.md).
