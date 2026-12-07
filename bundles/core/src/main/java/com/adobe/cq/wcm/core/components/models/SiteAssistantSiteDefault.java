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

import org.jetbrains.annotations.NotNull;
import org.osgi.annotation.versioning.ConsumerType;

/**
 * Use-object of the {@code sitedefault.html} script of the Site Assistant component: decides whether the site-level
 * default mounts on the current page. It exposes display-safe values only.
 *
 * @since com.adobe.cq.wcm.core.components.models 12.35.0
 */
@ConsumerType
public interface SiteAssistantSiteDefault {

    /**
     * @return {@code true} when the site default is enabled, the API base is valid, the current content path lies
     *         under one of the configured content path prefixes (matched server side on a path segment boundary) and
     *         the request path validates as a mount path.
     * @since com.adobe.cq.wcm.core.components.models 12.35.0
     */
    default boolean isActive() {
        return false;
    }

    /**
     * @return the single public path to emit as the widget's mount prefix: the request's own URI path (the value
     *         {@code window.location.pathname} will have), validated by the strict path pattern; an empty string when
     *         the site default is not active for this request or the path does not validate.
     * @since com.adobe.cq.wcm.core.components.models 12.35.0
     */
    @NotNull
    default String getMountPath() {
        return "";
    }

    /**
     * @return the validated API base path, or an empty string when invalid.
     * @since com.adobe.cq.wcm.core.components.models 12.35.0
     */
    @NotNull
    default String getApiBase() {
        return "";
    }
}
