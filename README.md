# Roulette

A casino roulette wheel for Wear OS (Galaxy Watch Ultra), seen straight from above.

The screen is the wheel. The light stays still while the rotor turns under it, and the highlights react to wrist motion.

## Status

Early probe: visuals and frame cost only. **There is no ball physics yet**; the ball follows a fixed orbit.

- European wheel, 37 pockets
- One OpenGL ES 3.0 fragment shader (`app/src/main/assets/wheel.frag`), no 3D engine
- On-screen readout: render size, fps, frame time

## Controls

- Drag around the wheel to spin it.
- Tap to switch the render size: 480, 400, 360 px.
- Press the hardware Back button to exit (swipe-to-dismiss is off).

## Build and install

Windows, JDK 17+, Android SDK 36, wireless debugging enabled on the watch.

```powershell
powershell -ExecutionPolicy Bypass -File .\run.ps1 -Pair <ip:pair-port> -Code <code> -Connect <ip:port>
```

Omit `-Pair` and `-Code` once the watch is paired.

## Roadmap

1. Measure frame time and heat on the watch; bake the geometry into textures if needed.
2. Ball physics in a pure Kotlin module with tests, including a fairness run.
3. Haptics, sound, the winning number shown large.
