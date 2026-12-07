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
package com.adobe.cq.wcm.core.components.internal.services.contentai;

import java.time.Duration;
import org.apache.http.client.methods.*;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.message.BasicStatusLine;
import org.apache.http.ProtocolVersion;
import org.junit.jupiter.api.Test;
import com.adobe.cq.wcm.core.components.internal.services.contentai.passage.EnrichmentRequestContext;
import com.adobe.cq.wcm.core.components.services.contentai.ContentAIClientException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ContentAIContextTest {
    @Test void expiredDeadlineMakesNoSearchRequest() throws Exception {
        CloseableHttpClient transport = mock(CloseableHttpClient.class);
        ContentAIClientImpl client = client(transport);
        assertThrows(ContentAIClientException.class, () -> client.searchWithContext("source", "ACQUISITION", "q", 10,
            EnrichmentRequestContext.start(Duration.ZERO)));
        verifyNoInteractions(transport);
    }
    @Test void clampsTimeoutsAndRegistersAbortForRepeatedSearch() throws Exception {
        CloseableHttpClient transport = mock(CloseableHttpClient.class);
        EnrichmentRequestContext context = EnrichmentRequestContext.start(Duration.ofSeconds(1));
        when(transport.execute(any(HttpUriRequest.class))).thenAnswer(call -> {
            HttpPost request = call.getArgument(0);
            assertTrue(request.getConfig().getSocketTimeout() <= 1000);
            assertTrue(request.getConfig().getConnectTimeout() <= 1000);
            assertTrue(request.getConfig().getConnectionRequestTimeout() <= 1000);
            assertEquals("synthetic-content-ai-client-id", request.getFirstHeader("X-Api-Key").getValue());
            context.cancel();
            assertTrue(request.isAborted());
            CloseableHttpResponse response = mock(CloseableHttpResponse.class);
            when(response.getStatusLine()).thenReturn(new BasicStatusLine(new ProtocolVersion("HTTP", 1, 1), 200, "OK"));
            when(response.getEntity()).thenReturn(new StringEntity("{\"results\":[]}"));
            return response;
        });
        assertThrows(ContentAIClientException.class, () -> client(transport).searchWithContext("source", "ACQUISITION", "q", 10, context));
    }
    private ContentAIClientImpl client(CloseableHttpClient transport) {
        ContentAIClientImpl client = new ContentAIClientImpl() {
            @Override protected CloseableHttpClient buildHttpClient(ContentAIConfig config) { return transport; }
            @Override protected String resolveBaseUrl(ContentAIConfig config) { return "https://example.com/adobe/contentAI"; }
        };
        ContentAIConfig config = mock(ContentAIConfig.class);
        when(config.apiKey()).thenReturn("synthetic-content-ai-client-id");
        client.activate(config);
        return client;
    }
}
