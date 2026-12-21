package interview.guide.modules.knowledgebase.metrics;

import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import interview.guide.modules.knowledgebase.service.KnowledgeBaseQueryProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * RAG Uniform cover of operational indicators (P1-04).
 *
 * <p>Fixed Meter name with limited labels, and Service does not directly contact MeterRegistry.
 * The label only allows the five low base keys for the mode/result/stage/variant/reason,
 * Users are prohibited from using ID, Session ID, Knowledge Base ID, question text, unusual messages and Provider URL.
 *
 * <p>Closes the switch (app.ai.rag.metrics-enabled=false) or the missing Registry no-op.
 * The bottom model HTTP indicators have been covered by Spring AI Office, which is only to complement the business phase.
 */
@Component
public class RagMetrics {

  public static final String REQUESTS = "app.rag.requests";
  public static final String STAGE_DURATION = "app.rag.stage.duration";
  public static final String RETRIEVAL_HITS = "app.rag.retrieval.hits";
  public static final String REWRITE_FALLBACKS = "app.rag.rewrite.fallbacks";
  public static final String REFUSALS = "app.rag.refusals";

  private final MeterRegistry registry;
  private final boolean enabled;

  public RagMetrics(ObjectProvider<MeterRegistry> registryProvider,
                     KnowledgeBaseQueryProperties queryProperties) {
    this.registry = registryProvider != null ? registryProvider.getIfAvailable() : null;
    this.enabled = queryProperties.isMetricsEnabled() && this.registry != null;
  }

  public boolean enabled() {
    return enabled;
  }

  /** Outcome of request: mode=sync|stream，result=success|reject|error|- No, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, no, */
  public void recordRequest(String mode, String result) {
    if (enabled) {
      registry.counter(REQUESTS, "mode", mode, "result", result).increment();
    }
  }

  /** Phase time: stage=rewrite|retrieve|generate|total */
  public void recordStageDuration(String stage, String result, long durationNanos) {
    if (enabled) {
      Timer.builder(STAGE_DURATION)
          .tag("stage", stage)
          .tag("result", result)
          .publishPercentileHistogram()
          .register(registry)
          .record(java.time.Duration.ofNanos(durationNanos));
    }
  }

  /** Search for the distribution of hits: variant=rewritten|original|single|merged */
  public void recordRetrievalHits(String variant, int hits) {
    if (enabled) {
      DistributionSummary.builder(RETRIEVAL_HITS)
          .tag("variant", variant)
          .register(registry)
          .record(hits);
    }
  }

  /** Rewrite Back: reson=disabled|blank|error|unchanged; successfully rewritten */
  public void recordRewriteFallback(String reason) {
    if (enabled) {
      registry.counter(REWRITE_FALLBACKS, "reason", reason).increment();
    }
  }

  /** Rejected: reason=invalid_request|no_hit|model_refusal; anomalies and cancellations */
  public void recordRefusal(String reason) {
    if (enabled) {
      registry.counter(REFUSALS, "reason", reason).increment();
    }
  }
}
