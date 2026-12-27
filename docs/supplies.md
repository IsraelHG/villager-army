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

Look at a chest or barrel (from other mods too) and give the Upkeep order. Mark one at every post, and the
soldiers there take their food and arrows from it, the ones you hire later included. Mark as many as you like.

### Who uses which chest

1. Every soldier has its own chest: the one closest to its post, and any that stand right beside it (within 6
   blocks, on about the same floor), so you can keep food in one and arrows in the next. The two archers in a
   tower use the chest in the tower. Give them a new post and they use the closest chest there. Soldiers
   following you, or walking a route, use whichever is closest at the time.
2. If their own chest is out of something, they go to your main chest.
3. Any other chest is for emergencies: they only go there with no food or no arrows left at all.

Look at a chest to see how many soldiers have it as their own, and how much food and how many arrows are in it.
Open the command wheel to see that over all your chests at once.

### Assigning a chest

To keep a chest for certain soldiers, pick them at the bottom of the command wheel (one of your groups, your
archers, a leader's unit), look at the chest and give the Assign chest order on the Logistics page.

- They go to that chest first, even if another one is closer. Nobody else ever takes from it, not even a
  soldier with nothing left.
- If they're posted more than 64 blocks away from it, they use the closest open chest there instead.
- Giving the order again replaces the soldiers who had it. The Upkeep order opens the chest to everyone.
- When the last soldier it was assigned to dies, leaves or gets another chest, it's open to everyone again.
- Soldiers on supply duty still fill it, but never take from it for another chest.
- Your main chest can't be assigned, since every other chest is filled from it.

- A soldier restocks before it runs out: under 4 meals it goes for 16, and under 16 arrows an archer
  goes for 64.
- Two soldiers go to a chest at a time, so a wall never empties out all at once. The rest wait for a place
  instead of trying another chest. Soldiers following
  you go only when you stand still, or when they've run out.
- Archers take plain arrows first. If you'd like someone to have the special ones, hand them over yourself.
- Medics take bandages as well: under 4 they go for 16.
- If a soldier can't get to a chest, it leaves it alone for two minutes and uses the next closest.
- If every chest it may use is empty, it tells you.

### Putting extras away

Soldiers don't only take from these chests. What they have too much of goes back in, for whoever needs it
next.

- **Food:** nobody carries more than 64 meals, or more than [two kinds](soldiers.md#sharing-gear). They share what
  they have with the comrades around them, and put what's left over in their own upkeep chest, or in the main one if it's full.
- **Arrows:** one slot of arrows stays in the pack, and the rest goes in the chest, special ones first. What's in
  a quiver doesn't count.
- An archer always keeps at least 64 arrows, so if it has too few plain ones it holds on to some special ones.
  At a chest with plain arrows it swaps those for plain ones.
- They don't walk over for every arrow: a trip just to put things away happens at most every 30 seconds.
- If those are full, or you have none, they hold on to it, except for a third kind of food. That gets thrown out.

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
