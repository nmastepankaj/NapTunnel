package com.codingnap.naptunnel.common.dto;

public record HttpErrorMeta(
        int statusCode,
        String message
) {
}
