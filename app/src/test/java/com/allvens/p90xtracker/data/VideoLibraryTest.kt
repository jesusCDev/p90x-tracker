package com.allvens.p90xtracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoLibraryTest {

    @Test
    fun `matches on name ignoring case and extension`() {
        assertEquals("chest & back", VideoLibrary.videoKey("Chest & Back.mp4"))
        assertEquals("chest & back", VideoLibrary.videoKey("CHEST & BACK.MKV"))
        assertEquals("chest, shoulders & triceps", VideoLibrary.videoKey("Chest, Shoulders & Triceps.m4v"))
        assertEquals("x stretch", VideoLibrary.videoKey(" X Stretch .avi"))
    }

    @Test
    fun `ignores anything that is not a video we play`() {
        assertNull(VideoLibrary.videoKey(".nomedia"))
        assertNull(VideoLibrary.videoKey("Chest & Back.srt"))
        assertNull(VideoLibrary.videoKey("Chest & Back"))
        assertNull(VideoLibrary.videoKey(".mp4"))
        assertNull(VideoLibrary.videoKey("notes.txt"))
    }
}
