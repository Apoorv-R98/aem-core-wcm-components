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
package com.adobe.cq.wcm.core.components.models;

import java.util.Collections;
import java.util.List;

import org.jetbrains.annotations.NotNull;

/**
 * Use-object of the {@code sitedefault.html} script of the Site Assistant component: decides whether the site-level
 * default mounts on the current page. It exposes display-safe values only.
 *
 * @since com.adobe.cq.wcm.core.components.models 12.34.0
 */
public interface SiteAssistantSiteDefault {

    /**
     * @return {@code true} when the site default is enabled, the API base is valid and the current page lies under one
     *         of the configured path prefixes (matched on a path segment boundary).
     * @since com.adobe.cq.wcm.core.components.models 12.34.0
     */
    default boolean isActive() {
        return false;
    }

    /**
     * @return the valid configured path prefixes, without trailing slashes.
     * @since com.adobe.cq.wcm.core.components.models 12.34.0
     */
    @NotNull
    default List<String> getPathPrefixes() {
        return Collections.emptyList();
    }

    /**
     * @return the validated API base path, or an empty string when invalid.
     * @since com.adobe.cq.wcm.core.components.models 12.34.0
     */
    @NotNull
    default String getApiBase() {
        return "";
    }
}
