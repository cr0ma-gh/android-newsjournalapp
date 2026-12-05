package com.newsjournal.app

import com.newsjournal.app.data.UserPrefs
import com.newsjournal.app.data.cleanTags
import com.newsjournal.app.ui.FeedState
import com.newsjournal.app.ui.isToday
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TagsAndScheduleTest {
    @Test
    fun cleansTags() {
        assertEquals(
            listOf("Unione Europea", "BCE", "Mutui"),
            cleanTags(listOf(" #Unione Europea", "BCE", "unione europea", "", "Mutui")),
        )
        assertEquals(5, cleanTags((1..9).map { "t$it" }).size)
    }

    @Test
    fun followsTagsIgnoringCase() {
        val p = UserPrefs(followedTags = listOf("Intelligenza artificiale"))
        assertTrue(p.follows("intelligenza Artificiale"))
        assertTrue(p.hasInterests)
        assertFalse(p.follows("Ferrari"))
    }

    @Test
    fun topEditionIsDaily() {
        val now = System.currentTimeMillis()
        assertTrue(FeedState(fetchedAtMillis = now).updatedToday)
        assertFalse(FeedState(fetchedAtMillis = now - 2 * 24 * 3600_000L).updatedToday)
        assertFalse(FeedState().updatedToday)
        assertTrue(isToday(now))
    }
}
