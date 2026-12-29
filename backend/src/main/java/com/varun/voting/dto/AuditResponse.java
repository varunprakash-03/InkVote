package com.varun.voting.dto;

import java.util.List;

public record AuditResponse(boolean valid, long ballotsChecked, String chainHead, List<String> problems) {
}
