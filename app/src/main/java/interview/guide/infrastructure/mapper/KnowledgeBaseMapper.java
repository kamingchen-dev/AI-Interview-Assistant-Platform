package interview.guide.infrastructure.mapper;

import interview.guide.modules.knowledgebase.model.KnowledgeBaseEntity;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseListItemDTO;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

import java.util.List;

/**
 * Mapr of the knowledge base entity to DTO
 * Auto-generated conversion code using MapStruct
 */
@Mapper(
    componentModel = MappingConstants.ComponentModel.SPRING,
    unmappedTargetPolicy = ReportingPolicy.IGNORE
)
public interface KnowledgeBaseMapper {

    /**
     * Convert knowledge base entities to list item DTO
     */
    KnowledgeBaseListItemDTO toListItemDTO(KnowledgeBaseEntity entity);

    /**
     * Convert the list of knowledge base entities to the list of list items DTO
     */
    List<KnowledgeBaseListItemDTO> toListItemDTOList(List<KnowledgeBaseEntity> entities);
}

