package vn.devt.billet.core.model

import java.time.LocalDate
import java.time.ZoneId
import vn.devt.billet.core.format.localDate
import vn.devt.billet.core.format.parseInstant

data class DayGroup(val date: LocalDate, val expenses: List<Expense>) {
    val totalMinor get() = expenses.sumOf { it.amountMinor }
}

/** Nhóm theo ngày địa phương, ngày mới nhất trước; trong ngày thì khoản mới nhất trước. */
fun groupByDay(expenses: List<Expense>, zone: ZoneId = ZoneId.systemDefault()): List<DayGroup> = expenses
    .mapNotNull { expense -> parseInstant(expense.occurredAt)?.let { it to expense } }
    .sortedByDescending { it.first }
    .groupBy({ it.first.localDate(zone) }, { it.second })
    .map { (date, items) -> DayGroup(date, items) }
