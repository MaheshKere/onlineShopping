package com.shopsphere.order;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;
import org.springframework.web.server.ResponseStatusException;

@Component
@Profile("postgres")
class Catalog {
    record Product(long id, String sku, BigDecimal price, String currency) {}
    private final RestClient client;

    Catalog(@Value("${catalog.url:http://127.0.0.1:8080}") String url) {
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(2));
        client = RestClient.builder().baseUrl(url).requestFactory(factory).build();
    }

    Product lookup(long id) {
        try {
            var p = client.get().uri("/api/products/{id}", id).retrieve().body(Product.class);
            if (p == null || p.id != id || p.sku == null || p.sku.isBlank() || p.sku.length() > 64
                    || p.price == null || p.price.signum() < 0 || p.price.scale() > 2
                    || p.price.compareTo(new BigDecimal("10000000000")) >= 0
                    || p.currency == null || !p.currency.matches("[A-Z]{3}"))
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
            return p;
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
        }
    }
}
