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
import org.apache.sling.models.annotations.Default;
import org.apache.sling.models.annotations.Exporter;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.injectorspecific.InjectionStrategy;
import org.apache.sling.models.annotations.injectorspecific.OSGiService;
import org.apache.sling.models.annotations.injectorspecific.ValueMapValue;
import org.jetbrains.annotations.NotNull;

import com.adobe.cq.export.json.ComponentExporter;
import com.adobe.cq.export.json.ExporterConstants;
import com.adobe.cq.wcm.core.components.internal.services.siteassistant.SiteAssistantConfigService;
import com.adobe.cq.wcm.core.components.internal.services.siteassistant.SiteAssistantSupport;
import com.adobe.cq.wcm.core.components.models.SiteAssistant;
import com.adobe.cq.wcm.core.components.util.AbstractComponentImpl;

/**
 * Exposes only display hints and the validated {@code apiBase}. It never reads or exports a key, source name,
 * provider, profile identifier or credential.
 */
@Model(adaptables = SlingHttpServletRequest.class,
    adapters = {SiteAssistant.class, ComponentExporter.class},
    resourceType = SiteAssistantImpl.RESOURCE_TYPE)
@Exporter(name = ExporterConstants.SLING_MODEL_EXPORTER_NAME, extensions = ExporterConstants.SLING_MODEL_EXTENSION)
public class SiteAssistantImpl extends AbstractComponentImpl implements SiteAssistant {

    protected static final String RESOURCE_TYPE = "core/wcm/components/siteassistant/v1/siteassistant";

    @OSGiService(injectionStrategy = InjectionStrategy.OPTIONAL)
    private SiteAssistantConfigService configService;

    @ValueMapValue(name = PN_LAUNCHER_LABEL, injectionStrategy = InjectionStrategy.OPTIONAL)
    @Default(values = "")
    private String launcherLabel;

    @ValueMapValue(name = PN_POSITION, injectionStrategy = InjectionStrategy.OPTIONAL)
    @Default(values = POSITION_END)
    private String position;

    @ValueMapValue(name = PN_GREETING, injectionStrategy = InjectionStrategy.OPTIONAL)
    @Default(values = "")
    private String greeting;

    @NotNull
    @Override
    public String getLauncherLabel() {
        return SiteAssistantSupport.cleanDisplayText(launcherLabel, LAUNCHER_LABEL_MAX_LENGTH);
    }

    @NotNull
    @Override
    public String getPosition() {
        return POSITION_START.equals(position) ? POSITION_START : POSITION_END;
    }

    @NotNull
    @Override
    public String getGreeting() {
        return SiteAssistantSupport.cleanDisplayText(greeting, GREETING_MAX_LENGTH);
    }

    @NotNull
    @Override
    public String getApiBase() {
        return configService == null ? "" : configService.getApiBase();
    }

    @Override
    public boolean isEnabled() {
        return !getApiBase().isEmpty();
    }

    @NotNull
    @Override
    public String getExportedType() {
        return RESOURCE_TYPE;
    }
}
