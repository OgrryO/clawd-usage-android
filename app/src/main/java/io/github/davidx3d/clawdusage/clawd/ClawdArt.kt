package io.github.davidx3d.clawdusage.clawd

// Port of lib/mascot.ps1 from clawd-usage-winwidget.
// Clawd from the Claude Code welcome screen - built from the same block glyphs as in
// the terminal, with the same click animations. Clawd is 9 cells by 3 rows. Each cell
// is split into 2x4 pixels: that way quadrant glyphs and the "lower quarter" (eyelid)
// fit the grid losslessly, and a pixel comes out almost square, as in the terminal.

const val CLAWD_COLS = 9
const val CLAWD_ROWS = 3
const val MASCOT_PX = 2.0f
const val MASCOT_PY = 2.2f
const val MASCOT_W = 2 * CLAWD_COLS * MASCOT_PX
const val MASCOT_H = 4 * CLAWD_ROWS * MASCOT_PY
// The lower half of the legs row is empty - the canvas is lowered by it to the "ground".
const val MASCOT_SINK = 2 * MASCOT_PY

// Glyph quadrants as bits: 1 - top-left, 2 - top-right, 4 - bottom-left, 8 - bottom-right.
val ClawdQuad: Map<Char, Int> = mapOf(
    ' ' to 0, '█' to 15, '▀' to 3, '▄' to 12, '▌' to 5, '▐' to 10, '▘' to 1, '▝' to 2,
    '▖' to 4, '▗' to 8, '▛' to 7, '▜' to 11, '▙' to 13, '▟' to 14,
)

class Arms(val r1L: String, val r1R: String, val r2L: String, val r2R: String)

// Arms: what sits left and right of the eyes (row 0) and of the chest (row 1).
val ClawdArms: Map<String, Arms> = mapOf(
    "down" to Arms(" ▐", "", "▝▜", "█▀"),
    "up" to Arms("▗▟", "▄", " ▜", "█▘"),
    "right" to Arms(" ▐", "▄", "▝▜", "█▘"),   // one-up in Claude Code
    "left" to Arms("▗▟", "", " ▜", "█▀"),
)
val ClawdFeet: Map<String, String> = mapOf(
    "both" to " ▝▝   ▝▝ ",
    "left" to " ▝▝      ",
    "right" to "      ▝▝ ",
)

class FacingRow(val glyphs: String, val from: Int, val to: Int)

// Turns in place: glyph rows and columns from..to where the black face shows.
val ClawdFacing: Map<String, List<FacingRow>> = mapOf(
    "right-12" to listOf(FacingRow(" ▐█▜██▛█ ", 2, 8), FacingRow("▝▜██████▀", 2, 7), FacingRow(" ▝▝   ▝▝ ", 0, 0)),
    "right-30" to listOf(FacingRow("  █▛██▛▌ ", 2, 7), FacingRow(" ▝█████▛ ", 2, 7), FacingRow("  ▘▘  ▘▘ ", 0, 0)),
    "right-55" to listOf(FacingRow("  ▐█▛█▜  ", 3, 7), FacingRow("  ▐████  ", 3, 7), FacingRow("  ▝▝ ▝▝  ", 0, 0)),
    "right-75" to listOf(FacingRow("   ██▛▌  ", 3, 6), FacingRow("   ███▌  ", 3, 6), FacingRow("   ▘  ▘  ", 0, 0)),
    "edge" to listOf(FacingRow("   ▐██   ", 4, 6), FacingRow("   ▐██   ", 4, 6), FacingRow("   ▝ ▝   ", 0, 0)),
    "back-105" to listOf(FacingRow("   ███▌  ", 3, 6), FacingRow("   ███▌  ", 3, 6), FacingRow("   ▘  ▘  ", 0, 0)),
    "back-125" to listOf(FacingRow("  ▐████  ", 3, 7), FacingRow("  ▐████  ", 3, 7), FacingRow("  ▝▝ ▝▝  ", 0, 0)),
    "back-150" to listOf(FacingRow("  █████▌ ", 2, 7), FacingRow(" ▝█████▛ ", 2, 7), FacingRow("  ▘▘  ▘▘ ", 0, 0)),
    "back" to listOf(FacingRow(" ▐██████ ", 2, 8), FacingRow("▝▜██████▀", 2, 7), FacingRow(" ▝▝   ▝▝ ", 0, 0)),
    "left-75" to listOf(FacingRow("   ▛██▌  ", 3, 6), FacingRow("   ███▌  ", 3, 6), FacingRow("   ▘  ▘  ", 0, 0)),
    "left-55" to listOf(FacingRow("  ▐▜▛██  ", 3, 7), FacingRow("  ▐████  ", 3, 7), FacingRow("  ▝▝ ▝▝  ", 0, 0)),
    "left-30" to listOf(FacingRow("  ▛██▛█▌ ", 2, 7), FacingRow(" ▝█████▛ ", 2, 7), FacingRow("  ▘▘  ▘▘ ", 0, 0)),
    "left-12" to listOf(FacingRow(" ▐▛███▜█ ", 2, 8), FacingRow("▝▜██████▀", 2, 7), FacingRow(" ▝▝   ▝▝ ", 0, 0)),
)

