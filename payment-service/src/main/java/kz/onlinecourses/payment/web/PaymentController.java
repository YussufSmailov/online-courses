package kz.onlinecourses.payment.web;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.List;
import kz.onlinecourses.common.security.CurrentUser;
import kz.onlinecourses.payment.application.PaymentService;
import kz.onlinecourses.payment.domain.PaymentStatus;
import kz.onlinecourses.payment.mapper.PaymentMapper;
import kz.onlinecourses.payment.web.dto.PageResponse;
import kz.onlinecourses.payment.web.dto.PaymentResponse;
import kz.onlinecourses.payment.web.dto.PaymentStatusHistoryResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(PaymentController.BASE_PATH)
public class PaymentController {

    static final String BASE_PATH = "/api/v1/payments";

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "id");

    private final PaymentService paymentService;
    private final PaymentMapper mapper;
    private final CurrentUser currentUser;

    public PaymentController(PaymentService paymentService, PaymentMapper mapper, CurrentUser currentUser) {
        this.paymentService = paymentService;
        this.mapper = mapper;
        this.currentUser = currentUser;
    }

    @GetMapping("/{id}")
    public PaymentResponse get(@PathVariable @Positive Long id) {
        return mapper.toResponse(paymentService.get(id));
    }

    @GetMapping("/{id}/history")
    public List<PaymentStatusHistoryResponse> history(@PathVariable @Positive Long id) {
        return mapper.toHistoryResponses(paymentService.history(id));
    }

    @GetMapping("/enrollment/{enrollmentId}")
    public PaymentResponse byEnrollment(@PathVariable @Positive Long enrollmentId) {
        return mapper.toResponse(paymentService.getByEnrollment(enrollmentId));
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('STUDENT')")
    public PageResponse<PaymentResponse> my(@RequestParam(defaultValue = "0") @PositiveOrZero int page,
                                            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return mapper.toPaymentPage(paymentService.findMy(currentUser.id(), PageRequest.of(page, size, NEWEST_FIRST)));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public PageResponse<PaymentResponse> search(@RequestParam(required = false) PaymentStatus status,
                                                @RequestParam(defaultValue = "0") @PositiveOrZero int page,
                                                @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return mapper.toPaymentPage(paymentService.search(status, PageRequest.of(page, size, NEWEST_FIRST)));
    }
}
