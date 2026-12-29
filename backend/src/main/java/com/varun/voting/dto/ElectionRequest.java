package com.varun.voting.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record ElectionRequest(
        @NotBlank @Size(max = 150) String title,
        @Size(max = 1000) String description,
        LocalDate startDate,
        LocalDate endDate) {

    @AssertTrue(message = "endDate must not be before startDate")
    public boolean isDateRangeValid() {
        return startDate == null || endDate == null || !endDate.isBefore(startDate);
    }
}
