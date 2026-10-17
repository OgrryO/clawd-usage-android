# clawd-usage-android

Your Claude plan limits on the Android home screen, with Clawd living in the widget.
It shows the same numbers as `/usage` in Claude Code, and Clawd reacts to what your
limits are doing.

**This is an Android port of [clawd-usage-winwidget](https://github.com/Enhed/clawd-usage-winwidget)
by [@Enhed](https://github.com/Enhed).** The layout, colors, Clawd's glyphs, every
animation, the hearts, the sky and the weather logic are ported line by line from the
original PowerShell/WPF code. Nothing was redesigned. All credit for the idea and the
design goes to the original project.

<img src="docs/widget.gif" alt="The large widget: Clawd runs while usage climbs, rain falls in the sky" width="420">

- **No server.** The phone asks Anthropic directly. Nothing runs on your computer and
  there is no backend in between.
- **Official numbers only.** You get the same session (5-hour), weekly and per-model
  (Fable) limits that claude.ai and `/usage` show. Reading them spends no tokens.
- **Clawd.** The crab from Claude Code's welcome screen, built from the same block glyphs.
  He sleeps when nothing is happening, runs while your usage climbs, sweats near the limit
  and lies belly-up when it's used up. Tap him for a random Claude Code animation and a heart.
- **Three widgets.** Small (2×2), medium (4×2) and large (4×4). All three can be resized,
  and each one adds more rows (Fable, activity, status, account) as space allows.
- **Material 3 Expressive settings.** The app uses dynamic colors, rounded segmented
  groups and expressive shapes, plus a live preview of the widget that you can tap.

| Small | Medium | Large |
|---|---|---|
| <img src="docs/small.png" width="200"> | <img src="docs/medium.png" width="300"> | <img src="docs/large.png" width="300"> |

<img src="docs/app.png" alt="The settings app" width="300">

## Install

Download the APK from [Releases](https://github.com/david-x3d/clawd-usage-android/releases)
and install it. You need Android 12 or newer. Open the app, sign in, then use
**Add widget** or long-press the home screen → Widgets → Clawd Usage.

## Sign in

You can sign in two ways. Both talk to Anthropic directly from the phone.

1. **Sign in with claude.ai** (recommended). The app opens claude.ai in a built-in
   browser and you log in as usual. After that it reads the same endpoint that claude.ai's
   own usage page uses. Google sign-in may not work inside an embedded browser. In that
   case, log in with your email and the code claude.ai sends you.
2. **OAuth token.** Paste a token from `claude setup-token`. The app reads Claude Code's
   OAuth usage endpoint with it.

The session stays on the phone. **Sign out** in the app removes it.

## What it shows

Everything matches the desktop widget unless noted.

- **Big number.** The current session (5-hour window). The bar turns green → yellow (60%) →
  red (85%), and you can change both thresholds.
- **resets in 3h 03m.** Time until the window resets, or the clock time if you turn on
  *Resets as clock time*.
- **WEEK** and **FABLE · WEEK.** The weekly limit and the separate weekly Fable limit. The
  Fable row is hidden when Anthropic doesn't report it. Other model-scoped limits show up
  here the same way.
- **ACTIVITY.** This replaces the desktop's SESSIONS row. A phone can't see the Claude Code
  processes on your computer, so the app works it out from the limits instead: *working*
  while your session usage is climbing, *idle* while the 5-hour window is open, and
  *nothing running* when it isn't. Clawd's mood comes from the same signal.
- **Service status** from status.claude.com.
- **Plan and account**, plus the time of the last update. The time is marked *stale*
  when it's old.

### Clawd

| situation | Clawd |
|---|---|
| no usage for 5 hours | burrows into the sand and sleeps, "z"s float up |
| the 5-hour window is open | wanders, looks around, whistles |
| 30 minutes with no new usage | dozes standing up, sometimes startles |
| usage is climbing | runs edge to edge with a focused squint, dust flying |
| usage stopped climbing | crouches and throws his arms up, like in Claude Code |
| you tap him | a random Claude Code animation (jump, spin, peekaboo, wink, boop, sneeze, coin hop…) and a heart |
| the 5-hour window resets | celebrates: two jumps, green "!", confetti |
| session above the red threshold | sweats and darts his eyes |
| session at 100% | lies belly-up with X eyes; tap him and his soul floats out on a string |

The three hearts in the header are his health. Each half-heart is about 16.7% of the
session limit that's left. Health changes how he moves. Full of energy, he walks faster
and hops. When he's tired, he yawns and slows down. Barely alive, he staggers and trips.

The **Clawd playground** in the app is the original's right-click developer menu. You can
force any mood, play any animation, set the hearts, or pick the time of day and the weather.

### Sky

The faint sky behind the number follows real sunrise and sunset. The sun moves along an
arc, and at night you get the moon in its actual phase and twinkling stars. Weather adds
clouds that drift with the wind, plus drizzle, rain, snow (it settles under Clawd's feet),
fog and thunderstorms.

Under **Location and time** you choose where the sky's weather, sunrise and sunset come from:

- **By IP**, the default. Same as the original: ipwho.is, with ipapi.co and ipinfo.io as fallbacks.
- **GPS.** The phone's location. You only need coarse location, and the app asks for it
  when you pick this.
- **Manual.** Latitude and longitude that you type in.

Weather comes from [Open-Meteo](https://open-meteo.com), falling back to
[met.no](https://api.met.no). Neither needs a key.

## How the widget animates

Android widgets can't run their own timer. So the app renders Clawd's next few seconds
ahead of time. It runs the original state machine at its real 60/90 ms pace and hands the
frames to the launcher as a flip-book. The loops close on themselves: a run there and back,
a stroll that walks home, a nap exactly one "z" long. Rain, snow and twinkling stars loop
too. Identical frames are shared, and every frame is cropped to what changes, so a widget
stays within the launcher's memory limit. One-shot animations (a tap, a reset, finishing
work) play once and then hand back to the loop.

Turn off **Animate on the home screen** if you'd rather save battery. The widgets then show
still frames.

## Languages

The app comes in English, German, Russian, French, Spanish, Portuguese (Brazil and Portugal),
Italian, Dutch, Polish, Ukrainian, Czech, Slovak, Slovenian, Croatian, Serbian, Bulgarian,
Romanian, Hungarian, Greek, Turkish, Swedish, Danish, Norwegian, Finnish, Estonian, Latvian,
Lithuanian, Catalan, Chinese (Simplified and Traditional), Japanese and Korean. The Russian
and French texts for Clawd and the weather come from the original.

Pick a language in the app or in Android's per-app language settings. The translations live
in `i18n/*.txt`, and `python3 i18n/gen.py` builds the resource files from them. Adding a
language means adding one more block there.

## Building

```bash
./gradlew assembleDebug
```

You need JDK 17 and the Android SDK (compile SDK 37). The code is Kotlin with Jetpack
Compose for the app. The widgets use plain RemoteViews.

| file | ported from |
|---|---|
| `clawd/ClawdArt.kt`, `clawd/MascotGeo.kt` | `lib/mascot.ps1` (glyphs, poses, sequences, geometry) |
| `clawd/Clawd.kt` | `lib/mascot.ps1`, `lib/mascot-step.ps1`, `lib/hearts.ps1` |
| `sky/Sky.kt`, `sky/Weather.kt` | `lib/sky.ps1`, `lib/weather.ps1` |
| `render/Card.kt`, `render/CardModel.kt` | `widget.xaml`, `lib/update.ps1`, `lib/format.ps1` |
| `data/ClaudeApi.kt` | `lib/usage.ps1` (the phone reads the same numbers over HTTPS instead of `claude -p /usage`) |

## Credits

- [clawd-usage-winwidget](https://github.com/Enhed/clawd-usage-winwidget) by
  [@Enhed](https://github.com/Enhed): the original widget this app is ported from.
- Clawd and Claude belong to Anthropic.

## License

[MIT](LICENSE), the same as the original. The original copyright notice is kept.

---

Not affiliated with Anthropic.
