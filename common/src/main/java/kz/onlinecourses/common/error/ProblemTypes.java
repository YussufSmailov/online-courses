package kz.onlinecourses.common.error;

import java.net.URI;

/**
 * Values of the ProblemDetail {@code type} field. A stable, machine-readable error id:
 * clients branch on it instead of parsing {@code detail}. URNs, not links: nothing to host.
 */
public final class ProblemTypes {

    public static final URI VALIDATION = URI.create("urn:problem-type:validation-error");
    public static final URI NOT_FOUND = URI.create("urn:problem-type:not-found");
    public static final URI CONFLICT = URI.create("urn:problem-type:conflict");
    public static final URI BUSINESS_RULE = URI.create("urn:problem-type:business-rule-violation");
    public static final URI FORBIDDEN = URI.create("urn:problem-type:forbidden");
    public static final URI CONCURRENT_UPDATE = URI.create("urn:problem-type:concurrent-update");
    public static final URI DATA_INTEGRITY = URI.create("urn:problem-type:data-integrity-violation");
    public static final URI INTERNAL = URI.create("urn:problem-type:internal-error");

    private ProblemTypes() {
    }
}
