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
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;

/**
 * Validation rules shared by the Site Assistant model and configuration. They mirror the Site Assistant service,
 * which rejects {@code <}, {@code >}, {@code &} and control characters in display hints.
 */
public final class SiteAssistantSupport {

    private static final Pattern API_BASE = Pattern.compile("^/[A-Za-z0-9._~/-]{1,200}$");
    private static final Pattern PREFIX = Pattern.compile("^/[A-Za-z0-9._~/-]*$");

    private SiteAssistantSupport() {
    }

    /**
     * @param value a candidate API base
     * @return {@code true} for a same-origin path matching {@code ^/[A-Za-z0-9._~/-]{1,200}$} without {@code ..}
     *         or {@code //}
     */
    public static boolean isValidApiBase(String value) {
        return value != null
            && API_BASE.matcher(value).matches()
            && !value.contains("..")
            && !value.contains("//");
    }

    /**
     * Validates a display hint. A value is rejected (an empty string is returned, never a truncation) when it
     * contains a control character, {@code <}, {@code >} or {@code &}, or is longer than {@code maxLength} code
     * points. Surrounding spaces are trimmed.
     *
     * @param value     the stored value
     * @param maxLength the maximum length in code points
     * @return the trimmed valid value or an empty string
     */
    public static String cleanDisplayText(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        boolean invalid = value.codePoints().anyMatch(cp -> Character.isISOControl(cp) || cp == '<' || cp == '>' || cp == '&');
        String trimmed = value.trim();
        if (invalid || trimmed.codePointCount(0, trimmed.length()) > maxLength) {
            return "";
        }
        return trimmed;
    }

    /**
     * @param prefix a configured path prefix
     * @return the prefix without trailing slashes, or an empty string when it is not a valid absolute content path
     *         prefix
     */
    public static String normalizePrefix(String prefix) {
        if (prefix == null) {
            return "";
        }
        String trimmed = StringUtils.stripEnd(prefix.trim(), "/");
        if (trimmed.isEmpty() || !PREFIX.matcher(trimmed).matches() || trimmed.contains("..") || trimmed.contains("//")) {
            return "";
        }
        return trimmed;
    }

    /**
     * @param path     a content path
     * @param prefixes normalized prefixes
     * @return {@code true} when the path equals a prefix or lies below it on a path segment boundary
     */
    public static boolean matchesPrefix(String path, List<String> prefixes) {
        if (path == null) {
            return false;
        }
        for (String prefix : prefixes) {
            if (path.equals(prefix) || path.startsWith(prefix + "/")) {
                return true;
            }
        }
        return false;
    }
}
