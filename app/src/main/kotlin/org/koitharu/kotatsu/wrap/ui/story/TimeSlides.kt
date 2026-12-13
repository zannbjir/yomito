package org.koitharu.kotatsu.wrap.ui.story

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.wrap.domain.WrapStats
import org.koitharu.kotatsu.wrap.ui.common.ExpressiveShapes
import org.koitharu.kotatsu.wrap.ui.common.Reveal
import org.koitharu.kotatsu.wrap.ui.common.durationLabel
import org.koitharu.kotatsu.wrap.ui.common.grouped
import org.koitharu.kotatsu.wrap.ui.common.hourLabel
import org.koitharu.kotatsu.wrap.ui.common.monthName
import org.koitharu.kotatsu.wrap.ui.common.rememberCountUp
import org.koitharu.kotatsu.wrap.ui.common.rememberSpringIn
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle as DateStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IntroSlide(stats: WrapStats, p: Palette, key: Int) {
	val bloom by rememberSpringIn(key, delayMillis = 120, bouncy = true)
	val clock = rememberMinuteClock()
	SlideFrame(
		key,
		listOf(
			Blob(ExpressiveShapes.Clover8, p.ghost, 1.15f, 1.02f, 0.02f, turns = 1),
			Blob(ExpressiveShapes.Cookie12, p.ghost, 0.9f, -0.12f, 1.0f, turns = -1),
		),
	) {
		Eyebrow(stringResource(R.string.wrap), p, key)
		BoxWithConstraints(
			Modifier
				.weight(1f)
				.fillMaxWidth(),
			contentAlignment = Alignment.Center,
		) {
			val d = minOf(maxWidth, maxHeight) * 0.86f
			// Two small shapes orbit the big one.
			Box(
				Modifier
					.size(d * 0.26f)
					.offset(x = d * 0.42f, y = -d * 0.36f)
					.graphicsLayer { rotationZ = clock.value * 720f; scaleX = bloom; scaleY = bloom }
					.background(p.a2, ExpressiveShapes.Cookie9),
			)
			Box(
				Modifier
					.size(d * 0.2f)
					.offset(x = -d * 0.44f, y = d * 0.38f)
					.graphicsLayer { rotationZ = -clock.value * 720f; scaleX = bloom; scaleY = bloom }
					.background(p.a3, ExpressiveShapes.Flower),
			)
			// The year in a clover that blooms out of a circle, then turns and breathes.
			Box(
				Modifier
					.size(d)
					.graphicsLayer {
						rotationZ = (1f - bloom) * -90f + clock.value * 60f
						val breathe = 1f + 0.025f * sin(clock.value * 2f * PI.toFloat() * 6f)
						val s = (0.4f + 0.6f * bloom) * breathe
						scaleX = s
						scaleY = s
					}
					.background(p.a1, ExpressiveShapes.clover(depth = 0.42f * bloom.coerceIn(0f, 1.2f))),
			)
			Text(stats.year.toString(), style = heroStyle("2026").copy(fontSize = heroStyle("2026").fontSize * 0.8f), color = p.onA1)
		}
		Reveal(key, delayMillis = 350) {
			Text(stringResource(R.string.wrap_intro_title), style = MaterialTheme.typography.displayMedium, color = p.on)
		}
		Spacer(Modifier.height(14.dp))
		Reveal(key, delayMillis = 500) {
			FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
				Sticker(stringResource(R.string.wrap_intro_hours, stats.totalHours.grouped()), p.a1, p.onA1, rotation = -3f)
				Sticker(stringResource(R.string.wrap_intro_series, stats.titlesStarted), p.a2, p.onA2, rotation = 2f)
				Sticker(stringResource(R.string.wrap_intro_sources, stats.sourcesUsed), p.a3, p.onA3, rotation = -2f)
			}
		}
		Spacer(Modifier.height(14.dp))
		Reveal(key, delayMillis = 650) {
			Text(stringResource(R.string.wrap_intro_hint), style = MaterialTheme.typography.bodyLarge, color = p.muted)
		}
	}
}

