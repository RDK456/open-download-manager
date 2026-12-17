package com.downloadhub.core

import java.time.LocalDate

/** A monthly data allowance and where this month's downloading is heading. */
object DataBudget {
    fun monthKey(day: LocalDate = LocalDate.now()): String = "%04d-%02d".format(day.year, day.monthValue)

    /** Bytes expected by month's end if the pace so far holds; the plain total during day one. */
    fun forecast(used: Long, day: LocalDate = LocalDate.now()): Long {
        val elapsed = day.dayOfMonth.coerceAtLeast(1)
        return used * day.lengthOfMonth() / elapsed
    }

    /** "12.3 GB of 50 GB this month, heading for 61 GB", or "" when no allowance is set. */
    fun summary(used: Long, budget: Long, day: LocalDate = LocalDate.now()): String {
        if (budget <= 0) return ""
        val ahead = forecast(used, day)
        val tail = if (ahead > budget) ", heading for ${DisplayFormat.bytes(ahead)}" else ""
        return "${DisplayFormat.bytes(used)} of ${DisplayFormat.bytes(budget)} this month$tail"
    }

    /** The warning for crossing 90% or the whole allowance, once each: [warned] is the last level said. */
    fun warning(used: Long, budget: Long, warned: Int): Pair<Int, String?> {
        if (budget <= 0) return 0 to null
        val level = when { used >= budget -> 2; used * 10 >= budget * 9 -> 1; else -> 0 }
        if (level <= warned) return level.coerceAtLeast(warned) to null
        return level to if (level == 2) "Monthly data allowance used up." else "90% of the monthly data allowance used."
    }
}
