package com.briefready.brief;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
public record BriefRequest(@NotBlank @Size(max=12000) String request) {}
