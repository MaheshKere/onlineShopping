package com.shopsphere.inventory;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Profile("postgres")
@EnableScheduling
@ConditionalOnProperty(name = "inventory.expiry.enabled", havingValue = "true")
class HoldExpiry {
    private final Reservations holds;

    HoldExpiry(Reservations holds) {
        this.holds = holds;
    }

    @Scheduled(fixedDelay = 5000)
    void release() {
        holds.expireBatch();
    }
}
