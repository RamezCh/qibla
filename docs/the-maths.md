# The maths, for the curious

This is for anyone who read [how Qibla finds the direction](how-it-works.md) and asked "yes, but how does it *calculate* that?"

You can skip every formula and still follow along, because the words around it explain the same thing.

- [Directions are numbers](#directions-are-numbers)
- [Two tools: sine and cosine](#two-tools-sine-and-cosine)
- [Where is the Kaaba from here?](#where-is-the-kaaba-from-here)
- [Where are the sun and the moon?](#where-are-the-sun-and-the-moon)
- [A complete example](#a-complete-example)
- [The compass](#the-compass)
- [The map](#the-map)
- [Following your turn](#following-your-turn)
- [How sure is the app?](#how-sure-is-the-app)
- [Questions an uncle might ask](#questions-an-uncle-might-ask)

## Directions are numbers

Stand still and turn once around: that is 360 degrees. The app counts from north, clockwise. North is 0, east is 90, south is 180 and west is 270.

![Every direction is a number: north 0, east 90, south 180, west 270. In London, from the shadow at 68 degrees to the qibla at 119 degrees is 51 degrees to the right.](images/drawings/maths-numbers.svg)

So "how far must I turn?" is only a subtraction:

```math
\text{turn} = \text{qibla} - \text{the way you face}
```

If the answer is more than 180, the other way round is shorter, so the app adds or takes away 360. If you face 350 and the qibla is at 10, then 10 − 350 = −340. Add 360 and you get 20 to the right.

## Two tools: sine and cosine

These two words scare people, but they answer a simple question. **If I walk one step in some direction, how much of that step goes north, and how much goes east?**

- **Cosine** gives the north part.
- **Sine** gives the east part.

Walk straight north and the north part is 1 and the east part is 0. Walk northeast and both are about 0.71.

It also works backwards. If you know the east part and the north part, you can find the direction. That is called the **arctangent**, and the app uses it all the time.

## Where is the Kaaba from here?

Every place on Earth has two numbers. **Latitude** says how far north or south it is, and **longitude** says how far east or west. The app uses 21.4225 north and 39.8262 east for the Kaaba.

Now draw three points on a globe: you, the Kaaba and the North Pole. They make a triangle. Its sides are bent, because the Earth is round, but the rules for such triangles have been known for many centuries. About a thousand years ago, Muslim scholars such as al-Biruni already used them to calculate the qibla.

![You, the Kaaba and the North Pole make a triangle on the globe. The east part and the north part together give a direction.](images/drawings/maths-triangle.svg)

The rules tell us how much of the way sets off towards the east, and how much towards the north:

```math
\begin{aligned}
\text{east} &= \sin(\Delta)\cdot\cos(K) \\
\text{north} &= \cos(Y)\cdot\sin(K) - \sin(Y)\cdot\cos(K)\cdot\cos(\Delta)
\end{aligned}
```

*Y* is your latitude, *K* is the Kaaba's latitude, and *Δ* is the difference between the two longitudes.

**Try it for Trafalgar Square in London** (51.508 north, 0.128 west). The difference in longitude is 39.954.

- The east part is 0.60.
- The north part is −0.33. The minus means south.
- So: mostly east, a bit south. The arctangent turns this into **119 degrees**.

You can check this with the calculator on your phone. Make sure it is set to degrees.

**One more step.** The Earth isn't a perfect ball. It is slightly flattened, like a ball someone sat on. The app uses a more careful method for that shape, published by Thaddeus Vincenty in 1975. It starts with a guess and improves it again and again until nothing changes. For London the answer goes from 118.99 to 118.87 degrees. We compared the two methods for many places around the world, and they never differed by more than about 0.3 degrees.

## Where are the sun and the moon?

**The sun.** Think of a clock hand that goes around once a year. If it moved perfectly evenly, one multiplication would tell you where it is. The real motion is slightly uneven, because the Earth's path is not a perfect circle. So the app starts with the even clock hand and adds a small correction, which is never more than about 2 degrees.

**The moon.** This is the same idea, but the moon is restless, because the Earth and the sun both pull on it. The app starts with an even clock hand and adds up a long list of small corrections: 27 main ones for how far along its path the moon is, and 13 for how far above or below that path. The biggest is about 6 degrees, and the last ones are tiny.

**From space to your street.** Now the app knows where the sun or moon is in space. But you see it from your own spot on a turning Earth. The Earth turns 360 degrees in about a day, so about **15 degrees every hour**. From the exact time and your place, the app works out three numbers: how far the sun is to the east, to the north, and up. The arctangent of east and north gives its direction.

For the moon there is one extra detail. It is so close that people in different countries see it in slightly different places, by up to about 1 degree. The app corrects for that too.

## A complete example

Trafalgar Square, 21 June 2026, 4 in the afternoon. You find the thin shadow of a pole.

1. The app works out that the sun is at 247.5 degrees, a bit south of west.
2. A shadow points the opposite way, so take away half a circle: 247.5 − 180 = **67.5**. That is the way your phone points when it lies along the shadow.
3. The qibla is at **118.9**.
4. 118.9 − 67.5 = 51.4. The app says: turn right 51 degrees.

That is the whole trick. The moon works the same way without step 2, because you face the moon itself.

You can even predict the shadow. The sun is 46 degrees above the horizon, so a pole of 1 metre has a shadow of about 97 centimetres:

```math
\text{shadow length} = \frac{\text{pole height}}{\tan(\text{height of the sun})}
```

## The compass

**From the compass's north to true north.** A compass needle doesn't point exactly to the North Pole. If it points 4 degrees too far east where you are, the app adds 4:

```math
\text{true direction} = \text{compass direction} + \text{local difference}
```

The local difference comes from the World Magnetic Model. Scientists measure the Earth's magnetism and publish it as a list of 168 numbers, with another 168 for how it changes from year to year. The app puts your place and the date into that recipe. The recipe is good until 2030, and then the app needs new numbers.

**Is something else pulling?** The same recipe says how strongly the Earth should pull where you are, both level with the ground and downwards. The app compares this with what the phone feels.

Say the level pull should be 20 units, but the phone feels 3 units too much, and the downward pull is wrong by 4. Then some metal is adding its own pull. The app can't see how much of that goes sideways, which is the part that turns the needle, so it assumes a similar amount:

```math
\text{sideways} = \sqrt{\frac{3^2+4^2}{2}} \approx 3.5
\qquad
\text{possible error} = \arctan\!\left(\frac{3.5}{20}\right) \approx 10^\circ
```

Ten degrees is too much, so the app warns you. It is a sensible guess, not a measurement. If the metal pulls *only* sideways, this check can miss it.

## The map

**A street or wall** is a line between two points on the map. The app calculates its direction just like the way to the Kaaba, only over a few metres.

Longer is better. The app assumes that the ends of a wall on the map can be wrong by a bit more than half a metre each. For a wall of 10 metres, that can turn the line by about 5 degrees. For a street of 100 metres, it is only half a degree.

**A tower** depends on where *you* stand:

![Near the tower, a small mistake about your spot changes the direction a lot. Far away, the same mistake hardly matters.](images/drawings/maths-distance.svg)

```math
\text{possible error} = \arcsin\!\left(\frac{\text{mistake in the spots}}{\text{distance to the tower}}\right)
```

With a mistake of 15 metres, a tower 200 metres away gives an error of about 4 degrees. At 1 kilometre it is less than 1 degree. If the error could be more than 15 degrees, the app refuses the tower.

This is also why your exact location hardly matters for the qibla. The Kaaba is like a tower that is thousands of kilometres away. A mistake of 1 km at a distance of 4,000 km is about 0.014 degrees.

## Following your turn

The motion sensor doesn't know directions. It only feels **how fast** the phone turns. If you turn 30 degrees per second for 2 seconds, you turned 60 degrees:

```math
\text{angle turned} = \text{speed} \times \text{time}
```

The app does this many times a second and adds up all the little pieces. Each piece has a tiny mistake, and the mistakes add up as well. This is why it stops trusting the result after two minutes.

## How sure is the app?

There are several small sources of error, and they rarely all push the same way. So the app doesn't simply add them. It uses the rule of Pythagoras, the one about the triangle with sides 3, 4 and 5:

```math
\text{total} = \sqrt{a^2 + b^2 + c^2 + \dots}
```

For example, you line up with a shadow while the sun is 30 degrees high. The app assumes you can be about 3.2 degrees off. For every minute after that it allows another 1.5 degrees, so 3 degrees after two minutes. Together that is not 6.2 but about 4.4.

It allows more if the motion sensor hasn't settled yet.

If the total is 8 degrees or less, and the app has found no other problem, the reading counts as good, and the arrow can turn green.

**An honest note.** The directions of the Kaaba, the sun and the moon are solid maths. Numbers such as "3 degrees for aiming" and "1.5 degrees per minute" are different. They are our careful starting estimates, and we are still testing them on real phones.

## Questions an uncle might ask

**Why not just draw a straight line on a map?** A flat map stretches the Earth, so a straight line on it is usually not the shortest way. The globe doesn't lie.

**What if I am exactly on the other side of the Earth from the Kaaba?** Then every direction is equally short. That spot is in the South Pacific, so it is mostly a problem for sailors.

**Can the sun and moon maths be a little off?** Yes, by a few hundredths of a degree. Your hand is off by a hundred times more. We compare the results with NASA's positions, and the difference must stay within about 0.03 degrees.

**Does the internet do the calculating?** No. Your phone does all of it. Only the map pictures come from the internet, unless you saved them.

**Can I check the formulas in the app?** Yes, everything is open:

| What | Where |
|---|---|
| Direction to the Kaaba | [Geo.kt](../app/src/main/java/app/qibla/core/Geo.kt) |
| Sun and moon | [Sky.kt](../app/src/main/java/app/qibla/core/Sky.kt) |
| Compass north | [Magnetic.kt](../app/src/main/java/app/qibla/core/Magnetic.kt) |
| Streets, walls and towers | [MapLine.kt](../app/src/main/java/app/qibla/core/MapLine.kt) |
| Following your turn | [Inertial.kt](../app/src/main/java/app/qibla/core/Inertial.kt) and [Tracker.kt](../app/src/main/java/app/qibla/core/Tracker.kt) |
| How sure the app is | [Quality.kt](../app/src/main/java/app/qibla/core/Quality.kt) |
| The tests | [CoreTest.kt](../app/src/test/java/app/qibla/core/CoreTest.kt) |

The sun and moon formulas come from the book *Astronomical Algorithms* by Jean Meeus.
