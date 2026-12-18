// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.azure.storage.blob;

import com.azure.core.util.Context;
import com.azure.storage.blob.implementation.util.BlobSasImplUtil;
import com.azure.storage.blob.models.UserDelegationKey;
import com.azure.storage.blob.sas.BlobSasPermission;
import com.azure.storage.blob.sas.BlobServiceSasQueryParameters;
import com.azure.storage.blob.sas.BlobServiceSasSignatureValues;
import com.azure.storage.common.StorageSharedKeyCredential;
import com.azure.storage.common.implementation.StorageImplUtils;
import com.azure.storage.common.sas.SasIpRange;
import com.azure.storage.common.sas.SasProtocol;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that blob service SAS generation rejects caller-supplied values containing a newline ('\n') character,
 * since '\n' is the string-to-sign field separator, and that valid inputs keep producing a correctly signed SAS.
 */
@SuppressWarnings("deprecation")
public class SasNewlineValidationTests {
    private static final OffsetDateTime START = OffsetDateTime.of(2020, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
    private static final OffsetDateTime EXPIRY = OffsetDateTime.of(2030, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
    private static final String KEY = Base64.getEncoder().encodeToString("key".getBytes(StandardCharsets.UTF_8));
    private static final StorageSharedKeyCredential CREDENTIAL = new StorageSharedKeyCredential("account", KEY);

    /**
     * Mutable description of a SAS generation request so that each test case can inject a newline into exactly one
     * field.
     */
    private static final class Spec {
        BlobServiceSasSignatureValues values = new BlobServiceSasSignatureValues(EXPIRY,
            new BlobSasPermission().setReadPermission(true).setWritePermission(true)).setStartTime(START)
                .setProtocol(SasProtocol.HTTPS_HTTP)
                .setSasIpRange(new SasIpRange().setIpMin("1.1.1.1").setIpMax("2.2.2.2"))
                .setCacheControl("cache")
                .setContentDisposition("disposition")
                .setContentEncoding("encoding")
                .setContentLanguage("language")
                .setContentType("type");
        String accountName = "account";
        String containerName = "container";
        String blobName = "blob";
        String snapshotId = null;
        String versionId = null;
        String encryptionScope = "scope";
        UserDelegationKey key = new UserDelegationKey().setSignedObjectId("oid")
            .setSignedTenantId("tid")
            .setSignedStart(START)
            .setSignedExpiry(EXPIRY)
            .setSignedService("b")
            .setSignedVersion("2020-02-10")
            .setValue(KEY);

        BlobSasImplUtil implUtil() {
            return new BlobSasImplUtil(values, containerName, blobName, snapshotId, versionId, encryptionScope);
        }
    }

    private static Arguments arg(String fieldName, Consumer<Spec> mutator) {
        return Arguments.of(fieldName, mutator);
    }

    /**
     * Replaces the permission object with a raw permission string through the deprecated constructor, which is the
     * only public way to supply arbitrary permission text.
     */
    private static void setRawPermissions(Spec s, String permissions) {
        s.values = new BlobServiceSasSignatureValues(null, SasProtocol.HTTPS_HTTP, START, EXPIRY, permissions, null,
            null, null, null, null, null, null);
    }

    private static Stream<Arguments> commonFields() {
        return Stream.of(arg("containerName", s -> s.containerName = "con\ntainer"),
            arg("blobName", s -> s.blobName = "blob\n"), arg("blobName", s -> s.blobName = "a\r\nb"),
            arg("permissions", s -> setRawPermissions(s, "r\nw")),
            arg("sasIpRange", s -> s.values.setSasIpRange(new SasIpRange().setIpMin("1.1.1.1\n"))),
            arg("sasIpRange", s -> s.values.setSasIpRange(new SasIpRange().setIpMin("1.1.1.1").setIpMax("\n2"))),
            arg("snapshotId", s -> s.snapshotId = "snap\nshot"), arg("versionId", s -> s.versionId = "\nversion"),
            arg("encryptionScope", s -> s.encryptionScope = "scope\n"),
            arg("cacheControl", s -> s.values.setCacheControl("cache\n")),
            arg("contentDisposition", s -> s.values.setContentDisposition("dis\nposition")),
            arg("contentEncoding", s -> s.values.setContentEncoding("en\ncoding")),
            arg("contentLanguage", s -> s.values.setContentLanguage("lang\nuage")),
            arg("contentType", s -> s.values.setContentType("type\n")));
    }

    private static Stream<Arguments> sharedKeyFieldSupplier() {
        return Stream.concat(commonFields(),
            Stream.of(arg("identifier", s -> s.values = new BlobServiceSasSignatureValues("id\nentifier"))));
    }

    private static Stream<Arguments> userDelegationFieldSupplier() {
        return Stream.concat(commonFields(),
            Stream.of(arg("accountName", s -> s.accountName = "acc\nount"),
                arg("userDelegationKey.signedObjectId", s -> s.key.setSignedObjectId("oid\n")),
                arg("userDelegationKey.signedTenantId", s -> s.key.setSignedTenantId("tid\n")),
                arg("userDelegationKey.signedService", s -> s.key.setSignedService("b\n")),
                arg("userDelegationKey.signedVersion", s -> s.key.setSignedVersion("2020-02-10\n")),
                arg("userDelegationKey.signedDelegatedUserTenantId",
                    s -> s.key.setSignedDelegatedUserTenantId("dtid\n")),
                arg("preauthorizedAgentObjectId", s -> s.values.setPreauthorizedAgentObjectId("agent\n")),
                arg("correlationId", s -> s.values.setCorrelationId("corr\nelation")),
                arg("delegatedUserObjectId", s -> s.values.setDelegatedUserObjectId("duoid\n")),
                arg("requestHeaders", s -> s.values.setRequestHeaders(Collections.singletonMap("x-ms-h\n", "v"))),
                arg("requestHeaders", s -> s.values.setRequestHeaders(Collections.singletonMap("x-ms-h", "v\n"))),
                arg("requestQueryParameters",
                    s -> s.values.setRequestQueryParameters(Collections.singletonMap("q\n", "v"))),
                arg("requestQueryParameters",
                    s -> s.values.setRequestQueryParameters(Collections.singletonMap("q", "\nv")))));
    }

    @ParameterizedTest
    @MethodSource("sharedKeyFieldSupplier")
    public void generateSasRejectsNewline(String fieldName, Consumer<Spec> mutator) {
        Spec spec = new Spec();
        mutator.accept(spec);

        assertRejected(fieldName, () -> spec.implUtil().generateSas(CREDENTIAL, null, Context.NONE));
    }

    @Test
    public void generateSasRejectsNewlineInAccountName() {
        StorageSharedKeyCredential credential = new StorageSharedKeyCredential("acc\nount", KEY);

        assertRejected("accountName", () -> new Spec().implUtil().generateSas(credential, null, Context.NONE));
    }

    @ParameterizedTest
    @MethodSource("userDelegationFieldSupplier")
    public void generateUserDelegationSasRejectsNewline(String fieldName, Consumer<Spec> mutator) {
        Spec spec = new Spec();
        mutator.accept(spec);

        assertRejected(fieldName,
            () -> spec.implUtil().generateUserDelegationSas(spec.key, spec.accountName, null, Context.NONE));
    }

    private static Stream<Arguments> deprecatedSharedKeyFieldSupplier() {
        return Stream.of(arg("containerName", s -> s.values.setContainerName("con\ntainer")),
            arg("blobName", s -> s.values.setBlobName("blob\n")),
            arg("snapshotId", s -> s.values.setSnapshotId("snap\n")),
            arg("permissions", s -> setRawPermissions(s, "r\n")),
            arg("sasIpRange", s -> s.values.setSasIpRange(new SasIpRange().setIpMin("\n1.1.1.1"))),
            arg("cacheControl", s -> s.values.setCacheControl("cache\n")),
            arg("contentDisposition", s -> s.values.setContentDisposition("dis\nposition")),
            arg("contentEncoding", s -> s.values.setContentEncoding("en\ncoding")),
            arg("contentLanguage", s -> s.values.setContentLanguage("lang\nuage")),
            arg("contentType", s -> s.values.setContentType("type\n")),
            arg("identifier", s -> s.values.setIdentifier("id\nentifier")));
    }

    @ParameterizedTest
    @MethodSource("deprecatedSharedKeyFieldSupplier")
    public void deprecatedGenerateSasQueryParametersRejectsNewline(String fieldName, Consumer<Spec> mutator) {
        Spec spec = new Spec();
        spec.values.setContainerName("container").setBlobName("blob");
        mutator.accept(spec);

        assertRejected(fieldName, () -> spec.values.generateSasQueryParameters(CREDENTIAL));
    }

    private static Stream<Arguments> deprecatedUserDelegationFieldSupplier() {
        return Stream.of(arg("accountName", s -> s.accountName = "acc\nount"),
            arg("containerName", s -> s.values.setContainerName("con\ntainer")),
            arg("blobName", s -> s.values.setBlobName("\nblob")),
            arg("contentType", s -> s.values.setContentType("type\n")),
            arg("userDelegationKey.signedObjectId", s -> s.key.setSignedObjectId("oid\n")),
            arg("userDelegationKey.signedTenantId", s -> s.key.setSignedTenantId("tid\n")),
            arg("userDelegationKey.signedService", s -> s.key.setSignedService("b\n")),
            arg("userDelegationKey.signedVersion", s -> s.key.setSignedVersion("v\n")),
            arg("delegatedUserObjectId", s -> s.values.setDelegatedUserObjectId("duoid\n")));
    }

    @ParameterizedTest
    @MethodSource("deprecatedUserDelegationFieldSupplier")
    public void deprecatedGenerateUserDelegationSasQueryParametersRejectsNewline(String fieldName,
        Consumer<Spec> mutator) {
        Spec spec = new Spec();
        spec.values.setContainerName("container").setBlobName("blob");
        mutator.accept(spec);

        assertRejected(fieldName, () -> spec.values.generateSasQueryParameters(spec.key, spec.accountName));
    }

    @Test
    public void validSharedKeySasIsSignedOverUnmodifiedStringToSign() {
        Spec spec = new Spec();
        spec.snapshotId = "2020-01-01T00:00:00.0000000Z";
        AtomicReference<String> stringToSign = new AtomicReference<>();

        String sas = spec.implUtil().generateSas(CREDENTIAL, stringToSign::set, Context.NONE);

        assertNotNull(stringToSign.get());
        assertTrue(stringToSign.get().contains("\n/blob/account/container/blob\n"), stringToSign.get());
        assertTrue(stringToSign.get().endsWith("\ncache\ndisposition\nencoding\nlanguage\ntype"), stringToSign.get());
        assertEquals(CREDENTIAL.computeHmac256(stringToSign.get()), getSignature(sas));
    }

    @Test
    public void validUserDelegationSasIsSignedOverUnmodifiedStringToSign() {
        Spec spec = new Spec();
        spec.key.setSignedDelegatedUserTenantId("dtid");
        spec.values.setPreauthorizedAgentObjectId("agent")
            .setCorrelationId("correlation")
            .setDelegatedUserObjectId("duoid")
            .setRequestHeaders(Collections.singletonMap("x-ms-h", "v"))
            .setRequestQueryParameters(Collections.singletonMap("q", "v"));
        AtomicReference<String> stringToSign = new AtomicReference<>();

        String sas
            = spec.implUtil().generateUserDelegationSas(spec.key, spec.accountName, stringToSign::set, Context.NONE);

        assertNotNull(stringToSign.get());
        assertTrue(stringToSign.get().contains("\nagent\n"), stringToSign.get());
        assertEquals(StorageImplUtils.computeHMac256(spec.key.getValue(), stringToSign.get()), getSignature(sas));
    }

    @Test
    public void validDeprecatedSasQueryParametersAreSigned() {
        Spec spec = new Spec();
        spec.values.setContainerName("container").setBlobName("blob");

        BlobServiceSasQueryParameters sharedKey = spec.values.generateSasQueryParameters(CREDENTIAL);
        BlobServiceSasQueryParameters userDelegation = spec.values.generateSasQueryParameters(spec.key, "account");

        assertNotNull(sharedKey.getSignature());
        assertNotNull(userDelegation.getSignature());
    }

    @Test
    public void carriageReturnWithoutNewlineIsNotRejected() {
        Spec spec = new Spec();
        spec.values.setContentType("type\r");

        assertFalse(spec.implUtil().generateSas(CREDENTIAL, null, Context.NONE).isEmpty());
    }

    private static void assertRejected(String fieldName, Runnable action) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, action::run);
        assertTrue(e.getMessage().contains("'" + fieldName + "'"), e.getMessage());
    }

    private static String getSignature(String sas) {
        Map<String, String[]> query = StorageImplUtils.parseQueryStringSplitValues(sas);
        return query.get("sig")[0];
    }
}
