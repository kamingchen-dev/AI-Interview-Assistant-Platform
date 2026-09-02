package interview.guide.common.ai;

import com.openai.client.OpenAIClient;
import interview.guide.common.config.LlmProviderProperties;
import interview.guide.common.config.LlmProviderProperties.AdvisorConfig;
import interview.guide.common.config.LlmProviderProperties.ProviderConfig;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import io.micrometer.observation.ObservationRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.SafeGuardAdvisor;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.document.MetadataMode;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Creates and caches YAML-configured chat clients and embedding models.
 */
@Component
@Slf4j
public class LlmProviderRegistry {

  private final LlmProviderProperties properties;
  private final ObservationRegistry observationRegistry;
  private final Map<String, ChatClient> clientCache = new ConcurrentHashMap<>();
  private final Map<String, OpenAiChatModel> chatModelCache = new ConcurrentHashMap<>();
  private final Map<String, EmbeddingModel> embeddingModelCache = new ConcurrentHashMap<>();

  public LlmProviderRegistry(
      LlmProviderProperties properties,
      Optional<ObservationRegistry> observationRegistry
  ) {
    this.properties = properties;
    this.observationRegistry = observationRegistry.orElse(ObservationRegistry.NOOP);
  }

  public ChatClient getChatClient(String providerId) {
    return clientCache.computeIfAbsent(providerId, this::createChatClient);
  }

  public ChatClient getDefaultChatClient() {
    return getChatClient(properties.getDefaultProvider());
  }

  public ChatClient getChatClientOrDefault(String providerId) {
    return getChatClient(resolveChatProviderId(providerId));
  }

  /**
   * Returns a client without conversational memory or logging advisors.
   */
  public ChatClient getPlainChatClient(String providerId) {
    String resolvedId = resolveChatProviderId(providerId);
    return clientCache.computeIfAbsent(resolvedId + ":plain", ignored -> {
      ChatClient.Builder builder = ChatClient.builder(getChatModel(resolvedId));
      buildSafeGuardAdvisor().ifPresent(advisor -> builder.defaultAdvisors(List.of(advisor)));
      return builder.build();
    });
  }

  public EmbeddingModel getEmbeddingModel(String providerId) {
    return embeddingModelCache.computeIfAbsent(providerId, this::createEmbeddingModel);
  }

  public EmbeddingModel getDefaultEmbeddingModel() {
    String providerId = isBlank(properties.getDefaultEmbeddingProvider())
        ? properties.getDefaultProvider()
        : properties.getDefaultEmbeddingProvider();
    return getEmbeddingModel(providerId);
  }

  private ChatClient createChatClient(String providerId) {
    ChatClient.Builder builder = ChatClient.builder(getChatModel(providerId));
    List<Advisor> advisors = buildAdvisors();
    if (!advisors.isEmpty()) {
      builder.defaultAdvisors(advisors);
    }
    log.info("Created ChatClient: provider={}, advisors={}", providerId, advisors.size());
    return builder.build();
  }

  private OpenAiChatModel getChatModel(String providerId) {
    return chatModelCache.computeIfAbsent(providerId, id -> {
      ProviderConfig config = loadProvider(id);
      OpenAIClient client = ApiPathResolver.buildOpenAiClient(config.getBaseUrl(), config.getApiKey());
      OpenAiChatOptions options = OpenAiChatOptions.builder()
          .model(config.getModel())
          .temperature(config.getTemperature() == null ? 0.2 : config.getTemperature())
          .build();
      return OpenAiChatModel.builder()
          .openAiClient(client)
          .openAiClientAsync(client.async())
          .options(options)
          .observationRegistry(observationRegistry)
          .build();
    });
  }

  private EmbeddingModel createEmbeddingModel(String providerId) {
    ProviderConfig config = loadProvider(providerId);
    if (!Boolean.TRUE.equals(config.getSupportsEmbedding()) || isBlank(config.getEmbeddingModel())) {
      throw new BusinessException(
          ErrorCode.PROVIDER_CONFIG_READ_FAILED,
          "Provider '" + providerId + "' does not define an embedding model"
      );
    }
    OpenAIClient client = ApiPathResolver.buildOpenAiClient(config.getBaseUrl(), config.getApiKey());
    OpenAiEmbeddingOptions options = OpenAiEmbeddingOptions.builder()
        .model(config.getEmbeddingModel())
        .dimensions(resolveEmbeddingDimensions(config.getEmbeddingDimensions()))
        .build();
    return OpenAiEmbeddingModel.builder()
        .openAiClient(client)
        .metadataMode(MetadataMode.EMBED)
        .options(options)
        .observationRegistry(observationRegistry)
        .build();
  }

  private List<Advisor> buildAdvisors() {
    AdvisorConfig config = properties.getAdvisors();
    if (config == null || !config.isEnabled()) {
      return List.of();
    }
    List<Advisor> advisors = new ArrayList<>();
    if (config.isMessageChatMemoryEnabled()) {
      advisors.add(MessageChatMemoryAdvisor.builder(
          MessageWindowChatMemory.builder()
              .maxMessages(Math.max(1, config.getMessageChatMemoryMaxMessages()))
              .build()
      ).build());
    }
    if (config.isSimpleLoggerEnabled()) {
      advisors.add(new SimpleLoggerAdvisor());
    }
    buildSafeGuardAdvisor().ifPresent(advisors::add);
    return advisors;
  }

  private Optional<SafeGuardAdvisor> buildSafeGuardAdvisor() {
    AdvisorConfig config = properties.getAdvisors();
    if (config == null || !config.isSafeguardEnabled()) {
      return Optional.empty();
    }
    return Optional.of(SafeGuardAdvisor.builder()
        .sensitiveWords(config.getSafeguardWords())
        .failureResponse(config.getSafeguardFailureResponse())
        .order(config.getSafeguardOrder())
        .build());
  }

  private ProviderConfig loadProvider(String providerId) {
    Map<String, ProviderConfig> providers = properties.getProviders();
    ProviderConfig config = providers == null ? null : providers.get(providerId);
    if (config == null) {
      throw new BusinessException(
          ErrorCode.PROVIDER_CONFIG_READ_FAILED,
          "Unknown LLM provider: " + providerId
      );
    }
    return config;
  }

  private String resolveChatProviderId(String providerId) {
    return isBlank(providerId) ? properties.getDefaultProvider() : providerId;
  }

  private int resolveEmbeddingDimensions(Integer dimensions) {
    return dimensions != null && dimensions > 0 ? dimensions : properties.getEmbeddingDimensions();
  }

  private boolean isBlank(String value) {
    return value == null || value.isBlank();
  }
}
