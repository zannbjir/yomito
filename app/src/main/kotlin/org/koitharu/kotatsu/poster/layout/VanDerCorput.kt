package org.koitharu.kotatsu.poster.layout

/** The van der Corput radical inverse in [base], always in 0..1: the low-discrepancy sequence behind the deterministic Shuffle. */
object VanDerCorput {

	/** The [index]-th value of the sequence, 0 ≤ result < 1. */
	fun value(index: Int, base: Int): Float {
		require(base >= 2) { "base must be at least 2" }
		var x = index
		var f = 1.0
		var r = 0.0
		while (x > 0) {
			f /= base
			r += (x % base) * f
			x /= base
		}
		return r.toFloat()
	}
}
