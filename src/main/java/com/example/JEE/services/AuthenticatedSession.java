package com.example.JEE.services;

import com.example.JEE.dto.UserSignInResponse;
import java.time.Duration;

public record AuthenticatedSession(
        UserSignInResponse user,
        String accessToken,
        String refreshToken,
        Duration accessTokenTtl,
        Duration refreshTokenTtl) {}
