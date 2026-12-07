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

import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@ObjectClassDefinition(
    name = "Core Components Site Assistant",
    description = "Site-level configuration of the Site Assistant component. Display-only; holds no credentials."
)
public @interface SiteAssistantConfig {

    String DEFAULT_API_BASE = "/api/v1/conversations";

    @AttributeDefinition(
        name = "API Base",
        description = "Same-origin path of the Site Assistant service, matching ^/[A-Za-z0-9._~/-]{1,200}$ with no " +
            "'..' and no '//'. An invalid value disables the widget."
    )
    String apiBase() default DEFAULT_API_BASE;

    @AttributeDefinition(
        name = "Site Default Enabled",
        description = "Mount the assistant on pages under the configured path prefixes through the page-level " +
            "sitedefault.html include, where no component instance exists."
    )
    boolean siteDefaultEnabled() default false;

    @AttributeDefinition(
        name = "Site Default Path Prefixes",
        description = "Content/path prefixes (matched on a path segment boundary) where the site default mounts, " +
            "for example /content/wknd. Empty means never."
    )
    String[] siteDefaultPathPrefixes() default {};

    /*
     * TODO(production): register-item 12 - Admin API reachability from AEM as a Cloud Service author is undecided.
     * Both properties below are for the future registration pusher and are unused today.
     */
    @AttributeDefinition(
        name = "Admin API URL",
        description = "Reserved for the future registration pusher; unused."
    )
    String adminApiUrl() default "";

    @AttributeDefinition(
        name = "Registration Credential Reference",
        description = "Secret-placeholder reference (for example $[secret:SITE_ASSISTANT_REGISTRATION]) only, never a " +
            "secret value. Reserved for the future registration pusher; unused."
    )
    String registrationCredentialRef() default "";
}
