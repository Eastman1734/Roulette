**English** | [Русский](README.ru.md)

![Roulette for Wear OS](docs/hero.png)

A European roulette wheel for your wrist. Spin it with a finger, throw the ball, and feel it rattle around the watch until it drops into a pocket. Just the wheel: no bets, no chips.

<p align="center"><img src="docs/demo.webp" width="360" alt="A full throw: the ball circles the track, hits the rotor and settles"></p>

## How to play

![Swipe to spin, tap to throw, read the number](docs/how-to-play.png)

1. **Swipe** around the centre: the wheel takes the speed of your finger.
2. **Tap** while it turns: the ball is thrown against the rotor from the point you touched.
3. When the ball settles, the number appears in the colour of its pocket.

## The ball is simulated

No result is picked in advance. The ball is a rigid body in 3D, stepped every millisecond on a bowl with a 0.4 m radius. It bounces off the outer wall, 8 deflectors, the rotor and the 37 frets. Your tap sets where it starts and your swipe sets how fast the wheel turns; the only random number is the launch speed of the ball.

<p align="center"><img src="docs/trajectory.png" width="480" alt="Path of one throw with the strongest impacts circled"></p>

*One throw: the path goes from light to dark, circles mark hard impacts.*

## Feel and looks

- **Haptics.** Hard hits are felt as ticks whose strength follows the impact speed.
- **Live highlights.** Reflections on wood and brass move with your wrist.
- **Sharp on any screen.** Drawn at the watch’s own resolution with 2×2 supersampling; a slow GPU drops to one sample while things move.
- **Battery aware.** Shape and materials are computed once into textures. The screen redraws at full rate for the ball, at half rate for a coasting wheel, and a still picture is redrawn only when the highlights move.
- **Standalone.** No phone app. The only permission is vibration.

## Install

Requires Wear OS 3 or newer (API 30+) with OpenGL ES 3.0.

1. Download the APK from [Releases](https://github.com/Eastman1734/Roulette/releases/latest).
2. Turn on wireless debugging on the watch and connect with `adb connect <ip:port>` (pair first with `adb pair` if needed).
3. `adb install -r Roulette-1.2.apk`

If a build signed with a different key is already installed, uninstall it first. This includes 1.0 and 1.1, which were signed with a debug key.

## Build from source

You need JDK 17+ and the Android SDK (platform 36). On Windows:

```powershell
.\run.ps1 -Connect <ip:port>                               # build, install, start
.\run.ps1 -Pair <ip:port> -Code <code> -Connect <ip:port>  # first time
```

Elsewhere: `sh gradlew :app:assembleRelease`.

## Code map

| File | What it does |
|---|---|
| `Physics.kt` | ball and rotor simulation |
| `MainActivity.kt` | touch, rendering loop, haptics, tilt |
| `assets/bake.frag` | bakes the wheel geometry and materials once |
| `assets/wheel.frag` | lights the wheel and draws the ball |

<sub>Wheel images are rendered with the game’s own shaders and physics; the watch body around them is decorative.</sub>
