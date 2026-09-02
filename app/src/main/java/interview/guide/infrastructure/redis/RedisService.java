package interview.guide.infrastructure.redis;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RStream;
import org.redisson.api.RedissonClient;
import org.redisson.api.stream.AutoClaimResult;
import org.redisson.api.stream.StreamAddArgs;
import org.redisson.api.stream.StreamCreateGroupArgs;
import org.redisson.api.stream.StreamMessageId;
import org.redisson.api.stream.StreamReadGroupArgs;
import org.redisson.client.RedisException;
import org.redisson.client.codec.StringCodec;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class RedisService {

  private final RedissonClient redissonClient;
  private final ConcurrentMap<String, StreamMessageId> reclaimCursors = new ConcurrentHashMap<>();

  @FunctionalInterface
  public interface StreamMessageProcessor {
    void process(StreamMessageId messageId, Map<String, String> fields);
  }

  public boolean streamConsumeMessages(
      String streamKey,
      String groupName,
      String consumerName,
      int batchSize,
      long blockTimeoutMs,
      long pendingIdleTimeoutMs,
      int pendingClaimBatchSize,
      StreamMessageProcessor processor
  ) {
    RStream<String, String> stream = getStream(streamKey);
    Map<StreamMessageId, Map<String, String>> messages = reclaimPendingMessages(
        stream, streamKey, groupName, consumerName, pendingClaimBatchSize, pendingIdleTimeoutMs);
    if (processMessages(messages, processor)) {
      return true;
    }

    try {
      messages = stream.readGroup(
          groupName,
          consumerName,
          StreamReadGroupArgs.neverDelivered()
              .count(batchSize)
              .timeout(Duration.ofMillis(blockTimeoutMs))
      );
    } catch (ClassCastException exception) {
      log.debug("Redis Stream read returned an incompatible payload: stream={}", streamKey, exception);
      return false;
    }
    return processMessages(messages, processor);
  }

  public void createStreamGroup(String streamKey, String groupName) {
    try {
      getStream(streamKey).createGroup(StreamCreateGroupArgs.name(groupName).makeStream());
      log.info("Redis Stream consumer group created: stream={}, group={}", streamKey, groupName);
    } catch (RedisException exception) {
      if (exception.getMessage() != null && exception.getMessage().contains("BUSYGROUP")) {
        return;
      }
      throw exception;
    }
  }

  public String streamAdd(String streamKey, Map<String, String> fields, int maxLength) {
    StreamAddArgs<String, String> arguments = StreamAddArgs.entries(fields);
    if (maxLength > 0) {
      arguments.trimNonStrict().maxLen(maxLength);
    }
    StreamMessageId messageId = getStream(streamKey).add(arguments);
    log.debug("Redis Stream message added: stream={}, messageId={}, maxLength={}",
        streamKey, messageId, maxLength);
    return messageId.toString();
  }

  public void streamAck(String streamKey, String groupName, StreamMessageId... messageIds) {
    getStream(streamKey).ack(groupName, messageIds);
  }

  private Map<StreamMessageId, Map<String, String>> reclaimPendingMessages(
      RStream<String, String> stream,
      String streamKey,
      String groupName,
      String consumerName,
      int batchSize,
      long pendingIdleTimeoutMs
  ) {
    if (pendingIdleTimeoutMs <= 0) {
      return Map.of();
    }

    String cursorKey = streamKey + ":" + groupName;
    StreamMessageId startId = reclaimCursors.getOrDefault(cursorKey, StreamMessageId.MIN);
    AutoClaimResult<String, String> claimResult = stream.autoClaim(
        groupName,
        consumerName,
        pendingIdleTimeoutMs,
        TimeUnit.MILLISECONDS,
        startId,
        batchSize
    );

    StreamMessageId nextId = claimResult.getNextId();
    if (nextId == null || StreamMessageId.MIN.equals(nextId)) {
      reclaimCursors.remove(cursorKey);
    } else {
      reclaimCursors.put(cursorKey, nextId);
    }

    List<StreamMessageId> deletedIds = claimResult.getDeletedIds();
    if (deletedIds != null && !deletedIds.isEmpty()) {
      log.warn("Pending messages were trimmed before reclaim: stream={}, group={}, ids={}",
          streamKey, groupName, deletedIds);
    }

    Map<StreamMessageId, Map<String, String>> claimedMessages = claimResult.getMessages();
    if (claimedMessages != null && !claimedMessages.isEmpty()) {
      log.info("Pending messages reclaimed: stream={}, group={}, consumer={}, count={}",
          streamKey, groupName, consumerName, claimedMessages.size());
    }
    return claimedMessages == null ? Map.of() : claimedMessages;
  }

  private boolean processMessages(
      Map<StreamMessageId, Map<String, String>> messages,
      StreamMessageProcessor processor
  ) {
    if (messages == null || messages.isEmpty()) {
      return false;
    }
    messages.forEach(processor::process);
    return true;
  }

  private RStream<String, String> getStream(String streamKey) {
    return redissonClient.getStream(streamKey, StringCodec.INSTANCE);
  }
}
