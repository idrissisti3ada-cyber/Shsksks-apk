package com.example

import com.example.ocr.CodeExtractor
import com.example.overlay.OverlayStateStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class CodeDistributionTest {

    @Before
    fun resetStore() {
        OverlayStateStore.clearHistoryAndRearm()
    }

    @Test
    fun extractsContiguousAndSpacedTwelveCharCodes() {
        val ocrSample = """
            Your reward code is AB12CD34EF56 and spaced AJ19 DND0 184J.
            Prefix CODE 9X2K 7M1P Q4Z8 expires soon.
            Ignore lowercase ab12cd34ef56 and 16-digit 1234 5678 9012 3456 and PRESS CONFIRM NOW.
            Also in photo text: 99887766AABB!
        """.trimIndent()

        val extracted = CodeExtractor.extractTwelveCharCodes(ocrSample)
        assertEquals(
            listOf("AB12CD34EF56", "AJ19DND0184J", "9X2K7M1PQ4Z8", "99887766AABB"),
            extracted
        )
    }

    @Test
    fun distributesDistinctCodesOnePerPageUntilPagesEnd() {
        val codes = listOf("AAAA1111BBBB", "CCCC2222DDDD", "EEEE3333FFFF")
        val assignments = OverlayStateStore.ingestDetectedCodes(codes)

        assertEquals(2, assignments.size)
        assertEquals(1, assignments[0].first.pageNumber)
        assertEquals("AAAA1111BBBB", assignments[0].second)
        assertEquals(2, assignments[1].first.pageNumber)
        assertEquals("CCCC2222DDDD", assignments[1].second)

        val logs = OverlayStateStore.detectedCodes.value
        val thirdEntry = logs.firstOrNull { it.code == "EEEE3333FFFF" }
        assertNull(thirdEntry?.assignedPageNumber)
    }
}
