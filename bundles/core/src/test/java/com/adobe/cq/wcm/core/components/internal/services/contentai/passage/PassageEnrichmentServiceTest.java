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

import java.time.Duration;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class PassageEnrichmentServiceTest {
    @Test void disabledServiceDoesNotInvokeRetrievalOrExternalWork() {
        try (PassageEnrichmentService service = new PassageEnrichmentService()) {
            assertTrue(service.execute(EnrichmentRequestContext.start(Duration.ofSeconds(10)), () -> {
                fail("Disabled must not run callable"); return Collections.emptyList();
            }).isEmpty());
        }
    }
    @Test void deadlineStartsBeforeRetrievalAndCancelsUnderlyingWork() throws Exception {
        try (PassageEnrichmentService service = new PassageEnrichmentService()) {
            service.configureTransport(Collections.emptySet(), Collections.emptySet(), new PublicPageFetcher(), mock(AzurePassageSelector.class));
            AtomicBoolean interrupted = new AtomicBoolean();
            CountDownLatch done = new CountDownLatch(1);
            assertTrue(service.execute(EnrichmentRequestContext.start(Duration.ofMillis(30)), () -> {
                try { new CountDownLatch(1).await(); }
                catch (InterruptedException expected) { interrupted.set(true); }
                finally { done.countDown(); }
                return Collections.emptyList();
            }).isEmpty());
            assertTrue(done.await(1, TimeUnit.SECONDS));
            assertTrue(interrupted.get());
        }
    }
    @Test void noBudgetRemainingSkipsRetrieval() {
        try (PassageEnrichmentService service = new PassageEnrichmentService()) {
            service.configureTransport(Collections.emptySet(), Collections.emptySet(), new PublicPageFetcher(), mock(AzurePassageSelector.class));
            assertTrue(service.execute(EnrichmentRequestContext.start(Duration.ZERO), () -> {
                fail("No retrieval after deadline"); return Collections.emptyList();
            }).isEmpty());
        }
    }

    @Test void closingServiceAbortsIoEvenWhenWorkerDoesNotRespondToInterrupt() throws Exception {
        PassageEnrichmentService service = new PassageEnrichmentService();
        service.configureTransport(Collections.emptySet(), Collections.emptySet(), new PublicPageFetcher(), mock(AzurePassageSelector.class));
        java.util.concurrent.ExecutorService caller = java.util.concurrent.Executors.newSingleThreadExecutor();
        EnrichmentRequestContext context = EnrichmentRequestContext.start(Duration.ofSeconds(10));
        org.apache.http.client.methods.HttpGet request = new org.apache.http.client.methods.HttpGet("https://example.com");
        CountDownLatch registered = new CountDownLatch(1), release = new CountDownLatch(1);
        java.util.concurrent.Future<?> result = caller.submit(() -> service.execute(context, () -> {
            context.register(request); registered.countDown();
            // Models a socket operation that is not reliably interrupted by Thread.interrupt().
            boolean released = false;
            while (!released) { try { release.await(); released = true; } catch (InterruptedException ignored) { /* remain blocked */ } }
            context.checkActive();
            return Collections.emptyList();
        }));
        try {
            assertTrue(registered.await(1, TimeUnit.SECONDS));
            service.close();
            assertTrue(request.isAborted());
        } finally { release.countDown(); result.get(1, TimeUnit.SECONDS); caller.shutdownNow(); service.close(); }
    }

    @Test void reconfigurationAbortsPreviousContextBeforeFollowingOperations() throws Exception {
        try (PassageEnrichmentService service = new PassageEnrichmentService()) {
            service.configureTransport(Collections.emptySet(), Collections.emptySet(), new PublicPageFetcher(), mock(AzurePassageSelector.class));
            java.util.concurrent.ExecutorService caller = java.util.concurrent.Executors.newSingleThreadExecutor();
            EnrichmentRequestContext context = EnrichmentRequestContext.start(Duration.ofSeconds(10));
            org.apache.http.client.methods.HttpGet request = new org.apache.http.client.methods.HttpGet("https://example.com");
            CountDownLatch registered = new CountDownLatch(1), release = new CountDownLatch(1);
            AtomicBoolean nextOperation = new AtomicBoolean();
            java.util.concurrent.Future<?> result = caller.submit(() -> service.execute(context, () -> {
                context.register(request); registered.countDown(); release.await(); context.checkActive();
                nextOperation.set(true); return Collections.emptyList();
            }));
            try {
                assertTrue(registered.await(1, TimeUnit.SECONDS));
                service.configureTransport(Collections.emptySet(), Collections.emptySet(), new PublicPageFetcher(), null);
                assertTrue(request.isAborted());
                release.countDown(); result.get(1, TimeUnit.SECONDS); assertFalse(nextOperation.get());
            } finally { release.countDown(); caller.shutdownNow(); }
        }
    }
}
