/*
 * Copyright 2026 Adobe. All rights reserved.
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and limitations under the License.
 */
package com.adobe.cq.wcm.core.components.internal.services.contentai.passage;

import java.net.InetAddress;
import java.net.URI;
import java.time.Duration;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicLong;
import org.apache.http.client.methods.HttpGet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PassageCoreTest {
    private final PassageExtractor extractor = new PassageExtractor();

    @Test void extractsVerbatimCandidatesWithoutSendingNavigationToModel() {
        CapturedPage page = extractor.capture("<nav>Menu words</nav><main><p>Return unused items within 30 days.</p>"
            + "<p hidden>secret hidden text</p><script>bad()</script></main>");
        assertTrue(page.text.contains("Menu words"));
        assertFalse(page.text.contains("secret hidden"));
        assertFalse(page.text.contains("bad()"));
        assertEquals(1, extractor.extract(page).size());
        PassageCandidate candidate = extractor.extract(page).get(0);
        assertEquals("Return unused items within 30 days.", candidate.quote);
        assertEquals(candidate.quote, page.text.substring(candidate.start, candidate.end));
        assertEquals("https://example.com/help?lang=en#:~:text=Return%20unused%20items%20within%2030%20days.",
            new TextFragmentLinkBuilder().build(URI.create("https://example.com/help?lang=en"), candidate, page).get().toString());
    }

    @Test void ignoresInactiveTabCarouselAndAccordionPanels() {
        CapturedPage page = extractor.capture("<main><div class=\"cmp-tabs__tabpanel cmp-tabs__tabpanel--active\"><p>Visible overview text.</p></div>"
            + "<div class=\"cmp-tabs__tabpanel\"><p>Hidden itinerary text.</p></div>"
            + "<div class=\"cmp-carousel__item\"><p>Hidden slide text.</p></div>"
            + "<div class=\"cmp-accordion__panel cmp-accordion__panel--hidden\"><p>Collapsed panel text.</p></div></main>");
        assertTrue(page.text.contains("Visible overview text."));
        assertFalse(page.text.contains("Hidden itinerary"));
        assertFalse(page.text.contains("Hidden slide"));
        assertFalse(page.text.contains("Collapsed panel"));
    }

    @Test void doesNotJoinSiblingSpansOfCardsButKeepsInlineSpansInParagraphs() {
        CapturedPage page = extractor.capture("<main><ul><li><article><a href=\"/y\"><span>Yosemite Backpacking</span>"
            + "<span>Yosemite National Park, designated a World Heritage Site in 1984, is best known for its cliffs.</span></a>"
            + "</article></li></ul><p>Pack a <span>warm</span> jacket for the summit day.</p></main>");
        assertTrue(extractor.extract(page).stream().noneMatch(c -> c.quote.contains("Backpacking Yosemite")));
        assertTrue(extractor.extract(page).stream().anyMatch(c -> c.quote.startsWith("Yosemite National Park, designated")));
        assertTrue(extractor.extract(page).stream().anyMatch(c -> c.quote.equals("Pack a warm jacket for the summit day.")));
    }

    @Test void neverBuildsQuotesAcrossNonBreakingSpaces() {
        CapturedPage page = extractor.capture("<main><p>Prepare for a two-day summit attempt.&nbsp; During this phase, "
            + "some of the classic routes around Chamonix will be explored. The final day we summit.</p></main>");
        for (PassageCandidate candidate : extractor.extract(page)) {
            assertFalse(candidate.quote.indexOf('\u00a0') >= 0);
            assertFalse(candidate.quote.startsWith(" "));
        }
        assertTrue(extractor.extract(page).stream().anyMatch(c -> c.quote.startsWith("During this phase")));
        assertTrue(extractor.extract(page).stream().noneMatch(c -> c.quote.contains("attempt. During")));
    }

    @Test void detectsIdenticalOccurrencesOutsideCandidateBudget() {
        String sentence = "Return unused items within 30 days.";
        StringBuilder html = new StringBuilder("<nav><p>" + sentence + "</p></nav><main><p>" + sentence + "</p>");
        for (int i = 0; i < 50; i++) { html.append("<p>Unrelated paragraph ").append(i).append(".</p>"); }
        html.append("</main><footer><p>").append(sentence).append("</p></footer>");
        CapturedPage page = extractor.capture(html.toString());
        assertEquals(40, extractor.extract(page).size());
        assertFalse(new TextFragmentLinkBuilder().build(URI.create("https://example.com/help"),
            extractor.extract(page).get(0), page).isPresent());
    }

    @Test void encodesFragmentDelimitersAndKeepsWordBoundaries() {
        CapturedPage page = extractor.capture("<main><p>Returns cost €5, non-refundable &amp; 10% extra.</p></main>");
        URI link = new TextFragmentLinkBuilder().build(URI.create("https://example.com/help"), extractor.extract(page).get(0), page).get();
        assertEquals("https://example.com/help#:~:text=Returns%20cost%20%E2%82%AC5%2C%20non%2Drefundable%20%26%2010%25%20extra.", link.toString());
        assertFalse(new TextFragmentLinkBuilder().build(URI.create("https://example.com/help#router"),
            extractor.extract(page).get(0), page).isPresent());
    }

    @Test void disambiguatesWithinParagraphUsingActualSurroundingText() {
        CapturedPage page = extractor.capture("<main><p>First policy. Return unused items within 30 days. Original offer.</p>"
            + "<p>Different policy. Return unused items within 30 days. Updated offer.</p></main>");
        assertTrue(new TextFragmentLinkBuilder().build(URI.create("https://example.com/help"),
            extractor.extract(page).get(1), page).isPresent());
    }

    @Test void sharesDeadlineAndAbortsRegisteredRequests() throws Exception {
        AtomicLong clock = new AtomicLong();
        EnrichmentRequestContext context = new EnrichmentRequestContext(Duration.ofSeconds(10), clock::get);
        clock.set(Duration.ofSeconds(9).toNanos());
        assertEquals(1000, context.remainingMillis());
        HttpGet request = new HttpGet("https://example.com");
        context.register(request);
        clock.set(Duration.ofSeconds(10).toNanos());
        assertThrows(java.io.IOException.class, context::checkActive);
        assertTrue(request.isAborted());
        HttpGet late = new HttpGet("https://example.com");
        assertThrows(java.io.IOException.class, () -> context.register(late));
        assertTrue(late.isAborted());
    }

    @Test void sourcePolicyRejectsPrivateMixedAndSpoofedDestinations() throws Exception {
        assertThrows(java.io.IOException.class, () -> PublicPageFetcher.validateSource(URI.create("https://example.com.evil.test/a"),
            Collections.singleton(URI.create("https://example.com"))));
        for (String ip : new String[]{"127.0.0.1", "10.1.1.1", "169.254.169.254", "100.64.0.1", "192.0.2.1",
                "198.18.0.1", "203.0.113.1", "::1", "fe80::1", "fc00::1", "2001:db8::1"}) {
            assertFalse(PublicPageFetcher.isPublicAddress(InetAddress.getByName(ip)), ip);
        }
        assertTrue(PublicPageFetcher.isPublicAddress(InetAddress.getByName("8.8.8.8")));
        assertThrows(java.io.IOException.class, () -> PublicPageFetcher.validateAddresses(new InetAddress[]{
            InetAddress.getByName("8.8.8.8"), InetAddress.getByName("127.0.0.1")}));
    }

    @Test void everyLongParagraphWindowHasDistinctContextContainingItsWholeQuote() {
        StringBuilder html = new StringBuilder("<main><p>");
        for (int i = 0; i < 100; i++) { html.append("Detail ").append(i).append(" about returns. "); }
        html.append("</p></main>");
        CapturedPage page = extractor.capture(html.toString());
        assertTrue(page.candidates.size() > 3);
        assertNotEquals(page.candidates.get(0).excerpt, page.candidates.get(1).excerpt);
        for (PassageCandidate candidate : page.candidates) {
            assertTrue(candidate.excerpt.contains(candidate.quote), candidate.id);
            assertTrue(candidate.excerpt.codePointCount(0, candidate.excerpt.length()) <= 400);
        }
    }

    @Test void brSeparatesRenderedWordsInsteadOfFabricatingQuote() {
        CapturedPage page = extractor.capture("<main><p>Return<br>unused items within 30 days.</p></main>");
        assertEquals("Return unused items within 30 days.", page.candidates.get(0).quote);
        assertEquals("https://example.com/help#:~:text=Return%20unused%20items%20within%2030%20days.",
            new TextFragmentLinkBuilder().build(URI.create("https://example.com/help"), page.candidates.get(0), page).get().toString());
    }
}