@Composable
internal fun HoursSlide(stats: WrapStats, p: Palette, key: Int) {
	val hours by rememberCountUp(stats.totalHours, key)
	val max = stats.monthlyMinutes.max().coerceAtLeast(1).toFloat()
	SlideFrame(
		key,
		listOf(
			Blob(ExpressiveShapes.Cookie12, p.ghost, 1.0f, 1.05f, 0.18f, turns = 1),
			Blob(ExpressiveShapes.Clover4, p.ghost, 0.7f, -0.15f, 0.55f, turns = -1),
		),
	) {
		Eyebrow(stringResource(R.string.wrap_hours_eyebrow), p, key)
		Spacer(Modifier.height(4.dp))
		Row(verticalAlignment = Alignment.Bottom) {
			Text(hours.grouped(), style = heroStyle(stats.totalHours.grouped()), color = p.on)
			Spacer(Modifier.width(12.dp))
			Text(stringResource(R.string.wrap_hours_unit), style = MaterialTheme.typography.headlineMedium, color = p.muted, modifier = Modifier.padding(bottom = 18.dp))
		}
		Reveal(key, delayMillis = 450, fromScale = 0.6f) {
			Sticker(stringResource(R.string.wrap_hours_days_nonstop, stats.totalMinutes / 1440f), p.a3, p.onA3)
		}
		Spacer(Modifier.height(10.dp))
		Reveal(key, delayMillis = 250) {
			Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
				Tile(stringResource(R.string.wrap_hours_per_day), durationLabel(stats.minutesPerActiveDay), p.a1, p.onA1, Modifier.weight(1f), ExpressiveShapes.Cookie4)
				Tile(
					stringResource(R.string.wrap_hours_busiest_month),
					stringResource(R.string.wrap_month_hours, monthName(stats.peakMonth), stats.monthlyMinutes[stats.peakMonth] / 60),
					p.a2, p.onA2, Modifier.weight(1f), ExpressiveShapes.Sunny,
				)
			}
		}
		Spacer(Modifier.height(16.dp))
		// Month bars, with the peak in the third accent and a sun on top of it.
		Row(
			Modifier
				.weight(1f)
				.heightIn(min = 120.dp)
				.fillMaxWidth(),
			horizontalArrangement = Arrangement.spacedBy(5.dp),
			verticalAlignment = Alignment.Bottom,
		) {
			stats.monthlyMinutes.forEachIndexed { month, minutes ->
				val grow by rememberSpringIn(key, delayMillis = 300 + month * 40, bouncy = true)
				val peak = month == stats.peakMonth
				Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
					BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
						val h = maxHeight - 34.dp
						val barH = h * (grow * minutes / max).coerceIn(0.04f, 1f)
						if (peak) {
							Box(
								Modifier
									.align(Alignment.BottomCenter)
									.offset(y = -barH - 4.dp)
									.size(30.dp)
									.graphicsLayer { scaleX = grow; scaleY = grow }
									.background(p.a3, ExpressiveShapes.Sunny),
							)
						}
						Box(
							Modifier
								.fillMaxWidth()
								.height(barH)
								.background(if (peak) p.a3 else p.on.copy(alpha = 0.2f), CircleShape),
						)
					}
					Spacer(Modifier.height(6.dp))
					Text(
						monthName(month, DateStyle.NARROW),
						style = MaterialTheme.typography.labelMedium,
						color = if (peak) p.on else p.muted,
					)
				}
			}
		}
		Spacer(Modifier.height(12.dp))
		Reveal(key, delayMillis = 900) {
			Text(
				stringResource(R.string.wrap_hours_active_days, stats.activeDays),
				style = MaterialTheme.typography.titleMedium,
				color = p.on,
			)
		}
	}
}

