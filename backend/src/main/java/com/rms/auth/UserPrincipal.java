package com.rms.auth;

import java.util.List;

public record UserPrincipal(Long id, String username, String realName, List<String> roles) {
    public static final String REQUEST_ATTR = "rms.user";
}
