package com.emaki.feature.library

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.emaki.domain.toplist.TopListCategory
import com.emaki.domain.toplist.TopListPeriod
import java.util.Locale

@Composable
internal fun subscriptionNamespaceLabel(namespace: String): String = when (namespace.trim().lowercase(Locale.ROOT)) {
    "" -> stringResource(R.string.subscriptions_namespace_other_unknown)
    "artist" -> stringResource(R.string.subscriptions_namespace_artist)
    "character" -> stringResource(R.string.subscriptions_namespace_character)
    "circle" -> stringResource(R.string.subscriptions_namespace_circle)
    "parody" -> stringResource(R.string.subscriptions_namespace_parody)
    "female" -> stringResource(R.string.subscriptions_namespace_female)
    "male" -> stringResource(R.string.subscriptions_namespace_male)
    "language" -> stringResource(R.string.subscriptions_namespace_language)
    "mixed" -> stringResource(R.string.subscriptions_namespace_mixed)
    "other" -> stringResource(R.string.subscriptions_namespace_other)
    "cosplayer" -> stringResource(R.string.subscriptions_namespace_cosplayer)
    "reclass" -> stringResource(R.string.subscriptions_namespace_reclass)
    else -> namespace.trim()
}

@androidx.annotation.StringRes
internal fun TopListCategory.labelRes(): Int = when (this) {
    TopListCategory.GALLERIES -> R.string.toplist_category_galleries
    TopListCategory.UPLOADERS -> R.string.toplist_category_uploaders
    TopListCategory.TAGGING -> R.string.toplist_category_tagging
    TopListCategory.HENTAI_AT_HOME -> R.string.toplist_category_hentai_at_home
    TopListCategory.EH_TRACKER -> R.string.toplist_category_eh_tracker
    TopListCategory.CLEANUP -> R.string.toplist_category_cleanup
    TopListCategory.RATING_AND_REVIEWING -> R.string.toplist_category_rating
}

@androidx.annotation.StringRes
internal fun TopListPeriod.labelRes(): Int = when (this) {
    TopListPeriod.ALL_TIME -> R.string.toplist_period_all_time
    TopListPeriod.PAST_YEAR -> R.string.toplist_period_past_year
    TopListPeriod.PAST_MONTH -> R.string.toplist_period_past_month
    TopListPeriod.PAST_WEEK -> R.string.toplist_period_past_week
    TopListPeriod.YESTERDAY -> R.string.toplist_period_yesterday
}
