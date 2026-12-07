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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.apache.http.HttpEntity;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpRequestBase;
import org.apache.http.entity.ContentType;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;

public class PublicPageFetcher {
    public String fetch(URI source, Set<URI> approvedOrigins, EnrichmentRequestContext context) throws IOException {
        validateSource(source, approvedOrigins);
        HttpGet get = new HttpGet(source);
        get.setHeader("Accept", "text/html");
        return executeRequest(get, "text/html", 512 * 1024, context);
    }

    static String execute(HttpRequestBase request, String expectedType, int cap, EnrichmentRequestContext context) throws IOException {
        return new PublicPageFetcher().executeRequest(request, expectedType, cap, context);
    }

    protected String executeRequest(HttpRequestBase request, String expectedType, int cap, EnrichmentRequestContext context) throws IOException {
        context.checkActive();
        InetAddress[] addresses = resolveAddresses(request.getURI().getHost());
        validateAddresses(addresses);
        context.checkActive();
        request.setConfig(RequestConfig.custom().setConnectTimeout(context.timeout(2000))
            .setSocketTimeout(context.timeout(3000)).setConnectionRequestTimeout(context.timeout(2000)).build());
        context.register(request);
        String host = request.getURI().getHost();
        try (CloseableHttpClient client = buildClient(host, addresses);
             CloseableHttpResponse response = client.execute(request)) {
            context.checkActive();
            HttpEntity entity = response.getEntity();
            if (response.getStatusLine().getStatusCode() != 200 || entity == null) { throw new IOException("Source unavailable"); }
            ContentType type = ContentType.get(entity);
            if (type == null || !expectedType.equalsIgnoreCase(type.getMimeType())) { throw new IOException("Unsupported response type"); }
            byte[] bytes = readBounded(entity.getContent(), cap, context);
            return new String(bytes, type.getCharset() == null ? StandardCharsets.UTF_8 : type.getCharset());
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid source response");
        } finally { context.unregister(request); }
    }

    protected InetAddress[] resolveAddresses(String host) throws IOException { return InetAddress.getAllByName(host); }
    protected CloseableHttpClient buildClient(String host, InetAddress[] addresses) {
        final InetAddress[] pinned = addresses.clone();
        return HttpClients.custom().disableRedirectHandling().disableCookieManagement().disableAutomaticRetries()
            .setDnsResolver(name -> {
                if (!host.equalsIgnoreCase(name)) { throw new java.net.UnknownHostException("Unapproved destination"); }
                return pinned.clone();
            }).build();
    }

    public static byte[] readBounded(InputStream input, int cap, EnrichmentRequestContext context) throws IOException {
        try (InputStream stream = input; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = stream.read(buffer)) != -1) {
                context.checkActive();
                if (count > cap - output.size()) { throw new IOException("Source too large"); }
                output.write(buffer, 0, count);
            }
            context.checkActive();
            return output.toByteArray();
        }
    }

    public static void validateSource(URI source, Set<URI> approvedOrigins) throws IOException {
        if (!"https".equals(source.getScheme()) || source.getHost() == null || source.getUserInfo() != null
                || source.getRawFragment() != null || source.toASCIIString().length() > 2048) { throw new IOException("Unapproved source"); }
        boolean approved = approvedOrigins.stream().anyMatch(origin -> "https".equals(origin.getScheme())
            && origin.getUserInfo() == null && origin.getRawQuery() == null && origin.getRawFragment() == null
            && (origin.getRawPath().isEmpty() || "/".equals(origin.getRawPath()))
            && source.getHost().equalsIgnoreCase(origin.getHost()) && effectivePort(source) == effectivePort(origin));
        if (!approved) { throw new IOException("Unapproved source"); }
    }
    private static int effectivePort(URI uri) { return uri.getPort() == -1 ? 443 : uri.getPort(); }
    static void validateAddresses(InetAddress[] addresses) throws IOException {
        if (addresses.length == 0) { throw new IOException("No public source address"); }
        for (InetAddress address : addresses) { if (!isPublicAddress(address)) { throw new IOException("Nonpublic source address"); } }
    }
    static boolean isPublicAddress(InetAddress address) {
        byte[] bytes = address.getAddress();
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) { return false; }
        int a = bytes[0] & 255, b = bytes[1] & 255;
        if (bytes.length == 16) {
            return (a & 0xe0) == 0x20 && !(a == 0x20 && b == 1 && ((bytes[2] & 0xff) < 2
                || ((bytes[2] & 255) == 0x0d && (bytes[3] & 255) == 0xb8)));
        }
        int c = bytes[2] & 255;
        return a > 0 && a < 224 && a != 10 && a != 127 && !(a == 169 && b == 254)
            && !(a == 172 && b >= 16 && b <= 31) && !(a == 100 && b >= 64 && b <= 127)
            && !(a == 192 && (b == 0 || b == 168)) && !(a == 198 && (b == 18 || b == 19 || (b == 51 && c == 100)))
            && !(a == 203 && b == 0 && c == 113);
    }
}
