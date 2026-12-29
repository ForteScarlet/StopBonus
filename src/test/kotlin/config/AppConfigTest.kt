package config

import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * 验证记录时区的默认设置和手动选择。
 */
class AppConfigTest {
    /**
     * 未指定时区或配置无效时跟随系统，已保存的有效时区优先。
     */
    @Test
    fun resolvesRecordZone() {
        assertEquals(ZoneId.systemDefault(), AppConfig().zoneId())
        assertEquals(ZoneId.systemDefault(), AppConfig("invalid").zoneId())
        assertEquals(ZoneId.of("Asia/Shanghai"), AppConfig("Asia/Shanghai").zoneId())
        assertEquals(ZoneId.of("UTC"), AppConfig("UTC").zoneId())
    }
}
