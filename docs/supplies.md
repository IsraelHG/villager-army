# Supplies

Soldiers eat, shoot and wear out their gear. With a base of any size you don't want to be handing out
bread one soldier at a time, so there are three parts to this: chests for food and arrows, armories for
weapons and armor, and soldiers who keep both stocked.

## A setup that works

1. Put a chest near each place your soldiers stand guard, look at it, and give the Upkeep order.
2. Place an Armory near the barracks or the gate.
3. Choose one big chest and one armory as your stores. Look at each and give the Main supply order, then
   fill them.
4. Give one soldier Supply duty near the middle of the base. A Quartermaster is best, but anyone can.
5. From then on, you only fill the main two. `/recruits supplies` shows what's in all of them.

## Upkeep chests

Look at a chest or barrel (from other mods too) and give the Upkeep order: from then
on your whole army takes food and arrows from it, soldiers you hire later included. Mark as many as
you like.

- A soldier restocks before it runs out: under 4 meals it goes for 16, and under 16 arrows an archer
  goes for 64. It uses the nearest chest that has what it needs, so an empty one sends it on to the
  next.
- Two soldiers go to a chest at a time, so a wall never empties out all at once. Soldiers following
  you go only when you stand still, or when they've run out.
- Archers take plain arrows first. If you'd like someone to have the special ones, hand them over yourself.
- Medics take bandages as well: under 4 they go for 16.
- If every chest is empty, one of them tells you.

### Putting extras away

Soldiers don't only take from these chests. What they have too much of goes back in, for whoever needs it
next.

- **Food:** nobody carries more than 64. They stop picking it up at that point, share what they have with the
  comrades around them, and put what's left over in the nearest upkeep chest with room, the least filling
  food first.
- **Arrows:** one slot of arrows stays in the pack, and the rest goes in the chest, special ones first. What's in
  a quiver doesn't count.
- An archer always keeps at least 64 arrows, so if it has too few plain ones it holds on to some special ones.
  At a chest with plain arrows it swaps those for plain ones.
- They don't walk over for every arrow: a trip just to put things away happens at most every 30 seconds.
- Nothing gets thrown away. If every chest is full, or you have none, they hold on to it.

## Armories

Craft an Armory (a chest, four planks and four iron ingots) and place it. It holds six
rows of weapons, shields and armor for your army, and only you can open it. The top row is yours:
soldiers never touch it.

- Soldiers draw what they need: a weapon when theirs is gone, anything better than what they have, a
  fresh piece in place of one about to break, and a new shield for a shieldman. What they had goes
  on the rack for someone else. Higher ranks nearby get first pick, and gear you put on a soldier
  yourself stays on it.
- They leave what they don't need: weapons of another kind, spares beyond one, and armor picked up
  from a zombie that's no better than their own goes to the nearest armory with room.

## Supply duty

Give a soldier this order where you want it based, and it keeps every upkeep chest and
armory within 128 blocks stocked, on foot, with a barrel on its back. It walks steadily, a little
slower with a load, through doors, gates and up stairs.

- Aim Main supply at a chest and at an armory to choose the ones the others are filled from. The
  soldier tops up whichever is lowest: chests to 64 food and 128 arrows once they're down to half,
  armories to two pieces of each kind of gear. Gear piling up at an outlying armory goes back to the
  main one.
- Without a main one it evens them out: some from the fullest goes to the emptiest.
- Any soldier can do it, and several can share the work. A Quartermaster carries twice as much. If
  it's attacked it fights and then finishes the run, and it drops its load if it's killed.
- When the main chest runs dry, or something blocks the way, it tells you.
- Your chests and armories are labelled while the wheel is open, and when you look at one. They only
  work in loaded chunks, like everything else your soldiers do.
