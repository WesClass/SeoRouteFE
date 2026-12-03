package com.example.seoroute

import com.example.seoroute.network.EventTranslator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

// Both cases return before ML Kit is touched, so they run on the JVM.
class EventTranslatorTest {
    @Test
    fun textWithoutHangulIsUnchanged() = runBlocking {
        EventTranslator.enabled.value = true
        assertEquals("Seoul Jazz Night", EventTranslator.translate("Seoul Jazz Night"))
    }

    @Test
    fun toggleOffKeepsKorean() = runBlocking {
        EventTranslator.enabled.value = false
        assertEquals("중구", EventTranslator.translate("중구"))
    }
}
