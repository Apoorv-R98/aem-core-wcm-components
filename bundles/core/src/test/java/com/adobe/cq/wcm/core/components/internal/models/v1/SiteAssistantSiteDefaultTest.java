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

import org.apache.sling.api.SlingHttpServletRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;

import com.adobe.cq.wcm.core.components.context.CoreComponentTestContext;
import com.adobe.cq.wcm.core.components.internal.services.siteassistant.SiteAssistantConfigServiceImpl;
import com.adobe.cq.wcm.core.components.models.SiteAssistantSiteDefault;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.wcm.testing.mock.aem.junit5.AemContext;
import io.wcm.testing.mock.aem.junit5.AemContextExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(AemContextExtension.class)
class SiteAssistantSiteDefaultTest {

    private static final String CONFIGURED = "siteDefaultPathPrefixes";

    private final AemContext context = CoreComponentTestContext.newAemContext();

    private SiteAssistantSiteDefault on(String pagePath, String requestUri, Object... config) {
        context.registerInjectActivateService(new SiteAssistantConfigServiceImpl(), config);
        context.currentPage(context.create().page(pagePath));
        SlingHttpServletRequest request = Mockito.spy(context.request());
        Mockito.doReturn(requestUri).when(request).getRequestURI();
        SiteAssistantSiteDefault model = request.adaptTo(SiteAssistantSiteDefault.class);
        assertNotNull(model);
        return model;
    }

    private static Object[] enabled(String... prefixes) {
        return new Object[] {"siteDefaultEnabled", true, CONFIGURED, prefixes};
    }

    @Test
    void disabledByDefault() {
        SiteAssistantSiteDefault model = on("/content/site/en", "/content/site/en.html");
        assertFalse(model.isActive());
        assertEquals("", model.getMountPath());
    }

    @Test
    void activeEmitsExactlyTheRequestPath() {
        SiteAssistantSiteDefault model = on("/content/site/en", "/content/site/en.html", enabled("/content/site"));
        assertTrue(model.isActive());
        assertEquals("/api/v1/conversations", model.getApiBase());
        assertEquals("/content/site/en.html", model.getMountPath());
    }

    @Test
    void mappedPublicPathIsEmittedNotTheContentPath() {
        SiteAssistantSiteDefault model = on("/content/site/en", "/en/home.html", enabled("/content/site"));
        assertTrue(model.isActive());
        assertEquals("/en/home.html", model.getMountPath());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/content/site/en%20x.html", "/content/s\u00e9/en.html", "/content/../en.html", "/content//en.html",
        "/content/en.html;jsessionid=1", "", "en.html", "/"})
    void unvalidatedRequestPathFailsSafe(String requestUri) {
        SiteAssistantSiteDefault model = on("/content/site/en", requestUri, enabled("/content/site"));
        assertEquals("", model.getMountPath());
        assertFalse(model.isActive());
    }

    @Test
    void nullRequestPathFailsSafe() {
        SiteAssistantSiteDefault model = on("/content/site/en", null, enabled("/content/site"));
        assertEquals("", model.getMountPath());
        assertFalse(model.isActive());
    }

    @Test
    void inactivePageHasNoMountPath() {
        SiteAssistantSiteDefault model = on("/content/site-old/en", "/content/site-old/en.html", enabled("/content/site"));
        assertFalse(model.isActive());
        assertEquals("", model.getMountPath());
    }

    @Test
    void notActiveWhenEnabledButNoPrefixes() {
        assertFalse(on("/content/site/en", "/content/site/en.html", "siteDefaultEnabled", true).isActive());
    }

    @Test
    void notActiveWhenPrefixesButNotEnabled() {
        assertFalse(on("/content/site/en", "/content/site/en.html", CONFIGURED, new String[] {"/content/site"}).isActive());
    }

    @Test
    void notActiveWhenApiBaseInvalid() {
        SiteAssistantSiteDefault model = on("/content/site/en", "/content/site/en.html", "siteDefaultEnabled", true,
            CONFIGURED, new String[] {"/content/site"}, "apiBase", "//evil.example/x");
        assertFalse(model.isActive());
        assertEquals("", model.getApiBase());
        assertEquals("", model.getMountPath());
    }

    @Test
    void notActiveWithoutCurrentPage() {
        context.registerInjectActivateService(new SiteAssistantConfigServiceImpl(), enabled("/content/site"));
        SlingHttpServletRequest request = Mockito.spy(context.request());
        Mockito.doReturn("/content/site/en.html").when(request).getRequestURI();
        SiteAssistantSiteDefault model = request.adaptTo(SiteAssistantSiteDefault.class);
        assertNotNull(model);
        assertFalse(model.isActive());
        assertEquals("", model.getMountPath());
    }

    @Test
    void configuredContentPrefixesAreNeverExposed() throws Exception {
        SiteAssistantSiteDefault model = on("/content/secret-site/en", "/en.html", enabled("/content/secret-site"));
        assertTrue(model.isActive());
        for (java.lang.reflect.Method method : SiteAssistantSiteDefault.class.getMethods()) {
            assertFalse(method.getName().toLowerCase().contains("prefix"), "no prefix accessor allowed: " + method.getName());
        }
        String json = new ObjectMapper().writeValueAsString(model);
        assertFalse(json.contains("secret-site"), json);
        assertFalse(model.getMountPath().contains("secret-site"));
        assertFalse(model.getApiBase().contains("secret-site"));
    }
}
