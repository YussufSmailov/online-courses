package kz.onlinecourses.common.logging;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.annotation.ImportCandidates;
import org.springframework.boot.test.context.runner.ReactiveWebApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.web.servlet.FilterRegistrationBean;

class CorrelationIdAutoConfigurationTest {

    private final WebApplicationContextRunner servletRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(CorrelationIdAutoConfiguration.class));

    @Test
    void isListedInAutoConfigurationImports() {
        Iterable<String> candidates = ImportCandidates.load(AutoConfiguration.class, getClass().getClassLoader());
        assertThat(candidates).contains(CorrelationIdAutoConfiguration.class.getName());
    }

    @Test
    void servletApp_getsFilter() {
        servletRunner.run(context -> assertThat(context)
                .hasBean(CorrelationIdAutoConfiguration.FILTER_BEAN_NAME)
                .getBean(CorrelationIdAutoConfiguration.FILTER_BEAN_NAME, FilterRegistrationBean.class)
                .extracting(FilterRegistrationBean::getFilter)
                .isInstanceOf(CorrelationIdFilter.class));
    }

    @Test
    void serviceWithOwnFilterBean_keepsItsOwn() {
        servletRunner.withBean(CorrelationIdAutoConfiguration.FILTER_BEAN_NAME, String.class, () -> "own")
                .run(context -> assertThat(context.getBean(CorrelationIdAutoConfiguration.FILTER_BEAN_NAME))
                        .isEqualTo("own"));
    }

    @Test
    void reactiveApp_getsNothing() {
        new ReactiveWebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(CorrelationIdAutoConfiguration.class))
                .run(context -> assertThat(context).doesNotHaveBean(CorrelationIdAutoConfiguration.FILTER_BEAN_NAME));
    }
}