@Composable
internal fun SeasonsSlide(stats: WrapStats, p: Palette, key: Int) {
	val maxSeason = stats.seasonMinutes.max().coerceAtLeast(1).toFloat()
	val seasons = listOf(
		stringResource(R.string.wrap_season_winter),
		stringResource(R.string.wrap_season_spring),
		stringResource(R.string.wrap_season_summer),
		stringResource(R.string.wrap_season_autumn),
	)
	val clock = rememberMinuteClock()
	val shapes = listOf(ExpressiveShapes.Cookie6, ExpressiveShapes.Flower, ExpressiveShapes.Sunny, ExpressiveShapes.Clover4)
	val fills = listOf(p.a2 to p.onA2, p.a3 to p.onA3, p.a1 to p.onA1, p.a2 to p.onA2)
	SlideFrame(
		key,
		listOf(Blob(ExpressiveShapes.Cookie9, p.ghost, 1.1f, 1.1f, -0.05f, turns = 1)),
	) {
		Eyebrow(stringResource(R.string.wrap_seasons_eyebrow), p, key)
		Spacer(Modifier.height(12.dp))
		Reveal(key, delayMillis = 80) {
			Text(
				stringResource(R.string.wrap_seasons_title, seasons[stats.peakSeason]),
				style = MaterialTheme.typography.displaySmall,
				color = p.on,
			)
		}
		Spacer(Modifier.height(8.dp))
		Column(Modifier.weight(1f)) {
			for (row in 0..1) {
				Row(Modifier.weight(1f)) {
					for (col in 0..1) {
						val s = row * 2 + col
						val share = stats.seasonMinutes[s] / maxSeason
						val pop by rememberSpringIn(key, delayMillis = 200 + s * 110, bouncy = true)
						BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
							val d = minOf(maxWidth, maxHeight) * (0.7f + 0.3f * share)
							Box(
								Modifier
									.size(d)
									.graphicsLayer {
										rotationZ = clock.value * 360f * (if (s % 2 == 0) 1 else -1)
										scaleX = pop
										scaleY = pop
									}
									.background(fills[s].first, shapes[s]),
							)
							Column(
								horizontalAlignment = Alignment.CenterHorizontally,
								modifier = Modifier.graphicsLayer { alpha = pop.coerceIn(0f, 1f) },
							) {
								Text(seasons[s], style = MaterialTheme.typography.titleMedium, color = fills[s].second)
								Text(
									stringResource(R.string.wrap_hours_short, stats.seasonMinutes[s] / 60),
									style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
									color = fills[s].second,
								)
							}
						}
					}
				}
			}
		}
		Spacer(Modifier.height(8.dp))
		PaceWave(stats, p, key)
		Spacer(Modifier.height(12.dp))
		Reveal(key, delayMillis = 900) {
			Sticker(
				stringResource(
					R.string.wrap_seasons_quietest,
					monthName(stats.quietMonth, DateStyle.FULL),
					stats.monthlyMinutes[stats.quietMonth] / 60,
				),
				p.a3, p.onA3,
			)
		}
	}
}

/** The year's pace as a soft wave through the months, peak marked with a dot. */
@Composable
private fun PaceWave(stats: WrapStats, p: Palette, key: Int) {
	val draw by rememberSpringIn(key, delayMillis = 400)
	val values = stats.monthlyMinutes
	val max = values.max().coerceAtLeast(1).toFloat()
	val min = values.min().toFloat()
	Column {
		Canvas(
			Modifier
				.fillMaxWidth()
				.height(72.dp),
		) {
			val step = size.width / (values.size - 1)
			fun y(v: Int) = size.height - 6.dp.toPx() - (size.height - 14.dp.toPx()) * ((v - min) / (max - min).coerceAtLeast(1f)) * draw
			val line = Path()
			values.forEachIndexed { i, v ->
				val x = i * step
				if (i == 0) {
					line.moveTo(x, y(v))
				} else {
					val px = (i - 1) * step
					line.cubicTo(px + step / 2, y(values[i - 1]), x - step / 2, y(v), x, y(v))
				}
			}
			val area = Path().apply {
				addPath(line)
				lineTo(size.width, size.height)
				lineTo(0f, size.height)
				close()
			}
			drawPath(area, p.on.copy(alpha = 0.14f))
			drawPath(line, p.on, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
			val peak = stats.peakMonth
			drawCircle(p.a1, 9.dp.toPx(), Offset(peak * step, y(values[peak])))
			drawCircle(p.onA1, 3.dp.toPx(), Offset(peak * step, y(values[peak])))
		}
		Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
			values.indices.forEach { Text(monthName(it, DateStyle.NARROW), style = MaterialTheme.typography.labelSmall, color = p.muted) }
		}
	}
}

