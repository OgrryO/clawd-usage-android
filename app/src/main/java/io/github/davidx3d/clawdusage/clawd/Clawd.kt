package io.github.davidx3d.clawdusage.clawd

import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

/** What the renderer needs from one step of the mascot. Coordinates are mascot-area units. */
class MascotOut {
    var geo: MascotGeo? = null
    var rx = 0f
    var lift = 0f

    var zVisible = false; var zSize = 7f; var zOpacity = 1f; var zLeft = 0f; var zBottom = 0f
    var bubble = ""; var bubbleColor = 0; var bubbleLeft = 0f; var bubbleBottom = 0f
    var sweatVisible = false; var sweatOpacity = 1f; var sweatLeft = 0f; var sweatTop = 0f
    val dustVisible = BooleanArray(3); val dustOpacity = FloatArray(3); val dustLeft = FloatArray(3); val dustBottom = FloatArray(3)
    val confVisible = BooleanArray(12); val confLeft = FloatArray(12); val confBottom = FloatArray(12); val confWidth = FloatArray(12)
    var loveVisible = false; var loveOpacity = 1f; var loveLeft = 0f; var loveBottom = 0f
    var soulVisible = false; var soulRects: List<URect> = emptyList(); var soulOpacity = 1f; var soulLeft = 0f; var soulLiftTop = 0f
    var tag = ""

    // Hearts in the header.
    var heartsVisible = false; var heartsShow = 0; var heartsBeat = 1f; var halves: Int? = null
}

private class Confetto(var x: Double = 0.0, var y: Double = 0.0, var v: Double = 0.0, var d: Double = 0.0)

/**
 * Clawd's brain: a port of the mascot state machine of clawd-usage-winwidget
 * (Set-MascotMood, Start-MascotClick, Step-Mascot, Step-MascotAct, Step-Hearts).
 * One [step] is one tick of the original DispatcherTimer: 60 ms while a Claude Code
 * animation plays, 90 ms otherwise ([tickMs]).
 */
class Clawd(seed: Long = System.nanoTime(), var labels: (String) -> String = { it }) {
    val rnd = Random(seed)

    var x = -1.0; var dir = 1; var target: Double? = null; var look = 0
    var tick = 0; var blinkAt = 30
    var mood = "idle"; var crit = false; var idleSince = System.currentTimeMillis()
    var act: String? = null; var actT = 0
    var force: String? = null; var forceCrit = false; var demo = -1; var demoT = 0
    var pct: Int? = null; var halvesShown: Int? = null; var lostT = -1; var lostFrom = 0
    var forceHearts: Int? = null; var drainT = -1; var loveT = -1; var noteT = -1; var confT = -1
    var busy = -1; var waiting = 0; var lastReset: Long? = null; var lastPct: Int? = null
    var buried = false; var cur = "idle"
    /** Minutes without interaction before an idle Clawd dozes (10 on the desktop). */
    var dozeMinutes = 10.0
    /** Steps the long-running random acts (wave/stretch/yawn/jump...) are allowed to start. */
    var randomActs = true
    /** Set by the widget loop builder: walk back here and stay, so the loop closes seamlessly. */
    var homeX: Double? = null

    private val confetti = List(12) { Confetto() }
    val out = MascotOut()

    val tickMs: Long get() = if (act != null && ClawdSeqs.containsKey(act)) CLAWD_FRAME_MS else MASCOT_TICK_MS

    fun startAct(name: String) {
        act = name
        actT = 0
        if (name == "celebrate") startConfetti()
    }

    /** Entrance on widget start. */
    fun startEntrance() = startAct(ClawdEntranceActs[rnd.nextInt(ClawdEntranceActs.size)])

