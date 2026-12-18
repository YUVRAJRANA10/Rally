package com.rally.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class DevEnvImportConfigTest {

    @Configuration
    static class EmptyConfig {
    }

    @Test
    @DisplayName("Dev profile loads application-dev.yml cleanly and resolves placeholders from imported .env properties")
    void devProfileSupportsOptionalDotEnvImport(@TempDir Path tempDir) throws Exception {
        Path envFile = tempDir.resolve(".env");
        Files.writeString(envFile, """
                LIVEKIT_URL=wss://rally-test.livekit.cloud
                LIVEKIT_API_KEY=API_TEST_KEY
                LIVEKIT_API_SECRET=SECRET_TEST_VALUE
                """);

        String tempImport = "optional:file:" + envFile.toAbsolutePath().toString().replace("\\", "/") + "[.properties]";

        try (ConfigurableApplicationContext ctx = new SpringApplicationBuilder(EmptyConfig.class)
                .web(WebApplicationType.NONE)
                .profiles("dev")
                .properties("spring.config.import=" + tempImport)
                .run()) {
            var env = ctx.getEnvironment();
            assertThat(env.getProperty("rally.livekit.url")).isEqualTo("wss://rally-test.livekit.cloud");
            assertThat(env.getProperty("rally.livekit.api-key")).isEqualTo("API_TEST_KEY");
            assertThat(env.getProperty("rally.livekit.api-secret")).isEqualTo("SECRET_TEST_VALUE");
        }
    }

    @Test
    @DisplayName("Dev profile loads application-dev.yml directly without overriding spring.config.import")
    void devProfileLoadsApplicationDevDirectly() {
        try (ConfigurableApplicationContext ctx = new SpringApplicationBuilder(EmptyConfig.class)
                .web(WebApplicationType.NONE)
                .profiles("dev")
                .run()) {
            var env = ctx.getEnvironment();
            assertThat(env.getProperty("spring.datasource.url"))
                    .isEqualTo("jdbc:postgresql://localhost:5432/rally");
        }
    }
}
