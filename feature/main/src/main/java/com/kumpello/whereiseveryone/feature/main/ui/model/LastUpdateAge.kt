package com.kumpello.whereiseveryone.feature.main.ui.model

import androidx.annotation.StringRes
import com.kumpello.whereiseveryone.feature.main.R

enum class LastUpdateAge(val opacity: Double, @StringRes val displayNameRes: Int) {
    OLD_AS_FUCK(0.3, R.string.update_very_old),
    OLD(0.45, R.string.update_old),
    SOMEWHAT_OLD(0.6, R.string.update_somewhat_old),
    SOMEWHAT_NEW(0.75, R.string.update_somewhat_new),
    NEW(0.9, R.string.update_new),
    FRESH(1.0, R.string.update_fresh)
}