package com.example.sis.persistence;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import java.util.Map;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.core.env.MapPropertySource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Test fixture only: product contexts use the canonical runtime; bootstrap remains separate for setup/assertions. */
public final class PostgresTestAccounts {
    private PostgresTestAccounts() { }
    public static SpringApplicationBuilder application(Class<?>... sources) {
        String password=System.getenv("SIS_APP_RUNTIME_PASSWORD");assertNotNull(password,"Runner must create the canonical runtime login");
        return new SpringApplicationBuilder(sources).initializers(context->context.getEnvironment().getPropertySources()
            .addFirst(new MapPropertySource("owned-fixture-runtime",Map.of("spring.datasource.username","sis_app_runtime","spring.datasource.password",password))));
    }
    public static JdbcClient bootstrapJdbc(String url) {
        return JdbcClient.create(new DriverManagerDataSource(url,System.getenv("SPRING_DATASOURCE_USERNAME"),System.getenv("SPRING_DATASOURCE_PASSWORD")));
    }
}