    // Click on the mascot - a random Claude Code animation and a heart, if it is
    // free. Lying with the limit exhausted - its soul leaves the body instead.
    fun click() {
        if (mood == "dead" || cur == "dead") {
            if (act == null) startAct("soul")
            return
        }
        loveT = 0
        // Asleep in the burrow - does not come out, just opens its eyes and looks around.
        if (buried && cur == "sleep") {
            if (act == null) startAct("stir")
            return
        }
        if (act != null) return
        startAct(ClawdClickActs[rnd.nextInt(ClawdClickActs.size)])
    }

    private fun startConfetti() {
        for (c in confetti) {
            c.x = x - 12 + rnd.nextDouble() * (MASCOT_W + 24)
            c.y = 34 + rnd.nextDouble() * 12
            c.v = 0.9 + rnd.nextDouble() * 1.2
            c.d = (rnd.nextDouble() - 0.5) * 0.8
        }
        confT = 0
    }

    /**
     * Set-MascotMood. The phone has no session registry, so the caller passes what it
     * can tell from the limits: [busyN] - usage is going up right now, [sessionsN] - the
     * 5-hour window is open. [waitingN] stays for the developer menu.
     */
    fun setMood(busyN: Int, waitingN: Int, sessionsN: Int, pctNow: Int?, sessionReset: Long?, critPercent: Int) {
        val newMood = when {
            pctNow != null && pctNow >= 100 -> "dead"
            waitingN > 0 -> "wait"
            busyN > 0 -> "work"
            sessionsN > 0 -> "idle"
            else -> "sleep"
        }
        if (newMood != mood) idleSince = System.currentTimeMillis()
        mood = newMood

        // A session finished its reply (rather than stopping to wait for us) - jump.
        if (busy > 0 && busyN < busy && waitingN <= waiting && act == null) startAct("jump")
        busy = busyN
        waiting = waitingN
        crit = pctNow != null && pctNow >= critPercent
        pct = pctNow

        // The 5-hour window reset: reset time moved forward, percent dropped - celebrate.
        if (sessionReset != null) {
            val lr = lastReset; val lp = lastPct
            if (lr != null && sessionReset > lr && lp != null && pctNow != null && pctNow < lp) startAct("celebrate")
            lastReset = sessionReset
            lastPct = pctNow
        }
    }

    // How many heart halves to show: 0..6, or null if there is no data.
    fun halves(): Int? {
        val h = when {
            forceHearts != null -> forceHearts!!
            force == "dead" -> 0
            pct != null -> ceil(max(0, 100 - pct!!) * 6 / 100.0).toInt()
            else -> return null
        }
        return min(6, max(0, h))
    }

    fun stopDemo() {
        demo = -1; demoT = 0
        force = null; forceCrit = false; act = null
        if (drainT >= 0) { drainT = -1; forceHearts = null }
    }

    private class DemoStep(val kind: String, val id: String)

    private val demoSteps: List<DemoStep> = listOf(
        DemoStep("mood", "sleep"), DemoStep("mood", "doze"), DemoStep("mood", "idle"),
        DemoStep("mood", "work"), DemoStep("crit", "work"), DemoStep("mood", "wait"),
        DemoStep("drain", "idle"),
    ) + MascotDemoActs.map { DemoStep("act", it) }

    val demoCount get() = demoSteps.size

    fun startDemo() { stopDemo(); demo = 0; demoT = 0 }

    private fun stepDemo() {
        val s = demoSteps[demo]
        if (demoT == 0) {
            forceCrit = false
            when (s.kind) {
                "mood" -> { force = s.id; act = null }
                "crit" -> { force = s.id; act = null; forceCrit = true }
                "act" -> { force = "idle"; target = null; startAct(s.id) }
                "drain" -> { force = "work"; act = null; drainT = 0 }
            }
        }
        demoT++
        val len = when (s.kind) {
            "act" -> MascotActs.getValue(s.id) + 12
            "drain" -> DRAIN_LEN + 10
            else -> 55
        }
        if (demoT >= len) {
            demoT = 0
            demo++
            if (demo >= demoSteps.size) stopDemo()
        }
    }

