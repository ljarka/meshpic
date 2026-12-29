package com.github.ljarka.meshpic.core.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.github.ljarka.meshpic.core.ui.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** "13:35" today, "yesterday", or a date. With [withTime] older days also show the hour. */
@Composable
fun friendlyTime(epochSeconds: Long, today: LocalDate, withTime: Boolean = false): String {
    val moment = Instant.ofEpochSecond(epochSeconds).atZone(ZoneId.systemDefault())
    val time = moment.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
    val day = when (moment.toLocalDate()) {
        today -> return time
        today.minusDays(1) -> stringResource(R.string.ui_yesterday)
        else -> moment.format(DateTimeFormatter.ofPattern("d MMM"))
    }
    return if (withTime) "$day, $time" else day
}
