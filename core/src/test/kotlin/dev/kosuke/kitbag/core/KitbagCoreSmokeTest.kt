package dev.kosuke.kitbag.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class KitbagCoreSmokeTest {
    @Test
    fun baselineMetadataMatchesIosSpec() {
        assertEquals("Kitbag", KitbagCore.ENGINE_NAME)
        assertEquals("0.8.5", KitbagCore.IOS_BASELINE_VERSION)
        assertEquals("1466144", KitbagCore.IOS_BASELINE_COMMIT)
    }
}
