// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.azure.storage.file.share;

import com.azure.core.util.Context;
import com.azure.storage.common.StorageSharedKeyCredential;
import com.azure.storage.common.implementation.StorageImplUtils;
import com.azure.storage.common.sas.SasIpRange;
import com.azure.storage.common.sas.SasProtocol;
import com.azure.storage.file.share.implementation.util.ShareSasImplUtil;
import com.azure.storage.file.share.models.UserDelegationKey;
import com.azure.storage.file.share.sas.ShareFileSasPermission;
import com.azure.storage.file.share.sas.ShareServiceSasSignatureValues;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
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
 * Verifies that Share service SAS generation rejects caller-supplied values containing a newline ('\n') character,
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
        ShareServiceSasSignatureValues values = new ShareServiceSasSignatureValues(EXPIRY,
            new ShareFileSasPermission().setReadPermission(true).setWritePermission(true)).setStartTime(START)
                .setProtocol(SasProtocol.HTTPS_HTTP)
                .setSasIpRange(new SasIpRange().setIpMin("1.1.1.1").setIpMax("2.2.2.2"))
                .setCacheControl("cache")
                .setContentDisposition("disposition")
                .setContentEncoding("encoding")
                .setContentLanguage("language")
                .setContentType("type");
        String accountName = "account";
        String shareName = "share";
        String filePath = "dir/file";
        UserDelegationKey key = new UserDelegationKey().setSignedObjectId("oid")
            .setSignedTenantId("tid")
            .setSignedStart(START)
            .setSignedExpiry(EXPIRY)
            .setSignedService("f")
            .setSignedVersion("2020-02-10")
            .setValue(KEY);

        ShareSasImplUtil implUtil() {
            return new ShareSasImplUtil(values, shareName, filePath);
        }
    }

    private static Arguments arg(String fieldName, Consumer<Spec> mutator) {
        return Arguments.of(fieldName, mutator);
    }

    private static Stream<Arguments> commonFields() {
        return Stream.of(arg("shareName", s -> s.shareName = "sha\nre"),
            arg("filePath", s -> s.filePath = "dir/file\n"), arg("filePath", s -> s.filePath = "dir\r\nfile"),
            arg("sasIpRange", s -> s.values.setSasIpRange(new SasIpRange().setIpMin("1.1.1.1\n"))),
            arg("sasIpRange", s -> s.values.setSasIpRange(new SasIpRange().setIpMin("1.1.1.1").setIpMax("\n2"))),
            arg("cacheControl", s -> s.values.setCacheControl("cache\n")),
            arg("contentDisposition", s -> s.values.setContentDisposition("dis\nposition")),
            arg("contentEncoding", s -> s.values.setContentEncoding("en\ncoding")),
            arg("contentLanguage", s -> s.values.setContentLanguage("lang\nuage")),
            arg("contentType", s -> s.values.setContentType("type\n")));
    }

    private static Stream<Arguments> sharedKeyFieldSupplier() {
        return Stream.concat(commonFields(),
            Stream.of(arg("identifier", s -> s.values = new ShareServiceSasSignatureValues("id\nentifier"))));
    }

    private static Stream<Arguments> userDelegationFieldSupplier() {
        return Stream.concat(commonFields(),
            Stream.of(arg("accountName", s -> s.accountName = "acc\nount"),
                arg("userDelegationKey.signedObjectId", s -> s.key.setSignedObjectId("oid\n")),
                arg("userDelegationKey.signedTenantId", s -> s.key.setSignedTenantId("tid\n")),
                arg("userDelegationKey.signedService", s -> s.key.setSignedService("f\n")),
                arg("userDelegationKey.signedVersion", s -> s.key.setSignedVersion("2020-02-10\n")),
                arg("userDelegationKey.signedDelegatedUserTenantId",
                    s -> s.key.setSignedDelegatedUserTenantId("dtid\n")),
                arg("delegatedUserObjectId", s -> s.values.setDelegatedUserObjectId("duoid\n"))));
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
        return Stream.of(arg("accountName", s -> s.accountName = "acc\nount"),
            arg("shareName", s -> s.values.setShareName("sha\nre")),
            arg("filePath", s -> s.values.setFilePath("file\n")),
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
        spec.values.setShareName("share").setFilePath("dir/file");
        mutator.accept(spec);
        StorageSharedKeyCredential credential = new StorageSharedKeyCredential(spec.accountName, KEY);

        assertRejected(fieldName, () -> spec.values.generateSasQueryParameters(credential));
    }

    @Test
    public void deprecatedGenerateSasQueryParametersAcceptsValidValues() {
        Spec spec = new Spec();
        spec.values.setShareName("share").setFilePath("dir/file");

        assertNotNull(spec.values.generateSasQueryParameters(CREDENTIAL).getSignature());
    }

    @Test
    public void validSharedKeySasIsSignedOverUnmodifiedStringToSign() {
        AtomicReference<String> stringToSign = new AtomicReference<>();

        String sas = new Spec().implUtil().generateSas(CREDENTIAL, stringToSign::set, Context.NONE);

        assertNotNull(stringToSign.get());
        assertTrue(stringToSign.get().contains("\n/file/account/share/dir/file\n"), stringToSign.get());
        assertTrue(stringToSign.get().endsWith("\ncache\ndisposition\nencoding\nlanguage\ntype"), stringToSign.get());
        assertEquals(CREDENTIAL.computeHmac256(stringToSign.get()), getSignature(sas));
    }

    @Test
    public void validUserDelegationSasIsSignedOverUnmodifiedStringToSign() {
        Spec spec = new Spec();
        spec.key.setSignedDelegatedUserTenantId("dtid");
        spec.values.setDelegatedUserObjectId("duoid");
        AtomicReference<String> stringToSign = new AtomicReference<>();

        String sas
            = spec.implUtil().generateUserDelegationSas(spec.key, spec.accountName, stringToSign::set, Context.NONE);

        assertNotNull(stringToSign.get());
        assertTrue(stringToSign.get().contains("\ndtid\nduoid\n"), stringToSign.get());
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
