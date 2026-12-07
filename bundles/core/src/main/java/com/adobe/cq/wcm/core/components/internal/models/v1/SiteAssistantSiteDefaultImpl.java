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

import java.util.Collections;
import java.util.List;

import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.injectorspecific.InjectionStrategy;
import org.apache.sling.models.annotations.injectorspecific.OSGiService;
import org.apache.sling.models.annotations.injectorspecific.ScriptVariable;
import org.jetbrains.annotations.NotNull;

import com.adobe.cq.wcm.core.components.internal.services.siteassistant.SiteAssistantConfigService;
import com.adobe.cq.wcm.core.components.models.SiteAssistantSiteDefault;
import com.day.cq.wcm.api.Page;

/**
 * Backing model of {@code sitedefault.html}: decides whether the site-level default mounts on the current page.
 */
@Model(adaptables = SlingHttpServletRequest.class, adapters = SiteAssistantSiteDefault.class)
public class SiteAssistantSiteDefaultImpl implements SiteAssistantSiteDefault {

    @OSGiService(injectionStrategy = InjectionStrategy.OPTIONAL)
    private SiteAssistantConfigService configService;

    @ScriptVariable(name = "currentPage", injectionStrategy = InjectionStrategy.OPTIONAL)
    private Page currentPage;

    @Override
    public boolean isActive() {
        return configService != null
            && currentPage != null
            && !configService.getApiBase().isEmpty()
            && configService.isSiteDefaultFor(currentPage.getPath());
    }

    @NotNull
    @Override
    public List<String> getPathPrefixes() {
        return configService == null ? Collections.emptyList() : configService.getSiteDefaultPathPrefixes();
    }

    @NotNull
    @Override
    public String getApiBase() {
        return configService == null ? "" : configService.getApiBase();
    }
}
