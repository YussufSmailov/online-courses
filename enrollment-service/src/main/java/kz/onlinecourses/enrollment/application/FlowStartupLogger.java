package kz.onlinecourses.enrollment.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
class FlowStartupLogger {

    private static final Logger log = LoggerFactory.getLogger(FlowStartupLogger.class);

    private final EnrollmentFlowProperties flow;
    private final SeatReservedHandler handler;

    FlowStartupLogger(EnrollmentFlowProperties flow, SeatReservedHandler handler) {
        this.flow = flow;
        this.handler = handler;
    }

    @EventListener(ApplicationReadyEvent.class)
    void logFlow() {
        log.info("Enrollment flow: payment step {} -> {}",
                flow.paymentStepEnabled() ? "ON" : "OFF", handler.getClass().getSimpleName());
    }
}
