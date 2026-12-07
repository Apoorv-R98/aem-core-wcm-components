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
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Properties;
import org.apache.http.client.methods.HttpPost;

/** Local POSIX-only POC settings. Never serialize or log these values. */
public final class AzureSettings {
    private final URI requestUri;
    private final String apiKey;

    private AzureSettings(URI requestUri, String apiKey) {
        this.requestUri = requestUri;
        this.apiKey = apiKey;
    }

    public static AzureSettings load(Path file) throws IOException {
        try {
            Path absolute = file.toAbsolutePath().normalize();
            Path parent = absolute.getParent();
            if (parent == null || !Files.isRegularFile(absolute, LinkOption.NOFOLLOW_LINKS)
                    || Files.isSymbolicLink(parent)
                    || !Files.getPosixFilePermissions(absolute, LinkOption.NOFOLLOW_LINKS)
                        .equals(PosixFilePermissions.fromString("rw-------"))
                    || !Files.getPosixFilePermissions(parent, LinkOption.NOFOLLOW_LINKS)
                        .equals(PosixFilePermissions.fromString("rwx------"))) {
                throw new IOException("Unsafe local Azure configuration");
            }
            ByteBuffer bytes = ByteBuffer.allocate(16385);
            try (SeekableByteChannel channel = Files.newByteChannel(absolute,
                    StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
                while (bytes.hasRemaining() && channel.read(bytes) != -1) { /* bounded read */ }
            }
            if (bytes.position() > 16384) {
                throw new IOException("Azure configuration too large");
            }
            Properties properties = new Properties();
            properties.load(new ByteArrayInputStream(bytes.array(), 0, bytes.position()));
            URI endpoint = URI.create(value(properties, "azure.endpoint"));
            String deployment = value(properties, "azure.deployment");
            String version = value(properties, "azure.apiVersion");
            String key = value(properties, "azure.apiKey");
            String host = endpoint.getHost();
            if (!"https".equals(endpoint.getScheme()) || host == null
                    || !host.matches("(?i)[a-z0-9][a-z0-9-]*\\.openai\\.azure\\.com")
                    || endpoint.getUserInfo() != null || endpoint.getRawQuery() != null
                    || endpoint.getRawFragment() != null || endpoint.getPort() != -1
                    || !(endpoint.getRawPath().isEmpty() || "/".equals(endpoint.getRawPath()))
                    || !deployment.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,127}")
                    || !version.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}(-preview)?")
                    || !key.matches("[\\x21-\\x7e]{1,512}")) {
                throw new IOException("Invalid Azure configuration");
            }
            return new AzureSettings(URI.create("https://" + host.toLowerCase(java.util.Locale.ROOT)
                + "/openai/deployments/" + deployment + "/chat/completions?api-version=" + version), key);
        } catch (IllegalArgumentException | UnsupportedOperationException | SecurityException e) {
            throw new IOException("Azure configuration unavailable");
        }
    }

    private static String value(Properties properties, String name) {
        String text = properties.getProperty(name, "").trim();
        if (text.length() >= 2 && ((text.startsWith("\"") && text.endsWith("\""))
                || (text.startsWith("'") && text.endsWith("'")))) {
            return text.substring(1, text.length() - 1);
        }
        return text;
    }

    public URI requestUri() { return requestUri; }
    void authenticate(HttpPost post) { post.setHeader("api-key", apiKey); }
    @Override public String toString() { return "AzureSettings[redacted]"; }
}
