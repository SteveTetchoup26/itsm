package fr.nordal.itsm.system;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.nordal.itsm.OracleIntegrationTest;
import fr.nordal.itsm.system.SystemInfo.DatabaseStatus;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.info.BuildProperties;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.client.RestClient;

/** System information and probes, over HTTP, against Oracle. */
class SystemInfoIT extends OracleIntegrationTest {

    @LocalServerPort
    int port;

    @Autowired
    Flyway flyway;

    @Autowired
    BuildProperties buildProperties;

    @Autowired
    JdbcClient applicationJdbcClient;

    @Test
    void system_info_reports_the_migrated_schema_over_http() {
        var info = RestClient.create("http://localhost:" + port)
                .get()
                .uri("/api/v1/system/info")
                .retrieve()
                .body(SystemInfo.class);

        String latestMigration = flyway.info().current().getVersion().getVersion();
        assertThat(info)
                .isEqualTo(new SystemInfo("ITSM", buildProperties.getVersion(), latestMigration, DatabaseStatus.UP));
    }

    @Test
    void readiness_probe_needs_no_token() {
        // Compose health checks and the deployment job call it without a user (I1-03).
        var status = RestClient.create("http://localhost:" + port)
                .get()
                .uri("/actuator/health/readiness")
                .retrieve()
                .toBodilessEntity()
                .getStatusCode();

        assertThat(status.value()).isEqualTo(200);
    }

    @Test
    void application_account_cannot_modify_reference_data() {
        var update = applicationJdbcClient.sql("UPDATE APP_INFO SET INFO_VALUE = 'changed'");

        // Only the database call is inside the lambda: the expected exception can come from nowhere else.
        assertThatThrownBy(update::update)
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ORA-41900");
    }
}
