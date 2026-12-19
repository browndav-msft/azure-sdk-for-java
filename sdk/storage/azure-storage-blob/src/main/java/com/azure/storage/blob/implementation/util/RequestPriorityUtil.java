// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.

package com.azure.storage.blob.implementation.util;

import com.azure.storage.blob.policy.RequestPriorityPolicy;
import com.azure.storage.blob.policy.PreservedInstrumentationPolicy;
import com.azure.core.http.HttpPipeline;
import com.azure.core.http.HttpPipelineBuilder;
import com.azure.core.http.policy.HttpPipelinePolicy;
import java.util.ArrayList;
import java.util.List;

/** Internal helpers for configuring the default request priority. */
public final class RequestPriorityUtil {
    private RequestPriorityUtil() {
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
                policies.add(isInstrumentationPolicy(policy) ? new PreservedInstrumentationPolicy(policy) : policy);
            }
        }
        return new HttpPipelineBuilder().httpClient(pipeline.getHttpClient())
            .tracer(pipeline.getTracer())
            .policies(policies.toArray(new HttpPipelinePolicy[0]))
            .build();
    }

    private static boolean isInstrumentationPolicy(HttpPipelinePolicy policy) {
        // HttpPipelineBuilder reinitializes this internal azure-core policy, mutating the supplied pipeline.
        for (Class<?> type = policy.getClass(); type != null; type = type.getSuperclass()) {
            if ("com.azure.core.implementation.http.policy.InstrumentationPolicy".equals(type.getName())) {
                return true;
            }
        }
        return false;
    }

}
