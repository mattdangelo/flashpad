---
name: readme-demo
description: Re-record the README demo gif (repo/demo.gif) on a connected Android device, in the phone outline with the glow that follows the flashlight. Use when the UI changes and the README gif is out of date, or when asked to make a new demo gif.
---

# README demo gif

`repo/demo.gif` is two screen recordings, one after the other, composited into a phone outline on a dark background:
dragging the pad up and down then SOS, and then recording a preset, playing it, stopping it and deleting it. The glow
around the phone and the halo follow the pad's brightness. It's 400x720 at 25 fps, at the top of the README. Both
recordings start and end with only SOS in the hotbar, so the gif loops without a jump.

Everything is done by `scripts/demo.py` (Python 3 with numpy and Pillow; ffmpeg, ffprobe and adb). It finds adb on the
`PATH`, or in `$ADB`, or falls back to `F:\Android\SDK\platform-tools\adb.exe`.

## Steps

1. Install the current build on the device and open Flashpad. Delete every recorded preset, so the hotbar shows only
   SOS and the record button.
2. `python scripts/demo.py layout` measures the pad on the device. If it differs from the constants at the top of
   `demo.py` (written for a Pixel 9 Pro XL at display size 1008x2244), update them. Do the same for the hotbar positions
   (`SOS_XY`, `RECORD_XY`, `PRESET1_XY`, measured as the centres of the light pixels) if the hotbar has moved.
3. `python scripts/demo.py fit` fits the phone outline, background and glow from the current `repo/demo.gif`, so the
   frame stays identical from one version to the next. Run it before building `demo.gif` over itself.
4. `python scripts/demo.py record demo`, then `python scripts/demo.py record presets`. Each records the device with
   `screenrecord` while driving it with `input`. The status bar is switched to demo mode for the recording (and back
   after). The presets recording ends by deleting the preset it made: check the hotbar shows only SOS again.
5. `python scripts/demo.py build` writes `repo/demo.gif`.
6. Look at a few frames of it before committing, e.g. with Pillow: `im.seek(i); im.convert('RGB').save(...)`.

Work files (recordings, frames, the fitted model) go to `%TEMP%/flashpad-demo` unless you pass `--work`.

## How it stays smooth

- `adb shell input` is slow (about 110 ms a command), so the drag is recorded slowly, in 6 px steps, and then retimed.
  Each gif frame follows a cubic ease-in-out curve and shows the capture whose pad brightness is closest to the curve.
  The pad's colour encodes its brightness (DarkGray to LightGray), so it's read from a pad pixel.
- `screenrecord` writes a frame only when the screen changes. Frames are kept with their timestamps (`pts.txt`), and
  the real-time parts (SOS, presets) show the frame on screen at each 40 ms tick.
- The touch dot is drawn in post, not with Android's show-touches. That lets it sit exactly where the scripted finger is:
  the drag ends with the dot centred in the sun (brightness 0.5). Taps on the hotbar show the dot for 4 frames, up to
  the frame where the tap takes effect.
- The status bar strip comes from the first frame of the old gif (a clean 12:00, wifi and battery), so notification
  icons on the device don't matter.
- The presets part shows two loops of the preset. It cuts from the pause before the third loop to just after the real
  stop tap. Every loop looks the same, so the cut doesn't show.
- The gif uses one palette and no dithering: the frames are almost entirely grey, so 256 colours hold them exactly.

## Changing the gif

The timelines are in `build_demo` (frame numbers of the holds and drags, and when SOS starts) and `build_presets`
(the number of loops, the tail). The scripted input is in `demo_script` and `presets_script`. The preset presses are in
`PRESET_TAPS`.
