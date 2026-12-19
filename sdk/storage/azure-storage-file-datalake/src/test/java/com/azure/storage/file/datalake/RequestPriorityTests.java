// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.

package com.azure.storage.file.datalake;

import com.azure.core.http.HttpHeaderName;
import com.azure.core.http.HttpHeaders;
import com.azure.core.http.HttpPipelineBuilder;
import com.azure.core.test.http.MockHttpResponse;
import com.azure.storage.common.StorageSharedKeyCredential;
import com.azure.storage.common.test.shared.http.WireTapHttpClient;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class RequestPriorityTests {
    private static final String ENDPOINT = "https://account.dfs.core.windows.net";
    private static final HttpHeaderName PRIORITY = HttpHeaderName.fromString("x-ms-request-priority");

    private static WireTapHttpClient transport() {
        return new WireTapHttpClient(request -> Mono.just(new MockHttpResponse(request, 200,
            new HttpHeaders().set(PRIORITY, "3")
                .set("Content-Type", "application/xml")
                .set("x-ms-resource-type", "file")
                .set("x-ms-permissions", "rwxrwxrwx"),
            "<StorageServiceProperties/>".getBytes(StandardCharsets.UTF_8))));
    }

    private static void assertPriority(WireTapHttpClient transport, Integer expected) {
        assertEquals(expected == null ? null : expected.toString(),
            transport.getLastRequest().getHeaders().getValue(PRIORITY));
    }

    @Test
    public void syncBuildersAndDerivedClients() {
        WireTapHttpClient transport = transport();
        DataLakeServiceClient service = new DataLakeServiceClientBuilder().endpoint(ENDPOINT)
            .credential(new StorageSharedKeyCredential("account", "a2V5"))
            .httpClient(transport)
            .defaultRequestPriority(1)
            .buildClient();
        service.getProperties();
        assertPriority(transport, 1);
        DataLakeFileSystemClient fileSystem = service.getFileSystemClient("container");
        fileSystem.exists();
        assertPriority(transport, 1);
        fileSystem.getFileClient("file").exists();
        assertPriority(transport, 1);
        fileSystem.getFileClient("file").getAccessControl();
        assertPriority(transport, 1);
        fileSystem.getDirectoryClient("directory").getAccessControl();
        assertPriority(transport, 1);
        new DataLakeFileSystemClientBuilder().endpoint(ENDPOINT)
            .fileSystemName("container")
            .httpClient(transport)
            .defaultRequestPriority(2)
            .buildClient()
            .exists();
        assertPriority(transport, 2);
        new DataLakePathClientBuilder().endpoint(ENDPOINT)
            .fileSystemName("container")
            .pathName("file")
            .httpClient(transport)
            .defaultRequestPriority(7)
            .buildFileClient()
            .getAccessControl();
        assertPriority(transport, 7);
        new DataLakePathClientBuilder().endpoint(ENDPOINT)
            .fileSystemName("container")
            .pathName("directory")
            .httpClient(transport)
            .defaultRequestPriority(6)
            .buildDirectoryClient()
            .getAccessControl();
        assertPriority(transport, 6);
    }

    @Test
    public void asyncBuildersAndDerivedClients() {
        WireTapHttpClient transport = transport();
        DataLakeServiceAsyncClient service = new DataLakeServiceClientBuilder().endpoint(ENDPOINT)
            .credential(new StorageSharedKeyCredential("account", "a2V5"))
            .httpClient(transport)
            .defaultRequestPriority(4)
            .buildAsyncClient();
        service.getProperties().block();
        assertPriority(transport, 4);
        DataLakeFileSystemAsyncClient fileSystem = service.getFileSystemAsyncClient("container");
        fileSystem.exists().block();
        assertPriority(transport, 4);
        fileSystem.getFileAsyncClient("file").exists().block();
        assertPriority(transport, 4);
        fileSystem.getFileAsyncClient("file").getAccessControl().block();
        assertPriority(transport, 4);
        fileSystem.getDirectoryAsyncClient("directory").getAccessControl().block();
        assertPriority(transport, 4);
        new DataLakeFileSystemClientBuilder().endpoint(ENDPOINT)
            .fileSystemName("container")
            .httpClient(transport)
            .defaultRequestPriority(2)
            .buildAsyncClient()
            .exists()
            .block();
        assertPriority(transport, 2);
        new DataLakePathClientBuilder().endpoint(ENDPOINT)
            .fileSystemName("container")
            .pathName("file")
            .httpClient(transport)
            .defaultRequestPriority(7)
            .buildFileAsyncClient()
            .getAccessControl()
            .block();
        assertPriority(transport, 7);
        new DataLakePathClientBuilder().endpoint(ENDPOINT)
            .fileSystemName("container")
            .pathName("directory")
            .httpClient(transport)
            .defaultRequestPriority(6)
            .buildDirectoryAsyncClient()
            .getAccessControl()
            .block();
        assertPriority(transport, 6);
    }

    @Test
    public void suppliedPipelinePreservesPriorityOnBlobAndDfsRequests() {
        WireTapHttpClient transport = transport();
        DataLakeFileClient client = new DataLakePathClientBuilder().endpoint(ENDPOINT)
            .fileSystemName("container")
            .pathName("file")
            .pipeline(new HttpPipelineBuilder().httpClient(transport).build())
            .defaultRequestPriority(5)
            .buildFileClient();
        client.exists();
        assertPriority(transport, 5);
        client.getAccessControl();
        assertPriority(transport, 5);
    }
}
