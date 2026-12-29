package com.varun.voting.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ReceiptRequest(@NotBlank @Size(max = 60) String code) {
}
