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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.time.Duration;
import java.util.Collections;
import org.apache.http.ProtocolVersion;
import org.apache.http.client.methods.*;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.message.BasicStatusLine;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PublicPageFetcherTest {
    @Test void pinsValidatedDnsAndDoesNotForwardCredentials() throws Exception {
        CloseableHttpClient client = mock(CloseableHttpClient.class);
        when(client.execute(any(HttpUriRequest.class))).thenAnswer(call -> {
            HttpGet get = call.getArgument(0);
            assertNull(get.getFirstHeader("Authorization")); assertNull(get.getFirstHeader("api-key"));
            assertNull(get.getFirstHeader("X-Api-Key")); assertNull(get.getFirstHeader("Cookie"));
            return response(200, "<p>Source text</p>", ContentType.TEXT_HTML);
        });
        PublicPageFetcher fetcher = new PublicPageFetcher() {
            @Override protected InetAddress[] resolveAddresses(String host) throws IOException {
                return new InetAddress[]{InetAddress.getByName("8.8.8.8")};
            }
            @Override protected CloseableHttpClient buildClient(String host, InetAddress[] addresses) {
                assertEquals("example.com", host); assertEquals("8.8.8.8", addresses[0].getHostAddress()); return client;
            }
        };
        assertEquals("<p>Source text</p>", fetcher.fetch(URI.create("https://example.com/page"),
            Collections.singleton(URI.create("https://example.com")), EnrichmentRequestContext.start(Duration.ofSeconds(10))));
    }
    @Test void rejectsRedirectAndNonHtmlAndOversizedBodies() throws Exception {
        for (int status : new int[]{301, 302, 307}) {
            PublicPageFetcher fetcher = fetcher(response(status, "redirect", ContentType.TEXT_HTML));
            assertThrows(IOException.class, () -> fetcher.fetch(URI.create("https://example.com"),
                Collections.singleton(URI.create("https://example.com")), EnrichmentRequestContext.start(Duration.ofSeconds(10))));
        }
        PublicPageFetcher fetcher = fetcher(response(200, "{}", ContentType.APPLICATION_JSON));
        assertThrows(IOException.class, () -> fetcher.fetch(URI.create("https://example.com"),
            Collections.singleton(URI.create("https://example.com")), EnrichmentRequestContext.start(Duration.ofSeconds(10))));
        assertThrows(IOException.class, () -> PublicPageFetcher.readBounded(new ByteArrayInputStream(new byte[513]), 512,
            EnrichmentRequestContext.start(Duration.ofSeconds(10))));
    }
    private PublicPageFetcher fetcher(CloseableHttpResponse response) throws Exception {
        CloseableHttpClient client = mock(CloseableHttpClient.class);
        when(client.execute(any(HttpUriRequest.class))).thenReturn(response);
        return new PublicPageFetcher() {
            @Override protected InetAddress[] resolveAddresses(String host) throws IOException {
                return new InetAddress[]{InetAddress.getByName("8.8.8.8")};
            }
            @Override protected CloseableHttpClient buildClient(String host, InetAddress[] addresses) { return client; }
        };
    }
    private CloseableHttpResponse response(int status, String body, ContentType type) {
        CloseableHttpResponse response = mock(CloseableHttpResponse.class);
        when(response.getStatusLine()).thenReturn(new BasicStatusLine(new ProtocolVersion("HTTP", 1, 1), status, "fixture"));
        when(response.getEntity()).thenReturn(new StringEntity(body, type));
        return response;
    }
}
