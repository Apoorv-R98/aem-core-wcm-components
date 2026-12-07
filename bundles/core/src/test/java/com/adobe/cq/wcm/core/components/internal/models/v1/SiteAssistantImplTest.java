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

import java.util.Arrays;
import java.util.Iterator;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.adobe.cq.wcm.core.components.context.CoreComponentTestContext;
import com.adobe.cq.wcm.core.components.internal.services.siteassistant.SiteAssistantConfigServiceImpl;
import com.adobe.cq.wcm.core.components.models.SiteAssistant;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.wcm.testing.mock.aem.junit5.AemContext;
import io.wcm.testing.mock.aem.junit5.AemContextExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(AemContextExtension.class)
class SiteAssistantImplTest {

    private static final String CONTENT_ROOT = "/content";
    private static final String RT = SiteAssistantImpl.RESOURCE_TYPE;

    private final AemContext context = CoreComponentTestContext.newAemContext();

    private boolean configured;

    private void configure(Object... config) {
        context.registerInjectActivateService(new SiteAssistantConfigServiceImpl(), config);
        configured = true;
    }

    private SiteAssistant model(String name, Object... properties) {
        if (!configured) {
            configure();
        }
        Object[] all = new Object[properties.length + 2];
        all[0] = "sling:resourceType";
        all[1] = RT;
        System.arraycopy(properties, 0, all, 2, properties.length);
        context.create().resource(CONTENT_ROOT + "/" + name, all);
        context.currentResource(CONTENT_ROOT + "/" + name);
        return context.request().adaptTo(SiteAssistant.class);
    }

    @Test
    void defaults() {
        SiteAssistant assistant = model("defaults");
        assertNotNull(assistant);
        assertEquals("", assistant.getLauncherLabel());
        assertEquals("", assistant.getGreeting());
        assertEquals("end", assistant.getPosition());
        assertEquals("/api/v1/conversations", assistant.getApiBase());
        assertTrue(assistant.isEnabled());
        assertEquals(RT, assistant.getExportedType());
    }

    @Test
    void exportedTypeFollowsTheProxyResourceType() {
        context.create().resource("/apps/my/proxy/siteassistant", "sling:resourceSuperType", RT);
        context.create().resource(CONTENT_ROOT + "/proxied", "sling:resourceType", "my/proxy/siteassistant");
        context.currentResource(CONTENT_ROOT + "/proxied");
        SiteAssistant assistant = context.request().adaptTo(SiteAssistant.class);
        assertNotNull(assistant);
        assertEquals("my/proxy/siteassistant", assistant.getExportedType());
    }

    @Test
    void validDisplayProperties() {
        SiteAssistant assistant = model("valid", "launcherLabel", "Ask us", "position", "start", "greeting", "Hello, how can I help?");
        assertEquals("Ask us", assistant.getLauncherLabel());
        assertEquals("start", assistant.getPosition());
        assertEquals("Hello, how can I help?", assistant.getGreeting());
    }

    @Test
    void overLengthValuesAreDropped() {
        SiteAssistant assistant = model("long", "launcherLabel", "a".repeat(41), "greeting", "b".repeat(281));
        assertEquals("", assistant.getLauncherLabel());
        assertEquals("", assistant.getGreeting());
        SiteAssistant atLimit = model("limit", "launcherLabel", "a".repeat(40), "greeting", "b".repeat(280));
        assertEquals("a".repeat(40), atLimit.getLauncherLabel());
        assertEquals("b".repeat(280), atLimit.getGreeting());
    }

    @ParameterizedTest
    @ValueSource(strings = {"<b>x</b>", "a & b", "x > y", "bell\u0007", "new\nline", "\u0000"})
    void markupAndControlCharactersAreRejected(String value) {
        SiteAssistant assistant = model("unsafe", "launcherLabel", value, "greeting", value);
        assertEquals("", assistant.getLauncherLabel());
        assertEquals("", assistant.getGreeting());
    }

    @ParameterizedTest
    @ValueSource(strings = {"middle", "START", "", "left", "<script>"})
    void invalidPositionFallsBackToEnd(String value) {
        assertEquals("end", model("pos", "position", value).getPosition());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/conversations", "/assistant", "/a.b~c_d-e/f"})
    void validApiBaseIsEnabled(String apiBase) {
        configure("apiBase", apiBase);
        SiteAssistant assistant = model("api");
        assertEquals(apiBase, assistant.getApiBase());
        assertTrue(assistant.isEnabled());
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://evil.example/x", "//evil.example/x", "/a/../b", "", "/a b", "/a?x=1", "/", "javascript:alert(1)"})
    void invalidApiBaseDisables(String apiBase) {
        configure("apiBase", apiBase);
        SiteAssistant assistant = model("badapi", "launcherLabel", "Ask us");
        assertEquals("", assistant.getApiBase());
        assertFalse(assistant.isEnabled());
    }

    @Test
    void overLongApiBaseDisables() {
        configure("apiBase", "/" + "a".repeat(201));
        SiteAssistant assistant = model("longapi");
        assertEquals("", assistant.getApiBase());
        assertFalse(assistant.isEnabled());
    }

    @Test
    void disabledWithoutConfigService() {
        AemContext bare = CoreComponentTestContext.newAemContext();
        bare.create().resource(CONTENT_ROOT + "/bare", "sling:resourceType", RT);
        bare.currentResource(CONTENT_ROOT + "/bare");
        SiteAssistant assistant = bare.request().adaptTo(SiteAssistant.class);
        assertEquals("", assistant.getApiBase());
        assertFalse(assistant.isEnabled());
    }

    @Test
    void exporterContainsOnlySafeFields() throws Exception {
        SiteAssistant assistant = model("export",
            "launcherLabel", "Ask us", "position", "start", "greeting", "Hello",
            "contentSource", "my-source", "contentSources", new String[] {"my-source"}, "provider", "openai",
            "profileId", "profile-1", "apiKey", "sk-secret", "sourceName", "src", "registrationCredentialRef", "$[secret:X]");
        String json = new ObjectMapper().writeValueAsString(assistant);
        JsonNode node = new ObjectMapper().readTree(json);
        Set<String> allowed = new TreeSet<>(Arrays.asList("launcherLabel", "position", "greeting", "apiBase", "enabled",
            ":type", "id", "dataLayer", "appliedCssClassNames"));
        Iterator<String> names = node.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            assertTrue(allowed.contains(name), "unexpected exported field: " + name);
        }
        assertEquals("Ask us", node.get("launcherLabel").asText());
        assertEquals("start", node.get("position").asText());
        assertEquals("Hello", node.get("greeting").asText());
        assertEquals("/api/v1/conversations", node.get("apiBase").asText());
        assertTrue(node.get("enabled").asBoolean());
        for (String forbidden : new String[] {"sk-secret", "my-source", "openai", "profile-1", "$[secret", "registrationCredentialRef",
            "adminApiUrl", "src"}) {
            assertFalse(json.contains(forbidden), "exported JSON must not contain " + forbidden);
        }
    }
}
