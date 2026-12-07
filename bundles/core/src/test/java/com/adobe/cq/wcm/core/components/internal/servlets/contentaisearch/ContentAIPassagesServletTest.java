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
package com.adobe.cq.wcm.core.components.internal.servlets.contentaisearch;

import java.util.*;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import com.adobe.cq.wcm.core.components.context.CoreComponentTestContext;
import com.adobe.cq.wcm.core.components.models.ContentAISupportedSearch;
import com.adobe.cq.wcm.core.components.services.contentai.ContentSourceSearchResult;
import com.adobe.cq.wcm.core.components.internal.services.contentai.passage.*;
import io.wcm.testing.mock.aem.junit5.AemContext;
import io.wcm.testing.mock.aem.junit5.AemContextExtension;
import org.apache.sling.api.SlingHttpServletRequest;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(AemContextExtension.class)
class ContentAIPassagesServletTest {
    private final AemContext context = CoreComponentTestContext.newAemContext();
    private PassageEnrichmentService service;
    private FirstPageResultLookup lookup;
    private ContentAIPassagesServlet servlet;
    @BeforeEach void setup() throws Exception {
        service = mock(PassageEnrichmentService.class);
        lookup = mock(FirstPageResultLookup.class);
        context.registerService(PassageEnrichmentService.class, service);
        context.registerService(FirstPageResultLookup.class, lookup);
        ContentAISupportedSearch model = mock(ContentAISupportedSearch.class);
        when(model.getContentSources()).thenReturn(Collections.singletonList("approved-source"));
        when(model.getContentSourceType()).thenReturn("ACQUISITION");
        when(model.getResultsSize()).thenReturn(10);
        context.registerAdapter(SlingHttpServletRequest.class, ContentAISupportedSearch.class, model);
        context.currentResource(context.create().resource("/content/poc", "sling:resourceType",
            "core/wcm/components/contentaisearch/v2/contentaisearch", "passageEnrichmentEnabled", true));
        context.request().setRemoteAddr("127.0.0.1");
        when(service.isEnabled()).thenReturn(true);
        when(service.approvesSources(anyList())).thenReturn(true);
        when(service.execute(any(), any())).thenAnswer(call -> ((Callable<?>) call.getArgument(1)).call());
        servlet = context.registerInjectActivateService(new ContentAIPassagesServlet());
    }
    private static ContentSourceSearchResult.Item item(String id) {
        ContentSourceSearchResult.Item item = new ContentSourceSearchResult.Item(); item.setId(id); return item;
    }
    @Test void validatesDisplayedIdsBeforeApplyingThreeResultLimit() throws Exception {
        when(lookup.fetch(any(), eq("returns"), any())).thenReturn(Arrays.asList(item("A1"), item("A2"), item("B"), item("C")));
        when(service.enrich(eq("returns"), anyList(), any())).thenAnswer(call -> {
            List<ContentSourceSearchResult.Item> selected = call.getArgument(1);
            assertEquals(Arrays.asList("A1", "B", "C"), Arrays.asList(selected.get(0).getId(), selected.get(1).getId(), selected.get(2).getId()));
            return Collections.emptyList();
        });
        context.request().setQueryString("q=returns&resultIds=%5B%22A1%22%2C%22B%22%2C%22C%22%5D");
        servlet.doGet(context.request(), context.response());
        assertEquals(200, context.response().getStatus());
        verify(service).enrich(eq("returns"), anyList(), any());
        assertEquals("retrieval", context.response().getHeader("X-Passage-Stage"));
    }
    @Test void rejectsMalformedIdsAndClientUrlsBeforeRetrieval() throws Exception {
        context.request().setQueryString("q=returns&resultIds=%5B%22A1%22%2C%22A1%22%5D");
        servlet.doGet(context.request(), context.response());
        assertEquals(400, context.response().getStatus());
        verifyNoInteractions(lookup);
    }
    @Test void disabledMakesNoRetrievalCalls() throws Exception {
        when(service.isEnabled()).thenReturn(false);
        context.request().setQueryString("q=returns&resultIds=%5B%22A1%22%5D");
        servlet.doGet(context.request(), context.response());
        assertEquals(200, context.response().getStatus());
        verifyNoInteractions(lookup);
        verify(service, never()).execute(any(), any());
        assertEquals("disabled", context.response().getHeader("X-Passage-State"));
    }
    @Test void remoteRequestsAreBlockedBeforeAnyWork() throws Exception {
        context.request().setRemoteAddr("192.0.2.2");
        context.request().setQueryString("q=returns&resultIds=%5B%22A1%22%5D");
        servlet.doGet(context.request(), context.response());
        assertEquals(403, context.response().getStatus());
        verifyNoInteractions(lookup);
    }
    @Test void expandedIpv6LoopbackIsAccepted() throws Exception {
        context.request().setRemoteAddr("0:0:0:0:0:0:0:1");
        when(service.isEnabled()).thenReturn(false);
        context.request().setQueryString("q=returns&resultIds=%5B%22A1%22%5D");
        servlet.doGet(context.request(), context.response());
        assertEquals(200, context.response().getStatus());
        verifyNoInteractions(lookup);
    }
    @Test void scopedIpv6LoopbackIsAcceptedButRemoteOrNamedPeersStayBlocked() throws Exception {
        when(service.isEnabled()).thenReturn(false);
        for (String address : Arrays.asList("::1%0", "0:0:0:0:0:0:0:1%lo0", "[0:0:0:0:0:0:0:1]", "[::1]")) {
            context.request().setRemoteAddr(address);
            context.response().setStatus(200);
            servlet.doGet(context.request(), context.response());
            assertEquals(200, context.response().getStatus(), address);
        }
        for (String address : Arrays.asList("localhost", "::2", "[::2]", "[192.0.2.1]", "fe80::1%lo0", "192.0.2.1", "127.0.0.1.evil.test")) {
            context.request().setRemoteAddr(address);
            servlet.doGet(context.request(), context.response());
            assertEquals(403, context.response().getStatus(), address);
        }
        verifyNoInteractions(lookup);
    }
    @Test void unknownIdsNeverTriggerReplacementEnrichment() throws Exception {
        when(lookup.fetch(any(), anyString(), any())).thenReturn(Collections.singletonList(item("A1")));
        when(service.enrich(anyString(), anyList(), any())).thenAnswer(call -> {
            assertTrue(((List<?>) call.getArgument(1)).isEmpty()); return Collections.emptyList();
        });
        context.request().setQueryString("q=returns&resultIds=%5B%22unknown%22%5D");
        servlet.doGet(context.request(), context.response());
        assertEquals(200, context.response().getStatus());
    }
}
