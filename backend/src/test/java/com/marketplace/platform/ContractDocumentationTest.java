package com.marketplace.platform;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** AC-007: every implemented endpoint must exist in the approved REST contract. */
@Tag("feature-001")
class ContractDocumentationTest extends AbstractIntegrationTest {

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @Test
    @DisplayName("AC-007: every implemented /api/v1 endpoint is documented in contracts/api-v1.md")
    void implementedEndpoints_areDocumented() throws IOException {
        String contract = Files.readString(RepositoryFiles.resolve("specifications/contracts/api-v1.md"));

        Set<String> implemented = new TreeSet<>();
        handlerMapping.getHandlerMethods().forEach((info, method) -> info.getPatternValues().stream()
                .filter(path -> path.startsWith("/api/v1/"))
                .map(path -> path.substring("/api/v1".length()))
                .filter(path -> !path.startsWith("/test"))
                .forEach(implemented::add));

        assertThat(implemented).as("the platform exposes at least the health endpoint").isNotEmpty();
        assertThat(implemented)
                .as("every implemented endpoint must be documented in the contract")
                .allSatisfy(path -> assertThat(contract).as("path %s", path).contains(path));
    }
}
