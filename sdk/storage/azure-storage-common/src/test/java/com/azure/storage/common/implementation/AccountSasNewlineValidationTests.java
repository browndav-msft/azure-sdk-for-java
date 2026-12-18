// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.azure.storage.common.implementation;

import com.azure.core.util.Context;
import com.azure.storage.common.StorageSharedKeyCredential;
import com.azure.storage.common.Utility;
import com.azure.storage.common.sas.AccountSasPermission;
import com.azure.storage.common.sas.AccountSasResourceType;
import com.azure.storage.common.sas.AccountSasService;
import com.azure.storage.common.sas.AccountSasSignatureValues;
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
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that account SAS generation rejects caller-supplied values containing a newline ('\n') character, since
 * '\n' is the string-to-sign field separator, and that valid inputs keep producing the same string-to-sign.
 */
@SuppressWarnings("deprecation")
public class AccountSasNewlineValidationTests {
    private static final OffsetDateTime START = OffsetDateTime.of(2020, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
    private static final OffsetDateTime EXPIRY = OffsetDateTime.of(2030, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
    private static final String KEY = Base64.getEncoder().encodeToString("key".getBytes(StandardCharsets.UTF_8));
    private static final StorageSharedKeyCredential CREDENTIAL = new StorageSharedKeyCredential("account", KEY);

    private static AccountSasSignatureValues validValues() {
        return new AccountSasSignatureValues(EXPIRY, AccountSasPermission.parse("rwdl"),
            new AccountSasService().setBlobAccess(true).setQueueAccess(true),
            new AccountSasResourceType().setService(true).setContainer(true).setObject(true)).setStartTime(START)
                .setProtocol(SasProtocol.HTTPS_HTTP)
                .setSasIpRange(new SasIpRange().setIpMin("1.1.1.1").setIpMax("2.2.2.2"));
    }

    private static Stream<Arguments> invalidFieldSupplier() {
        return Stream.of(Arguments.of("services", (Consumer<AccountSasSignatureValues>) v -> v.setServices("bq\n")),
            Arguments.of("resourceTypes", (Consumer<AccountSasSignatureValues>) v -> v.setResourceTypes("s\nco")),
            Arguments.of("sasIpRange",
                (Consumer<AccountSasSignatureValues>) v -> v.setSasIpRange(new SasIpRange().setIpMin("1.1.1.1\n"))),
            Arguments.of("sasIpRange", (Consumer<AccountSasSignatureValues>) v -> v
                .setSasIpRange(new SasIpRange().setIpMin("1.1.1.1").setIpMax("\n2.2.2.2"))));
    }

    @ParameterizedTest
    @MethodSource("invalidFieldSupplier")
    public void generateSasRejectsNewline(String fieldName, Consumer<AccountSasSignatureValues> mutator) {
        AccountSasSignatureValues values = validValues();
        mutator.accept(values);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
            () -> new AccountSasImplUtil(values, null).generateSas(CREDENTIAL, Context.NONE));
        assertTrue(e.getMessage().contains("'" + fieldName + "'"), e.getMessage());
    }

    @ParameterizedTest
    @MethodSource("invalidFieldSupplier")
    public void deprecatedGenerateSasQueryParametersRejectsNewline(String fieldName,
        Consumer<AccountSasSignatureValues> mutator) {
        AccountSasSignatureValues values = validValues();
        mutator.accept(values);

        IllegalArgumentException e
            = assertThrows(IllegalArgumentException.class, () -> values.generateSasQueryParameters(CREDENTIAL));
        assertTrue(e.getMessage().contains("'" + fieldName + "'"), e.getMessage());
    }

    @Test
    public void generateSasRejectsNewlineInEncryptionScope() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
            () -> new AccountSasImplUtil(validValues(), "scope\n").generateSas(CREDENTIAL, Context.NONE));
        assertTrue(e.getMessage().contains("'encryptionScope'"), e.getMessage());
    }

    @Test
    public void generateSasRejectsNewlineInAccountName() {
        StorageSharedKeyCredential credential = new StorageSharedKeyCredential("account\nother", KEY);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
            () -> new AccountSasImplUtil(validValues(), null).generateSas(credential, Context.NONE));
        assertTrue(e.getMessage().contains("'accountName'"), e.getMessage());

        e = assertThrows(IllegalArgumentException.class, () -> validValues().generateSasQueryParameters(credential));
        assertTrue(e.getMessage().contains("'accountName'"), e.getMessage());
    }

    @Test
    public void generateSasValidInputStringToSignUnchanged() {
        StringBuilder captured = new StringBuilder();
        String sas
            = new AccountSasImplUtil(validValues(), "scope").generateSas(CREDENTIAL, captured::append, Context.NONE);

        String expected = String.join("\n", "account", "rwdl", "bq", "sco", "2020-01-01T00:00:00Z",
            "2030-01-01T00:00:00Z", "1.1.1.1-2.2.2.2", "https,http", Constants.SAS_SERVICE_VERSION, "scope", "");
        assertEquals(expected, captured.toString());
        assertTrue(sas.contains("sig=" + Utility.urlEncode(CREDENTIAL.computeHmac256(expected))));
    }

    @Test
    public void deprecatedGenerateSasQueryParametersValidInputSignatureUnchanged() {
        AccountSasSignatureValues values = validValues();
        String signature = values.generateSasQueryParameters(CREDENTIAL).getSignature();

        String expected = String.join("\n", "account", "rwdl", "bq", "sco", "2020-01-01T00:00:00Z",
            "2030-01-01T00:00:00Z", "1.1.1.1-2.2.2.2", "https,http", "2020-10-02", "");
        assertEquals(CREDENTIAL.computeHmac256(expected), signature);
    }
}
