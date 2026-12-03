package ma.ump.deptinfo.backend.dtos;

import ma.ump.deptinfo.backend.entities.ResourceType;
import java.time.LocalDateTime;

public record ResourceResponseDTO(
        Long id,
        String title,
        String description,
        ResourceType type,
        Long moduleId,
        String moduleCode,
        String moduleName,
        String fileName,
        String mimeType,
        Long fileSize,
        String externalUrl,
        boolean published,
        boolean manageable,
        String authorName,
        LocalDateTime createdAt) { }
