package com.varun.voting.dto;

import com.varun.voting.model.Role;

public record LoginResponse(String token, String voterId, String fullName, Role role) {
}
