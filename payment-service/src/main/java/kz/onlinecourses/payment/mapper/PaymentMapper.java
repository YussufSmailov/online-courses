package kz.onlinecourses.payment.mapper;

import kz.onlinecourses.payment.domain.Certificate;
import kz.onlinecourses.payment.domain.Payment;
import kz.onlinecourses.payment.web.dto.CertificateResponse;
import kz.onlinecourses.payment.web.dto.CertificateVerificationResponse;
import kz.onlinecourses.payment.web.dto.PageResponse;
import kz.onlinecourses.payment.web.dto.PaymentResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;
import org.springframework.data.domain.Page;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface PaymentMapper {

    PaymentResponse toResponse(Payment payment);

    CertificateResponse toCertificateResponse(Certificate certificate);

    @Mapping(target = "valid", constant = "true")
    CertificateVerificationResponse toVerification(Certificate certificate);

    default PageResponse<PaymentResponse> toPaymentPage(Page<Payment> page) {
        return new PageResponse<>(
                page.getContent().stream().map(this::toResponse).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }

    default PageResponse<CertificateResponse> toCertificatePage(Page<Certificate> page) {
        return new PageResponse<>(
                page.getContent().stream().map(this::toCertificateResponse).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }
}
