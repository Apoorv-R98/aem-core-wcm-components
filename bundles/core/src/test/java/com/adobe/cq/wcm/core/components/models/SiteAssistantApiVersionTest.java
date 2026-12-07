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

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.io.IOUtils;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The released baseline is 2.34.0 with models package 12.34.0; adding the exported SiteAssistant interfaces is a
 * minor change, so the package version must be at least 12.35.0. The OSGi annotations have CLASS retention, so the
 * compiled class files are inspected (no source or module-relative paths).
 */
class SiteAssistantApiVersionTest {

    private static String classText(Class<?> type, String name) throws Exception {
        try (InputStream in = type.getResourceAsStream(name)) {
            return new String(IOUtils.toByteArray(in), StandardCharsets.ISO_8859_1);
        }
    }

    @Test
    void packageVersionIsAtLeastTheFirstReleaseWithTheSiteAssistantApi() throws Exception {
        String text = classText(SiteAssistant.class, "package-info.class");
        assertTrue(text.contains("Lorg/osgi/annotation/versioning/Version;"));
        Matcher matcher = Pattern.compile("(\\d+)\\.(\\d+)\\.(\\d+)").matcher(text);
        assertTrue(matcher.find(), "no @Version value found");
        int major = Integer.parseInt(matcher.group(1));
        int minor = Integer.parseInt(matcher.group(2));
        assertTrue(major > 12 || (major == 12 && minor >= 35), "models package must be >= 12.35.0, was " + matcher.group());
    }

    @Test
    void publicInterfacesAreConsumerTypes() throws Exception {
        for (Class<?> type : new Class<?>[] {SiteAssistant.class, SiteAssistantSiteDefault.class}) {
            assertTrue(classText(type, type.getSimpleName() + ".class").contains("Lorg/osgi/annotation/versioning/ConsumerType;"),
                type.getSimpleName() + " must be a @ConsumerType");
        }
    }
}
