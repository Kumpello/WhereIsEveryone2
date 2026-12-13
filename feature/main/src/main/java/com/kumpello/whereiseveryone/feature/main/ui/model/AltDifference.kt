package com.kumpello.whereiseveryone.feature.main.ui.model

import androidx.annotation.StringRes
import com.kumpello.whereiseveryone.feature.main.R

enum class AltDifference(@StringRes val displayNameRes: Int) {
    WAY_LOWER(R.string.altitude_way_lower),
    SOMEWHAT_SAME(R.string.altitude_somewhat_same),
    WAY_HIGHER(R.string.altitude_way_higher)
}