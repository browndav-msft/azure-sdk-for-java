// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.azure.storage.file.datalake;

import com.azure.core.util.Context;
import com.azure.storage.common.StorageSharedKeyCredential;
import com.azure.storage.common.implementation.StorageImplUtils;
import com.azure.storage.common.sas.SasIpRange;
import com.azure.storage.common.sas.SasProtocol;
import com.azure.storage.file.datalake.implementation.util.DataLakeSasImplUtil;
import com.azure.storage.file.datalake.models.UserDelegationKey;
import com.azure.storage.file.datalake.sas.DataLakeServiceSasSignatureValues;
import com.azure.storage.file.datalake.sas.PathSasPermission;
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
 * Verifies that Data Lake service SAS generation rejects caller-supplied values containing a newline ('\n')
 * character, since '\n' is the string-to-sign field separator, and that valid inputs keep producing a correctly
 * signed SAS.
 */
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
        DataLakeServiceSasSignatureValues values = new DataLakeServiceSasSignatureValues(EXPIRY,
            new PathSasPermission().setReadPermission(true).setWritePermission(true)).setStartTime(START)
                .setProtocol(SasProtocol.HTTPS_HTTP)
                .setSasIpRange(new SasIpRange().setIpMin("1.1.1.1").setIpMax("2.2.2.2"))
                .setEncryptionScope("scope")
                .setCacheControl("cache")
                .setContentDisposition("disposition")
                .setContentEncoding("encoding")
                .setContentLanguage("language")
                .setContentType("type");
        String accountName = "account";
        String fileSystemName = "filesystem";
        String pathName = "dir/file";
        UserDelegationKey key = new UserDelegationKey().setSignedObjectId("oid")
            .setSignedTenantId("tid")
            .setSignedStart(START)
            .setSignedExpiry(EXPIRY)
            .setSignedService("b")
            .setSignedVersion("2020-02-10")
            .setValue(KEY);

        DataLakeSasImplUtil implUtil() {
            return new DataLakeSasImplUtil(values, fileSystemName, pathName, false);
        }
    }

    private static Arguments arg(String fieldName, Consumer<Spec> mutator) {
        return Arguments.of(fieldName, mutator);
    }

    private static Stream<Arguments> commonFields() {
        return Stream.of(arg("fileSystemName", s -> s.fileSystemName = "file\nsystem"),
            arg("pathName", s -> s.pathName = "dir/file\n"), arg("pathName", s -> s.pathName = "dir\r\nfile"),
            arg("sasIpRange", s -> s.values.setSasIpRange(new SasIpRange().setIpMin("1.1.1.1\n"))),
            arg("sasIpRange", s -> s.values.setSasIpRange(new SasIpRange().setIpMin("1.1.1.1").setIpMax("\n2"))),
            arg("encryptionScope", s -> s.values.setEncryptionScope("scope\n")),
            arg("cacheControl", s -> s.values.setCacheControl("cache\n")),
            arg("contentDisposition", s -> s.values.setContentDisposition("dis\nposition")),
            arg("contentEncoding", s -> s.values.setContentEncoding("en\ncoding")),
            arg("contentLanguage", s -> s.values.setContentLanguage("lang\nuage")),
            arg("contentType", s -> s.values.setContentType("type\n")));
    }

    private static Stream<Arguments> sharedKeyFieldSupplier() {
        return Stream.concat(commonFields(),
            Stream.of(arg("identifier", s -> s.values = new DataLakeServiceSasSignatureValues("id\nentifier"))));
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
                arg("agentObjectId", s -> s.values.setAgentObjectId("\nagent")),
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

    @Test
    public void validSharedKeySasIsSignedOverUnmodifiedStringToSign() {
        AtomicReference<String> stringToSign = new AtomicReference<>();

        String sas = new Spec().implUtil().generateSas(CREDENTIAL, stringToSign::set, Context.NONE);

        assertNotNull(stringToSign.get());
        assertTrue(stringToSign.get().contains("\n/blob/account/filesystem/dir/file\n"), stringToSign.get());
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
