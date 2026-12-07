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

/** Only the safe navigation projection crosses the browser boundary. */
public final class PassageEnrichment {
    private final String id;
    private final String originalUrl;
    private final String passageUrl;
    private final String snippet;
    PassageEnrichment(String id, String originalUrl, String passageUrl, String snippet) {
        this.id = id;
        this.originalUrl = originalUrl;
        this.passageUrl = passageUrl;
        this.snippet = snippet;
    }
    public String getId() { return id; }
    public String getOriginalUrl() { return originalUrl; }
    public String getPassageUrl() { return passageUrl; }
    public String getSnippet() { return snippet; }
}
