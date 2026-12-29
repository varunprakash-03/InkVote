package com.varun.voting.dto;

import com.varun.voting.model.Party;

import java.util.UUID;

public record PartyResponse(Long id, String partyName, String symbol, String leaderName, UUID symbolImageId) {

    public static PartyResponse from(Party p) {
        return new PartyResponse(p.getId(), p.getPartyName(), p.getSymbol(), p.getLeaderName(), p.getSymbolImageId());
    }
}
