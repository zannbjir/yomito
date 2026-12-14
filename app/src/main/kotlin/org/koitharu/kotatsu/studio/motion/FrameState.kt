package org.koitharu.kotatsu.studio.motion

/**
 * Output of [StudioClock.frame]: all values needed by the renderer for one frame at time `t`.
 * Camera moves on a 9.2s sine period (non-cycle-locked); card sway, glare and bokeh wrap on the
 * 3.6s cycle. [bokeh] is a fixed list of 16 rising motes; [cardSway] has one Pair per card slot.
 */
data class FrameState(
	/** Camera translate-X: 7.5 * sin(2π·t/9.2) in canvas pixels. */
	val camX: Float,
	/** Camera translate-Y: 6.0 * cos(2π·t/9.2). */
	val camY: Float,
	/** Camera scale: 1.022..1.036. */
	val camZoom: Float,
	/** Per-slot orbital sway offsets: (dx, dy) for each of the 4 cards. */
	val cardSway: List<Pair<Float, Float>>,
	/** Per-slot additional tilt delta (radians) for each of the 4 cards. */
	val dTilt: List<Float>,
	/** Bokeh motes rising from bottom; [BokehMote.radius] in canvas pixels. */
	val bokeh: List<BokehMote>,
	/** Phase 0..1 of the diagonal glare sweep (0 = bottom-left, 1 = top-right). */
	val glarePhase: Float,
	/** Star glint intensity 0..1 for the anamorphic needle flare at card corners. */
	val starGlint: Float,
	/** Cutout foreground parallax-X offset: -camX * motion.parallaxX. */
	val cutoutX: Float,
	/** Cutout foreground parallax-Y offset: -camY * motion.parallaxY. */
	val cutoutY: Float,
)

/** One floating bokeh particle. [radius] is in canvas pixels at 1080-wide scale. */
data class BokehMote(
	val x: Float,
	val y: Float,
	val radius: Float,
	val alpha: Float,
)
