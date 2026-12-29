package com.varun.voting.dto;

import com.varun.voting.model.Party;

public record PartyResponse(Long id, String partyName, String symbol) {

    public static PartyResponse from(Party p) {
        return new PartyResponse(p.getId(), p.getPartyName(), p.getSymbol());
    }
}
