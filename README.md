# JoyWalk

A GPS joystick for Android. It shows a floating joystick over other apps and moves your mock location at walking, jogging, biking or car speed.

## Build

**Option A: Android Studio.** Open this folder, let Gradle sync, then use Run ▶ with your phone connected.

**Option B: GitHub (works from your phone).** Upload this folder to a new GitHub repository. The included workflow builds the app automatically. Open the **Actions** tab, select the latest run and download **JoyWalk-apk**. Unzip it and install `app-debug.apk`; you'll need to allow installs from unknown sources.

## One-time phone setup

1. Settings → About phone → tap **Build number** 7 times to turn on Developer options.
2. Developer options → **Select mock location app** → JoyWalk.
3. Open JoyWalk and tap **Start joystick**. Grant location and "draw over other apps" when you're asked.

## Use

- Paste a starting point as `lat, lon`. In Google Maps you can long-press a spot to copy its coordinates.
- Drag the joystick: up is north. Tilting it only partway moves you more slowly.
- Speed presets: Walk 5, Jog 10, Bike 20 and Car 50 km/h.
- Move the panel by dragging **⠿ JoyWalk**. Tap ✕ to stop, and your real GPS comes back.
- Your last position is saved, so the next session continues from where you stopped.

## Notes

- Android only, because iOS doesn't allow apps to fake GPS.
- For the most reliable results, turn off Wi-Fi scanning and Bluetooth scanning under Settings → Location → Location services. Otherwise Google may sometimes snap you back to your real location.
- Some apps detect mock locations and refuse to work with them, mostly games and banking apps.
- To change the speeds, edit `PRESETS` in `OverlayService.kt`.
