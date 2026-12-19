// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.

package com.azure.storage.blob.implementation.util;

import com.azure.core.http.HttpHeaderName;
import com.azure.core.http.HttpHeaders;
import com.azure.core.http.HttpPipeline;
import com.azure.core.http.HttpPipelineBuilder;
import com.azure.core.http.policy.AddHeadersPolicy;
import com.azure.core.http.policy.HttpPipelinePolicy;

import java.util.ArrayList;
import java.util.List;

/**
 * Adds the client default request priority before authentication.
 * <p>RESERVED FOR INTERNAL USE.</p>
 */
public final class RequestPriorityPolicy extends AddHeadersPolicy {
    private static final HttpHeaderName REQUEST_PRIORITY = HttpHeaderName.fromString("x-ms-request-priority");

    private RequestPriorityPolicy(Integer priority) {
        super(new HttpHeaders().set(REQUEST_PRIORITY, priority.toString()));
    }

    /**
     * Adds the priority policy to a copy of the per-call policies.
     *
     * @param policies The configured per-call policies.
     * @param priority The default priority, or null if none is configured.
     * @return The policies to use for the new pipeline.
     */
    public static List<HttpPipelinePolicy> withPriority(List<HttpPipelinePolicy> policies, Integer priority) {
        if (priority == null) {
            return policies;
        }
        List<HttpPipelinePolicy> updated = new ArrayList<>(policies);
        updated.add(new RequestPriorityPolicy(priority));
        return updated;
    }

    /**
     * Adds the priority policy to a supplied pipeline without changing the original pipeline.
     *
     * @param pipeline The supplied pipeline.
     * @param priority The default priority, or null if none is configured.
     * @return The pipeline to use for the client.
     */
    public static HttpPipeline withPriority(HttpPipeline pipeline, Integer priority) {
        if (priority == null) {
            return pipeline;
        }
        List<HttpPipelinePolicy> policies = new ArrayList<>();
        policies.add(new RequestPriorityPolicy(priority));
        for (int i = 0; i < pipeline.getPolicyCount(); i++) {
            HttpPipelinePolicy policy = pipeline.getPolicy(i);
            if (!(policy instanceof RequestPriorityPolicy)) {
                policies.add(policy);
            }
        }
        return new HttpPipelineBuilder().httpClient(pipeline.getHttpClient())
            .policies(policies.toArray(new HttpPipelinePolicy[0]))
            .tracer(pipeline.getTracer())
            .build();
    }
}
