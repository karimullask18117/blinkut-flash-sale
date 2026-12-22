package com.blinkut.checkout.controller;

import com.blinkut.checkout.entity.OrderEntity;
import com.blinkut.checkout.security.WebhookSignatureVerifier;
import com.blinkut.checkout.service.CheckoutOutboxPublisher;
import com.blinkut.checkout.service.CheckoutSagaService;
import com.blinkut.checkout.service.PaymentProviderService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class CheckoutControllerTest {
    @Test
    void existingPendingOrderDoesNotStartAnotherPayment() {
        CheckoutSagaService saga = mock(CheckoutSagaService.class);
        PaymentProviderService provider = mock(PaymentProviderService.class);
        CheckoutController controller = new CheckoutController(
                mock(WebhookSignatureVerifier.class),
                new ObjectMapper(),
                saga,
                provider,
                mock(CheckoutOutboxPublisher.class));
        OrderEntity order = new OrderEntity(
                "order-1", "reservation-1", "idem-1", "PAYMENT_PENDING");
        when(saga.createOrderResult("reservation-1", "idem-1"))
                .thenReturn(new CheckoutSagaService.CreateOrderResult(order, false));

        var response = controller.checkout("idem-1", Map.of("reservation_id", "reservation-1"));

        assertEquals(200, response.getStatusCode().value());
        verify(provider, never()).submit(anyString(), any());
    }

    @Test
    void newlyCreatedOrderStartsOnePayment() {
        CheckoutSagaService saga = mock(CheckoutSagaService.class);
        PaymentProviderService provider = mock(PaymentProviderService.class);
        CheckoutController controller = new CheckoutController(
                mock(WebhookSignatureVerifier.class),
                new ObjectMapper(),
                saga,
                provider,
                mock(CheckoutOutboxPublisher.class));
        OrderEntity order = new OrderEntity(
                "order-1", "reservation-1", "idem-1", "PAYMENT_PENDING");
        when(saga.createOrderResult("reservation-1", "idem-1"))
                .thenReturn(new CheckoutSagaService.CreateOrderResult(order, true));

        var response = controller.checkout("idem-1", Map.of("reservation_id", "reservation-1"));

        assertEquals(200, response.getStatusCode().value());
        verify(provider).submit("order-1", null);
    }
}
