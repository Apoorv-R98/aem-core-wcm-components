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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import org.apache.http.client.methods.HttpPost;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class AzureSettingsTest {
    @TempDir Path temp;

    private Path settings(String endpoint, String deployment) throws IOException {
        Path dir = temp.toRealPath();
        Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString("rwx------"));
        Path file = dir.resolve("azure.properties");
        Files.write(file, ("azure.endpoint=" + endpoint + "\nazure.deployment=" + deployment
            + "\nazure.apiVersion=2024-10-21\nazure.apiKey=synthetic-test-key\n").getBytes(StandardCharsets.UTF_8));
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
        return file;
    }

    @Test void buildsAzureRequestWithoutPuttingKeyInUrl() throws Exception {
        AzureSettings config = AzureSettings.load(settings("https://demo.openai.azure.com/", "poc-deployment"));
        assertEquals("https://demo.openai.azure.com/openai/deployments/poc-deployment/chat/completions?api-version=2024-10-21",
            config.requestUri().toString());
        HttpPost post = new HttpPost(config.requestUri());
        config.authenticate(post);
        assertEquals("synthetic-test-key", post.getFirstHeader("api-key").getValue());
        assertNull(post.getFirstHeader("X-Api-Key"));
        assertFalse(config.toString().contains("synthetic-test-key"));
    }

    @Test void rejectsUnapprovedEndpointAndIdentifiers() throws Exception {
        for (String endpoint : new String[]{"http://demo.openai.azure.com", "https://demo.openai.azure.com.evil.test",
                "https://user@demo.openai.azure.com", "https://demo.openai.azure.com/path",
                "https://demo.openai.azure.com?key=x", "https://demo.openai.azure.com:8443"}) {
            assertThrows(IOException.class, () -> AzureSettings.load(settings(endpoint, "poc")));
        }
        assertThrows(IOException.class, () -> AzureSettings.load(settings("https://demo.openai.azure.com", "../poc")));
    }

    @Test void rejectsBlankKeyAndUnsafePermissions() throws Exception {
        Path file = settings("https://demo.openai.azure.com", "poc");
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-r--r--"));
        assertThrows(IOException.class, () -> AzureSettings.load(file));
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
        Files.write(file, "azure.apiKey=\n".getBytes(StandardCharsets.UTF_8));
        assertThrows(IOException.class, () -> AzureSettings.load(file));
    }

    @Test void rejectsSymlinkAndOversizedConfiguration() throws Exception {
        Path file = settings("https://demo.openai.azure.com", "poc");
        Path link = file.resolveSibling("link.properties");
        Files.createSymbolicLink(link, file);
        assertThrows(IOException.class, () -> AzureSettings.load(link));
        Files.write(file, new byte[16385]);
        assertThrows(IOException.class, () -> AzureSettings.load(file));
    }
    @Test void acceptsQuotedPropertiesAndDottedDeploymentWithoutChangingKey() throws Exception {
        Path file = settings("\"https://demo.openai.azure.com/\"", "\"gpt-5.4\"");
        String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8)
            .replace("azure.apiVersion=2024-10-21", "azure.apiVersion=\"2024-12-01-preview\"")
            .replace("azure.apiKey=synthetic-test-key", "azure.apiKey=\"synthetic-test-key\"");
        Files.write(file, text.getBytes(StandardCharsets.UTF_8));
        AzureSettings loaded = AzureSettings.load(file);
        assertEquals("https://demo.openai.azure.com/openai/deployments/gpt-5.4/chat/completions?api-version=2024-12-01-preview", loaded.requestUri().toString());
        HttpPost post = new HttpPost(loaded.requestUri());
        loaded.authenticate(post);
        assertEquals("synthetic-test-key", post.getFirstHeader("api-key").getValue());
    }
}