// Eyes: black pixels "dx,dy" from the top-left corner of the eye cell
// (columns 2 and 6 of the first row). With ";" - left and right eye separately.
// open/left/right/closed/wink - exactly as in Claude Code, the rest are custom.
val EyeShapes: Map<String, String> = mapOf(
    "open" to "1,2 1,3",                         // normal
    "left" to "0,0 0,1",                         // looking left
    "right" to "2,0 2,1",                        // looking right
    "closed" to "0,3 1,3",                       // eyelid line, asleep
    "blink" to "0,3 1,3",                        // blink
    "wink" to "1,2 1,3;0,3 1,3",                 // wink
    "happy" to "0,3 1,2 2,3",                    // happy ^ ^
    "focus" to "1,3",                            // focused squint
    "wide" to "0,1 1,1 0,2 1,2 0,3 1,3",         // wide open
    "x" to "0,1 2,1 1,2 0,3 2,3",                // crosses
    "yawn" to "0,3 1,3",                         // yawning (mouth drawn separately)
    "gasp" to "0,1 2,1 1,2 0,3 2,3",             // crosses with open mouth - soul leaving
)

val MascotMoods = listOf("sleep", "doze", "idle", "work", "wait", "dead")

// ----------------------------------------------- animations from Claude Code ----
// Frame - pose plus offset: off - rows lowered by (1 - crouched, legs hidden;
// 3 - fully hidden; negative - above the frame), x - shift in cells, poof - dust
// puffs at the sides when crouching, shadow - shadow in the coin hop. Anything
// outside the 9x3 frame is clipped, as in the terminal. Frame - 60 ms.
const val CLAWD_FRAME_MS = 60L
const val MASCOT_TICK_MS = 90L

data class SeqFrame(
    val eyes: String, val arms: String, val feet: String,
    val off: Int = 0, val x: Int = 0, val facing: String = "",
    val poof: String = "", val shadow: String = "",
)

private val ClawdPoses = mapOf(
    "default" to "open/down/both",
    "arms-up" to "open/up/both",
    "look-left" to "left/down/both",
    "look-right" to "right/down/both",
)

private fun f(pose: String, n: Int = 1, off: Int = 0, x: Int = 0, poof: String = "", shadow: String = ""): List<SeqFrame> {
    val fr = if (pose.startsWith("face:")) {
        SeqFrame("open", "down", "both", off, x, pose.substring(5), poof, shadow)
    } else {
        val (e, a, ft) = (ClawdPoses[pose] ?: pose).split('/')
        SeqFrame(e, a, ft, off, x, "", poof, shadow)
    }
    return List(n) { fr }
}

private fun turn(list: List<String>, shadow: String = ""): List<SeqFrame> =
    list.flatMap { f("face:$it", 1, shadow = shadow) }

val ClawdSeqs: LinkedHashMap<String, List<SeqFrame>> = run {
    val cr = f("default", 1, off = 1, poof = "dot") + f("default", 1, off = 1, poof = "wave")   // crouch before the jump
    val bo = f("default")                                                                    // rest
    val ts = f("closed/down/both") + bo                                                      // blink at the end
    val jumpSeq = cr + f("arms-up", 3) + bo + cr + f("arms-up", 3) + bo
    var waddle = f("look-right", 1, x = -9)
    for (u in -6..-1) waddle = waddle + f("right/down/${if (u % 2 == 0) "left" else "right"}", 2, x = u)
    linkedMapOf(
        "jump" to jumpSeq,
        "look" to f("look-right", 5) + f("look-left", 5) + bo,
        "celebrate" to jumpSeq + f("default", 3, off = 1),
        "skip" to f("default", 1, off = 1, x = -9) + f("arms-up", 2, x = -6) + f("default", 1, x = -6) +
            f("default", 1, off = 1, x = -6) + f("arms-up", 2, x = -3) + f("default", 1, x = -3) +
            f("default", 1, off = 1, x = -3) + f("arms-up", 2) + cr + bo,
        "spin" to f("look-left", 2) + f("look-right", 2) + f("look-left", 2) + f("arms-up", 3) + bo,
        "peekaboo" to f("default", 1, off = 3) + f("default", 3, off = 2) + f("look-right", 3, off = 2) +
            f("look-left", 3, off = 2) + f("default", 2, off = 2) + f("default", 1, off = 1) +
            f("arms-up", 4) + f("default", 2) + ts,
        "drop" to f("arms-up", 1, off = -3) + f("arms-up", 2, off = -2) + f("arms-up", 2, off = -1) +
            f("arms-up", 1) + cr + f("default", 3) + ts,
        "waddle" to waddle + f("look-right", 2) + f("default", 2) + ts,
        "peek" to f("look-right", 1, x = -9) + f("look-right", 5, x = -6) + f("look-right", 3, x = -9) +
            f("look-right", 4, x = -5) + f("arms-up", 2, x = -3) + f("arms-up", 2) + cr + bo,
        "wink" to f("wink/down/both", 5) + bo,
        "boop" to f("closed/down/both", 1, off = 1, poof = "dot") + f("closed/down/both", 2, off = 1, poof = "wave") +
            f("look-left", 4) + f("default", 2) + ts,
        "tap" to f("open/down/left", 2) + f("open/down/right", 2) + f("open/down/left", 2) +
            f("open/down/right", 2) + f("open/down/left", 1) + f("open/down/right", 1) +
            f("arms-up", 3) + bo,
        "sneeze" to f("closed/up/both", 4) + f("closed/down/both", 2, off = 1, poof = "wave") +
            f("closed/down/both", 2) + f("default", 2) + ts,
        "turn" to turn(listOf("right-12", "right-30", "right-55", "right-75", "edge")) +
            turn(listOf("back-105", "back-125", "back-150", "back", "back")) +
            turn(listOf("back-150", "back-125", "back-105", "edge")) +
            turn(listOf("left-75", "left-55", "left-30", "left-12")) + bo,
        "coin-hop" to f("default", 2, off = 1) + f("arms-up", 1, shadow = "wide") +
            turn(listOf("right-55", "edge", "back-125", "back"), "narrow") +
            turn(listOf("back-125", "edge", "left-55"), "narrow") +
            f("arms-up", 1, shadow = "wide") + cr + bo,
    )
}

