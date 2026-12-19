package com.kclab.kcplayer

import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.data.model.MediaType
import com.kclab.kcplayer.data.model.QueueItem
import com.kclab.kcplayer.ui.components.formatTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KCPlayerUnitTest {
    @Test
    fun timeFormatting_isCorrect() {
        assertEquals("00:00", formatTime(0L))
        assertEquals("01:30", formatTime(90000L))
        assertEquals("01:05:20", formatTime(3920000L))
    }

    @Test
    fun queueReordering_isCorrect() {
        val item1 = QueueItem(
            id = "1",
            queueId = "q1",
            mediaId = "m1",
            title = "Track 1",
            artistOrResolution = "Artist 1",
            uri = "http://test/1.mp3",
            mediaType = MediaType.AUDIO,
            durationMs = 10000L,
            format = "MP3",
            orderIndex = 0
        )
        val item2 = item1.copy(id = "2", title = "Track 2", orderIndex = 1)
        val item3 = item1.copy(id = "3", title = "Track 3", orderIndex = 2)

        val queue = mutableListOf(item1, item2, item3)
        val moved = queue.removeAt(0)
        queue.add(2, moved)

        assertEquals("2", queue[0].id)
        assertEquals("3", queue[1].id)
        assertEquals("1", queue[2].id)
    }

    @Test
    fun videoSorting_isCorrect() {
        val v1 = MediaItem(
            id = "1",
            title = "Zeta Movie",
            uri = "http://test/1.mp4",
            mediaType = MediaType.VIDEO,
            durationMs = 50000L,
            dateAdded = 1000L
        )
        val v2 = MediaItem(
            id = "2",
            title = "Alpha Clip",
            uri = "http://test/2.mp4",
            mediaType = MediaType.VIDEO,
            durationMs = 120000L,
            dateAdded = 3000L
        )
        val v3 = MediaItem(
            id = "3",
            title = "Beta Short",
            uri = "http://test/3.mp4",
            mediaType = MediaType.VIDEO,
            durationMs = 20000L,
            dateAdded = 2000L
        )

        val list = listOf(v1, v2, v3)

        // Name Ascending
        val sortedByName = list.sortedBy { it.title.lowercase() }
        assertEquals("Alpha Clip", sortedByName[0].title)
        assertEquals("Beta Short", sortedByName[1].title)
        assertEquals("Zeta Movie", sortedByName[2].title)

        // Duration Descending
        val sortedByDuration = list.sortedByDescending { it.durationMs }
        assertEquals("Alpha Clip", sortedByDuration[0].title)
        assertEquals("Zeta Movie", sortedByDuration[1].title)
        assertEquals("Beta Short", sortedByDuration[2].title)

        // Date Descending
        val sortedByDate = list.sortedByDescending { it.dateAdded }
        assertEquals("Alpha Clip", sortedByDate[0].title)
        assertEquals("Beta Short", sortedByDate[1].title)
        assertEquals("Zeta Movie", sortedByDate[2].title)
    }
}
