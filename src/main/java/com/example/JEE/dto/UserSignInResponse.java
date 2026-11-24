package com.example.JEE.dto;

import java.util.UUID;

public record UserSignInResponse(UUID user_id, String user_role) {

}
