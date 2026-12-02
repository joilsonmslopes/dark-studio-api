package com.darkstudio.model;

import com.darkstudio.enumeration.VideoStatus;

import java.util.UUID;

public record VideoJob(
        UUID id,
        VideoStatus status,
        String error
) {
}
