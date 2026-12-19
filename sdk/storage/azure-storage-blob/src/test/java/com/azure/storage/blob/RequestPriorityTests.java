// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.

package com.azure.storage.blob;

import com.azure.core.http.HttpHeaderName;
import com.azure.core.http.HttpHeaders;
import com.azure.core.http.HttpPipelineBuilder;
import com.azure.core.test.http.MockHttpResponse;
import com.azure.core.util.Context;
import com.azure.storage.blob.specialized.SpecializedBlobClientBuilder;
import com.azure.storage.common.StorageSharedKeyCredential;
import com.azure.storage.common.test.shared.http.WireTapHttpClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import reactor.core.publisher.Mono;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class RequestPriorityTests {
    private static final String ENDPOINT = "https://account.blob.core.windows.net";
    private static final HttpHeaderName PRIORITY = HttpHeaderName.fromString("x-ms-request-priority");

    private static WireTapHttpClient transport() {
        return new WireTapHttpClient(request -> Mono.just(new MockHttpResponse(request, 200,
            new HttpHeaders().set(PRIORITY, "3")
                .set("x-ms-sku-name", "Standard_LRS")
                .set("x-ms-account-kind", "StorageV2"))));
    }

    private static void assertPriority(WireTapHttpClient transport, Integer expected) {
        assertEquals(expected == null ? null : expected.toString(),
            transport.getLastRequest().getHeaders().getValue(PRIORITY));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = { -1, 0, 3, 7, 8, Integer.MIN_VALUE, Integer.MAX_VALUE })
    public void blobSync(Integer priority) {
        WireTapHttpClient transport = transport();
        BlobClient client = new BlobClientBuilder().endpoint(ENDPOINT)
            .containerName("container")
            .blobName("blob")
            .httpClient(transport)
            .defaultRequestPriority(priority)
            .buildClient();
        assertTrue(client.existsWithResponse(null, Context.NONE).getValue());
        assertPriority(transport, priority);
        assertEquals("3", client.existsWithResponse(null, Context.NONE).getHeaders().getValue(PRIORITY));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = { -1, 0, 3, 7, 8, Integer.MIN_VALUE, Integer.MAX_VALUE })
    public void blobAsync(Integer priority) {
        WireTapHttpClient transport = transport();
        BlobAsyncClient client = new BlobClientBuilder().endpoint(ENDPOINT)
            .containerName("container")
            .blobName("blob")
            .httpClient(transport)
            .defaultRequestPriority(priority)
            .buildAsyncClient();
        assertTrue(client.exists().block());
        assertPriority(transport, priority);
    }

    @Test
    public void blobBuildersAndDerivedClients() {
        WireTapHttpClient transport = transport();
        BlobServiceClient service = new BlobServiceClientBuilder().endpoint(ENDPOINT)
            .credential(new StorageSharedKeyCredential("account", "a2V5"))
            .httpClient(transport)
            .defaultRequestPriority(1)
            .buildClient();
        service.getAccountInfo();
        assertPriority(transport, 1);
        service.getBlobContainerClient("container").getBlobClient("blob").getAppendBlobClient().exists();
        assertPriority(transport, 1);
        service.getBlobContainerClient("container").getBlobClient("blob").getPageBlobClient().exists();
        assertPriority(transport, 1);
        service.getBlobContainerClient("container").getBlobClient("blob").getBlockBlobClient().exists();
        assertPriority(transport, 1);
        new BlobContainerClientBuilder().endpoint(ENDPOINT)
            .containerName("container")
            .httpClient(transport)
            .defaultRequestPriority(2)
            .buildClient()
            .exists();
        assertPriority(transport, 2);
        new SpecializedBlobClientBuilder().endpoint(ENDPOINT)
            .containerName("container")
            .blobName("blob")
            .httpClient(transport)
            .defaultRequestPriority(6)
            .buildBlockBlobClient()
            .exists();
        assertPriority(transport, 6);
    }

    @Test
    public void blobAsyncBuildersAndDerivedClients() {
        WireTapHttpClient transport = transport();
        BlobServiceAsyncClient service = new BlobServiceClientBuilder().endpoint(ENDPOINT)
            .credential(new StorageSharedKeyCredential("account", "a2V5"))
            .httpClient(transport)
            .defaultRequestPriority(4)
            .buildAsyncClient();
        service.getAccountInfo().block();
        assertPriority(transport, 4);
        service.getBlobContainerAsyncClient("container")
            .getBlobAsyncClient("blob")
            .getBlockBlobAsyncClient()
            .exists()
            .block();
        assertPriority(transport, 4);
        new BlobContainerClientBuilder().endpoint(ENDPOINT)
            .containerName("container")
            .httpClient(transport)
            .defaultRequestPriority(2)
            .buildAsyncClient()
            .exists()
            .block();
        assertPriority(transport, 2);
        new SpecializedBlobClientBuilder().endpoint(ENDPOINT)
            .containerName("container")
            .blobName("blob")
            .httpClient(transport)
            .defaultRequestPriority(6)
            .buildAppendBlobAsyncClient()
            .exists()
            .block();
        assertPriority(transport, 6);
    }

    @Test
    public void suppliedPipelineAndBuilderReuse() {
        WireTapHttpClient transport = transport();
        BlobClientBuilder builder = new BlobClientBuilder().endpoint(ENDPOINT)
            .containerName("container")
            .blobName("blob")
            .pipeline(new HttpPipelineBuilder().httpClient(transport).build());
        BlobClient first = builder.defaultRequestPriority(7).buildClient();
        BlobClient second = builder.defaultRequestPriority(null).buildClient();
        first.exists();
        assertPriority(transport, 7);
        second.exists();
        assertNull(transport.getLastRequest().getHeaders().getValue(PRIORITY));
    }
}