    // One-shot animation frame; returns the speech bubble text above the head.
    private fun stepAct(f: MFrame): String {
        val t = actT
        var bubble = ""
        val a = act!!
        val seq = ClawdSeqs[a]
        if (seq != null) {
            // Claude Code animations - frame by frame, the pose itself sets the gaze.
            val fr = seq[min(t, seq.size - 1)]
            f.eyes = fr.eyes; f.arms = fr.arms; f.feet = fr.feet; f.off = fr.off; f.x = fr.x
            f.facing = fr.facing; f.poof = fr.poof; f.shadow = fr.shadow
            f.look = 0
            if (a == "celebrate") bubble = "!"
        } else {
            when (a) {
                "wave" -> {
                    f.look = 0; f.eyes = "happy"
                    f.arms = if ((t / 4) % 2 != 0) "down" else "right"
                }
                "stretch" -> if (t in 4 until 18) { f.arms = "up"; f.eyes = "closed"; f.lift = 1.5 }
                "yawn" -> {
                    f.look = 0
                    f.eyes = if (t in 3 until 17) "yawn" else "closed"
                }
                "stumble" -> {
                    // Flops down (crouched, legs hidden), then gets up and stares, stunned.
                    if (t < 12) { f.off = 1; f.eyes = "closed" } else f.eyes = "wide"
                    f.look = 0
                }
                "soul" -> {
                    // Like in anime: the soul flies out of the open mouth on a thread, hangs over
                    // the body, then gets sucked back in - and the body twitches.
                    f.flip = true; f.look = 0
                    if (t < 6) {
                        f.eyes = "x"
                        f.feet = if (t % 2 != 0) "left" else "right"
                    } else if (t < SOUL_BACK + 6) {
                        f.eyes = "gasp"
                        f.soulT = t
                        f.soul = if (t < SOUL_UP) {
                            val k = (t - 6) / (SOUL_UP - 6.0)
                            SOUL_TOP * (1 - (1 - k) * (1 - k))        // floats out, slowing down
                        } else if (t < SOUL_BACK) {
                            SOUL_TOP + 1.5 * sin((t - SOUL_UP) / 2.5)
                        } else {
                            val k = (t - SOUL_BACK) / 6.0
                            SOUL_TOP * (1 - k * k)                    // snaps back in
                        }
                    } else if (t < SOUL_BACK + 9) {
                        f.eyes = "wide"; f.lift = 2.5                 // wakes for a moment
                    } else {
                        f.eyes = "x"
                    }
                }
                "burrow" -> {
                    // Looks around, digs with its legs sinking into the sand, and closes its eyes.
                    if (t < 4) {
                        f.look = if (t < 2) -1 else 1
                    } else if (t < 24) {
                        f.look = 0; f.eyes = "focus"
                        f.dig = min(BURROW_DIG, floor((t - 4) / 3.5).toInt())
                        f.feet = if ((t / 2) % 2 != 0) "left" else "right"
                        f.arms = if ((t / 2) % 2 != 0) "up" else "down"
                        f.spray = (t % 3) + 1
                    } else {
                        f.look = 0; f.dig = BURROW_DIG
                        f.eyes = if (t < 27) "blink" else "closed"
                    }
                }
                "unburrow" -> {
                    // Eyes wide, jumps out of the sand and shakes itself off.
                    f.look = 0
                    if (t < 3) {
                        f.dig = BURROW_DIG; f.eyes = "wide"
                    } else if (t < 9) {
                        f.dig = max(0, BURROW_DIG - (t - 3)); f.eyes = "wide"
                        f.arms = "up"; f.spray = (t % 3) + 1
                        if (t == 8) f.lift = 2.0
                    } else if (t < 21) {
                        f.eyes = "closed"
                        f.look = if ((t / 2) % 2 != 0) -1 else 1
                        f.feet = if ((t / 2) % 2 != 0) "left" else "right"
                        if (t < 15) f.spray = (t % 3) + 1
                    } else if (t < 23) {
                        f.eyes = "blink"
                    }
                }
                "stir" -> {
                    // Rises in the burrow, looks around and sinks back into the sand.
                    f.dig = if (t < 15) BURROW_DIG - 1 else BURROW_DIG
                    if (t < 3) { f.eyes = "wide"; f.look = 0 }
                    else if (t < 13) f.look = if (t < 8) -1 else 1
                    else if (t < 17) { f.eyes = "blink"; f.look = 0 }
                    else { f.eyes = "closed"; f.look = 0 }
                }
            }
        }
        actT++
        if (actT >= MascotActs.getValue(a)) act = null
        return bubble
    }

