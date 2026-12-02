package com.example.order.dto;

import com.example.order.entity.Address;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record AddressDto(
        @NotBlank String street,
        @NotBlank String city,
        String state,
        @NotBlank String postalCode,
        @NotBlank @Pattern(regexp = "[A-Z]{2}") String country) {

    public static AddressDto from(Address address) {
        return new AddressDto(
                address.getStreet(),
                address.getCity(),
                address.getState(),
                address.getPostalCode(),
                address.getCountry());
    }

    public Address toEntity() {
        return new Address(street, city, state, postalCode, country);
    }
}
