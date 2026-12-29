package com.varun.voting.dto;

import com.varun.voting.model.Constituency;

public record ConstituencyResponse(Long id, String name) {

    public static ConstituencyResponse from(Constituency c) {
        return new ConstituencyResponse(c.getId(), c.getName());
    }
}
