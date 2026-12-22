package com.prowider.dto;

public record ServiceDto(
        Long id,
        String code,
        String name,
        Long rotationIndex
) {}
