/*
 * Copyright 2026 Adobe. All rights reserved.
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and limitations under the License.
 */
package com.adobe.cq.wcm.core.components.internal.services.contentai.passage;

import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@ObjectClassDefinition(name = "Garage Week website passages (local POC only)")
public @interface PassageConfig {
    @AttributeDefinition(name = "Enable local POC") boolean enabled() default false;
    @AttributeDefinition(name = "Approved public HTTPS origins") String[] sourceOrigins() default {};
    @AttributeDefinition(name = "Approved ACQUISITION source names") String[] contentSources() default {};
    @AttributeDefinition(name = "Local owner-only Azure properties path") String credentialFile() default "";
}
