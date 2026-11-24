package com.example.JEE.controller;

import com.example.JEE.dto.UserSignInRequest;
import com.example.JEE.dto.UserSignInResponse;
import com.example.JEE.services.UserSingInService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final UserSingInService userSignInService;

    public AuthController(UserSingInService userSignInService) {
        this.userSignInService = userSignInService;
    }

    @PostMapping("/sign-in")
    public UserSignInResponse signIn(@RequestBody UserSignInRequest request) {
        return userSignInService.signIn(request);
    }

}
