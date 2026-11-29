package com.imdbselector.infrastructure.adapter.in.http.dto;

public final class AuthDtos {
    private AuthDtos() {
    }

    public record AuthRequest(String username, String password) {
    }

    public record ChangePasswordRequest(String currentPassword, String newPassword) {
    }
}
