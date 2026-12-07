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

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * HTL cannot be rendered offline, so this is a structural check of the two scripts' markup (comments stripped).
 * The site default emits in ALL WCM modes and relies on the widget loader's client-side editor guards; the
 * component instance renders only a placeholder (no live element) in edit, design and preview.
 */
class SiteAssistantHtlStructureTest {

    private static final Path COMPONENT = Paths.get(
        "../../content/src/content/jcr_root/apps/core/wcm/components/siteassistant/v1/siteassistant");

    private static String markup(String file) throws Exception {
        String source = new String(Files.readAllBytes(COMPONENT.resolve(file)), StandardCharsets.UTF_8);
        return source.replaceAll("(?s)<!--.*?-->", "");
    }

    @Test
    void siteDefaultEmitsInAllWcmModes() throws Exception {
        String markup = markup("sitedefault.html");
        assertFalse(markup.contains("wcmmode"), "sitedefault.html must not condition on wcmmode");
        assertTrue(markup.contains("siteDefault.active"));
    }

    @Test
    void siteDefaultKeepsScriptStringEscapingAndOrder() throws Exception {
        String markup = markup("sitedefault.html");
        assertTrue(markup.contains("siteDefault.mountPath @ context='scriptString'"));
        assertTrue(markup.contains("siteDefault.apiBase @ context='scriptString'"));
        assertTrue(markup.indexOf("SITE_ASSISTANT_CONFIG") < markup.indexOf("clientlib.js"));
    }

    @Test
    void instanceRendersNoLiveElementWhenAuthoring() throws Exception {
        String markup = markup("siteassistant.html");
        assertTrue(markup.contains("wcmmode.edit || wcmmode.design || wcmmode.preview"));
    }
}