    /**
     * Step-Mascot. [span] - how far Clawd can walk in the mascot area (area width minus
     * his width); [mouseLook] - where the finger/cursor is relative to him (-1/0/1) or null;
     * [touched] - someone is interacting right now (keeps him from dozing off).
     */
    fun step(span: Double, mouseLook: Int? = null, touched: Boolean = false, now: Long = System.currentTimeMillis()): MascotOut {
        val o = out
        tick++
        // max(0.0, NaN) is NaN, and a NaN x never leaves: both checks below are false for it.
        val sp = if (span.isFinite()) max(0.0, span) else 0.0
        if (!x.isFinite() || x < 0) x = sp / 2
        if (x > sp) x = sp

        if (demo >= 0) stepDemo()
        if (drainT >= 0) {
            forceHearts = max(0, 6 - drainT / DRAIN_STEP)
            drainT++
            if (drainT >= DRAIN_LEN) { drainT = -1; forceHearts = null }
        }
        var md = force ?: mood
        // Zero hearts - always lies down, including when set manually.
        if (forceHearts != null && forceHearts == 0) md = "dead"
        // Health from hearts; no data - "fine".
        val halves = halves()
        val tierN = halves ?: 5
        val tier = HealthTiers.getValue(tierN)
        val perky = tier.speed >= 0.9   // lively enough to jump and whistle
        // A touch wakes him; long silence - dozes standing up.
        if (touched) idleSince = now
        if (md == "idle" && force == null && (now - idleSince) / 60000.0 >= dozeMinutes) md = "doze"

        // Falling asleep - burrows into the sand once the current animation finishes;
        // waking up - climbs out of the burrow at once, whatever is playing.
        if (md == "sleep") {
            if (!buried && act == null) { buried = true; startAct("burrow") }
        } else if (buried) {
            buried = false
            startAct("unburrow")
        }

        val f = MFrame()
        f.look = look
        cur = md
        var bubble = ""; var zzz = false; var canBlink = true; var dust = false

        if (act != null) {
            bubble = stepAct(f)
            canBlink = false
        } else {
            when (md) {
                "sleep" -> { f.dig = BURROW_DIG; f.eyes = "closed"; f.look = 0; zzz = true }
                "doze" -> {
                    // Nods off, and sometimes startles and goggles.
                    f.look = 0
                    val p = tick % 70
                    if (p < 6) {
                        f.eyes = "wide"
                        if (p < 2) f.lift = 1.5
                    } else {
                        f.eyes = "blink"; zzz = true
                    }
                }
                "dead" -> {
                    f.flip = true; f.eyes = "x"; f.look = 0
                    // Occasionally twitches his legs.
                    val p = tick % 50
                    if (p < 6) f.feet = if (p % 2 != 0) "left" else "right"
                }
                "wait" -> {
                    bubble = "?"; f.eyes = "wide"
                    f.look = mouseLook ?: 0
                    // Jumps and waves: hey, someone is waiting for you.
                    val p = tick % 40
                    if (p < 8) {
                        val k = p / 7.0
                        f.lift = 12 * k * (1 - k)
                        f.arms = "right"
                    }
                }
                else -> {
                    val speed: Double
                    if (md == "work") {
                        speed = 1.6 * tier.speed
                        // Runs from edge to edge.
                        if (target == null) target = if (dir > 0) sp else 0.0
                    } else {
                        speed = 0.6 * tier.speed
                        val hx = homeX
                        if (hx != null) {
                            if (target == null && abs(x - hx) > 1e-6) target = hx
                        } else if (target == null) {
                            if (rnd.nextInt(70) == 0) target = rnd.nextDouble() * sp
                            else if (rnd.nextInt(45) == 0) look = rnd.nextInt(-1, 2)
                            else if (randomActs && rnd.nextInt(400) == 0) startAct(listOf("wave", "stretch", "look")[rnd.nextInt(3)])
                        }
                    }
                    var walking = false
                    val tg = target
                    if (tg != null) {
                        val d = tg - x
                        if (abs(d) <= speed) {
                            x = tg; target = null
                            if (md == "work") dir = -dir
                        } else {
                            dir = sign(d).toInt()
                            x += speed * dir
                            look = dir
                            walking = true
                        }
                    }
                    if (walking) {
                        // The less energy, the slower the steps.
                        var stp = if (md == "work") 2 else 3
                        if (tier.speed < 0.8) stp++
                        if (tier.speed < 0.5) stp++
                        f.feet = if ((tick / stp) % 2 != 0) "left" else "right"
                        if (md == "work") {
                            if (f.feet == "left" && perky) f.lift = 1.0
                            dust = true
                            if (randomActs && perky && rnd.nextInt(150) == 0) startAct("jump")
                        } else if (perky && noteT < 0 && rnd.nextInt(80) == 0) {
                            noteT = 0   // whistles while walking
                        }
                        if (randomActs && tier.stumble > 0 && rnd.nextInt(tier.stumble) == 0) startAct("stumble")
                    } else if (crit || forceCrit) {
                        // Limit running out - eyes dart nervously.
                        look = if ((tick / 5) % 2 != 0) -1 else 1
                    } else {
                        // Standing - follows the finger.
                        if (mouseLook != null) look = mouseLook
                    }
                    f.look = look
                    if (md == "work") f.eyes = "focus"
                    // Full of energy - jumps for joy; tired - yawns.
                    if (act == null && randomActs) {
                        if (tier.hop > 0 && rnd.nextInt(tier.hop) == 0) startAct("jump")
                        if (tier.yawn > 0 && rnd.nextInt(tier.yawn) == 0) startAct("yawn")
                    }
                }
            }
        }

        // Tired eyes on top of the normal and working ones.
        if (tier.eyes != null && act == null && (f.eyes == "open" || f.eyes == "focus")) f.eyes = tier.eyes

        // Petted - pleased.
        if (loveT >= 0 && act == null && f.eyes == "open") f.eyes = "happy"
        // Whistling: notes, if there are no other bubbles.
        if (noteT >= 0) {
            if (bubble.isEmpty() && md == "idle") bubble = "♪"
            noteT++
            if (noteT >= 30) noteT = -1
        }

        if (canBlink && f.eyes == "open" && tick >= blinkAt) {
            f.eyes = "blink"
            if (tick >= blinkAt + 1) blinkAt = tick + rnd.nextInt(25, 70)
        }

        o.geo = MascotGeometry.get(f)
        // Barely alive - sways.
        var rx = x
        if (tier.stagger && md != "sleep" && md != "dead") rx += 1.5 * sin(tick / 3.0)
        o.rx = rx.roundToInt().toFloat()
        o.lift = f.lift.toFloat()

        // Sleep: a "z" floats up from behind the head and fades.
        o.zVisible = zzz
        if (zzz) {
            val p = (tick % 30) / 30.0
            o.zSize = (7 + 4 * p).toFloat()
            o.zOpacity = (1 - p).toFloat()
            val zb = if (f.dig > 0) 9 else if (f.off > 0) 12 else 19
            o.zLeft = (x + 28 + 3 * sin(p * 2 * PI)).toFloat()
            o.zBottom = (zb + 14 * p).toFloat()
        }

        // Bubble over the head: "?" - a session awaits a reply, "!" - celebration.
        o.bubble = bubble
        if (bubble.isNotEmpty()) {
            o.bubbleColor = when (bubble) {
                "?" -> 0xFFFBBF24.toInt()
                "!" -> 0xFF4ADE80.toInt()
                else -> 0xFF93C5FD.toInt()
            }
            o.bubbleLeft = (x + MASCOT_W / 2 - 6).toFloat()
            o.bubbleBottom = (22 + f.lift + 1.5 * sin(tick / 3.0)).toFloat()
        }

        // Session limit almost used up - sweats.
        o.sweatVisible = (crit || forceCrit || tier.sweat) && md != "sleep" && md != "dead"
        if (o.sweatVisible) {
            val p = (tick % 20) / 20.0
            o.sweatOpacity = (1 - p).toFloat()
            o.sweatLeft = if (f.look < 0) 31f else 2f
            o.sweatTop = (-2 + 6 * p - f.lift).toFloat()
        }

        stepHearts(o)

        // Dust from under the feet while running.
        for (i in 0 until 3) {
            o.dustVisible[i] = dust
            if (!dust) continue
            val p = ((tick + i * 3) % 9) / 9.0
            val dx = if (dir > 0) 4 - 8 * p - 2 * i else MASCOT_W - 6 + 8 * p + 2 * i
            o.dustOpacity[i] = (0.7 * (1 - p)).toFloat()
            o.dustLeft[i] = (x + dx).toFloat()
            o.dustBottom[i] = (4 * p).toFloat()
        }

        // Confetti: falls, drifts sideways and shimmers as it flips.
        if (confT >= 0) {
            for ((i, c) in confetti.withIndex()) {
                c.y -= c.v; c.x += c.d
                o.confVisible[i] = c.y > 0
                o.confWidth[i] = if (((tick + i) / 2) % 2 != 0) 2.5f else 1.2f
                o.confLeft[i] = c.x.toFloat()
                o.confBottom[i] = c.y.toFloat()
            }
            confT++
            if (confT >= 45) { confT = -1; o.confVisible.fill(false) }
        } else o.confVisible.fill(false)

        // Petted (click) - a heart floats up.
        o.loveVisible = loveT >= 0
        if (loveT >= 0) {
            val k = loveT / 20.0
            o.loveOpacity = (1 - k).toFloat()
            o.loveLeft = (x + MASCOT_W / 2 - 5 + 2 * sin(k * 6)).toFloat()
            o.loveBottom = (23 + f.lift + 14 * k).toFloat()
            loveT++
            if (loveT >= 20) loveT = -1
        }

        // A spirit leaves the mouth of the lying Clawd and shimmers.
        o.soulVisible = f.soul > 0.5
        if (o.soulVisible) {
            o.soulRects = soulGeo(f.soul, f.soulT)
            o.soulOpacity = (0.7 + 0.15 * sin(f.soulT / 1.7)).toFloat()
            o.soulLeft = (x + 9.5 * MASCOT_PX).toFloat()
            o.soulLiftTop = (f.lift + 6 * MASCOT_PY).toFloat()
        }

        // Developer mode caption: what is being shown now.
        var tag = ""
        if (demo >= 0 || force != null || forceCrit || forceHearts != null) {
            tag = when {
                drainT >= 0 -> if (md == "dead") labels("mood.dead") else labels("health.$tierN")
                act != null -> labels("act.$act")
                forceCrit -> labels("tag.sweat")
                else -> labels("mood.$md")
            }
            if (forceHearts != null && drainT < 0 && md != "dead") tag = "$tag · ${labels("health.$tierN")}"
            tag = if (demo >= 0) "demo ${demo + 1}/${demoSteps.size} · $tag" else "dev · $tag"
        }
        o.tag = tag
        return o
    }

