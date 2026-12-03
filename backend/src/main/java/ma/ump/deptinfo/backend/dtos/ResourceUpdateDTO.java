package ma.ump.deptinfo.backend.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import ma.ump.deptinfo.backend.entities.ResourceType;

public record ResourceUpdateDTO(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 4000) String description,
        @NotNull ResourceType type,
        boolean published) { }
