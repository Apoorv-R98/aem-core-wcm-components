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

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import com.adobe.cq.wcm.core.components.internal.services.contentai.ContentAIClientImpl;
import com.adobe.cq.wcm.core.components.internal.services.contentai.ContentSourceSearchMerger;
import com.adobe.cq.wcm.core.components.models.ContentAISupportedSearch;
import com.adobe.cq.wcm.core.components.services.contentai.ContentAIClient;
import com.adobe.cq.wcm.core.components.services.contentai.ContentAIClientException;
import com.adobe.cq.wcm.core.components.services.contentai.ContentSourceSearchResult;

@Component(service = FirstPageResultLookup.class)
public class FirstPageResultLookup {
    @Reference private ContentAIClient client;
    public List<ContentSourceSearchResult.Item> fetch(ContentAISupportedSearch model, String query, EnrichmentRequestContext context)
            throws IOException, ContentAIClientException {
        context.checkActive();
        if (!(client instanceof ContentAIClientImpl)) { throw new IOException("Deadline-aware retrieval unavailable"); }
        int limit = Math.min(50, Math.max(1, model.getResultsSize()));
        List<ContentSourceSearchResult> partials = new ArrayList<>();
        for (String source : model.getContentSources()) {
            context.checkActive();
            partials.add(((ContentAIClientImpl) client).searchWithContext(source, model.getContentSourceType(), query, limit, context));
        }
        context.checkActive();
        return ContentSourceSearchMerger.merge(partials, limit).getResults();
    }
}
