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

public final class PassageCandidate {
    final String id;
    final String quote;
    final String excerpt;
    final int start;
    final int end;
    final int blockStart;
    final int blockEnd;
    PassageCandidate(String id, String text, int start, int end, int blockStart, int blockEnd) {
        this.id = id;
        this.start = start;
        this.end = end;
        this.blockStart = blockStart;
        this.blockEnd = blockEnd;
        this.quote = text.substring(start, end);
        int preceding = Math.min(80, text.codePointCount(blockStart, start));
        int excerptStart = text.offsetByCodePoints(start, -preceding);
        int excerptEnd = text.offsetByCodePoints(excerptStart, Math.min(400, text.codePointCount(excerptStart, blockEnd)));
        // At most 80 preceding + 160 quote code points: the entire selected quote always fits.
        this.excerpt = text.substring(excerptStart, excerptEnd);
    }
}
