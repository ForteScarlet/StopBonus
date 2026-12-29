package view.account.home

import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runComposeUiTest
import picker.core.*
import picker.foundation.PickerSemantics
import java.time.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * 检查结束时间弹窗的校验和提交行为。
 */
@OptIn(ExperimentalTestApi::class)
class RecordTimePickerDialogTest {
    /**
     * 超出范围的日期不能提交，改选有效日期后只有点击完成才会更新记录。
     */
    @Test
    fun confirmCommitsOnlyTheValidSelection() = runComposeUiTest {
        val initial = Instant.parse("2026-12-28T14:57:32Z")
        var result: Instant? = null
        setContent {
            RecordTimePickerDialog(
                RecordTimeField.End, initial, PickerEnvironment(Clock.fixed(initial, ZoneOffset.UTC)),
                TimeFormatOptions(precision = TimePrecision.Second), DateConstraints(),
                InstantConstraints(max = initial), { result = it }, {}, {},
            )
        }
        onNodeWithTag(PickerSemantics.day(LocalDate.of(2026, 12, 29))).performClick()
        onNodeWithText("完成").assertIsNotEnabled()
        onNodeWithTag(PickerSemantics.day(LocalDate.of(2026, 12, 27))).performClick()
        runOnIdle { assertNull(result) }
        onNodeWithText("完成").performClick()
        runOnIdle { assertEquals(initial.minusSeconds(86400), result) }
    }
}
