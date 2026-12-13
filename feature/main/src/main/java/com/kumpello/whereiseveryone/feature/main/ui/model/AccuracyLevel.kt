package com.kumpello.whereiseveryone.feature.main.ui.model

import androidx.annotation.StringRes
import com.kumpello.whereiseveryone.feature.main.R

enum class AccuracyLevel(@StringRes val displayNameRes: Int) {
    TRAGIC(R.string.accuracy_tragic),
    LOW(R.string.accuracy_low),
    MEDIUM(R.string.accuracy_medium),
    HIGH(R.string.accuracy_high),
    PERFECT(R.string.accuracy_perfect),
    UNKNOWN(R.string.accuracy_unknown),
}