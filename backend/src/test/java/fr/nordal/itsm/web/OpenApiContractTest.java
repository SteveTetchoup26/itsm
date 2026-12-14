package fr.nordal.itsm.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import fr.nordal.itsm.ticket.application.OpenTicketService;
import fr.nordal.itsm.ticket.domain.TicketRepository;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * Writes the OpenAPI contract of the whole application to api/openapi.json (ADR-008). The file is
 * versioned: the CI fails when it differs from what the code generates (contract not committed),
 * and reports incompatible changes against main. The database is not needed: its auto-configuration
 * (JDBC, Flyway, JPA) is left out and the beans that use it are replaced by mocks, so that
 * "./mvnw test" regenerates the contract without Docker.
 */
@SpringBootTest(
        properties = {
            "ITSM_API_DOCS_ENABLED=true",
            "spring.autoconfigure.exclude="
                    + "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,"
                    + "org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration,"
                    + "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration,"
                    + "org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration",
            // Without a database there is no "db" health contributor for the readiness group.
            "management.endpoint.health.group.readiness.include=readinessState"
        })
@AutoConfigureMockMvc
class OpenApiContractTest {

    static final Path CONTRACT = Path.of("../api/openapi.json");

    @MockitoBean
    JdbcClient jdbcClient;

    // Replaces the JPA adapter, which needs the repositories left out above.
    @MockitoBean
    TicketRepository ticketRepository;

    // Needs a transaction manager, which comes with the data source left out above.
    @MockitoBean
    OpenTicketService openTicketService;

    @Autowired
    MockMvcTester mvc;

    @Test
    void writes_the_contract_of_the_api() throws IOException {
        var response = mvc.get().uri("/v3/api-docs").exchange();
        assertThat(response).hasStatus(HttpStatus.OK);

        String contract = response.getResponse()
                        .getContentAsString(StandardCharsets.UTF_8)
                        .strip() + "\n";
        assertThat(contract).contains("\"/api/v1/me\"", "\"/api/v1/system/info\"");
        assertEveryReferenceResolves(contract);
        Files.writeString(CONTRACT, contract);
    }

    // A $ref to a schema missing from the contract makes the file unusable by every tool.
    private static void assertEveryReferenceResolves(String contract) {
        Map<String, Object> schemas = JsonPath.read(contract, "$.components.schemas");
        List<String> references = JsonPath.read(contract, "$..['$ref']");
        assertThat(references)
                .isNotEmpty()
                .allSatisfy(reference ->
                        assertThat(schemas).containsKey(reference.substring("#/components/schemas/".length())));
    }
}
