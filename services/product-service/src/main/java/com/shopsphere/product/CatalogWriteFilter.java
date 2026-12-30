package com.shopsphere.product;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Component
@Profile("dev")
class CatalogWriteFilter extends OncePerRequestFilter {
    private final byte[] token;

    private final ObjectMapper mapper;

    CatalogWriteFilter(@Value("${catalog.write-token}") String token, ObjectMapper mapper) {
        this.mapper = mapper;
        if (token.isBlank() || token.length() < 32) {
            throw new IllegalStateException("Set CATALOG_WRITE_TOKEN in the local environment (at least 32 characters)");
        }
        this.token = token.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        if ("POST".equals(request.getMethod())) {
            String header = request.getHeader("Authorization");
            if (header == null || !header.regionMatches(true, 0, "Bearer ", 0, 7)
                    || !MessageDigest.isEqual(token, header.substring(7).getBytes(StandardCharsets.UTF_8))) {
                response.setHeader("WWW-Authenticate", "Bearer");
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
                mapper.writeValue(response.getOutputStream(), CatalogProblems.create(request,
                        HttpStatus.UNAUTHORIZED, "authentication-required", "A valid bearer token is required."));
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
