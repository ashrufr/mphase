package com.mphase

/**
 * The eight principal moon phases.
 *
 * The order matches the order of the lunar cycle starting at New Moon
 * and is used to pick the correct drawable image for a given phase.
 */
enum class MoonPhase(
    /** String resource id for the human readable phase name. */
    val labelRes: Int,
    /** Drawable resource id of the moon phase image (black background, made transparent at runtime). */
    val imageRes: Int,
    /** Drawable resource id of the companion dark-side mask (`*_darkmask`, opaque white where shadowed). */
    val darkMaskRes: Int,
    /** Drawable resource id of the light-side mask (`*_litmask`, opaque white where lit). */
    val litMaskRes: Int,
    /** Drawable resource id of the phase-specific Death Star source image. */
    val deathStarImageRes: Int,
) {
    NEW_MOON(R.string.phase_new_moon, R.drawable.moon_new, R.drawable.moon_new_darkmask, R.drawable.moon_new_litmask, R.drawable.death_star_new),
    WAXING_CRESCENT(R.string.phase_waxing_crescent, R.drawable.moon_waxing_crescent, R.drawable.moon_waxing_crescent_darkmask, R.drawable.moon_waxing_crescent_litmask, R.drawable.death_star_waxing_crescent),
    FIRST_QUARTER(R.string.phase_first_quarter, R.drawable.moon_first_quarter, R.drawable.moon_first_quarter_darkmask, R.drawable.moon_first_quarter_litmask, R.drawable.death_star_first_quarter),
    WAXING_GIBBOUS(R.string.phase_waxing_gibbous, R.drawable.moon_waxing_gibbous, R.drawable.moon_waxing_gibbous_darkmask, R.drawable.moon_waxing_gibbous_litmask, R.drawable.death_star_waxing_gibbous),
    FULL_MOON(R.string.phase_full_moon, R.drawable.moon_full, R.drawable.moon_full_darkmask, R.drawable.moon_full_litmask, R.drawable.death_star_full),
    WANING_GIBBOUS(R.string.phase_waning_gibbous, R.drawable.moon_waning_gibbous, R.drawable.moon_waning_gibbous_darkmask, R.drawable.moon_waning_gibbous_litmask, R.drawable.death_star_waning_gibbous),
    LAST_QUARTER(R.string.phase_last_quarter, R.drawable.moon_last_quarter, R.drawable.moon_last_quarter_darkmask, R.drawable.moon_last_quarter_litmask, R.drawable.death_star_last_quarter),
    WANING_CRESCENT(R.string.phase_waning_crescent, R.drawable.moon_waning_crescent, R.drawable.moon_waning_crescent_darkmask, R.drawable.moon_waning_crescent_litmask, R.drawable.death_star_waning_crescent),
    ;

    companion object {
        /** Phase ordered list, indexable by [MoonPhaseCalculator.PhaseState.index]. */
        val ORDERED: List<MoonPhase> = values().toList()
    }
}
