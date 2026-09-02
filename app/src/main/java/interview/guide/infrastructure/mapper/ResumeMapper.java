package interview.guide.infrastructure.mapper;

import interview.guide.modules.resume.model.ResumeAnalysisEntity;
import interview.guide.modules.resume.model.ResumeAnalysisResponse;
import interview.guide.modules.resume.model.ResumeDetailDTO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;
import org.mapstruct.ReportingPolicy;

import java.util.List;
import java.util.function.Function;


@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface ResumeMapper {



    @Mapping(target = "contentScore", source = "contentScore", qualifiedByName = "nullToZero")
    @Mapping(target = "structureScore", source = "structureScore", qualifiedByName = "nullToZero")
    @Mapping(target = "skillMatchScore", source = "skillMatchScore", qualifiedByName = "nullToZero")
    @Mapping(target = "expressionScore", source = "expressionScore", qualifiedByName = "nullToZero")
    @Mapping(target = "projectScore", source = "projectScore", qualifiedByName = "nullToZero")
    ResumeAnalysisResponse.ScoreDetail toScoreDetail(ResumeAnalysisEntity entity);




    @Mapping(target = "strengths", source = "strengths")
    @Mapping(target = "suggestions", source = "suggestions")
    ResumeDetailDTO.AnalysisHistoryDTO toAnalysisHistoryDTO(
        ResumeAnalysisEntity entity,
        List<String> strengths,
        List<Object> suggestions
    );


    default List<ResumeDetailDTO.AnalysisHistoryDTO> toAnalysisHistoryDTOList(
        List<ResumeAnalysisEntity> entities,
        Function<ResumeAnalysisEntity, List<String>> strengthsExtractor,
        Function<ResumeAnalysisEntity, List<Object>> suggestionsExtractor
    ) {
        return entities.stream()
            .map(e -> toAnalysisHistoryDTO(e, strengthsExtractor.apply(e), suggestionsExtractor.apply(e)))
            .toList();
    }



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

    @Named("nullToZero")
    default int nullToZero(Integer value) {
        return value != null ? value : 0;
    }
}
