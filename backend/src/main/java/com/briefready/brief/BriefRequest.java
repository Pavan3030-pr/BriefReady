package com.briefready.brief;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
public record BriefRequest(@NotBlank @Size(max=12000) String request,
    @Size(max=6000) String clarification, Boolean allowExternalAi,
    @Size(max=80) List<@NotNull @Valid Resolution> resolutions) {
    public record Resolution(@Min(0) int requestStart, @Min(0) int clarificationStart) {}
    public BriefRequest(String request,String clarification,Boolean allowExternalAi) {
        this(request,clarification,allowExternalAi,null);
    }
    public boolean aiAllowed() { return Boolean.TRUE.equals(allowExternalAi); }
}
