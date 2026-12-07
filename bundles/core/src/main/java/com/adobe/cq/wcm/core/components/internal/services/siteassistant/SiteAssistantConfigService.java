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

import java.util.List;

import org.jetbrains.annotations.NotNull;

/**
 * Read access to the validated Site Assistant site configuration. Exposes only display-safe values.
 */
public interface SiteAssistantConfigService {

    /**
     * @return one immutable snapshot of the whole configuration (a single atomic read).
     */
    @NotNull
    SiteAssistantSettings getSettings();

    /**
     * @return the validated API base path, or an empty string when the configured value is invalid.
     */
    @NotNull
    String getApiBase();

    /**
     * @return whether the site default is enabled.
     */
    boolean isSiteDefaultEnabled();

    /**
     * @return the valid, normalized (no trailing slash) site default path prefixes.
     */
    @NotNull
    List<String> getSiteDefaultPathPrefixes();

    /**
     * @param path a content path
     * @return {@code true} when the site default is enabled and the path equals a prefix or lies below it on a
     *         path segment boundary.
     */
    boolean isSiteDefaultFor(String path);
}
