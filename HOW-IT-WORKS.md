# How Qibla finds the direction

You don't have to take the app's word for it. This page explains, in everyday words, what the app does with the compass, the sun, the moon and the map, and where each one can go wrong.

- [The idea behind all four](#the-idea-behind-all-four)
- [Compass](#compass)
- [Sun](#sun)
- [Moon](#moon)
- [Map](#map)
- [After you line up the phone](#after-you-line-up-the-phone)
- [What green means](#what-green-means)
- [How to check the app yourself](#how-to-check-the-app-yourself)

## The idea behind all four

Imagine a friend asks you the way to the station. You need to know two things: where the station is from here, and which way your friend is facing. Then you can say "turn left a bit".

The app does the same.

1. **Where is the Kaaba from here?** The Kaaba doesn't move, and your phone knows roughly where you are. From those two places the app works out the direction. This is only maths, and it needs no internet.
2. **Which way are you facing?** This is the hard part, because a phone doesn't simply know it. The compass, the sun, the moon and the map are four different ways to find out.

![1. Where is the Kaaba from here? 2. Which way are you facing? 3. Turn by the difference.](docs/images/drawings/how-idea.svg)

Then the app tells you how far to turn.

Curious about the calculations? [The maths, for the curious](THE-MATHS.md) explains the formulas in simple terms, with an example you can check yourself.

**What if my location is a little wrong?** It hardly matters when you are far from Makkah. If you are 4,000 km away and your location is wrong by a whole kilometre, the direction changes by much less than one degree. Close to the Kaaba it does matter, and there the app tells you when it can't show a direction.

**Why does the direction look odd on a flat map?** The app uses the shortest way over the round Earth. Stretch a string over a globe from New York to Makkah and it sets off towards the northeast, although Makkah is further south. A flat map hides this.

## Compass

**How it works.** The Earth is a weak, giant magnet. Your phone has a small sensor that feels it, just like the needle of an ordinary compass.

A compass needle doesn't point exactly to the North Pole. The difference depends on where you are, and scientists publish it for the whole world. The app corrects for it.

**What can go wrong.** The sensor can't tell the Earth from any other magnet. A car, a steel beam, a radiator, a speaker, a laptop or a magnetic phone case can pull it to the side. This is why a compass is often wrong indoors.

![Away from metal the needle points north. Near metal or a magnet it is pulled to the side.](docs/images/drawings/how-compass.svg)

**How the app watches out for that.**

- It knows how strong the Earth's pull should be where you are. If the phone feels something different, something else is pulling too.
- It compares the compass with the phone's motion sensor, which feels turning. If the compass swings but you didn't turn, something is disturbing it.

When it notices a problem, it tells you not to rely on the reading, or that the reading is uncertain. **It can't notice every problem.** Some metal pulls the compass aside in a way that looks normal to the phone.

**For a good result:** go outdoors or away from metal, and hold the phone flat. If the app asks you to set up the compass, follow its three movements.

## Sun

**How it works.** The sun's path across the sky is known very precisely. If you know the place, the date and the time, you know where the sun is. A shadow always points straight away from the sun, so the app also knows which way every shadow points right now.

You lay the phone along a shadow, with its top pointing away from the object that casts it. Now the app knows which way the phone points. Metal and magnets make no difference.

![1. Lay the phone along a thin shadow, its top pointing away from the pole. 2. Turn as the app says. A wide shadow is not exact enough.](docs/images/drawings/how-sun.svg)

You never need to look at the sun, and you never should.

**What can go wrong.**

- **A wide or blurry shadow.** This is the big one. In our own test, using a person's shadow gave results up to 20 degrees apart. Use something thin, straight and upright, like a pole or a hanging cord.
- **A crooked phone.** If the phone lies 10 degrees off the shadow, the qibla is 10 degrees off too.
- **A leaning pole or sloping ground.** Both shift the shadow.
- **A wrong clock.** The sun moves on, so a clock that is an hour wrong can turn the answer by 15 degrees or more. The app uses the time from satellites when it can get it. If it can't, and your phone's clock was set by hand, it asks you to check the time.

The app doesn't offer the sun when it is very low or almost overhead, because the shadow is then too long and faint or too short to use.

## Moon

**How it works.** The same idea as the sun, without the shadow. The app works out where the moon is for your place and time. You hold the phone flat and turn until you and the top of the phone face the moon. Now the app knows which way the phone points.

![1. Face the moon with the phone flat and tap the button. 2. Turn as the app says. The moon stays where it is. Keep the phone flat, don't lift it.](docs/images/drawings/how-moon.svg)

The moon is not the qibla. It is only a signpost whose direction the app knows. After you line up with it, the app tells you how far to turn.

**What can go wrong.**

- **Aiming by eye.** You are pointing a flat phone at something up in the sky, so it is easy to be a few degrees off. Face the moon squarely, and don't lift the phone towards it. The higher the moon, the harder this is.
- **A wrong clock,** just as with the sun.
- **Mistaking a bright lamp for the moon,** or not seeing the moon because of clouds. The app can't see the sky, so it only knows where the moon should be.

The app offers the moon only after dark, when it is neither too low nor too high and more than a thin crescent.

## Map

**How it works.** Streets and walls don't move, and the map knows which way they run. If you point the phone the same way as a street you can see, the app knows which way the phone points. Metal and magnets make no difference.

![Street: point the phone the same way as the arrows. Room: point it at your outer wall. Tower: point it straight at it.](docs/images/drawings/how-map.svg)

There are three ways to do it:

- **A street or wall you can see.** Tap it on the map. Arrows appear along it. Point the top of the phone the same way as the arrows. You can stand anywhere near it.
- **A room with no view.** Find your building and tap the outer wall of your room. Point the top of the phone straight at that wall, or rest its top edge against it.
- **Something far away, like a tower.** Mark your own spot on the map first, tap the tower, then point the phone at it.

**What can go wrong.**

- **Choosing the wrong wall or street.** Take a moment to be sure it is the one in front of you.
- **Facing the wrong way along the street.** Then the answer is exactly backwards. Check the arrows, and turn them around in the app if you need to.
- **A mistake in the map.** The map is drawn by volunteers of OpenStreetMap. It is usually good, but a building can be drawn a little crooked or be missing. A long, straight street or wall is safer than a short one.
- **Marking the wrong spot.** This matters only for something far away, like the tower. The nearer it is, the more your own spot matters.

The map needs internet, unless you saved your area beforehand.

## After you line up the phone

With the sun, the moon or the map, you line up once and tap "My phone is in position". Then you turn towards the qibla, and the phone has to keep track of how far you turned.

It does this with its motion sensor. Think of walking through your own house with your eyes closed. For a short while you know very well which way you face, but the longer you walk, the less sure you are. The phone is the same, so **after two minutes at most, the app asks you to line up again.** It also asks again if you leave the app.

![Just lined up, the phone is quite sure which way it points. After two minutes it is less sure, so line up again.](docs/images/drawings/how-turning.svg)

Some phones don't have this sensor. The app then only tells you how many degrees to turn, and you turn by yourself.

## What green means

![Grey arrow: don't rely on this. Black arrow: follow it and keep turning. Green arrow: you are facing the qibla.](docs/images/drawings/how-green.svg)

Grey means the app doesn't trust the reading. Black (white if your phone uses dark colours) means follow the arrow, and the app says so if the reading is uncertain.

Green means two things together: the arrow is within 3 degrees of straight ahead, and the app thinks its reading is good, which means off by about 8 degrees at most.

That "8 degrees" is the app's own estimate, not a promise. We are still testing these limits on real phones. **No phone can promise an exact direction,** and an app that says it can is not being honest with you.

## How to check the app yourself

The best check is to use two ways that have nothing to do with each other. For example, use the compass outdoors, and then line up with a street on the map. If both agree, you can be much more confident. If they disagree, one of them is wrong: move away from metal and try both again.

You can also compare the direction with a mosque you trust, or look at the green line on the map and see which streets and buildings it crosses.

What we have checked so far:

- **The maths** is tested automatically every time the app changes. The sun and moon positions are compared with NASA's, the correction for north with the official test values, and the direction formula with a published example.
- **The aiming** depends on your phone, your surroundings and your hand. No automatic test can check that for you, which is why the app shows its doubts instead of hiding them.

All the code is open. The calculations are in [this folder](app/src/main/java/app/qibla/core) and their tests are in [this one](app/src/test/java/app/qibla/core). If the app points the wrong way for you, please [tell us](CONTRIBUTING.md#report-a-wrong-direction), without sharing where you live.