@Composable
internal fun ClockSlide(stats: WrapStats, p: Palette, key: Int) {
	val draw by rememberSpringIn(key, delayMillis = 150)
	val night by rememberCountUp((stats.nightShare * 100).toInt(), key, delayMillis = 600, stiffness = 60f)
	val clock = rememberMinuteClock()
	val max = stats.hourlyMinutes.max().coerceAtLeast(1).toFloat()
	SlideFrame(
		key,
		listOf(
			Blob(ExpressiveShapes.Sunny, p.ghost, 1.2f, 0.5f, 0.34f, turns = 1),
			Blob(ExpressiveShapes.Cookie4, p.ghost, 0.5f, 1.0f, 0.95f, turns = -1),
		),
	) {
		Eyebrow(stringResource(R.string.wrap_clock_eyebrow), p, key)
		BoxWithConstraints(
			Modifier
				.weight(1f)
				.fillMaxWidth(),
			contentAlignment = Alignment.Center,
		) {
			val d = minOf(maxWidth, maxHeight)
			Canvas(Modifier.size(d)) {
				val inner = size.minDimension * 0.24f
				val reach = size.minDimension * 0.5f - inner - 6.dp.toPx()
				for (h in 0 until 24) {
					val local = ((draw * 1.5f) - h / 24f * 0.5f).coerceIn(0f, 1.1f)
					val angle = Math.toRadians((h * 15 - 90).toDouble())
					val dir = Offset(cos(angle).toFloat(), sin(angle).toFloat())
					val len = (reach * stats.hourlyMinutes[h] / max).coerceAtLeast(8.dp.toPx()) * local
					val isNight = h >= 22 || h <= 4
					drawLine(
						color = when {
							h == stats.peakHour -> p.a3
							isNight -> p.a1
							else -> p.on.copy(alpha = 0.24f)
						},
						start = center + dir * inner,
						end = center + dir * (inner + len),
						strokeWidth = (d.toPx() / 30f).coerceAtMost(12.dp.toPx()),
						cap = StrokeCap.Round,
					)
				}
			}
			Box(
				Modifier
					.size(d * 0.36f)
					.graphicsLayer { rotationZ = clock.value * 360f }
					.background(p.a3, ExpressiveShapes.Cookie9),
			)
			Text(
				hourLabel(stats.peakHour),
				style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
				color = p.onA3,
			)
		}
		Reveal(key, delayMillis = 700) {
			Text(stringResource(R.string.wrap_clock_night, night), style = MaterialTheme.typography.headlineSmall, color = p.on)
		}
		Spacer(Modifier.height(14.dp))
		WeekdayBars(stats, p, key)
		Spacer(Modifier.height(10.dp))
		Reveal(key, delayMillis = 900) {
			Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				Pill(stringResource(R.string.wrap_clock_peak_hour, hourLabel(stats.peakHour)), p.a1, p.onA1)
				Pill(
					stringResource(
						R.string.wrap_clock_peak_weekday,
						stats.peakWeekday.getDisplayName(DateStyle.FULL, Locale.getDefault()),
					),
					p.a2,
					p.onA2,
				)
			}
		}
	}
}

@Composable
private fun WeekdayBars(stats: WrapStats, p: Palette, key: Int) {
	val max = stats.weekdayMinutes.max().coerceAtLeast(1).toFloat()
	Row(
		Modifier
			.fillMaxWidth()
			.height(92.dp),
		horizontalArrangement = Arrangement.spacedBy(8.dp),
		verticalAlignment = Alignment.Bottom,
	) {
		stats.weekdayMinutes.forEachIndexed { i, minutes ->
			val grow by rememberSpringIn(key, delayMillis = 500 + i * 50, bouncy = true)
			val peak = i == stats.peakWeekday.value - 1
			Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
				Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
					Box(
						Modifier
							.fillMaxWidth()
							.fillMaxHeight((grow * minutes / max).coerceIn(0.08f, 1f))
							.background(if (peak) p.a2 else p.on.copy(alpha = 0.2f), CircleShape),
					)
				}
				Spacer(Modifier.height(4.dp))
				Text(
					DayOfWeek.of(i + 1).getDisplayName(DateStyle.NARROW, Locale.getDefault()),
					style = MaterialTheme.typography.labelMedium,
					color = if (peak) p.on else p.muted,
				)
			}
		}
	}
}

