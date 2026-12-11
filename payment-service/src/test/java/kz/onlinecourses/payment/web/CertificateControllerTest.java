package kz.onlinecourses.payment.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import kz.onlinecourses.common.error.ErrorHandlingAutoConfiguration;
import kz.onlinecourses.common.error.NotFoundException;
import kz.onlinecourses.common.security.JwtSecurityAutoConfiguration;
import kz.onlinecourses.payment.application.CertificateService;
import kz.onlinecourses.payment.domain.Certificate;
import kz.onlinecourses.payment.mapper.PaymentMapperImpl;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = CertificateController.class,
        properties = "security.jwt.secret=test-secret-for-web-mvc-tests-only-0123456789")
@Import({PaymentMapperImpl.class, PaymentSecurityConfig.class})
@ImportAutoConfiguration({JwtSecurityAutoConfiguration.class, ErrorHandlingAutoConfiguration.class})
class CertificateControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CertificateService certificateService;

    private static Certificate certificate() {
        return Certificate.issue(3L, 1L, 3L, Instant.parse("2026-11-20T18:00:01Z"));
    }

    @Test
    void verifyIsPublicAndHidesTheStudent() throws Exception {
        when(certificateService.verify("OC-2026-000003")).thenReturn(certificate());

        mvc.perform(get("/api/v1/certificates/verify/OC-2026-000003"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.number").value("OC-2026-000003"))
                .andExpect(jsonPath("$.courseId").value(3))
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.studentId").doesNotExist());
    }

    @Test
    void verifyUnknownNumberIs404() throws Exception {
        when(certificateService.verify("OC-2026-999999"))
                .thenThrow(new NotFoundException("Certificate OC-2026-999999 not found"));

        mvc.perform(get("/api/v1/certificates/verify/OC-2026-999999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void verifyMalformedNumberIs400() throws Exception {
        mvc.perform(get("/api/v1/certificates/verify/hello"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(certificateService);
    }

    @Test
    void myCertificatesNeedAToken() throws Exception {
        mvc.perform(get("/api/v1/certificates/my"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void myCertificates() throws Exception {
        when(certificateService.findMy(eq(1L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(certificate()), PageRequest.of(0, 20), 1));

        mvc.perform(get("/api/v1/certificates/my")
                        .with(jwt().jwt(token -> token.subject("1")).authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].number").value("OC-2026-000003"))
                .andExpect(jsonPath("$.content[0].studentId").value(1));
    }
}
