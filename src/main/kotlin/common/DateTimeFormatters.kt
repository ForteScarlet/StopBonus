package common

import java.time.*
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.*

object DateTimeFormatters {
    private val formatLocale: Locale get() = Locale.getDefault(Locale.Category.FORMAT)

    // 如需本地化相对日期，可使用 ICU4J（com.ibm.icu:icu4j）的 RelativeDateTimeFormatter。
    // 由应用选择单位和偏移量，过去用负数。以中文为例，调用
    // RelativeDateTimeFormatter.getInstance(locale).format(-1.0, RelativeDateTimeUnit.DAY)
    // 可得到“昨天”，改用 formatNumeric 则得到“1天前”。“半年前”等特殊措辞仍需单独处理。
    // 当前仅使用中文相对日期，暂不引入 ICU4J 及其语言数据。

    /** 按日历日、整月和整年显示相对日期。未来日期使用本地化的完整日期。 */
    fun formatRelativeDate(
        targetDate: LocalDate,
        referenceDate: LocalDate,
        locale: Locale = formatLocale,
    ): String {
        val days = ChronoUnit.DAYS.between(targetDate, referenceDate)
        return when {
            days < 0 -> formatDate(targetDate, locale)
            days == 0L -> "今天"
            days == 1L -> "昨天"
            days == 2L -> "前天"
            days < 7 -> "${days}天前"
            days < 28 -> "${days / 7}周前"
            else -> formatMonthsAgo(targetDate, referenceDate)
        }
    }

    private fun formatMonthsAgo(target: LocalDate, reference: LocalDate): String {
        val calendarMonths = ChronoUnit.MONTHS.between(YearMonth.from(target), YearMonth.from(reference))
        // 当月没有对应日期时，以月末为满月日。
        val months = if (target.plusMonths(calendarMonths) > reference) calendarMonths - 1 else calendarMonths
        return when {
            months == 0L -> "4周前"
            calendarMonths == 1L -> "上个月"
            months == 6L -> "半年前"
            months < 12 -> "${months}个月前"
            else -> "${months / 12}年前"
        }
    }

    /** 过去 24 小时内显示经过的时间，更早的记录按指定时区显示相对日期和当地时间。 */
    fun formatRelativeDateTime(
        target: Instant,
        reference: Instant,
        zoneId: ZoneId,
        locale: Locale = formatLocale,
    ): String {
        val elapsed = Duration.between(target, reference)
        if (elapsed.isNegative) return formatDateTime(target.atZone(zoneId).toLocalDateTime(), locale)
        if (elapsed.toMinutes() == 0L) return "刚刚"
        if (elapsed.toHours() == 0L) return "${elapsed.toMinutes()}分钟前"
        if (elapsed.toDays() == 0L) return "${elapsed.toHours()}小时前"

        val checked = target.atZone(zoneId)
        val date = formatRelativeDate(checked.toLocalDate(), reference.atZone(zoneId).toLocalDate(), locale)
        return "$date ${formatTime(checked.toLocalTime(), locale)}"
    }

    fun formatTime(time: LocalTime, locale: Locale = formatLocale): String =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(time)

    fun formatDate(date: LocalDate, locale: Locale = formatLocale): String =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(date)

    fun formatDateTime(dateTime: LocalDateTime, locale: Locale = formatLocale): String =
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.LONG, FormatStyle.SHORT)
            .withLocale(locale)
            .format(dateTime)
}
