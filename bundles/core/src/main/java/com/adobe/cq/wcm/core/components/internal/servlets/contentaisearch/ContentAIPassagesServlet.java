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

import java.io.IOException;
import java.time.Duration;
import java.util.*;
import javax.servlet.Servlet;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.servlets.SlingSafeMethodsServlet;
import org.apache.sling.models.factory.ModelFactory;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import com.adobe.cq.wcm.core.components.internal.services.contentai.passage.*;
import com.adobe.cq.wcm.core.components.models.ContentAISupportedSearch;
import com.adobe.cq.wcm.core.components.services.contentai.ContentSourceSearchResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@Component(service = Servlet.class, property = {"sling.servlet.methods=GET", "sling.servlet.selectors=passages",
    "sling.servlet.extensions=json", "sling.servlet.resourceTypes=core/wcm/components/contentaisearch/v2/contentaisearch"})
public class ContentAIPassagesServlet extends SlingSafeMethodsServlet {
    private static final long serialVersionUID = 1L;
    private static final ObjectMapper MAPPER = new ObjectMapper();
    @Reference private transient PassageEnrichmentService service;
    @Reference private transient FirstPageResultLookup lookup;
    @Reference private transient ModelFactory modelFactory;

    @Override protected void doGet(SlingHttpServletRequest request, SlingHttpServletResponse response) throws IOException {
        EnrichmentRequestContext context = EnrichmentRequestContext.start(Duration.ofSeconds(10));
        response.setHeader("Cache-Control", "no-store");
        if (!isLoopback(request.getRemoteAddr())) {
            response.sendError(403, "Local POC only"); return;
        }
        List<PassageEnrichment> results = Collections.emptyList();
        response.setHeader("X-Passage-State", service.isEnabled() ? "enabled" : "disabled");
        if (request.getResource() == null || !request.getResource().getValueMap().get("passageEnrichmentEnabled", false)
                || !service.isEnabled()) { write(results, response); return; }
        String query = request.getParameter("q");
        String idsJson = request.getParameter("resultIds");
        if (query == null || query.trim().isEmpty() || query.length() > 512 || idsJson == null || idsJson.length() > 1024
                || request.getParameterMap().keySet().stream().anyMatch(name -> !"q".equals(name) && !"resultIds".equals(name))) {
            response.sendError(400, "Invalid passage request"); return;
        }
        List<String> ids;
        try { ids = parseIds(idsJson); }
        catch (IOException e) { response.sendError(400, "Invalid result identities"); return; }
        ContentAISupportedSearch adapted = request.adaptTo(ContentAISupportedSearch.class);
        if (adapted == null) { adapted = modelFactory.getModelFromWrappedRequest(request, request.getResource(), ContentAISupportedSearch.class); }
        final ContentAISupportedSearch model = adapted;
        response.setHeader("X-Passage-State", model == null ? "model-unavailable"
            : (!"ACQUISITION".equals(model.getContentSourceType()) ? "unsupported-source-type"
            : (!service.approvesSources(model.getContentSources()) ? "source-not-approved" : "ready")));
        if (model == null || !"ACQUISITION".equals(model.getContentSourceType()) || !service.approvesSources(model.getContentSources())
                || ids.isEmpty()) { write(results, response); return; }
        results = service.execute(context, () -> {
            context.stage(EnrichmentRequestContext.Stage.RETRIEVAL);
            Map<String, ContentSourceSearchResult.Item> authoritative = new LinkedHashMap<>();
            for (ContentSourceSearchResult.Item item : lookup.fetch(model, query, context)) { authoritative.put(item.getId(), item); }
            List<ContentSourceSearchResult.Item> selected = new ArrayList<>();
            for (String id : ids) { if (authoritative.containsKey(id)) { selected.add(authoritative.get(id)); } }
            context.checkActive();
            return service.enrich(query, selected, context);
        });
        response.setHeader("X-Passage-State", results.isEmpty() ? "no-enrichment" : "enriched");
        response.setHeader("X-Passage-Stage", context.stage());
        write(results, response);
    }
    private static boolean isLoopback(String address) {
        // Servlet remoteAddr is a numeric peer address, not the Host/Forwarded header.
        // Never resolve a supplied hostname as a way to authorize a request.
        if (address == null) {
            return false;
        }
        String literal = address;
        if (literal.startsWith("[") && literal.endsWith("]") && literal.indexOf(':') >= 0) {
            literal = literal.substring(1, literal.length() - 1);
        }
        int scope = literal.indexOf('%');
        if (scope >= 0) {
            if (literal.indexOf(':') < 0 || !literal.substring(scope + 1).matches("[A-Za-z0-9_.-]{1,64}")) {
                return false;
            }
            literal = literal.substring(0, scope);
        }
        if (!(literal.matches("[0-9.]+") || (literal.indexOf(':') >= 0 && literal.matches("[0-9A-Fa-f:]+")))) {
            return false;
        }
        try {
            return java.net.InetAddress.getByName(literal).isLoopbackAddress();
        } catch (java.net.UnknownHostException e) {
            return false;
        }
    }
    static List<String> parseIds(String json) throws IOException {
        JsonNode root = MAPPER.readTree(json);
        if (root == null || !root.isArray() || root.size() > 3) { throw new IOException("Invalid IDs"); }
        List<String> ids = new ArrayList<>();
        for (JsonNode id : root) {
            if (!id.isTextual() || id.textValue().trim().isEmpty() || id.textValue().length() > 256 || ids.contains(id.textValue())) {
                throw new IOException("Invalid IDs");
            }
            ids.add(id.textValue());
        }
        return ids;
    }
    private static void write(List<PassageEnrichment> results, SlingHttpServletResponse response) throws IOException {
        response.setContentType("application/json"); response.setCharacterEncoding("UTF-8");
        MAPPER.writeValue(response.getWriter(), Collections.singletonMap("results", results));
    }
}
