package com.shopsphere.product;

import jakarta.servlet.http.HttpServletRequest;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Comparator;

@RestControllerAdvice
@Order(-1) // Handle Catalog errors before Boot's default ProblemDetail advice.
class CatalogExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(CatalogExceptionHandler.class);

    record InvalidField(String field, String message) {}

    @ExceptionHandler(UnknownCategoryException.class)
    ProblemDetail unknownCategory(HttpServletRequest request) {
        return CatalogProblems.create(request, HttpStatus.BAD_REQUEST,
                "unknown-category", "Choose an existing category ID.");
    }

    @ExceptionHandler(ProductNotFoundException.class)
    ProblemDetail productNotFound(HttpServletRequest request) {
        return CatalogProblems.create(request, HttpStatus.NOT_FOUND,
                "product-not-found", "No product exists with the requested ID.");
    }

    @ExceptionHandler
    ProblemDetail validation(MethodArgumentNotValidException failure, HttpServletRequest request) {
        var errors = failure.getBindingResult().getFieldErrors().stream()
                .map(error -> new InvalidField(error.getField(),
                        error.isBindingFailure() ? "Invalid field format" : error.getDefaultMessage()))
                .sorted(Comparator.comparing(InvalidField::field).thenComparing(InvalidField::message))
                .toList();
        ProblemDetail problem = CatalogProblems.create(request, HttpStatus.BAD_REQUEST,
                "validation-failed", "Correct the invalid fields and submit the request again.");
        problem.setProperty("errors", errors);
        return problem;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail unreadable(HttpServletRequest request) {
        return CatalogProblems.create(request, HttpStatus.BAD_REQUEST,
                "unreadable-body", "Provide a JSON object with the expected field types.");
    }

    @ExceptionHandler
    ProblemDetail integrity(DataIntegrityViolationException failure, HttpServletRequest request) {
        if (failure.getCause() instanceof ConstraintViolationException violation
                && "23505".equals(violation.getSQLState())
                && "products_sku_key".equals(violation.getConstraintName())) {
            return CatalogProblems.create(request, HttpStatus.CONFLICT,
                    "duplicate-sku", "A product with this SKU already exists.");
        }
        log.error("Unexpected catalog integrity failure", failure);
        return CatalogProblems.create(request, HttpStatus.INTERNAL_SERVER_ERROR,
                "storage-error", "The product could not be saved.");
    }
}
