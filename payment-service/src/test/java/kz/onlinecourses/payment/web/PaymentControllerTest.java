package kz.onlinecourses.payment.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import kz.onlinecourses.common.error.ErrorHandlingAutoConfiguration;
import kz.onlinecourses.common.error.ForbiddenOperationException;
import kz.onlinecourses.common.error.NotFoundException;
import kz.onlinecourses.common.security.JwtSecurityAutoConfiguration;
import kz.onlinecourses.payment.application.PaymentService;
import kz.onlinecourses.payment.domain.Payment;
import kz.onlinecourses.payment.domain.PaymentStatus;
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
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = PaymentController.class,
        properties = "security.jwt.secret=test-secret-for-web-mvc-tests-only-0123456789")
@Import({PaymentMapperImpl.class, PaymentSecurityConfig.class})
@ImportAutoConfiguration({JwtSecurityAutoConfiguration.class, ErrorHandlingAutoConfiguration.class})
class PaymentControllerTest {

    private static final Long STUDENT_ID = 1L;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private PaymentService paymentService;

    private static JwtRequestPostProcessor user(Long id, String role) {
        return jwt().jwt(token -> token.subject(String.valueOf(id)))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private static Payment storedPayment(Long id) {
        Payment payment = Payment.failed(10L, STUDENT_ID, new BigDecimal("25000"), "CARD", "Card declined");
        ReflectionTestUtils.setField(payment, "id", id);
        return payment;
    }

    @Test
    void ownerGetsThePayment() throws Exception {
        when(paymentService.get(7L)).thenReturn(storedPayment(7L));

        mvc.perform(get("/api/v1/payments/7").with(user(STUDENT_ID, "STUDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.enrollmentId").value(10))
                .andExpect(jsonPath("$.amount").value(25000.00))
                .andExpect(jsonPath("$.currency").value("KZT"))
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.failureReason").value("Card declined"));
    }

    @Test
    void withoutTokenIs401() throws Exception {
        mvc.perform(get("/api/v1/payments/7"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
        verifyNoInteractions(paymentService);
    }

    @Test
    void otherStudentIs403() throws Exception {
        when(paymentService.get(7L)).thenThrow(new ForbiddenOperationException("Only the student who paid"));

        mvc.perform(get("/api/v1/payments/7").with(user(2L, "STUDENT")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void unknownPaymentIs404() throws Exception {
        when(paymentService.get(99L)).thenThrow(NotFoundException.of("Payment", 99L));

        mvc.perform(get("/api/v1/payments/99").with(user(STUDENT_ID, "STUDENT")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void paymentOfAnEnrollment() throws Exception {
        when(paymentService.getByEnrollment(10L)).thenReturn(storedPayment(7L));

        mvc.perform(get("/api/v1/payments/enrollment/10").with(user(STUDENT_ID, "STUDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7));
    }

    @Test
    void myPaymentsUseTheIdFromTheToken() throws Exception {
        when(paymentService.findMy(eq(STUDENT_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(storedPayment(7L)), PageRequest.of(0, 20), 1));

        mvc.perform(get("/api/v1/payments/my").with(user(STUDENT_ID, "STUDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(7))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void adminSearchesByStatus() throws Exception {
        when(paymentService.search(eq(PaymentStatus.FAILED), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(storedPayment(7L)), PageRequest.of(0, 20), 1));

        mvc.perform(get("/api/v1/payments").param("status", "FAILED").with(user(3L, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value("FAILED"));
    }

    @Test
    void adminSearchWithoutFilter() throws Exception {
        when(paymentService.search(isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        mvc.perform(get("/api/v1/payments").with(user(3L, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void studentCannotSearchAllPayments() throws Exception {
        mvc.perform(get("/api/v1/payments").with(user(STUDENT_ID, "STUDENT")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(paymentService);
    }

    @Test
    void unknownStatusIs400() throws Exception {
        mvc.perform(get("/api/v1/payments").param("status", "LOST").with(user(3L, "ADMIN")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(paymentService);
    }

    @Test
    void pageSizeAboveHundredIs400() throws Exception {
        mvc.perform(get("/api/v1/payments/my").param("size", "500").with(user(STUDENT_ID, "STUDENT")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(paymentService);
    }

    @Test
    void ownerGetsTheHistoryOldestFirst() throws Exception {
        when(paymentService.history(7L)).thenReturn(storedPayment(7L).getHistory());

        mvc.perform(get("/api/v1/payments/7/history").with(user(STUDENT_ID, "STUDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].status").value("PENDING"))
                .andExpect(jsonPath("$[0].changedAt").exists())
                .andExpect(jsonPath("$[1].status").value("FAILED"))
                .andExpect(jsonPath("$[1].reason").value("Card declined"));
    }

    @Test
    void historyWithoutTokenIs401() throws Exception {
        mvc.perform(get("/api/v1/payments/7/history"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(paymentService);
    }

    @Test
    void historyOfSomeoneElsesPaymentIs403() throws Exception {
        when(paymentService.history(7L)).thenThrow(new ForbiddenOperationException("Only the student who paid"));

        mvc.perform(get("/api/v1/payments/7/history").with(user(2L, "STUDENT")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void historyOfUnknownPaymentIs404() throws Exception {
        when(paymentService.history(99L)).thenThrow(NotFoundException.of("Payment", 99L));

        mvc.perform(get("/api/v1/payments/99/history").with(user(STUDENT_ID, "STUDENT")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void adminGetsAnyHistory() throws Exception {
        when(paymentService.history(7L)).thenReturn(storedPayment(7L).getHistory());

        mvc.perform(get("/api/v1/payments/7/history").with(user(3L, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }
}
