package app.tideline

/**
 * Decides, for each detected block, (a) whether it is a *new* attempt that should be added
 * to the counter and (b) whether a gentle "leave the section" action failed and needs to be
 * escalated to "leave the app". Pure logic so it can be unit-tested.
 */
class BlockPolicy(
    /** Re-detections of the same category within this window are the same attempt. */
    private val sameAttemptWindowMs: Long = 4_000,
    /** Repeated blocks of the same app within this window mean Back didn't work. */
    private val escalateWindowMs: Long = 2_500,
    /** How many rapid repeats are tolerated before going to the home screen. */
    private val escalateAfter: Int = 2,
) {
    data class Decision(val action: Action, val countAsNewAttempt: Boolean)

    private val lastSeen = HashMap<Category, Long>()
    private var lastPkg: String? = null
    private var lastAt = Long.MIN_VALUE / 2
    private var strikes = 0

    fun decide(pkg: String, verdict: Verdict.Block, now: Long): Decision {
        val rapid = pkg == lastPkg && now - lastAt < escalateWindowMs
        strikes = if (rapid) strikes + 1 else 0
        lastPkg = pkg
        lastAt = now

        val action = if (verdict.action == Action.LEAVE_SECTION && strikes >= escalateAfter) {
            Action.LEAVE_APP
        } else {
            verdict.action
        }

        val prev = lastSeen[verdict.category]
        val isNew = prev == null || now - prev > sameAttemptWindowMs
        lastSeen[verdict.category] = now
        return Decision(action, isNew)
    }
}
