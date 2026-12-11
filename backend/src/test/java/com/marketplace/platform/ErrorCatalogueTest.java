package com.marketplace.platform;

import static org.assertj.core.api.Assertions.assertThat;

import com.marketplace.platform.error.ErrorCodes;
import java.io.IOException;
import java.nio.file.Files;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** RULE-101: a code may only be used if the approved catalogue documents it. */
@Tag("feature-001")
class ErrorCatalogueTest {

    @Test
    @DisplayName("AC-002: every emitted error code is documented in contracts/error-codes.md")
    void everyCodeIsDocumented() throws IOException {
        String catalogue = Files.readString(RepositoryFiles.resolve("specifications/contracts/error-codes.md"));

        assertThat(ErrorCodes.values())
                .as("no code may be emitted that clients cannot look up")
                .allSatisfy(code -> assertThat(catalogue)
                        .as("code %s", code.code())
                        .contains("`" + code.code() + "`"));
    }
}
