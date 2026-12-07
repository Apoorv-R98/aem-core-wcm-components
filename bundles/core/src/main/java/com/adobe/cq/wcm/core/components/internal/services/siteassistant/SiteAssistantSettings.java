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

import java.util.Collections;
import java.util.List;

import org.jetbrains.annotations.NotNull;

/**
 * Immutable, validated snapshot of the Site Assistant site configuration. Display-safe values only; the
 * administration URL and credential reference are deliberately not part of it.
 */
public final class SiteAssistantSettings {

    private final String apiBase;
    private final boolean siteDefaultEnabled;
    private final List<String> siteDefaultPathPrefixes;

    public SiteAssistantSettings(@NotNull String apiBase, boolean siteDefaultEnabled, @NotNull List<String> prefixes) {
        this.apiBase = apiBase;
        this.siteDefaultEnabled = siteDefaultEnabled;
        this.siteDefaultPathPrefixes = Collections.unmodifiableList(new java.util.ArrayList<>(prefixes));
    }

    /**
     * @return the validated API base path, or an empty string when the configured value was invalid.
     */
    @NotNull
    public String getApiBase() {
        return apiBase;
    }

    public boolean isSiteDefaultEnabled() {
        return siteDefaultEnabled;
    }

    /**
     * @return the valid, normalized content path prefixes (server side only; never sent to the browser).
     */
    @NotNull
    public List<String> getSiteDefaultPathPrefixes() {
        return siteDefaultPathPrefixes;
    }

    /**
     * @param path a content path
     * @return {@code true} when the site default is enabled and the path equals a prefix or lies below it on a path
     *         segment boundary.
     */
    public boolean isSiteDefaultFor(String path) {
        return siteDefaultEnabled && SiteAssistantSupport.matchesPrefix(path, siteDefaultPathPrefixes);
    }
}