// On click - as in Claude Code: everything that starts in place (no slide-in).
val ClawdClickActs: List<String> = ClawdSeqs.keys.filter { ClawdSeqs.getValue(it)[0].x == 0 && it != "celebrate" }
// On widget start - entrance from any animation, as on first launch of a new version.
val ClawdEntranceActs: List<String> = ClawdSeqs.keys.filter { it != "celebrate" }

// Lengths of all one-shot animations, in frames.
val MascotActs: LinkedHashMap<String, Int> = run {
    val m = LinkedHashMap<String, Int>()
    for ((k, v) in ClawdSeqs) m[k] = v.size
    m["wave"] = 24
    m["stretch"] = 22
    m["yawn"] = 22
    m["stumble"] = 20
    m["soul"] = 66
    // Burrow: the demo shows these via sleep transitions, not needed separately.
    m["burrow"] = 30
    m["unburrow"] = 28
    m["stir"] = 22
    m
}
val MascotDemoActs: List<String> = MascotActs.keys.filter { it !in setOf("burrow", "unburrow", "stir") }

// Burrow: dig - pixel rows sunk into the sand (4 - top of the head and eyes stick out),
// spray - phase of sand grains flying from the legs (0 - none).
const val BURROW_DIG = 4

// Soul - a translucent mini-Clawd with a tail, a thread runs to the mouth.
const val SOUL_UP = 26       // frame when the soul reaches the top
const val SOUL_BACK = 48     // frame when it starts being sucked back
const val SOUL_TOP = 20.0f   // height above the mouth
const val SOUL_PX = 1.4f
val SoulArt = listOf(
    "..########..",
    "..#.####.#..",
    "############",
    "..########..",
    "...######...",
    "....####....",
    ".....##.....",
)

// ----- hearts (lib/hearts.ps1): tamagotchi-style health = how much session limit is left -----
const val HEART_PX = 1.4f
val HeartRows = listOf(".##.##.", "#######", "#######", ".#####.", "..###..", "...#...")
const val HEART_ON = 0xFFF87171.toInt()
const val HEART_OFF = 0xFF3F3F46.toInt()

// Demo "losing hearts": one half every DrainStep ticks, then lies down.
const val DRAIN_STEP = 22
const val DRAIN_LEN = 6 * DRAIN_STEP + 35

// Health by number of heart halves. Applies on top of any mode: walking speed,
// tired eyes, yawns, sweat, swaying and stumbling. 0 - lies down (dead mode).
class HealthTier(
    val speed: Double, val hop: Int = 0, val yawn: Int = 0, val eyes: String? = null,
    val sweat: Boolean = false, val stagger: Boolean = false, val stumble: Int = 0,
)

val HealthTiers: Map<Int, HealthTier> = mapOf(
    6 to HealthTier(1.25, hop = 300),
    5 to HealthTier(1.0),
    4 to HealthTier(0.9, yawn = 350),
    3 to HealthTier(0.75, yawn = 200, eyes = "focus"),
    2 to HealthTier(0.55, yawn = 160, eyes = "focus", sweat = true),
    1 to HealthTier(0.35, eyes = "blink", sweat = true, stagger = true, stumble = 220),
    0 to HealthTier(0.0),
)

val ConfettiColors = intArrayOf(
    0xFFF87171.toInt(), 0xFFFBBF24.toInt(), 0xFF4ADE80.toInt(),
    0xFF60A5FA.toInt(), 0xFFA78BFA.toInt(), 0xFFD77757.toInt(),
)

const val CLAWD_BODY = 0xFFD77757.toInt()
const val CLAWD_EYES = 0xFF141416.toInt()
const val CLAWD_FX = 0xFF6B7280.toInt()
const val CLAWD_SAND = 0xFFB8955E.toInt()
const val CLAWD_SWEAT = 0xFF7DD3FC.toInt()
const val CLAWD_SOUL = 0xFFF4F4F5.toInt()
