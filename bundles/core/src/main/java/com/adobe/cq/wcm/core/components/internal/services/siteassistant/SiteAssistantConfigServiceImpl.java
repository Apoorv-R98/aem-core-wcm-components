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

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.NotNull;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Modified;
import org.osgi.service.metatype.annotations.Designate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component(service = SiteAssistantConfigService.class)
@Designate(ocd = SiteAssistantConfig.class)
public class SiteAssistantConfigServiceImpl implements SiteAssistantConfigService {

    private static final Logger LOGGER = LoggerFactory.getLogger(SiteAssistantConfigServiceImpl.class);

    // One immutable snapshot, replaced atomically on (re)configuration; readers take a single consistent view.
    private volatile SiteAssistantSettings settings = new SiteAssistantSettings("", false, new ArrayList<>());

    @Activate
    @Modified
    protected void activate(SiteAssistantConfig config) {
        String apiBase = config.apiBase();
        if (!SiteAssistantSupport.isValidApiBase(apiBase)) {
            // property name only: the rejected value is never logged
            LOGGER.warn("Ignoring invalid configuration property 'apiBase'; the Site Assistant stays disabled");
            apiBase = "";
        }
        List<String> valid = new ArrayList<>();
        String[] configured = config.siteDefaultPathPrefixes();
        if (configured != null) {
            for (String prefix : configured) {
                String normalized = SiteAssistantSupport.normalizePrefix(prefix);
                if (normalized.isEmpty()) {
                    LOGGER.warn("Ignoring an invalid entry of configuration property 'siteDefaultPathPrefixes'");
                } else if (!valid.contains(normalized)) {
                    valid.add(normalized);
                }
            }
        }
        settings = new SiteAssistantSettings(apiBase, config.siteDefaultEnabled(), valid);
    }

    @NotNull
    @Override
    public SiteAssistantSettings getSettings() {
        return settings;
    }

    @NotNull
    @Override
    public String getApiBase() {
        return settings.getApiBase();
    }

    @Override
    public boolean isSiteDefaultEnabled() {
        return settings.isSiteDefaultEnabled();
    }

    @NotNull
    @Override
    public List<String> getSiteDefaultPathPrefixes() {
        return settings.getSiteDefaultPathPrefixes();
    }

    @Override
    public boolean isSiteDefaultFor(String path) {
        return settings.isSiteDefaultFor(path);
    }
}
