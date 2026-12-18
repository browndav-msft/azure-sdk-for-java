// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.

package com.azure.storage.blob.implementation.util;

import com.azure.core.http.HttpHeaderName;
import com.azure.core.http.HttpPipeline;
import com.azure.core.http.HttpPipelineBuilder;
import com.azure.core.http.HttpPipelineCallContext;
import com.azure.core.http.HttpPipelineNextPolicy;
import com.azure.core.http.HttpPipelineNextSyncPolicy;
import com.azure.core.http.HttpResponse;
import com.azure.core.http.policy.HttpPipelinePolicy;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;

/** Internal policy for the default Storage request priority. */
public final class RequestPriorityPolicy implements HttpPipelinePolicy {
    private static final HttpHeaderName REQUEST_PRIORITY = HttpHeaderName.fromString("x-ms-request-priority");
    private final String priority;

    private RequestPriorityPolicy(Integer priority) {
        this.priority = priority.toString();
    }

    @Override
    public Mono<HttpResponse> process(HttpPipelineCallContext context, HttpPipelineNextPolicy next) {
        context.getHttpRequest().setHeader(REQUEST_PRIORITY, priority);
        return next.process();
    }

    @Override
    public HttpResponse processSync(HttpPipelineCallContext context, HttpPipelineNextSyncPolicy next) {
        context.getHttpRequest().setHeader(REQUEST_PRIORITY, priority);
        return next.processSync();
    }

    /**
     * Adds the priority policy to a copy of the per-call policies.
     *
     * @param policies Existing per-call policies.
     * @param priority Priority, or null when unset.
     * @return The policies to use for a new pipeline.
     */
    public static List<HttpPipelinePolicy> withPriority(List<HttpPipelinePolicy> policies, Integer priority) {
        if (priority == null) {
            return policies;
        }
        List<HttpPipelinePolicy> result = new ArrayList<>(policies.size() + 1);
        result.add(new RequestPriorityPolicy(priority));
        result.addAll(policies);
        return result;
    }

    /**
     * Adds the priority to a supplied pipeline without changing the original pipeline.
     *
     * @param pipeline The supplied pipeline.
     * @param priority Priority, or null when unset.
     * @return The original or augmented pipeline.
     */
    public static HttpPipeline withPriority(HttpPipeline pipeline, Integer priority) {
        if (priority == null) {
            return pipeline;
        }
        List<HttpPipelinePolicy> policies = new ArrayList<>(pipeline.getPolicyCount() + 1);
        policies.add(new RequestPriorityPolicy(priority));
        for (int i = 0; i < pipeline.getPolicyCount(); i++) {
            HttpPipelinePolicy policy = pipeline.getPolicy(i);
            if (!(policy instanceof RequestPriorityPolicy)) {
                policies.add(policy);
            }
        }
        return new HttpPipelineBuilder().httpClient(pipeline.getHttpClient())
            .tracer(pipeline.getTracer())
            .policies(policies.toArray(new HttpPipelinePolicy[0]))
            .build();
    }
}
