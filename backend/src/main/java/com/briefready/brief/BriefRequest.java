package com.briefready.brief;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
public record BriefRequest(@NotBlank @Size(max=12000) String request,
    @Size(max=6000) String clarification, Boolean allowExternalAi,
    @Size(max=80) List<@NotNull @Valid Resolution> resolutions,
    @Size(max=80) List<@NotNull @Valid ConflictChoice> conflictChoices,
    @Size(max=80) List<@NotNull @Valid CriterionLink> criterionLinks) {
    public record Resolution(@Min(0) int requestStart, @Min(0) int clarificationStart) {}
    public record ConflictChoice(@Min(0) int keptStart,@Min(0) int supersededStart,@Min(0) int clarificationStart) {}
    public record CriterionLink(@NotNull @Pattern(regexp="REQUEST|CLARIFICATION") String deliverableSource,@Min(0) int deliverableStart,
        @NotNull @Pattern(regexp="REQUEST|CLARIFICATION") String criterionSource,@Min(0) int criterionStart) {}
    public BriefRequest(String request,String clarification,Boolean allowExternalAi) {
        this(request,clarification,allowExternalAi,null,null,null);
    }
    public BriefRequest(String request,String clarification,Boolean allowExternalAi,List<Resolution> resolutions) {
        this(request,clarification,allowExternalAi,resolutions,null,null);
    }
    public boolean aiAllowed() { return Boolean.TRUE.equals(allowExternalAi); }
}
