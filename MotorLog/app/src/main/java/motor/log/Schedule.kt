package motor.log

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.text.NumberFormat
import java.util.Locale

internal val russianDate = DateTimeFormatter.ofPattern("dd.MM.uuuu")
    .withResolverStyle(java.time.format.ResolverStyle.STRICT)
internal fun String.displayDate() = ifBlank { "" }.let { if (it.isEmpty()) "" else LocalDate.parse(it).format(russianDate) }
internal fun String.normal() = trim().lowercase().replace('ё','е')
internal fun Long?.rub() = this?.let { NumberFormat.getNumberInstance(Locale.forLanguageTag("ru")).format(it.toBigDecimal().movePointLeft(2)) + " ₽" } ?: "—"
internal fun parsePrice(input: String): Long? {
    if (input.isBlank()) return null
    require(input.matches(Regex("[0-9]{1,9}([,.][0-9]{1,2})?"))) { "Стоимость — до 9 цифр и двух знаков после запятой" }
    return input.replace(',', '.').toBigDecimal().movePointRight(2).longValueExact()
}
internal fun List<Job>.spent(field:(Job)->Long?) = filter { it.status == 2 }.mapNotNull(field).reduceOrNull(Long::plus)
internal fun Job.shouldRaise(current: Int) = status == 2 && (km ?: 0) > current

internal data class Deadline(val summary:String, val score:Double = Double.POSITIVE_INFINITY, val brief:String = summary)
internal fun deadline(rule:Rule, last:Job?, current:Int, today:LocalDate = LocalDate.now()):Deadline {
    if (last == null) return Deadline("Нет записи")
    val target = rule.km?.let { it + last.km!! }
    val date = rule.months?.let { LocalDate.parse(last.date).plusMonths(it.toLong()) }
    val km = target?.minus(current)
    val days = date?.let { ChronoUnit.DAYS.between(today,it) }
    val score = listOfNotNull(km?.div(1000.0), days?.div(30.0)).minOrNull() ?: return Deadline("Интервал не задан")
    val label = when {
        score < 0 -> "Просрочено"
        score == 0.0 -> "Пора обслужить"
        score <= 1 -> "Скоро"
        else -> "Осталось"
    }
    val times = listOfNotNull(km?.let { "%,d км (до %,d)".format(Locale.forLanguageTag("ru"),it,target) }, days?.let { "$it дн. (до ${date?.format(russianDate)})" })
    val brief = when {
        score <= 0 -> label
        else -> {
            val left = listOfNotNull(
                km?.let { "%,d км".format(Locale.forLanguageTag("ru"), it) },
                days?.let { "$it дн." }
            )
            "через " + left.joinToString(" или ")
        }
    }
    return Deadline("$label · " + times.joinToString(" / "),score,brief)
}
internal fun LogState.previous(rule:Rule) = jobs.filter { it.status==2 && it.ruleId==rule.id }
fun nearest(state: LogState, car: Car): String? =
    state.rules.filter { it.enabled && it.carId==car.id }.map {
        it.title to deadline(it,state.previous(it).firstOrNull(),car.km)
    }.filter { it.second.score.isFinite() }.minByOrNull { it.second.score }?.let { "${it.first} · ${it.second.brief}" }

internal fun workTitle(action:String, part:String, position:String):String {
    val name = when (part) {
        "Рычаг подвески" -> when(position) {
            "Передний правый" -> "переднего правого рычага"
            "Передний левый" -> "переднего левого рычага"
            else -> null
        }
        "Отбойник амортизатора" -> when(position) {
            "Задние" -> "задних отбойников"
            "Передние" -> "передних отбойников"
            else -> null
        }
        "Генератор" -> "генератора"
        "Прокладка ГБЦ" -> "прокладки ГБЦ"
        else -> null
    }
    return if(name!=null) "$action $name" else listOf(action,part,position).filter(String::isNotBlank).joinToString(" · ")
}
