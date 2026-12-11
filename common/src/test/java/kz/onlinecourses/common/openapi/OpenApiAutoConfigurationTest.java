package kz.onlinecourses.common.openapi;

import static org.assertj.core.api.Assertions.assertThat;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class OpenApiAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OpenApiAutoConfiguration.class));

    @Test
    void addsBearerSchemeAndGlobalRequirement() {
        runner.withPropertyValues("spring.application.name=course-service").run(context -> {
            OpenAPI openApi = context.getBean(OpenAPI.class);

            assertThat(openApi.getInfo().getTitle()).isEqualTo("course-service");
            SecurityScheme scheme = openApi.getComponents().getSecuritySchemes()
                    .get(OpenApiAutoConfiguration.BEARER_AUTH);
            assertThat(scheme.getType()).isEqualTo(SecurityScheme.Type.HTTP);
            assertThat(scheme.getScheme()).isEqualTo("bearer");
            assertThat(scheme.getBearerFormat()).isEqualTo("JWT");
            assertThat(openApi.getSecurity()).singleElement()
                    .satisfies(requirement -> assertThat(requirement)
                            .containsKey(OpenApiAutoConfiguration.BEARER_AUTH));
        });
    }

    @Test
    void notCreatedWithoutSpringdocOnClasspath() {
        runner.withClassLoader(new FilteredClassLoader(OpenAPI.class))
                .run(context -> assertThat(context).doesNotHaveBean(OpenAPI.class));
    }

    @Test
    void serviceCanProvideItsOwnOpenApi() {
        runner.withUserConfiguration(CustomOpenApi.class)
                .run(context -> assertThat(context.getBean(OpenAPI.class).getInfo()).isNull());
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomOpenApi {

        @Bean
        OpenAPI customOpenApi() {
            return new OpenAPI();
        }
    }
}
