package kz.onlinecourses.payment.web;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import kz.onlinecourses.common.security.CurrentUser;
import kz.onlinecourses.payment.application.CertificateService;
import kz.onlinecourses.payment.mapper.PaymentMapper;
import kz.onlinecourses.payment.web.dto.CertificateResponse;
import kz.onlinecourses.payment.web.dto.CertificateVerificationResponse;
import kz.onlinecourses.payment.web.dto.PageResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(CertificateController.BASE_PATH)
public class CertificateController {

    static final String BASE_PATH = "/api/v1/certificates";
    static final String VERIFY_PATH = BASE_PATH + "/verify/*";

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "id");

    private final CertificateService certificateService;
    private final PaymentMapper mapper;
    private final CurrentUser currentUser;

    public CertificateController(CertificateService certificateService, PaymentMapper mapper, CurrentUser currentUser) {
        this.certificateService = certificateService;
        this.mapper = mapper;
        this.currentUser = currentUser;
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('STUDENT')")
    public PageResponse<CertificateResponse> my(@RequestParam(defaultValue = "0") @PositiveOrZero int page,
                                                @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return mapper.toCertificatePage(
                certificateService.findMy(currentUser.id(), PageRequest.of(page, size, NEWEST_FIRST)));
    }

    @GetMapping("/{id}")
    public CertificateResponse get(@PathVariable @Positive Long id) {
        return mapper.toCertificateResponse(certificateService.get(id));
    }

    @GetMapping("/verify/{number}")
    @SecurityRequirements
    public CertificateVerificationResponse verify(
            @PathVariable @Pattern(regexp = "OC-\\d{4}-\\d{6,}", message = "must look like OC-2026-000001") String number) {
        return mapper.toVerification(certificateService.verify(number));
    }
}
