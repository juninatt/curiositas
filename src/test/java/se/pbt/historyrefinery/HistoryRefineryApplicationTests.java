package se.pbt.historyrefinery;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.Environment;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies that the full application starts against a real database, catching wiring and
 * configuration errors early.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "refinery.admin.password=test-password")
class HistoryRefineryApplicationTests {

    @Autowired
    private Environment environment;

    /** Fails if the Spring context cannot start. */
    @Test
    void contextLoads() {
    }

    /**
     * Checks that the settings in application.yaml take effect. A setting indented under the
     * wrong parent is silently ignored, and the application still starts without it.
     */
    @Test
    void appliesConfiguration() {
        assertThat(environment.getProperty("spring.jpa.open-in-view")).isEqualTo("false");
        assertThat(environment.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("validate");
        assertThat(environment.getProperty("refinery.release"))
                .as("filled in from pom.xml by the build")
                .matches("\\d+\\.\\d+\\.\\d+.*");
    }

    /**
     * Checks that no setting still uses the old prefix "curiositas.", which the application no
     * longer reads, so a forgotten one would be ignored without a warning.
     */
    @Test
    void usesNoSettingsWithOldName() {
        List<String> oldSettings = ((ConfigurableEnvironment) environment).getPropertySources().stream()
                .filter(EnumerablePropertySource.class::isInstance)
                .flatMap(source -> Arrays.stream(((EnumerablePropertySource<?>) source).getPropertyNames()))
                .filter(name -> name.startsWith("curiositas."))
                .toList();

        assertThat(oldSettings).isEmpty();
    }
}