    private fun stepHearts(o: MascotOut) {
        val h = halves()
        o.halves = h
        if (h == null) { o.heartsVisible = false; halvesShown = null; return }
        o.heartsVisible = true
        // Lost a heart - the lost part blinks for a couple of seconds.
        val prev = halvesShown
        if (prev != null && h < prev) { lostT = 0; lostFrom = prev }
        halvesShown = h
        var show = h
        if (lostT >= 0) {
            if (lostT % 4 < 2) show = lostFrom
            lostT++
            if (lostT >= 16) lostT = -1
        }
        o.heartsShow = show
        // Last bit of health left - the hearts beat.
        var beat = 1f
        if (h in 1..2) {
            val p = tick % 12
            if (p == 0) beat = 1.3f else if (p == 1) beat = 1.15f
        }
        o.heartsBeat = beat
    }

    // Geometry with the origin at the mouth: soul at height h, sways and pulls the thread.
    private fun soulGeo(h: Double, t: Int): List<URect> {
        val l = ArrayList<URect>()
        val p = SOUL_PX
        val sway = 2.5 * sin(t / 4.0)
        // Thread: from the mouth to the soul's tail, wiggles and smoothly follows the sway.
        val n = floor(h / p).toInt()
        for (i in 0 until n) {
            val k = i.toDouble() / max(1, n)
            val dx = sway * k + 1.2 * sin(t / 2.0 + i * 0.7) * sin(k * PI)
            l += URect(((dx / p).roundToInt() * p - p / 2).toFloat(), -(i + 1) * p, p, p)
        }
        val top = (-h - SoulArt.size * p).toFloat()
        val x0 = (sway / p).roundToInt() * p - 6 * p
        for (y in SoulArt.indices) {
            val row = SoulArt[y]; var x = 0
            while (x < row.length) {
                if (row[x] != '#') { x++; continue }
                val a = x
                while (x < row.length && row[x] == '#') x++
                l += URect(x0 + a * p, top + y * p, (x - a) * p, p)
            }
        }
        return l
    }

