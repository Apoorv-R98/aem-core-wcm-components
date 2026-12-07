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

import javax.annotation.PostConstruct;

import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.injectorspecific.InjectionStrategy;
import org.apache.sling.models.annotations.injectorspecific.OSGiService;
import org.apache.sling.models.annotations.injectorspecific.ScriptVariable;
import org.apache.sling.models.annotations.injectorspecific.Self;
import org.jetbrains.annotations.NotNull;

import com.adobe.cq.wcm.core.components.internal.services.siteassistant.SiteAssistantConfigService;
import com.adobe.cq.wcm.core.components.internal.services.siteassistant.SiteAssistantSettings;
import com.adobe.cq.wcm.core.components.internal.services.siteassistant.SiteAssistantSupport;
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

    @Self
    private SlingHttpServletRequest request;

    private boolean active;
    private String apiBase = "";
    private String mountPath = "";

    @PostConstruct
    private void initModel() {
        // one atomic read of the configuration; the decision never mixes two configuration generations
        SiteAssistantSettings settings = configService == null ? null : configService.getSettings();
        if (settings == null || currentPage == null || settings.getApiBase().isEmpty()
            || !settings.isSiteDefaultFor(currentPage.getPath())) {
            return;
        }
        // The server is the authority: the browser receives only this request's own public path (what
        // window.location.pathname will be), validated by the strict path pattern. Configured content prefixes are
        // matched here against the content path and are never sent to the browser.
        // TODO(production): publish URL mapping is handled by emitting the request path; vanity URLs and dispatcher
        // rewrites must be verified on a real dispatcher setup (author is verified in the local integration).
        String path = SiteAssistantSupport.validPublicPath(request.getRequestURI());
        if (!path.isEmpty()) {
            active = true;
            apiBase = settings.getApiBase();
            mountPath = path;
        }
    }

    @Override
    public boolean isActive() {
        return active;
    }

    @NotNull
    @Override
    public String getMountPath() {
        return mountPath;
    }

    @NotNull
    @Override
    public String getApiBase() {
        return apiBase;
    }
}
