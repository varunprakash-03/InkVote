package com.varun.voting.dto;

import com.varun.voting.model.Election;
import com.varun.voting.model.ElectionStatus;

import java.time.LocalDate;

public record ElectionResponse(Long id, String title, String description, LocalDate startDate, LocalDate endDate,
                               ElectionStatus status) {

    public static ElectionResponse from(Election e) {
        return new ElectionResponse(e.getId(), e.getTitle(), e.getDescription(), e.getStartDate(), e.getEndDate(),
                e.getStatus());
    }
}
