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
 * Defines the {@code SiteAssistant} Sling Model used for the
 * {@code /apps/core/wcm/components/siteassistant} component.
 * <p>
 * The model carries display-only hints and a validated same-origin API base path. It never carries a key,
 * content source name, provider, profile identifier or any other credential.
 *
 * @since com.adobe.cq.wcm.core.components.models 12.35.0
 */
@ConsumerType
public interface SiteAssistant extends Component {

    String PN_LAUNCHER_LABEL = "launcherLabel";
    String PN_POSITION = "position";
    String PN_GREETING = "greeting";

    String POSITION_START = "start";
    String POSITION_END = "end";

    /** Maximum length (code points) of the launcher label. */
    int LAUNCHER_LABEL_MAX_LENGTH = 40;

    /** Maximum length (code points) of the greeting. */
    int GREETING_MAX_LENGTH = 280;

    /**
     * @return the launcher label, or an empty string when unset or invalid (longer than
     *         {@link #LAUNCHER_LABEL_MAX_LENGTH}, or containing control characters, Unicode line/paragraph separators, bidi or zero-width format characters, or
     *         {@code <}, {@code >}, {@code &}).
     * @since com.adobe.cq.wcm.core.components.models 12.35.0
     */
    @NotNull
    default String getLauncherLabel() {
        return "";
    }

    /**
     * @return {@link #POSITION_START} or {@link #POSITION_END} (the default, also used for any other stored value).
     * @since com.adobe.cq.wcm.core.components.models 12.35.0
     */
    @NotNull
    default String getPosition() {
        return POSITION_END;
    }

    /**
     * @return the greeting, or an empty string when unset or invalid (longer than {@link #GREETING_MAX_LENGTH},
     *         or containing control characters, Unicode line/paragraph separators, bidi or zero-width format characters, or
     *         {@code <}, {@code >}, {@code &}).
     * @since com.adobe.cq.wcm.core.components.models 12.35.0
     */
    @NotNull
    default String getGreeting() {
        return "";
    }

    /**
     * @return the validated same-origin API base path from the site configuration, or an empty string when it is
     *         unconfigured or invalid.
     * @since com.adobe.cq.wcm.core.components.models 12.35.0
     */
    @NotNull
    default String getApiBase() {
        return "";
    }

    /**
     * @return {@code true} when a valid API base is configured; otherwise the component renders only a static
     *         disabled marker.
     * @since com.adobe.cq.wcm.core.components.models 12.35.0
     */
    default boolean isEnabled() {
        return false;
    }
}
