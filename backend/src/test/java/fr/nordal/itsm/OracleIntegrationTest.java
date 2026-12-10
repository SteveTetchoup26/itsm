package fr.nordal.itsm;

import fr.nordal.itsm.security.TestIdentityProvider;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import oracle.jdbc.OracleDriver;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.SimpleDriverDataSource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.oracle.OracleContainer;
import org.testcontainers.utility.MountableFile;

/**
 * Base of every integration test: the whole application against a disposable Oracle 26ai, with
 * the same two accounts as every other environment (the init script of deploy/compose creates
 * ITSM_OWNER and ITSM_APP), and tokens from {@link TestIdentityProvider}.
 *
 * <p>One container for the whole run: started on first use, stopped by Testcontainers when the
 * JVM exits. Subclasses must not change the configuration (no extra properties, no mocks):
 * identical configurations share one Spring context, so the application also starts only once.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
public abstract class OracleIntegrationTest {

    // Throwaway credentials, only valid inside the test container.
    private static final String OWNER_PASSWORD = "TestOwner2026";
    private static final String APP_PASSWORD = "TestApp2026";

    // Same image as the local environment, read from the Compose file: a single place to change,
    // and the one Dependabot updates.
    private static final OracleContainer ORACLE = new OracleContainer(oracleImageOfCompose())
            .withEnv("ITSM_OWNER_PASSWORD", OWNER_PASSWORD)
            .withEnv("ITSM_APP_PASSWORD", APP_PASSWORD)
            .withCopyFileToContainer(
                    MountableFile.forHostPath("../deploy/compose/oracle/initdb/01-create-itsm-accounts.sh", 0755),
                    "/container-entrypoint-initdb.d/01-create-itsm-accounts.sh");

    static {
        ORACLE.start();
    }

    // Fills the variables read by application.yaml: the rest of the configuration is the real one.
    @DynamicPropertySource
    static void environment(DynamicPropertyRegistry registry) {
        registry.add("ITSM_DB_URL", ORACLE::getJdbcUrl);
        registry.add("ITSM_OWNER_PASSWORD", () -> OWNER_PASSWORD);
        registry.add("ITSM_APP_PASSWORD", () -> APP_PASSWORD);
        TestIdentityProvider.register(registry);
    }

    /**
     * Connection as the schema owner, for test data the application account may not write. A
     * test that changes data restores it: the database is shared by every integration test.
     */
    protected static JdbcClient ownerJdbcClient() {
        return JdbcClient.create(
                new SimpleDriverDataSource(new OracleDriver(), ORACLE.getJdbcUrl(), "ITSM_OWNER", OWNER_PASSWORD));
    }

    private static String oracleImageOfCompose() {
        try {
            String compose = Files.readString(Path.of("../deploy/compose/docker-compose.yml"));
            Matcher image = Pattern.compile("(?m)^\\s*image:\\s*(gvenzl/oracle-free:\\S+)")
                    .matcher(compose);
            if (!image.find()) {
                throw new IllegalStateException("No gvenzl/oracle-free image in deploy/compose/docker-compose.yml");
            }
            return image.group(1);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
