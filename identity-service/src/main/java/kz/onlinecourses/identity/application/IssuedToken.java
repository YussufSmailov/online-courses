package kz.onlinecourses.identity.application;

public record IssuedToken(String accessToken, long expiresInSeconds) {
}
