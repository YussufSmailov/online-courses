package kz.onlinecourses.common.logging;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.MDC;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

@ExtendWith(OutputCaptureExtension.class)
class CorrelationIdFilterTest {

    private final CorrelationIdFilter filter = new CorrelationIdFilter();
    private final AtomicReference<String> mdcInside = new AtomicReference<>();
    private final AtomicReference<HttpServletRequest> requestInside = new AtomicReference<>();

    private MockHttpServletResponse run(MockHttpServletRequest request) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain() {
            @Override
            public void doFilter(jakarta.servlet.ServletRequest req, jakarta.servlet.ServletResponse res) {
                mdcInside.set(MDC.get(CorrelationIdFilter.MDC_KEY));
                requestInside.set((HttpServletRequest) req);
            }
        });
        return response;
    }

    @Test
    void keepsIncomingId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(CorrelationIdFilter.HEADER, "demo-123");

        MockHttpServletResponse response = run(request);

        assertThat(response.getHeader(CorrelationIdFilter.HEADER)).isEqualTo("demo-123");
        assertThat(mdcInside.get()).isEqualTo("demo-123");
        assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isNull();
    }

    @Test
    void createsIdWhenMissing_andPutsItIntoTheRequest() throws Exception {
        MockHttpServletResponse response = run(new MockHttpServletRequest());

        String id = response.getHeader(CorrelationIdFilter.HEADER);
        assertThat(id).isNotBlank();
        assertThat(mdcInside.get()).isEqualTo(id);
        assertThat(requestInside.get().getHeader("x-correlation-id")).isEqualTo(id);
        assertThat(Collections.list(requestInside.get().getHeaderNames())).containsOnlyOnce(CorrelationIdFilter.HEADER);
        assertThat(Collections.list(requestInside.get().getHeaders(CorrelationIdFilter.HEADER))).containsExactly(id);
    }

    @Test
    void replacesUnsafeId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(CorrelationIdFilter.HEADER, "bad value\nwith newline");

        MockHttpServletResponse response = run(request);

        String id = response.getHeader(CorrelationIdFilter.HEADER);
        assertThat(id).isNotEqualTo("bad value\nwith newline").matches("[A-Za-z0-9._-]{1,64}");
        assertThat(requestInside.get().getHeader(CorrelationIdFilter.HEADER)).isEqualTo(id);
    }

    @Test
    void logsOneLineWithMethodPathStatusAndTime(CapturedOutput output) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/courses/1");

        run(request);

        assertThat(output.getOut()).containsPattern("GET /api/v1/courses/1 -> 200 \\(\\d+ ms\\)");
    }

    @Test
    void doesNotLogActuatorRequests(CapturedOutput output) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/health");

        run(request);

        assertThat(output.getOut()).doesNotContain("/actuator/health");
    }
}
