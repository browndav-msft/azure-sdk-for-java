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
    static final String REQUEST_PRIORITY_CONTEXT_KEY = "azure-storage-default-request-priority";
    private final Integer priority;

    private RequestPriorityPolicy(Integer priority) {
        this.priority = priority;
    }

    @Override
    public Mono<HttpResponse> process(HttpPipelineCallContext context, HttpPipelineNextPolicy next) {
        setPriority(context);
        return next.process();
    }

    @Override
    public HttpResponse processSync(HttpPipelineCallContext context, HttpPipelineNextSyncPolicy next) {
        setPriority(context);
        return next.processSync();
    }

    private void setPriority(HttpPipelineCallContext context) {
        Object inherited = context.getData(REQUEST_PRIORITY_CONTEXT_KEY).orElse(priority);
        Integer value = inherited instanceof Integer ? (Integer) inherited : priority;
        context.setData(REQUEST_PRIORITY_CONTEXT_KEY, value);
        context.getHttpRequest().setHeader(REQUEST_PRIORITY, value.toString());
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
