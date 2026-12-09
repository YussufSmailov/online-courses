package kz.onlinecourses.common.error;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration;
import org.springframework.boot.context.annotation.ImportCandidates;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ReactiveWebApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

class ErrorHandlingAutoConfigurationTest {

    private final WebApplicationContextRunner servletRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ErrorHandlingAutoConfiguration.class));

    @Test
    void isListedInAutoConfigurationImports() {
        Iterable<String> candidates = ImportCandidates.load(AutoConfiguration.class, getClass().getClassLoader());
        assertThat(candidates).contains(ErrorHandlingAutoConfiguration.class.getName());
    }

    @Test
    void servletApp_getsAllHandlers() {
        servletRunner.run(context -> assertThat(context)
                .hasSingleBean(GlobalExceptionHandler.class)
                .hasSingleBean(DataAccessExceptionHandler.class)
                .hasSingleBean(SecurityExceptionHandler.class));
    }

    @Test
    void reactiveApp_likeGateway_getsNothing() {
        new ReactiveWebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(ErrorHandlingAutoConfiguration.class))
                .run(context -> assertThat(context)
                        .doesNotHaveBean(GlobalExceptionHandler.class)
                        .doesNotHaveBean(DataAccessExceptionHandler.class)
                        .doesNotHaveBean(SecurityExceptionHandler.class));
    }

    @Test
    void withoutSpringSecurity_noSecurityHandler() {
        servletRunner.withClassLoader(new FilteredClassLoader(AccessDeniedException.class))
                .run(context -> assertThat(context)
                        .hasSingleBean(GlobalExceptionHandler.class)
                        .doesNotHaveBean(SecurityExceptionHandler.class));
    }

    @Test
    void bootsOwnProblemDetailsHandler_backsOff() {
        servletRunner.withConfiguration(AutoConfigurations.of(WebMvcAutoConfiguration.class))
                .withPropertyValues("spring.mvc.problemdetails.enabled=true")
                .run(context -> assertThat(context)
                        .hasSingleBean(ResponseEntityExceptionHandler.class)
                        .hasSingleBean(GlobalExceptionHandler.class));
    }
}
