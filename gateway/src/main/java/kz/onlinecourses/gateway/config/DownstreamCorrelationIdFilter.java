package kz.onlinecourses.gateway.config;

import kz.onlinecourses.common.logging.CorrelationIdFilter;
import org.springframework.cloud.gateway.server.mvc.filter.HttpHeadersFilter;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.function.ServerResponse;

@Component
public class DownstreamCorrelationIdFilter implements HttpHeadersFilter.ResponseHttpHeadersFilter {

    @Override
    public HttpHeaders apply(HttpHeaders downstreamHeaders, ServerResponse response) {
        HttpHeaders headers = new HttpHeaders();
        headers.putAll(downstreamHeaders);
        headers.remove(CorrelationIdFilter.HEADER);
        return headers;
    }
}
