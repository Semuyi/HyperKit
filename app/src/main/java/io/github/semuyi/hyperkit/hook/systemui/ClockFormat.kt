package io.github.semuyi.hyperkit.hook.systemui

import android.graphics.Typeface

internal fun clockSizeStep(option: Int) = when (option) { 1 -> -1; 2 -> -2; 3 -> 1; 4 -> 2; else -> 0 }

internal fun clockTypeface(original: Typeface, family: Int, weightOption: Int): Typeface {
    val font = when (family) {
        1 -> Typeface.SANS_SERIF
        2 -> Typeface.SERIF
        3 -> Typeface.MONOSPACE
        4 -> Typeface.create("sans-serif-condensed", Typeface.NORMAL)
        5 -> Typeface.create("sans-serif-rounded", Typeface.NORMAL)
        else -> original
    }
    val weight = when (weightOption) { 1 -> 300; 2 -> 400; 3 -> 500; 4 -> 700; else -> font.weight }
    return if (weight == font.weight) font else Typeface.create(font, weight, font.isItalic)
}

/** Patterns use the current system locale and time zone. A compact landscape override omits the date. */
internal fun clockPattern(
    is24: Boolean,
    showPeriod: Boolean,
    padHour: Boolean,
    seconds: Boolean,
    date: Int,
    landscape: Int,
    compact: Boolean,
    chinese: Boolean = true,
): String {
    val suffix = if (compact) 0 else when (landscape) {
        1, 2 -> 0
        3 -> 1
        else -> date
    }
    val includeSeconds = !compact && when (landscape) {
        1, 3 -> false
        2 -> true
        else -> seconds
    }
    return buildString {
        if (showPeriod && !compact && chinese) append("a ")
        val hour = if (is24 && !showPeriod) 'H' else 'h'
        if (padHour && !compact) append(hour)
        append(hour)
        append(":mm")
        if (includeSeconds) append(":ss")
        if (showPeriod && !compact && !chinese) append(" a")
        when (suffix) {
            1 -> append(" EEE")
            2 -> append(if (chinese) " M月d日" else " MMM d")
            3 -> append(if (chinese) " M月d日 EEE" else " MMM d EEE")
            4 -> append(" MM/dd")
            5 -> append(" MM/dd EEE")
            6 -> append(" yyyy-MM-dd")
        }
    }
}