    // ---- persistence: the widget keeps one brain between updates ----

    fun toJson(span: Double): JSONObject = JSONObject().apply {
        put("xf", if (span > 0 && x >= 0) x / span else 0.5)
        put("dir", dir); put("look", look); put("mood", mood); put("buried", buried)
        put("busy", busy); put("waiting", waiting); put("idleSince", idleSince)
        lastReset?.let { put("lastReset", it) }; lastPct?.let { put("lastPct", it) }
        pct?.let { put("pct", it) }; put("crit", crit); put("tick", tick)
        halvesShown?.let { put("halves", it) }
    }

    fun loadJson(j: JSONObject, span: Double) {
        val xf = j.optDouble("xf", 0.5).takeIf { it.isFinite() } ?: 0.5
        x = xf * (if (span.isFinite()) max(0.0, span) else 0.0)
        dir = j.optInt("dir", 1); look = j.optInt("look", 0); mood = j.optString("mood", "idle")
        buried = j.optBoolean("buried", false); cur = mood
        busy = j.optInt("busy", -1); waiting = j.optInt("waiting", 0)
        idleSince = j.optLong("idleSince", System.currentTimeMillis())
        lastReset = if (j.has("lastReset")) j.getLong("lastReset") else null
        lastPct = if (j.has("lastPct")) j.getInt("lastPct") else null
        pct = if (j.has("pct")) j.getInt("pct") else null
        crit = j.optBoolean("crit", false); tick = j.optInt("tick", 0)
        halvesShown = if (j.has("halves")) j.getInt("halves") else null
        blinkAt = tick + 30
    }
}
