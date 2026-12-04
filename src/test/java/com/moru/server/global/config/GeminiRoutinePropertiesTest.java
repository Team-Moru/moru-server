package com.moru.server.global.config;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

class GeminiRoutinePropertiesTest {

    @Test
    void bindsDockerComposeEnvironmentVariables() {
        runner(Map.of(
                "GEMINI_ROUTINE_API_KEY", "test-key",
                "GEMINI_ROUTINE_MODEL", "gemini-test-primary",
                "GEMINI_ROUTINE_API_MODEL", "gemini-test-legacy"))
                .run(context -> assertThat(context.getBean(GeminiRoutineProperties.class))
                        .isEqualTo(new GeminiRoutineProperties("test-key", "gemini-test-primary")));
    }

    @Test
    void acceptsTheModelVariableUsedByExistingLocalEnvironments() {
        runner(Map.of("GEMINI_ROUTINE_API_KEY", "test-key",
                "GEMINI_ROUTINE_API_MODEL", "gemini-test-legacy"))
                .run(context -> assertThat(context.getBean(GeminiRoutineProperties.class))
                        .isEqualTo(new GeminiRoutineProperties("test-key", "gemini-test-legacy")));
    }

    @Test
    void defaultsToFlashLiteWhenNoModelVariableIsSet() {
        runner(Map.of("GEMINI_ROUTINE_API_KEY", "test-key"))
                .run(context -> assertThat(context.getBean(GeminiRoutineProperties.class))
                        .isEqualTo(new GeminiRoutineProperties("test-key", "gemini-3.5-flash-lite")));
    }

    private ApplicationContextRunner runner(Map<String, Object> variables) {
        return new ApplicationContextRunner()
                .withInitializer(context -> context.getEnvironment().getPropertySources()
                        .replace("systemEnvironment", new SystemEnvironmentPropertySource("systemEnvironment", variables)))
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withUserConfiguration(PropertiesConfig.class);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(GeminiRoutineProperties.class)
    static class PropertiesConfig {
    }
}
