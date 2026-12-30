package com.emaki.core.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DailyEventParserTest {
    @Test
    fun parsesDailyExpEventPaneTextAndRewards() {
        val html = """
            <html><body>
            <div id="newsouter"><div id="newsinner">
              <div id="eventpane" style="width:720px; height:80px; margin:5px auto 0; text-align:center">
                <p style="font-size:10pt; font-weight:bold">It is the dawn of a new day!</p>
                <p>Reflecting on your journey so far, you find that you are a little wiser.</p>
                <p>You gain <strong>35</strong> EXP, <strong>7</strong> Credits!</p>
              </div>
            </div></div>
            <div class="dp"><a href="https://e-hentai.org/">Front Page</a></div>
            </body></html>
        """.trimIndent()

        val event = DailyEventParser.parse(html)!!

        assertEquals(35, event.exp)
        assertEquals(7, event.credits)
        assertEquals(
            "It is the dawn of a new day!\n" +
                "Reflecting on your journey so far, you find that you are a little wiser.\n" +
                "You gain 35 EXP, 7 Credits!",
            event.message,
        )
    }

    @Test
    fun parsesEventWithCommaSeparatedRewards() {
        val html = """
            <div id="eventpane">
              <p>Daily bonus</p>
              <p>You gain <strong>1,250</strong> EXP, <strong>120</strong> Credits!</p>
            </div>
        """.trimIndent()

        val event = DailyEventParser.parse(html)!!

        assertEquals(1250, event.exp)
        assertEquals(120, event.credits)
    }

    @Test
    fun parsesEventPaneWithoutRewardNumbers() {
        val html = """<div id="eventpane"><p>Site maintenance notice</p></div>"""

        val event = DailyEventParser.parse(html)!!

        assertEquals("Site maintenance notice", event.message)
        assertNull(event.exp)
        assertNull(event.credits)
    }

    @Test
    fun missingOrBlankEventPaneReturnsNull() {
        assertNull(DailyEventParser.parse(null))
        assertNull(DailyEventParser.parse(""))
        assertNull(DailyEventParser.parse("<html><body>No event pane</body></html>"))
        assertNull(DailyEventParser.parse("<div id=\"eventpane\"><p>  </p></div>"))
    }
}
