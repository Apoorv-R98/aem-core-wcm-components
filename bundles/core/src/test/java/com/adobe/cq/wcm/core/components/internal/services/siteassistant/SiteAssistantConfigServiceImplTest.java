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

import java.util.Arrays;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import io.wcm.testing.mock.aem.junit5.AemContext;
import io.wcm.testing.mock.aem.junit5.AemContextExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(AemContextExtension.class)
class SiteAssistantConfigServiceImplTest {

    private final AemContext context = new AemContext();
    private ListAppender<ILoggingEvent> appender;
    private Logger logger;

    @BeforeEach
    void captureLogs() {
        logger = (Logger) org.slf4j.LoggerFactory.getLogger(SiteAssistantConfigServiceImpl.class);
        logger.setLevel(Level.DEBUG);
        appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void releaseLogs() {
        logger.detachAppender(appender);
    }

    @Test
    void invalidApiBaseLogsWarnWithPropertyNameOnly() {
        context.registerInjectActivateService(new SiteAssistantConfigServiceImpl(), "apiBase", "https://evil.example/secret-x");
        assertEquals(1, appender.list.size());
        ILoggingEvent event = appender.list.get(0);
        assertEquals(Level.WARN, event.getLevel());
        assertTrue(event.getFormattedMessage().contains("apiBase"));
        assertFalse(event.getFormattedMessage().contains("evil.example"));
    }

    @Test
    void invalidPrefixLogsWarnWithPropertyNameOnly() {
        context.registerInjectActivateService(new SiteAssistantConfigServiceImpl(), "siteDefaultEnabled", true,
            "siteDefaultPathPrefixes", new String[] {"/content/ok", "bad-prefix-value", "/a/../b"});
        assertEquals(2, appender.list.size());
        for (ILoggingEvent event : appender.list) {
            assertEquals(Level.WARN, event.getLevel());
            assertTrue(event.getFormattedMessage().contains("siteDefaultPathPrefixes"));
            assertFalse(event.getFormattedMessage().contains("bad-prefix-value"));
            assertFalse(event.getFormattedMessage().contains("/a/../b"));
        }
    }

    @Test
    void validConfigurationLogsNothing() {
        context.registerInjectActivateService(new SiteAssistantConfigServiceImpl(), "siteDefaultEnabled", true,
            "siteDefaultPathPrefixes", new String[] {"/content/ok"});
        assertTrue(appender.list.isEmpty());
    }

    @Test
    void modifiedReplacesTheWholeSnapshot() {
        SiteAssistantConfigServiceImpl service = new SiteAssistantConfigServiceImpl();
        context.registerInjectActivateService(service, "apiBase", "/a", "siteDefaultEnabled", true,
            "siteDefaultPathPrefixes", new String[] {"/content/one"});
        assertEquals("/a", service.getApiBase());
        assertTrue(service.isSiteDefaultFor("/content/one/x"));
        SiteAssistantSettings before = service.getSettings();

        service.activate(config("/b", false, "/content/two"));
        SiteAssistantSettings after = service.getSettings();
        assertEquals("/b", service.getApiBase());
        assertFalse(service.isSiteDefaultFor("/content/two/x"));
        assertFalse(service.isSiteDefaultFor("/content/one/x"));
        // the earlier snapshot is immutable and unaffected
        assertEquals("/a", before.getApiBase());
        assertTrue(before.isSiteDefaultFor("/content/one/x"));
        assertEquals("/b", after.getApiBase());
    }

    private static SiteAssistantConfig config(String apiBase, boolean enabled, String... prefixes) {
        return new SiteAssistantConfig() {
            @Override
            public Class<? extends java.lang.annotation.Annotation> annotationType() {
                return SiteAssistantConfig.class;
            }

            @Override
            public String apiBase() {
                return apiBase;
            }

            @Override
            public boolean siteDefaultEnabled() {
                return enabled;
            }

            @Override
            public String[] siteDefaultPathPrefixes() {
                return prefixes;
            }

            @Override
            public String adminApiUrl() {
                return "";
            }

            @Override
            public String registrationCredentialRef() {
                return "";
            }
        };
    }

    @Test
    void defaults() {
        SiteAssistantConfigService service = context.registerInjectActivateService(new SiteAssistantConfigServiceImpl());
        assertEquals("/api/v1/conversations", service.getApiBase());
        assertFalse(service.isSiteDefaultEnabled());
        assertTrue(service.getSiteDefaultPathPrefixes().isEmpty());
        assertFalse(service.isSiteDefaultFor("/content/site/en"));
    }

    @Test
    void configuredApiBase() {
        SiteAssistantConfigService service = context.registerInjectActivateService(new SiteAssistantConfigServiceImpl(),
            "apiBase", "/assistant/v2");
        assertEquals("/assistant/v2", service.getApiBase());
    }

    @Test
    void invalidApiBaseYieldsEmpty() {
        for (String bad : new String[] {"https://evil.example/x", "//evil.example/x", "/a/../b", "", "/a b", "/a?x=1"}) {
            SiteAssistantConfigService service = new SiteAssistantConfigServiceImpl();
            context.registerInjectActivateService(service, "apiBase", bad);
            assertEquals("", service.getApiBase(), bad);
        }
    }

    @Test
    void siteDefaultRequiresEnabledAndPrefixes() {
        SiteAssistantConfigService disabled = context.registerInjectActivateService(new SiteAssistantConfigServiceImpl(),
            "siteDefaultEnabled", false, "siteDefaultPathPrefixes", new String[] {"/content/site"});
        assertFalse(disabled.isSiteDefaultFor("/content/site/en"));
    }

    @Test
    void emptyPrefixesNeverMatch() {
        SiteAssistantConfigService service = context.registerInjectActivateService(new SiteAssistantConfigServiceImpl(),
            "siteDefaultEnabled", true, "siteDefaultPathPrefixes", new String[] {});
        assertTrue(service.isSiteDefaultEnabled());
        assertFalse(service.isSiteDefaultFor("/content/site/en"));
        assertFalse(service.isSiteDefaultFor("/"));
    }

    @Test
    void prefixesMatchOnSegmentBoundaryAndInvalidOnesAreDropped() {
        SiteAssistantConfigService service = context.registerInjectActivateService(new SiteAssistantConfigServiceImpl(),
            "siteDefaultEnabled", true,
            "siteDefaultPathPrefixes", new String[] {"/content/site/", "/", "bad", "/a/../b", " ", "/content/other"});
        assertEquals(Arrays.asList("/content/site", "/content/other"), service.getSiteDefaultPathPrefixes());
        assertTrue(service.isSiteDefaultFor("/content/site"));
        assertTrue(service.isSiteDefaultFor("/content/site/en"));
        assertFalse(service.isSiteDefaultFor("/content/site-old"));
        assertFalse(service.isSiteDefaultFor("/content"));
        assertFalse(service.isSiteDefaultFor("/a/b"));
    }
}
