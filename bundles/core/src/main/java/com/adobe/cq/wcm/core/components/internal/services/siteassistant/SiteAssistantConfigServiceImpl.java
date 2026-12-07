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
import java.util.Collections;
import java.util.List;

import org.jetbrains.annotations.NotNull;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Modified;
import org.osgi.service.metatype.annotations.Designate;

@Component(service = SiteAssistantConfigService.class)
@Designate(ocd = SiteAssistantConfig.class)
public class SiteAssistantConfigServiceImpl implements SiteAssistantConfigService {

    private volatile String apiBase = "";
    private volatile boolean siteDefaultEnabled;
    private volatile List<String> prefixes = Collections.emptyList();

    @Activate
    @Modified
    protected void activate(SiteAssistantConfig config) {
        apiBase = SiteAssistantSupport.isValidApiBase(config.apiBase()) ? config.apiBase() : "";
        siteDefaultEnabled = config.siteDefaultEnabled();
        List<String> valid = new ArrayList<>();
        String[] configured = config.siteDefaultPathPrefixes();
        if (configured != null) {
            for (String prefix : configured) {
                String normalized = SiteAssistantSupport.normalizePrefix(prefix);
                if (!normalized.isEmpty() && !valid.contains(normalized)) {
                    valid.add(normalized);
                }
            }
        }
        prefixes = Collections.unmodifiableList(valid);
    }

    @NotNull
    @Override
    public String getApiBase() {
        return apiBase;
    }

    @Override
    public boolean isSiteDefaultEnabled() {
        return siteDefaultEnabled;
    }

    @NotNull
    @Override
    public List<String> getSiteDefaultPathPrefixes() {
        return prefixes;
    }

    @Override
    public boolean isSiteDefaultFor(String path) {
        return siteDefaultEnabled && SiteAssistantSupport.matchesPrefix(path, prefixes);
    }
}
