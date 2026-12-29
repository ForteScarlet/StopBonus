package config

import kotlinx.serialization.Serializable
import java.time.ZoneId

/**
 * 时区信息，包含ID和本地化显示名称
 */
data class TimezoneInfo(
    val id: String,
    val displayName: String
)

/**
 * 应用配置数据类
 *
 * 遵循容错原则：无效值降级为默认值
 */
@Serializable
data class AppConfig(
    /**
     * 记录使用的时区 ID，值为 [DEFAULT_TIMEZONE] 时跟随系统。
     */
    val timezone: String = DEFAULT_TIMEZONE,
    val autoCheckUpdates: Boolean = true,
) {
    /**
     * 返回记录使用的时区。选择跟随系统或配置无效时使用系统默认时区。
     */
    fun zoneId(): ZoneId = if (timezone == DEFAULT_TIMEZONE) {
        ZoneId.systemDefault()
    } else {
        runCatching { ZoneId.of(timezone) }.getOrElse { ZoneId.systemDefault() }
    }

    companion object {
        /**
         * 表示跟随系统时区的配置值。
         */
        const val DEFAULT_TIMEZONE = "system"
        val DEFAULT = AppConfig()

        /**
         * 时区ID到中文名称的映射
         */
        private val TIMEZONE_DISPLAY_NAMES = mapOf(
            DEFAULT_TIMEZONE to "跟随系统",
            "Asia/Shanghai" to "中国 - 上海 (UTC+8)",
            "Asia/Tokyo" to "日本 - 东京 (UTC+9)",
            "Asia/Seoul" to "韩国 - 首尔 (UTC+9)",
            "Asia/Singapore" to "新加坡 (UTC+8)",
            "America/New_York" to "美国 - 纽约 (UTC-5/-4)",
            "America/Los_Angeles" to "美国 - 洛杉矶 (UTC-8/-7)",
            "Europe/London" to "英国 - 伦敦 (UTC+0/+1)",
            "Europe/Paris" to "法国 - 巴黎 (UTC+1/+2)",
            "Australia/Sydney" to "澳大利亚 - 悉尼 (UTC+10/+11)",
            "UTC" to "协调世界时 (UTC)"
        )

        /**
         * 常用时区列表（以亚洲时区为主），包含本地化显示名称
         */
        val AVAILABLE_TIMEZONES: List<TimezoneInfo> = listOf(
            DEFAULT_TIMEZONE,
            "Asia/Shanghai",
            "Asia/Tokyo",
            "Asia/Seoul",
            "Asia/Singapore",
            "America/New_York",
            "America/Los_Angeles",
            "Europe/London",
            "Europe/Paris",
            "Australia/Sydney",
            "UTC"
        ).map { id ->
            TimezoneInfo(id, TIMEZONE_DISPLAY_NAMES[id] ?: id)
        }

        /**
         * 根据时区ID获取显示名称
         */
        fun getTimezoneDisplayName(timezoneId: String): String {
            return TIMEZONE_DISPLAY_NAMES[timezoneId] ?: timezoneId
        }
    }
}