@Composable
internal fun BingeSlide(stats: WrapStats, p: Palette, key: Int) {
	val session = stats.longestSession
	val pop by rememberSpringIn(key, delayMillis = 150, bouncy = true)
	val clock = rememberMinuteClock()
	SlideFrame(
		key,
		listOf(
			Blob(ExpressiveShapes.Clover8, p.ghost, 0.8f, -0.1f, 0.1f, turns = 1),
			Blob(ExpressiveShapes.Cookie6, p.ghost, 0.7f, 1.1f, 0.85f, turns = -1),
		),
	) {
		Eyebrow(stringResource(R.string.wrap_binge_eyebrow), p, key)
		Spacer(Modifier.height(10.dp))
		Reveal(key, delayMillis = 60) {
			Text(
				session.date.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault())),
				style = MaterialTheme.typography.headlineSmall,
				color = p.on,
			)
		}
		BoxWithConstraints(
			Modifier
				.weight(1f)
				.fillMaxWidth(),
			contentAlignment = Alignment.Center,
		) {
			val d = minOf(maxWidth, maxHeight) * 0.96f
			Box(
				Modifier
					.size(d * 0.3f)
					.offset(x = d * 0.4f, y = d * 0.34f)
					.graphicsLayer { rotationZ = -clock.value * 720f; scaleX = pop; scaleY = pop }
					.background(p.a3, ExpressiveShapes.Cookie4),
			)
			Box(
				Modifier
					.size(d)
					.graphicsLayer {
						rotationZ = clock.value * 360f
						val s = 0.3f + 0.7f * pop
						scaleX = s
						scaleY = s
					}
					.background(p.a1, ExpressiveShapes.SoftBurst),
			)
			Column(horizontalAlignment = Alignment.CenterHorizontally) {
				Text(
					durationLabel(session.minutes),
					style = heroStyle("4h 12").copy(fontSize = heroStyle("4h 12").fontSize * 0.82f),
					color = p.onA1,
				)
				Text(stringResource(R.string.wrap_binge_in_sitting), style = MaterialTheme.typography.titleLarge, color = p.onA1)
			}
		}
		Reveal(key, delayMillis = 400) {
			Sticker(session.title, p.a2, p.onA2, rotation = -2f)
		}
		Spacer(Modifier.height(12.dp))
		ChapterTicks(session.chapters, p, key)
		Spacer(Modifier.height(12.dp))
		Reveal(key, delayMillis = 600) {
			Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				Tile(stringResource(R.string.wrap_binge_chapters), session.chapters.toString(), p.a2, p.onA2, Modifier.weight(1f))
				Tile(
					stringResource(R.string.wrap_binge_per_chapter),
					durationLabel(session.minutes / session.chapters.coerceAtLeast(1)),
					p.a3, p.onA3, Modifier.weight(1f),
				)
				Tile(
					stringResource(R.string.wrap_binge_movies),
					stringResource(R.string.wrap_binge_movies_value, "%.1f".format(session.minutes / 120f)),
					p.faint, p.on, Modifier.weight(1f),
				)
			}
		}
	}
}

/** One tick per chapter of the binge, filling in one after another. */
@Composable
private fun ChapterTicks(count: Int, p: Palette, key: Int) {
	val filled by rememberCountUp(count, key, delayMillis = 500, stiffness = 25f)
	Canvas(
		Modifier
			.fillMaxWidth()
			.height(22.dp),
	) {
		if (count <= 0) return@Canvas
		val gap = 3.dp.toPx()
		val w = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1f)
		for (i in 0 until count) {
			drawRoundRect(
				color = if (i < filled) p.on else p.on.copy(alpha = 0.18f),
				topLeft = Offset(i * (w + gap), 0f),
				size = Size(w, size.height),
				cornerRadius = CornerRadius(w / 2),
			)
		}
	}
}

