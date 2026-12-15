package common

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DateTimeFormattersTest {
    @Test
    fun elapsedTimeAcrossMidnightUsesFullMinutesAndHours() {
        val zone = ZoneId.of("Asia/Shanghai")
        val checked = Instant.parse("2026-12-15T15:59:00Z")
        fun label(seconds: Long) = DateTimeFormatters.formatRelativeDateTime(
            checked, checked.plusSeconds(seconds), zone, Locale.CHINA,
        )
        assertEquals("刚刚", label(0))
        assertEquals("刚刚", label(59))
        assertEquals("1分钟前", label(60))
        assertEquals("5分钟前", label(300))
        assertEquals("59分钟前", label(3599))
        assertEquals("1小时前", label(3600))
        assertEquals("23小时前", label(86399))
        assertEquals("昨天 23:59", label(86400))
        assertEquals("前天 23:59", label(86460))
        assertEquals(DateTimeFormatters.formatDateTime(checked.atZone(zone).toLocalDateTime(), Locale.CHINA), label(-1))
    }

    @Test
    fun relativeDatesFollowCalendarDaysAcrossNewYear() {
        val today = LocalDate.of(2027, 1, 1)
        fun label(days: Long) = DateTimeFormatters.formatRelativeDate(today.minusDays(days), today, Locale.CHINA)
        assertEquals("今天", label(0))
        assertEquals("昨天", label(1))
        assertEquals("前天", label(2))
        assertEquals("3天前", label(3))
        assertEquals("4周前", label(30))
        assertEquals("1年前", label(365))
    }

    @Test
    fun relativeDatesUseCompletedMonthsAndYears() {
        val today = LocalDate.of(2026, 12, 15)
        fun label(months: Long) = DateTimeFormatters.formatRelativeDate(today.minusMonths(months), today)
        assertEquals("上个月", label(1))
        assertEquals("2个月前", label(2))
        assertEquals("半年前", label(6))
        assertEquals("7个月前", label(7))
        assertEquals("11个月前", label(11))
        assertEquals("1年前", label(23))
        assertEquals("2年前", label(24))
    }

    @Test
    fun monthEndAndLeapDayUseLastAvailableDay() {
        val end = LocalDate.of(2025, 2, 28)
        assertEquals("上个月", DateTimeFormatters.formatRelativeDate(LocalDate.of(2025, 1, 31), end))
        assertEquals("1年前", DateTimeFormatters.formatRelativeDate(LocalDate.of(2024, 2, 29), end))
    }

    @Test
    fun localizedDatesRespectFormatLocale() {
        val time = LocalDateTime.of(2026, 12, 15, 13, 58)
        assertTrue(DateTimeFormatters.formatDateTime(time, Locale.CHINA).contains("2026年12月15日"))
        assertTrue(DateTimeFormatters.formatDateTime(time, Locale.US).contains("December 15, 2026"))
        assertEquals(
            "December 15, 2026",
            DateTimeFormatters.formatRelativeDate(time.toLocalDate(), time.toLocalDate().minusDays(1), Locale.US),
        )
    }
}
