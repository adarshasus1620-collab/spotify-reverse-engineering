package com.tgknight.privatemusic.data.local

import org.junit.Assert.assertEquals
import org.junit.Test

class PermissionTest {
    @Test fun legacyReadOnlyThrough32() {
        for (api in 24..32) assertEquals("android.permission.READ_EXTERNAL_STORAGE", audioPermission(api))
    }

    @Test fun onlyAudioOnModernAndroid() {
        for (api in 33..37) assertEquals("android.permission.READ_MEDIA_AUDIO", audioPermission(api))
    }
}
