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

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TextFragmentLinkBuilder {
    public Optional<URI> build(URI source, PassageCandidate candidate, CapturedPage page) {
        if (!"https".equals(source.getScheme()) || source.getHost() == null || source.getUserInfo() != null
                || source.getRawFragment() != null || candidate.quote.isEmpty()
                || !page.text.substring(candidate.start, candidate.end).equals(candidate.quote)) { return Optional.empty(); }
        String quote = candidate.quote;
        String directive = encode(quote);
        if (occurrences(page.text, quote) != 1) {
            // Context remains inside the selected paragraph; never scope-match only capped candidates.
            String prefix = page.text.substring(candidate.blockStart, candidate.start).trim();
            String suffix = page.text.substring(candidate.end, candidate.blockEnd).trim();
            if (prefix.length() > 48) { prefix = prefix.substring(prefix.indexOf(' ', prefix.length() - 48) + 1); }
            if (suffix.length() > 48) { int end = suffix.lastIndexOf(' ', 48); suffix = end > 0 ? suffix.substring(0, end) : ""; }
            String expanded = (prefix.isEmpty() ? "" : prefix + " ") + quote + (suffix.isEmpty() ? "" : " " + suffix);
            if (expanded.equals(quote) || occurrences(page.text, expanded) != 1) { return Optional.empty(); }
            directive = (prefix.isEmpty() ? "" : encode(prefix) + "-,") + directive
                + (suffix.isEmpty() ? "" : ", -".replace(" ", "") + encode(suffix));
        }
        String target = source.toASCIIString() + "#:~:text=" + directive;
        return target.length() <= 2048 ? Optional.of(URI.create(target)) : Optional.empty();
    }
    private static int occurrences(String text, String quote) {
        Matcher matcher = Pattern.compile(Pattern.quote(quote), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(text);
        int count = 0;
        while (matcher.find()) {
            if ((matcher.start() == 0 || !Character.isLetterOrDigit(text.codePointBefore(matcher.start())))
                    && (matcher.end() == text.length() || !Character.isLetterOrDigit(text.codePointAt(matcher.end())))) { count++; }
        }
        return count;
    }
    private static String encode(String value) {
        try { return URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20").replace("-", "%2D"); }
        catch (java.io.UnsupportedEncodingException impossible) { throw new IllegalStateException("UTF-8 unavailable"); }
    }
}
