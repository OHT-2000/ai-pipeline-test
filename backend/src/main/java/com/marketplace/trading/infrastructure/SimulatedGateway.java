package com.marketplace.trading.infrastructure;

import com.marketplace.trading.application.PaymentGateway;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Q-003: the deterministic capture always succeeds and returns a stable reference. */
@Component
public class SimulatedGateway implements PaymentGateway {

    @Override
    public String capture(UUID orderId, long amountMinor, String currency) {
        return "SIM-" + orderId;
    }
}
