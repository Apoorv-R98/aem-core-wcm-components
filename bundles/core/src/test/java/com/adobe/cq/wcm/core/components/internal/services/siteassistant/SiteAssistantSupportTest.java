/*~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
 ~ Copyright 2026 Adobe
 ~
 ~ Licensed under the Apache License, Version 2.0 (the "License");
 ~ you may not use this file except in compliance with the License.
 ~ You may obtain a copy of the License at
 ~
 ~     http://www.apache.org/licenses/LICENSE-2.0
 ~
 ~ Unless required by applicable law or agreed to in writing, software
 ~ distributed under the License is distributed on an "AS IS" BASIS,
 ~ WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 ~ See the License for the specific language governing permissions and
 ~ limitations under the License.
 ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~*/
package com.adobe.cq.wcm.core.components.internal.services.siteassistant;

import java.util.Arrays;
import java.util.Collections;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SiteAssistantSupportTest {

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/conversations", "/a", "/a.b~c_d-e/f", "/assistant/"})
    void validApiBase(String value) {
        assertTrue(SiteAssistantSupport.isValidApiBase(value), value);
    }

    @Test
    void apiBaseLengthBoundary() {
        assertTrue(SiteAssistantSupport.isValidApiBase("/" + "a".repeat(200)));
        assertFalse(SiteAssistantSupport.isValidApiBase("/" + "a".repeat(201)));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"/", "api/v1", "https://evil.example/x", "http://evil.example", "//evil.example/x", "/a/../b",
        "/..", "/a//b", "/a b", "/a?x=1", "/a#f", "/a\\b", "javascript:alert(1)", "/a\n", "/\u00e9", "/a;b", "/a%2e%2e/b"})
    void invalidApiBase(String value) {
        assertFalse(SiteAssistantSupport.isValidApiBase(value), String.valueOf(value));
    }

    @Test
    void cleanDisplayTextKeepsValidText() {
        assertEquals("Ask us", SiteAssistantSupport.cleanDisplayText("  Ask us ", 40));
        assertEquals("Fragen? \u00dcber uns", SiteAssistantSupport.cleanDisplayText("Fragen? \u00dcber uns", 40));
        assertEquals("a".repeat(40), SiteAssistantSupport.cleanDisplayText("a".repeat(40), 40));
    }

    @Test
    void cleanDisplayTextRejectsOverLengthByCodePoints() {
        assertEquals("", SiteAssistantSupport.cleanDisplayText("a".repeat(41), 40));
        assertEquals("\uD83D\uDE00".repeat(40), SiteAssistantSupport.cleanDisplayText("\uD83D\uDE00".repeat(40), 40));
        assertEquals("", SiteAssistantSupport.cleanDisplayText("\uD83D\uDE00".repeat(41), 40));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "<b>hi</b>", "a > b", "Tom & Jerry", "x\u0007y", "line\nbreak", "tab\there", "nul\u0000", "\u007f"})
    void cleanDisplayTextRejectsInvalid(String value) {
        assertEquals("", SiteAssistantSupport.cleanDisplayText(value, 280));
    }

    @ParameterizedTest
    @ValueSource(strings = {"a\u2028b", "a\u2029b", "a\u200Bb", "a\u200Eb", "a\u200Fb", "a\u202Ab", "a\u202Eb", "a\u2060b",
        "a\u2064b", "a\u2066b", "a\u2069b", "\uFEFFab", "ab\uFEFF"})
    void cleanDisplayTextRejectsSeparatorsAndInvisibleFormatCharacters(String value) {
        assertEquals("", SiteAssistantSupport.cleanDisplayText(value, 280));
    }

    @Test
    void cleanDisplayTextKeepsOrdinaryUnicodeNextToTheBlockedRanges() {
        assertEquals("a\u2010b", SiteAssistantSupport.cleanDisplayText("a\u2010b", 40));
        assertEquals("a\u2065b".replace("\u2065", "\u2070"), SiteAssistantSupport.cleanDisplayText("a\u2070b", 40));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/content/site/en.html", "/en.html", "/a/b/c", "/a.b~c_d-e/f.html"})
    void validPublicPathKeepsStrictPaths(String value) {
        assertEquals(value, SiteAssistantSupport.validPublicPath(value));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"/", "x.html", "/a%20b", "/a%2e%2e/b", "/a/../b", "/a//b", "/a;x=1", "/a?x=1", "/a b", "/\u00e9",
        "http://evil.example/x", "//evil.example/x"})
    void validPublicPathRejectsEverythingElse(String value) {
        assertEquals("", SiteAssistantSupport.validPublicPath(value));
    }

    @Test
    void validPublicPathLengthBoundary() {
        assertEquals("/" + "a".repeat(200), SiteAssistantSupport.validPublicPath("/" + "a".repeat(200)));
        assertEquals("", SiteAssistantSupport.validPublicPath("/" + "a".repeat(201)));
    }

    @Test
    void normalizePrefix() {
        assertEquals("/content/site", SiteAssistantSupport.normalizePrefix("/content/site"));
        assertEquals("/content/site", SiteAssistantSupport.normalizePrefix("/content/site/"));
        assertEquals("/content/my_site", SiteAssistantSupport.normalizePrefix(" /content/my_site "));
        for (String bad : new String[] {null, "", "/", "//", "content/site", "/content/../x", "/content//x", "/a b",
            "https://x/y", "/a?b", "/a<b"}) {
            assertEquals("", SiteAssistantSupport.normalizePrefix(bad), String.valueOf(bad));
        }
    }

    @Test
    void matchesPrefixOnSegmentBoundary() {
        assertTrue(SiteAssistantSupport.matchesPrefix("/content/site", Collections.singletonList("/content/site")));
        assertTrue(SiteAssistantSupport.matchesPrefix("/content/site/en", Collections.singletonList("/content/site")));
        assertTrue(SiteAssistantSupport.matchesPrefix("/content/site/en/x", Arrays.asList("/content/other", "/content/site")));
        assertFalse(SiteAssistantSupport.matchesPrefix("/content/site-old", Collections.singletonList("/content/site")));
        assertFalse(SiteAssistantSupport.matchesPrefix("/content/sit", Collections.singletonList("/content/site")));
        assertFalse(SiteAssistantSupport.matchesPrefix("/content", Collections.singletonList("/content/site")));
        assertFalse(SiteAssistantSupport.matchesPrefix(null, Collections.singletonList("/content/site")));
        assertFalse(SiteAssistantSupport.matchesPrefix("/content/site", Collections.emptyList()));
    }
}
