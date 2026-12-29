package io.github.semuyi.hyperkit.hook.systemui

import org.junit.Assert.assertEquals
import org.junit.Test

class PanelColumnsTest {
    @Test fun unsupportedColumnsUseStockLayout() {
        for (value in listOf(-1, 0, 4, 7)) assertEquals(0, panelColumns(value))
        assertEquals(1, panelSpan(1, 0, true))
        assertEquals(2, panelSpan(2, 0, false))
    }

    @Test fun denseRowsMatchTheGridButNeverEnlargeTheStockIcons() {
        assertEquals(235, tilePitch(235, 0))
        assertEquals(235, tilePitch(235, 3))
        assertEquals(188, tilePitch(235, 5))
        assertEquals(157, tilePitch(235, 6))
    }

    @Test fun tileRowsFillTheSameWidthAsTwoCardsOrFourSliders() {
        listOf(3, 5, 6).forEachIndexed { index, columns ->
            assertEquals(columns, panelColumns(index + 1))
            val row = panelSpan(1, columns, true) * columns
            assertEquals(row, panelSpan(2, columns, false) * 2)
            assertEquals(row, panelSpan(1, columns, false) * 4)
            assertEquals(row, panelSpan(4, columns, false))
            assertEquals(row, panelSpan(row, columns, false))
        }
    }
}
