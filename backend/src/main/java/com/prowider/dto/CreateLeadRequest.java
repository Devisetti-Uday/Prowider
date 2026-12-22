package com.prowider.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateLeadRequest(
        @NotBlank(message = "Customer name is required")
        @Size(min = 2, max = 120, message = "Customer name must be between 2 and 120 characters")
        String customerName,

        @NotBlank(message = "Mobile number is required")
        @Pattern(regexp = "^[0-9]{10}$", message = "Mobile number must be exactly 10 digits")
        String mobileNumber,

        @NotBlank(message = "City is required")
        @Size(min = 2, max = 100, message = "City must be between 2 and 100 characters")
        String city,

        @NotBlank(message = "Service type is required")
        String serviceCode,

        @NotBlank(message = "Description is required")
        @Size(min = 5, max = 2000, message = "Description must be between 5 and 2000 characters")
        String description
) {}
