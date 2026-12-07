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
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.List;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.util.EntityUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class AzurePassageSelectorTest {
    @TempDir Path temp;
    private AzureSettings settings() throws Exception {
        Path dir = temp.toRealPath();
        Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString("rwx------"));
        Path file = dir.resolve("azure.properties");
        Files.write(file, ("azure.endpoint=https://demo.openai.azure.com\nazure.deployment=poc\n"
            + "azure.apiVersion=2024-10-21\nazure.apiKey=synthetic-test-key\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
        return AzureSettings.load(file);
    }
    @Test void selectsOnlyKnownCandidateAndUsesAzureHeader() throws Exception {
        AzurePassageSelector selector = new AzurePassageSelector(settings()) {
            @Override protected String send(HttpPost post, EnrichmentRequestContext context) throws IOException {
                assertEquals("synthetic-test-key", post.getFirstHeader("api-key").getValue());
                assertNull(post.getFirstHeader("X-Api-Key"));
                String body = EntityUtils.toString(post.getEntity());
                assertTrue(body.contains("candidateId"));
                assertTrue(body.contains("Return unused items"));
                com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
                com.fasterxml.jackson.databind.JsonNode input = mapper.readTree(mapper.readTree(body).path("messages").path(1).path("content").asText());
                com.fasterxml.jackson.databind.JsonNode request = mapper.readTree(body);
                assertFalse(request.has("temperature"));
                assertFalse(request.has("max_tokens"));
                assertEquals(128, request.path("max_completion_tokens").asInt());
                assertEquals("Return unused items within 30 days.", input.path("passages").path(0).path("quote").asText());
                return "{\"choices\":[{\"message\":{\"content\":\"{\\\"candidateId\\\":\\\"p0\\\"}\"}}]}";
            }
        };
        List<PassageCandidate> candidates = new PassageExtractor().capture("<main><p>Return unused items within 30 days.</p></main>").candidates;
        assertEquals("p0", selector.select("return window", candidates, EnrichmentRequestContext.start(Duration.ofSeconds(10))).get());
    }
    @Test void malformedUnknownAndNoMatchResponsesAreNotUsed() throws Exception {
        for (String response : new String[]{"bad", "{}",
                "{\"choices\":[{\"message\":{\"content\":\"{\\\"candidateId\\\":\\\"evil-url\\\"}\"}}]}"}) {
            AzurePassageSelector selector = new AzurePassageSelector(settings()) {
                @Override protected String send(HttpPost post, EnrichmentRequestContext context) { return response; }
            };
            assertFalse(selector.select("query", new PassageExtractor().capture("<p>Return unused items.</p>").candidates,
                EnrichmentRequestContext.start(Duration.ofSeconds(10))).isPresent());
        }
    }
    @Test void expiredContextPreventsAzureRequest() throws Exception {
        AzurePassageSelector selector = new AzurePassageSelector(settings()) {
            @Override protected String send(HttpPost post, EnrichmentRequestContext context) { fail("No request after deadline"); return ""; }
        };
        EnrichmentRequestContext context = EnrichmentRequestContext.start(Duration.ZERO);
        assertFalse(selector.select("query", new PassageExtractor().capture("<p>Return unused items.</p>").candidates, context).isPresent());
    }
}
