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

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.select.NodeTraversor;
import org.jsoup.select.NodeVisitor;

/** Full snapshot is independent of the smaller model candidate budget. */
public final class PassageExtractor {
    public CapturedPage capture(String html) {
        Element body = Jsoup.parse(html).body();
        body.select("script,style,noscript,template,[hidden],[aria-hidden=true],input[type=hidden]").remove();
        // Core Component panels hidden by CSS/JS until activated cannot be matched or scrolled to by a text fragment.
        body.select(".cmp-tabs__tabpanel:not(.cmp-tabs__tabpanel--active),"
            + ".cmp-carousel__item:not(.cmp-carousel__item--active),.cmp-accordion__panel--hidden").remove();
        final boolean hasMain = !body.select("main,article").isEmpty();
        StringBuilder text = new StringBuilder();
        Map<Node, Integer> starts = new IdentityHashMap<>();
        List<int[]> spans = new ArrayList<>();
        NodeTraversor.traverse(new NodeVisitor() {
            @Override public void head(Node node, int depth) {
                if (node instanceof Element && "br".equals(((Element) node).tagName())
                        && (text.length() == 0 || text.charAt(text.length() - 1) != ' ')) { text.append(' '); }
                if (node instanceof Element && (((Element) node).tag().isBlock() || cardSpan(node))) { text.append('\n'); }
                if (node instanceof Element && eligible((Element) node, hasMain)) { starts.put(node, text.length()); }
                if (node instanceof TextNode) {
                    String value = ((TextNode) node).getWholeText().replaceAll("[ \\t\\r\\n\\f]+", " ");
                    if (text.length() > 0 && text.charAt(text.length() - 1) == ' ' && value.startsWith(" ")) {
                        value = value.substring(1);
                    }
                    text.append(value);
                }
            }
            @Override public void tail(Node node, int depth) {
                Integer start = starts.get(node);
                if (start != null) {
                    int end = text.length();
                    while (start < end && Character.isWhitespace(text.charAt(start))) { start++; }
                    while (end > start && Character.isWhitespace(text.charAt(end - 1))) { end--; }
                    // Nested block content cannot become a continuous text-fragment component.
                    if (end > start && text.substring(start, end).indexOf('\n') == -1) { spans.add(new int[]{start, end}); }
                }
                if (node instanceof Element && (((Element) node).tag().isBlock() || cardSpan(node))) { text.append('\n'); }
            }
        }, body);
        String snapshot = text.toString();
        List<PassageCandidate> candidates = new ArrayList<>();
        int budget = 0;
        // Browsers do not collapse non-breaking spaces, so no quote may cross one.
        List<int[]> segments = new ArrayList<>();
        for (int[] span : spans) {
            int from = span[0];
            for (int i = span[0]; i <= span[1]; i++) {
                if (i == span[1] || snapshot.charAt(i) == '\u00a0') {
                    int begin = from;
                    while (begin < i && snapshot.charAt(begin) == ' ') { begin++; }
                    int finish = i;
                    while (finish > begin && snapshot.charAt(finish - 1) == ' ') { finish--; }
                    if (finish > begin) { segments.add(new int[]{begin, finish, span[0], span[1]}); }
                    from = i + 1;
                }
            }
        }
        for (int[] span : segments) {
            int start = span[0];
            while (start < span[1] && candidates.size() < 40) {
                int end = snapshot.offsetByCodePoints(start, Math.min(160, snapshot.codePointCount(start, span[1])));
                if (end < span[1]) {
                    int boundary = snapshot.lastIndexOf(' ', end);
                    if (boundary <= start) { break; }
                    end = boundary;
                }
                if (end - start < 8) { break; }
                PassageCandidate candidate = new PassageCandidate("p" + candidates.size(), snapshot, start, end, span[2], span[3]);
                if (budget + candidate.excerpt.length() + candidate.quote.length() > 12000) { break; }
                candidates.add(candidate);
                budget += candidate.excerpt.length() + candidate.quote.length();
                start = end;
                while (start < span[1] && snapshot.charAt(start) == ' ') { start++; }
            }
        }
        return new CapturedPage(snapshot, candidates);
    }
    public List<PassageCandidate> extract(CapturedPage page) { return page.candidates; }
    /** A span inside a container with no running text of its own is usually a CSS-blocked card field. */
    private static boolean cardSpan(Node node) {
        if (!(node instanceof Element) || !"span".equals(((Element) node).tagName()) || node.parent() == null) { return false; }
        for (Node sibling : node.parent().childNodes()) {
            if (sibling instanceof TextNode && !((TextNode) sibling).isBlank()) { return false; }
        }
        return true;
    }
    private static boolean eligible(Element element, boolean hasMain) {
        if (!cardSpan(element) && !"p".equals(element.tagName()) && !"li".equals(element.tagName())) { return false; }
        boolean inMain = false;
        for (Element parent = element; parent != null; parent = parent.parent()) {
            String tag = parent.tagName();
            if ("nav".equals(tag) || "header".equals(tag) || "footer".equals(tag) || "form".equals(tag)
                    || "pre".equals(tag)) { return false; }
            if ("main".equals(tag) || "article".equals(tag)) { inMain = true; }
        }
        return !hasMain || inMain;
    }
}
