package com.shopsphere.product;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

import java.net.URI;

final class CatalogProblems {
    private CatalogProblems() {}

    static ProblemDetail create(HttpServletRequest request, HttpStatus status, String code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("urn:shopsphere:catalog:" + code));
        problem.setInstance(URI.create(request.getRequestURI()));
        return problem;
    }
}
