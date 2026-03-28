package spring.db.dbisolationlevel.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest
@ActiveProfiles(resolver = ProfileBasedActiveProfilesResolver.class)
@EnabledIfSystemProperty(named = "it.profile", matches = "local-(postgres|mysql)-(repro|perf)")
public @interface ScenarioIntegrationTest {
}
