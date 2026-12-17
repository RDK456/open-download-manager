package com.downloadhub.core

import org.junit.Assert.assertEquals
import org.junit.Test

class PageLinksTest {
    private fun check(expected: String, given: String) = assertEquals(expected, PageLinks.direct(given))

    @Test fun githubFilePage() {
        check("https://raw.githubusercontent.com/o/r/main/docs/a%20b.pdf", "https://github.com/o/r/blob/main/docs/a%20b.pdf")
        check("https://raw.githubusercontent.com/o/r/v1.2/x.zip", "https://github.com/o/r/blob/v1.2/x.zip?raw=true#top")
    }

    @Test fun huggingFaceFilePage() {
        check("https://huggingface.co/org/m/resolve/main/model.safetensors", "https://huggingface.co/org/m/blob/main/model.safetensors")
        check("https://huggingface.co/datasets/org/d/resolve/main/t/a.parquet", "https://huggingface.co/datasets/org/d/blob/main/t/a.parquet")
    }

    @Test fun everythingElseIsUntouched() {
        listOf(
            "https://github.com/o/r", "https://github.com/o/r/releases/download/v1/blob/a.zip", "https://github.com/o/r/tree/main",
            "https://evil.test/o/r/blob/main/a.zip", "https://user:pw@github.com/o/r/blob/main/a", "magnet:?xt=urn:btih:abc", "not a url"
        ).forEach { check(it, it) }
    }
}
