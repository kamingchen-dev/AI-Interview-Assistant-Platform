package interview.guide.infrastructure.mapper;

import interview.guide.modules.interview.model.ResumeAnalysisResponse;
import interview.guide.modules.resume.model.ResumeAnalysisEntity;
import interview.guide.modules.resume.model.ResumeDetailDTO;
import interview.guide.modules.resume.model.ResumeEntity;
import interview.guide.modules.resume.model.ResumeListItemDTO;
import org.mapstruct.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Function;

/**
 * Object Mapr for Resumed Curricula vitae
 * Auto-generated conversion code using MapStruct
 * <p>
 * Note: JSON fields need manual processing on the Service layer
 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface ResumeMapper {

    // == sync, corrected by elderman == @elder_man ==========

    /**
     * Map Entity Basic Fields to ScorreDetail at DTO
     */
    @Mapping(target = "contentScore", source = "contentScore", qualifiedByName = "nullToZero")
    @Mapping(target = "structureScore", source = "structureScore", qualifiedByName = "nullToZero")
    @Mapping(target = "skillMatchScore", source = "skillMatchScore", qualifiedByName = "nullToZero")
    @Mapping(target = "expressionScore", source = "expressionScore", qualifiedByName = "nullToZero")
    @Mapping(target = "projectScore", source = "projectScore", qualifiedByName = "nullToZero")
    ResumeAnalysisResponse.ScoreDetail toScoreDetail(ResumeAnalysisEntity entity);

    // == sync, corrected by elderman == ==========

    /**
     * Convert ResumeEntity to ResumeListItemDTO
     * Additional upload required latestScore, lastAnalyzedAt, interviewCount
     */
    default ResumeListItemDTO toListItemDTO(
        ResumeEntity resume,
        Integer latestScore,
        LocalDateTime lastAnalyzedAt,
        Integer interviewCount
    ) {
        return new ResumeListItemDTO(
            resume.getId(),
            resume.getOriginalFilename(),
            resume.getFileSize(),
            resume.getUploadedAt(),
            resume.getAccessCount(),
            latestScore,
            lastAnalyzedAt,
            interviewCount,
            null,
            null
        );
    }

    /**
     * Simplified version: direct map from ResumeEntity (other fields are null)
     */
    @Mapping(target = "filename", source = "originalFilename")
    @Mapping(target = "latestScore", ignore = true)
    @Mapping(target = "lastAnalyzedAt", ignore = true)
    @Mapping(target = "interviewCount", ignore = true)
    ResumeListItemDTO toListItemDTOBasic(ResumeEntity entity);

    // == sync, corrected by elderman == @elder_man ==========

    /**
     * ResumeEntity to ResumeDetailDTO (excluding analyses and interviews)
     */
    @Mapping(target = "filename", source = "originalFilename")
    @Mapping(target = "analyses", ignore = true)
    @Mapping(target = "interviews", ignore = true)
    ResumeDetailDTO toDetailDTOBasic(ResumeEntity entity);

    // == sync, corrected by elderman == ==========

    /**
     * Convert AnalysisEntity to AnalysisHistoryDTO
     * Note: Strengths and suggestions need to be passed on from JSON after the Service layer
     */
    @Mapping(target = "strengths", source = "strengths")
    @Mapping(target = "suggestions", source = "suggestions")
    ResumeDetailDTO.AnalysisHistoryDTO toAnalysisHistoryDTO(
        ResumeAnalysisEntity entity,
        List<String> strengths,
        List<Object> suggestions
    );

    /**
     * Bulk Conversion (need to be treated in Service Layer
     */
    default List<ResumeDetailDTO.AnalysisHistoryDTO> toAnalysisHistoryDTOList(
        List<ResumeAnalysisEntity> entities,
        Function<ResumeAnalysisEntity, List<String>> strengthsExtractor,
        Function<ResumeAnalysisEntity, List<Object>> suggestionsExtractor
    ) {
        return entities.stream()
            .map(e -> toAnalysisHistoryDTO(e, strengthsExtractor.apply(e), suggestionsExtractor.apply(e)))
            .toList();
    }

    // == sync, corrected by elderman == @elder_man ==========

    /**
     * Create Resume AnalysisResponse from Resume AnalysisEntity
     * Note: JSON field and Resume association need to be set up at Service Layer
     */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "resume", ignore = true)
    @Mapping(target = "strengthsJson", ignore = true)
    @Mapping(target = "suggestionsJson", ignore = true)
    @Mapping(target = "analyzedAt", ignore = true)
    @Mapping(target = "contentScore", source = "scoreDetail.contentScore")
    @Mapping(target = "structureScore", source = "scoreDetail.structureScore")
    @Mapping(target = "skillMatchScore", source = "scoreDetail.skillMatchScore")
    @Mapping(target = "expressionScore", source = "scoreDetail.expressionScore")
    @Mapping(target = "projectScore", source = "scoreDetail.projectScore")
    ResumeAnalysisEntity toAnalysisEntity(ResumeAnalysisResponse response);

    /**
     * Update Existing Resume AnalysisEntity
     */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "resume", ignore = true)
    @Mapping(target = "strengthsJson", ignore = true)
    @Mapping(target = "suggestionsJson", ignore = true)
    @Mapping(target = "analyzedAt", ignore = true)
    @Mapping(target = "contentScore", source = "scoreDetail.contentScore")
    @Mapping(target = "structureScore", source = "scoreDetail.structureScore")
    @Mapping(target = "skillMatchScore", source = "scoreDetail.skillMatchScore")
    @Mapping(target = "expressionScore", source = "scoreDetail.expressionScore")
    @Mapping(target = "projectScore", source = "scoreDetail.projectScore")
    void updateAnalysisEntity(ResumeAnalysisResponse response, @MappingTarget ResumeAnalysisEntity entity);

    // == sync, corrected by elderman == @elder_man ==========

    @Named("nullToZero")
    default int nullToZero(Integer value) {
        return value != null ? value : 0;
    }
}
