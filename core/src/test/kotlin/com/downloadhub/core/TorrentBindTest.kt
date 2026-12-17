package com.downloadhub.core

import org.junit.Assert.assertEquals
import org.junit.Test

class TorrentBindTest {
    @Test fun noNameMeansAnyNetwork() = assertEquals("", TorrentBind.addressFor(" "))
    @Test fun aMissingAdapterCutsTorrentsOff() = assertEquals("127.0.0.1", TorrentBind.addressFor("odm-no-such-adapter"))
}
