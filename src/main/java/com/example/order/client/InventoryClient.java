package com.example.order.client;

import com.example.order.exception.InsufficientStockException;
import com.example.order.exception.InventoryServiceException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
@RequiredArgsConstructor
public class InventoryClient {

    static final String RESERVATIONS_PATH = "/api/inventory/reservations";

    private final RestClient inventoryRestClient;

    public String reserveStock(String checkoutId, List<StockLine> lines) {
        ReservationResponse response;
        try {
            response = inventoryRestClient.post()
                    .uri(RESERVATIONS_PATH)
                    .body(new ReservationRequest(checkoutId, lines))
                    .retrieve()
                    .onStatus(status -> status.value() == HttpStatus.CONFLICT.value(), (request, httpResponse) -> {
                        throw new InsufficientStockException("Insufficient stock for checkoutId=" + checkoutId);
                    })
                    .body(ReservationResponse.class);
        } catch (RestClientException ex) {
            throw new InventoryServiceException("Inventory reservation call failed for checkoutId=" + checkoutId, ex);
        }

        if (response == null || response.reservationId() == null) {
            throw new InventoryServiceException("Inventory response has no reservationId for checkoutId=" + checkoutId, null);
        }
        return response.reservationId();
    }

    public void releaseReservation(String reservationId) {
        try {
            inventoryRestClient.post()
                    .uri(RESERVATIONS_PATH + "/{reservationId}/release", reservationId)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException ex) {
            throw new InventoryServiceException("Inventory release failed for reservationId=" + reservationId, ex);
        }
    }

    public record StockLine(String productId, int quantity) {
    }

    public record ReservationRequest(String checkoutId, List<StockLine> items) {
    }

    public record ReservationResponse(String reservationId) {
    }
}
