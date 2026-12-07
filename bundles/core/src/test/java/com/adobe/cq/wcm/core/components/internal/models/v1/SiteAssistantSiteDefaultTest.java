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
package com.adobe.cq.wcm.core.components.internal.models.v1;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import com.adobe.cq.wcm.core.components.context.CoreComponentTestContext;
import com.adobe.cq.wcm.core.components.internal.services.siteassistant.SiteAssistantConfigServiceImpl;
import com.adobe.cq.wcm.core.components.models.SiteAssistantSiteDefault;
import io.wcm.testing.mock.aem.junit5.AemContext;
import io.wcm.testing.mock.aem.junit5.AemContextExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(AemContextExtension.class)
class SiteAssistantSiteDefaultTest {

    private final AemContext context = CoreComponentTestContext.newAemContext();

    private SiteAssistantSiteDefault on(String pagePath, Object... config) {
        context.registerInjectActivateService(new SiteAssistantConfigServiceImpl(), config);
        context.currentPage(context.create().page(pagePath));
        SiteAssistantSiteDefault model = context.request().adaptTo(SiteAssistantSiteDefault.class);
        assertNotNull(model);
        return model;
    }

    @Test
    void disabledByDefault() {
        SiteAssistantSiteDefault model = on("/content/site/en");
        assertFalse(model.isActive());
        assertTrue(model.getPathPrefixes().isEmpty());
    }

    @Test
    void activeOnMatchingPrefix() {
        SiteAssistantSiteDefault model = on("/content/site/en", "siteDefaultEnabled", true,
            "siteDefaultPathPrefixes", new String[] {"/content/site"});
        assertTrue(model.isActive());
        assertEquals("/api/v1/conversations", model.getApiBase());
        assertEquals(1, model.getPathPrefixes().size());
        assertEquals("/content/site", model.getPathPrefixes().get(0));
    }

    @Test
    void notActiveOnSiblingWithSharedStringPrefix() {
        assertFalse(on("/content/site-old/en", "siteDefaultEnabled", true,
            "siteDefaultPathPrefixes", new String[] {"/content/site"}).isActive());
    }

    @Test
    void notActiveWhenEnabledButNoPrefixes() {
        assertFalse(on("/content/site/en", "siteDefaultEnabled", true).isActive());
    }

    @Test
    void notActiveWhenPrefixesButNotEnabled() {
        assertFalse(on("/content/site/en", "siteDefaultPathPrefixes", new String[] {"/content/site"}).isActive());
    }

    @Test
    void notActiveWhenApiBaseInvalid() {
        SiteAssistantSiteDefault model = on("/content/site/en", "siteDefaultEnabled", true,
            "siteDefaultPathPrefixes", new String[] {"/content/site"}, "apiBase", "//evil.example/x");
        assertFalse(model.isActive());
        assertEquals("", model.getApiBase());
    }
}
