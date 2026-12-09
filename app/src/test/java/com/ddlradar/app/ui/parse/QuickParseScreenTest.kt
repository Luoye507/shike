package com.ddlradar.app.ui.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickParseScreenTest {
    @Test fun sharedTextPrefillsAndStartsLocalParse() {
        val state = resolveParseShare("Course", "  submit by tomorrow  ", null)
        assertEquals("Course", state.subject)
        assertEquals("submit by tomorrow", state.text)
        assertTrue(state.shouldParse)
        assertEquals(null, state.imageHint)
    }

    @Test fun sharedImageShowsLocalOnlyGuidanceWithoutParsing() {
        val state = resolveParseShare(null, null, "content://shared/image")
        assertFalse(state.shouldParse)
        assertTrue(state.imageHint!!.contains("纯本地文本识别模式"))
        assertTrue(state.imageHint.contains("复制图片中的文字"))
    }

    @Test fun sharedImageTextStillParsesTextLocally() {
        val state = resolveParseShare(null, "deadline tomorrow", "content://shared/image")
        assertTrue(state.shouldParse)
        assertTrue(state.imageHint!!.contains("本地文本识别模式"))
    }
}