@Composable
internal fun StreakSlide(stats: WrapStats, p: Palette, key: Int) {
	val total = stats.longestStreakDays
	val days by rememberCountUp(total, key)
	val start = stats.dateOfDay(stats.longestStreak.first.coerceAtLeast(0))
	val end = stats.dateOfDay(stats.longestStreak.last.coerceAtLeast(0))
	SlideFrame(
		key,
		listOf(Blob(ExpressiveShapes.Clover4, p.ghost, 0.9f, 1.05f, 0.08f, turns = 1)),
	) {
		Eyebrow(stringResource(R.string.wrap_streak_eyebrow), p, key)
		Row(verticalAlignment = Alignment.Bottom) {
			Text(days.toString(), style = heroStyle(total.toString()), color = p.on)
			Spacer(Modifier.width(12.dp))
			Column(Modifier.padding(bottom = 18.dp)) {
				Text(stringResource(R.string.wrap_streak_days), style = MaterialTheme.typography.headlineSmall, color = p.muted)
			}
		}
		if (total > 0) {
			Reveal(key, delayMillis = 200) {
				Sticker(
					stringResource(
						R.string.wrap_streak_range,
						monthName(start.monthValue - 1),
						start.dayOfMonth,
						monthName(end.monthValue - 1),
						end.dayOfMonth,
					),
					p.a1, p.onA1, rotation = -2f,
				)
			}
		}
		Spacer(Modifier.height(14.dp))
		YearRows(stats, p, key, Modifier.weight(1f))
		Spacer(Modifier.height(12.dp))
		Reveal(key, delayMillis = 700) {
			Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
				Tile(stringResource(R.string.wrap_streak_reading_days), stats.activeDays.toString(), p.a2, p.onA2, Modifier.weight(1f), ExpressiveShapes.Cookie12)
				val big = stats.dateOfDay(stats.biggestDay)
				Tile(
					stringResource(R.string.wrap_streak_biggest_day),
					stringResource(R.string.wrap_streak_biggest_day_value, monthName(big.monthValue - 1), big.dayOfMonth),
					p.a3, p.onA3, Modifier.weight(1f), ExpressiveShapes.SoftBurst,
				)
			}
		}
	}
}

/**
 * The whole year, one row per month and one pill per day, each as tall as that day's reading.
 * Streak days in the first accent, the biggest day in the third.
 */
@Composable
private fun YearRows(stats: WrapStats, p: Palette, key: Int, modifier: Modifier) {
	val reveal by rememberSpringIn(key, delayMillis = 250)
	val max = stats.dailyMinutes.max().coerceAtLeast(1).toFloat()
	Row(modifier.fillMaxWidth()) {
		Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceEvenly) {
			for (m in 0 until 12) {
				Text(
					monthName(m, DateStyle.NARROW),
					style = MaterialTheme.typography.labelSmall,
					color = p.muted,
					maxLines = 1,
					overflow = TextOverflow.Clip,
				)
			}
		}
		Spacer(Modifier.width(8.dp))
		Canvas(
			Modifier
				.weight(1f)
				.fillMaxHeight(),
		) {
			val rowH = size.height / 12f
			val gap = 2.dp.toPx()
			val w = (size.width - gap * 30) / 31f
			val first = LocalDate.of(stats.year, 1, 1)
			stats.dailyMinutes.forEachIndexed { day, minutes ->
				val date = first.plusDays(day.toLong())
				val row = date.monthValue - 1
				val col = date.dayOfMonth - 1
				val local = ((reveal * 1.4f) - row / 12f * 0.4f).coerceIn(0f, 1f)
				val maxH = rowH - 4.dp.toPx()
				val h = if (minutes > 0) (maxH * (0.4f + 0.6f * kotlin.math.sqrt(minutes / max))) * local else w
				val color = when {
					day == stats.biggestDay -> p.a3
					day in stats.longestStreak -> p.a1
					minutes > 0 -> p.on.copy(alpha = 0.34f)
					else -> p.on.copy(alpha = 0.1f)
				}
				val cy = row * rowH + rowH / 2
				drawRoundRect(
					color = color,
					topLeft = Offset(col * (w + gap), cy - h / 2),
					size = Size(w, h.coerceAtLeast(w)),
					cornerRadius = CornerRadius(w / 2),
				)
			}
		}
	}
}
