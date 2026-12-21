package interview.guide.infrastructure.mapper;

import interview.guide.modules.knowledgebase.model.KnowledgeBaseEntity;
import interview.guide.modules.knowledgebase.model.KnowledgeBaseListItemDTO;
import interview.guide.modules.knowledgebase.model.RagChatDTO.MessageDTO;
import interview.guide.modules.knowledgebase.model.RagChatDTO.SessionDTO;
import interview.guide.modules.knowledgebase.model.RagChatDTO.SessionDetailDTO;
import interview.guide.modules.knowledgebase.model.RagChatDTO.SessionListItemDTO;
import interview.guide.modules.knowledgebase.model.RagChatMessageEntity;
import interview.guide.modules.knowledgebase.model.RagChatSessionEntity;
import org.mapstruct.*;

import java.util.Collection;
import java.util.List;

/**
 * Mapr of RAG chat-related entities to DTO
 * Auto-generated conversion code using MapStruct
 */
@Mapper(
    componentModel = MappingConstants.ComponentModel.SPRING,
    unmappedTargetPolicy = ReportingPolicy.IGNORE,
    uses = KnowledgeBaseMapper.class
)
public interface RagChatMapper {

    /**
     * Converts the message entity to a session DTO
     */
    @Mapping(target = "knowledgeBaseIds", source = "session", qualifiedByName = "extractKnowledgeBaseIds")
    SessionDTO toSessionDTO(RagChatSessionEntity session);

    /**
     * Can not append message to mh folder: %s: %s
     */
    @Mapping(target = "type", source = "message", qualifiedByName = "getTypeString")
    MessageDTO toMessageDTO(RagChatMessageEntity message);

    /**
     * Convert message entity list to message DTO list
     */
    List<MessageDTO> toMessageDTOList(List<RagChatMessageEntity> messages);

    /**
     * Convert the collection of knowledge base entities into a list of knowledge base names
     * Support Set and List types
     */
    @Named("extractKnowledgeBaseNames")
    default List<String> extractKnowledgeBaseNames(Collection<KnowledgeBaseEntity> knowledgeBases) {
        return knowledgeBases.stream()
            .map(KnowledgeBaseEntity::getName)
            .toList();
    }

    /**
     * Extracting the list of knowledge base IDs from the session entity
     */
    @Named("extractKnowledgeBaseIds")
    default List<Long> extractKnowledgeBaseIds(RagChatSessionEntity session) {
        return session.getKnowledgeBaseIds();
    }

    /**
     * Fetch message type string
     */
    @Named("getTypeString")
    default String getTypeString(RagChatMessageEntity message) {
        return message.getTypeString();
    }

    /**
     * Convert a conversation entity to a session list entry DTO
     * Needs special handling: extract a list of knowledge base names and process the null value of ispinned
     */
    @Mapping(target = "knowledgeBaseNames", source = "session.knowledgeBases", qualifiedByName = "extractKnowledgeBaseNames")
    @Mapping(target = "isPinned", source = "session", qualifiedByName = "getIsPinnedWithDefault")
    SessionListItemDTO toSessionListItemDTO(RagChatSessionEntity session);

    /**
     * Handle the null value of ispinned, default is False
     */
    @Named("getIsPinnedWithDefault")
    default Boolean getIsPinnedWithDefault(RagChatSessionEntity session) {
        return session.getIsPinned() != null ? session.getIsPinned() : false;
    }

    /**
     * Convert Entity and Message List to Session Details DTO
     * Note: This approach needs to be implemented manually, as multiple data sources need to be combined
     * The conversion of the knowledge base list was done using KnowledgeBaseMapper on the Service Layer
     */
    default SessionDetailDTO toSessionDetailDTO(
            RagChatSessionEntity session,
            List<RagChatMessageEntity> messages,
            List<KnowledgeBaseListItemDTO> knowledgeBases) {
        List<MessageDTO> messageDTOs = toMessageDTOList(messages);

        return new SessionDetailDTO(
            session.getId(),
            session.getTitle(),
            knowledgeBases,
            messageDTOs,
            session.getCreatedAt(),
            session.getUpdatedAt()
        );
    }
}
