package tl.elisensa.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * The test database as a bean of the test's Spring context: it lives exactly as long as the (cached) context, so the
 * Flowable job executors never poll a database that a finished test class already stopped (that printed connection
 * errors and kept the JVM alive at the end of a run).
 */
@TestConfiguration(proxyBeanMethods = false)
public class Postgres {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer(DockerImageName.parse("postgis/postgis:16-3.4-alpine").asCompatibleSubstituteFor("postgres"))
                .withDatabaseName("elisensa");
    }
}
