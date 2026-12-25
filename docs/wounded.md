# Wounded soldiers and Medics

A hired soldier that takes a killing blow doesn't die on the spot. It goes down, and you have two minutes
to get it back on its feet.

## Going down

A soldier that's down lies on the ground and calls for help. You get its name, where it is and how long it
has in chat, and a countdown floats over it that you can see through walls. Enemies lose interest in it, but
it can still be hit by accident or by an explosion.

- It bleeds out in 2 minutes. The clock stops while someone is treating it or dragging it.
- Every point of damage it takes while it's down costs it 4 seconds.
- Going down again within 10 minutes halves the time it gets, down to 15 seconds at the least. A
  soldier that has been knocked down three times in one fight should be sent home.
- Some things still kill outright: falling out of the world, `/kill`, and one blow so hard it does the
  soldier's full health again on top of what it had left.

If nobody gets there in time it dies and drops its gear, as before. Soldiers for hire that you haven't
hired die the normal way.

## First aid

| Who | How long | With a bandage |
|---|---|---|
| A Medic | 5 seconds | half that |
| You | 6 seconds | half that |
| Any other soldier | 12 seconds | |

Hold right-click on a wounded soldier to treat it. A bandage in your hand is used up when it gets up. Other
players can help your soldiers too. Healing potions and anything else that heals also count: 8 points
of health is enough to get someone up.

A soldier gets up with a quarter of its health, another quarter if a Medic did the work, and another if a
bandage was used. Unless it was a Medic, it has Weakness for a minute.

Your soldiers help each other without being told. Ordinary soldiers finish the fight first and then see
to anyone within 16 blocks. Whoever saves a comrade gets merit and XP for it.

## Medics

Medics turn up for hire in villages, with a wooden sword, some bread and 8 bandages. They wear a white
armband with a green cross. Any soldier becomes one if you give it the Medic specialty (see
[Specialties and skills](ranks.md#specialties-and-skills)).

- A Medic goes to anyone who's down within 24 blocks, in the middle of a fight too, unless an enemy
  is right on top of it.
- If there are enemies close by, it drags the wounded soldier away from them first, towards you if you're
  the other way, and treats it there.
- When nobody is down, it bandages whoever nearby is under half health: other soldiers, itself, and you.
- It works without bandages, only slower and not as well. It'll tell you when it runs out.
- The Triage skill makes it patch up the wounded half again as fast.

To give an order to only your Medics, pick them at the bottom of the command wheel, or use
`/recruits follow medics`.

## Bandages

One wool and one string make four. Use one on a hurt soldier to give it 4 hearts (or a fifth of its health,
if that's more), or hold right-click to
use it on yourself for 2.

Put some in an [upkeep chest](supplies.md#upkeep-chests) and your Medics fetch their own: with fewer than 4
left they go for 16. Soldiers on supply duty don't carry bandages between chests, so stock those by hand.

## Turning it off

The `wounded` section of the [config](configuration.md#wounded) sets how long soldiers have, whether
ordinary soldiers give first aid, and whether any of this happens at all.
