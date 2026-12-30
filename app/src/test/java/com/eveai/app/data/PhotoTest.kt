package com.eveai.app.data

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class PhotoTest {
    @Test fun fitsTheLongSideWithoutUpscaling() {
        assertEquals(1280 to 960, PhotoSizing.fit(4000, 3000, 1280))
        assertEquals(720 to 1280, PhotoSizing.fit(2160, 3840, 1280))
        assertEquals(800 to 600, PhotoSizing.fit(800, 600, 1280))
        assertEquals(1280 to 1, PhotoSizing.fit(10000, 2, 1280))
    }

    @Test fun sampleSizeKeepsAtLeastTheTarget() {
        assertEquals(2, PhotoSizing.sampleSize(4000, 3000, 1280))   // 2000 px >= 1280, 1000 < 1280
        assertEquals(1, PhotoSizing.sampleSize(2000, 1500, 1280))
        assertEquals(1, PhotoSizing.sampleSize(800, 600, 1280))
        assertEquals(4, PhotoSizing.sampleSize(6000, 8000, 1280))   // 2000 px
    }

    @Test fun photoGoesOnTheLastUserMessageOnly() {
        val history = listOf("user" to "[Photo] first", "assistant" to "a", "user" to "solve")
        val msgs = JSONObject(EveClient.body("auto", true, "en", history, "data:image/jpeg;base64,AAAA")).getJSONArray("messages")
        assertEquals("data:image/jpeg;base64,AAAA", msgs.getJSONObject(2).getString("image"))
        assertFalse(msgs.getJSONObject(0).has("image"))
        val none = JSONObject(EveClient.body("auto", true, "en", history)).getJSONArray("messages")
        assertFalse(none.getJSONObject(2).has("image"))
        val notUser = JSONObject(EveClient.body("auto", true, "en", listOf("user" to "q", "assistant" to "a"), "data:x")).getJSONArray("messages")
        assertFalse(notUser.getJSONObject(1).has("image"))
    }
}
