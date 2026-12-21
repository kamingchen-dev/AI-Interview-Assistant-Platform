package interview.guide.infrastructure.redis;

import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RAtomicLong;
import org.redisson.api.RBucket;
import org.redisson.api.RKeys;
import org.redisson.api.RList;
import org.redisson.api.RLock;
import org.redisson.api.RMap;
import org.redisson.api.RStream;
import org.redisson.api.RedissonClient;
import org.redisson.api.options.KeysScanOptions;
import org.redisson.api.stream.AutoClaimResult;
import org.redisson.api.stream.StreamAddArgs;
import org.redisson.api.stream.StreamCreateGroupArgs;
import org.redisson.api.stream.StreamMessageId;
import org.redisson.api.stream.StreamReadGroupArgs;
import org.redisson.client.codec.StringCodec;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * Redis Service Envelope
 * Provide generic Redis operations, including caches, distributed locks, Stream messages queues, etc.
 *
 * <p><b>Redisson version compatibility note:</b>
 * <ul>
 *   <li>Currently suitable for Redisson 4.0.0.</li>
 *   <li>{@code stream.readGroup} / {@code stream.autoClaim} It could be thrown out when the results are empty.
 *       {@link ClassCastException}(Redisson returns EmptyList inside instead of empty Map),
 *       Both have been cassed and treated emptyly.</li>
 *   <li>Upgrades Redisson and then cleans the corresponding catch block if the anomaly is not dropped.</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RedisService {

    private final RedissonClient redissonClient;
    private final ConcurrentMap<String, StreamMessageId> streamReclaimCursors = new ConcurrentHashMap<>();

    // == sync, corrected by elderman == ====================

    /**
     * Set value (no expiry time)
     */
    public <T> void set(String key, T value) {
        RBucket<T> bucket = redissonClient.getBucket(key);
        bucket.set(value);
    }

    /**
     * Set value (with expiry date)
     */
    public <T> void set(String key, T value, Duration ttl) {
        RBucket<T> bucket = redissonClient.getBucket(key);
        bucket.set(value, ttl);
    }

    /**
     * Get Value
     */
    public <T> T get(String key) {
        RBucket<T> bucket = redissonClient.getBucket(key);
        return bucket.get();
    }

    /**
     * Fetch values, use loader loading and cache if not available
     */
    public <T> T getOrLoad(String key, Duration ttl, Function<String, T> loader) {
        RBucket<T> bucket = redissonClient.getBucket(key);
        T value = bucket.get();
        if (value == null) {
            value = loader.apply(key);
            if (value != null) {
                bucket.set(value, ttl);
            }
        }
        return value;
    }

    /**
     * Delete Key
     */
    public boolean delete(String key) {
        return redissonClient.getBucket(key).delete();
    }

    /**
     * Check if key exists
     */
    public boolean exists(String key) {
        return redissonClient.getBucket(key).isExists();
    }

    /**
     * Set Expiration Time
     */
    public boolean expire(String key, Duration ttl) {
        return redissonClient.getBucket(key).expire(ttl);
    }

    /**
     * Get remaining expiry time (ms)
     */
    public long getTimeToLive(String key) {
        return redissonClient.getBucket(key).remainTimeToLive();
    }

    // == sync, corrected by elderman == @elder_man ====================

    /**
     * Set Hash Fields
     */
    public <K, V> void hSet(String key, K field, V value) {
        RMap<K, V> map = redissonClient.getMap(key);
        map.put(field, value);
    }

    /**
     * Get Hash Fields
     */
    public <K, V> V hGet(String key, K field) {
        RMap<K, V> map = redissonClient.getMap(key);
        return map.get(field);
    }

    /**
     * Get the whole Hash
     */
    public <K, V> Map<K, V> hGetAll(String key) {
        RMap<K, V> map = redissonClient.getMap(key);
        return map.readAllMap();
    }

    /**
     * Remove Hash Fields
     */
    public <K, V> boolean hDelete(String key, K field) {
        RMap<K, V> map = redissonClient.getMap(key);
        return map.remove(field) != null;
    }

    /**
     * Check if Hash fields exist
     */
    public <K> boolean hExists(String key, K field) {
        RMap<K, Object> map = redissonClient.getMap(key);
        return map.containsKey(field);
    }

    // == sync, corrected by elderman == ====================

    /**
     * Get Lock (blocking waiting)
     */
    public RLock getLock(String lockKey) {
        return redissonClient.getLock(lockKey);
    }

    /**
     * Try to get locks (non-blocking)
     */
    public boolean tryLock(String lockKey, long waitTime, long leaseTime, TimeUnit unit) {
        RLock lock = redissonClient.getLock(lockKey);
        try {
            return lock.tryLock(waitTime, leaseTime, unit);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /**
     * Release the lock.
     */
    public void unlock(String lockKey) {
        RLock lock = redissonClient.getLock(lockKey);
        if (lock.isHeldByCurrentThread()) {
            lock.unlock();
        }
    }

    /**
     * Do lock operations
     */
    public <T> T executeWithLock(String lockKey, long waitTime, long leaseTime,
                                  TimeUnit unit, LockedOperation<T> operation) {
        RLock lock = redissonClient.getLock(lockKey);
        try {
            if (lock.tryLock(waitTime, leaseTime, unit)) {
                try {
                    return operation.execute();
                } finally {
                    lock.unlock();
                }
            }
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Failed to get lock: " + lockKey);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Get locks are broken: " + lockKey, e);
        }
    }

    @FunctionalInterface
    public interface LockedOperation<T> {
        T execute();
    }

    // == sync, corrected by elderman == ====================

    /**
     * Stream message processor interface
     */
    @FunctionalInterface
    public interface StreamMessageProcessor {
        void process(StreamMessageId messageId, Map<String, String> data);
    }

    /**
     * Consumption Streat Message (block mode)
     * Use Redis BLOCK parameters to keep the service provider waiting for messages more efficiently than client-to-client queries
     *
     * @param streamKey      Stream Key
     * @param groupName      Consumer group name
     * @param consumerName   Consumer name
     * @param count          Number of readings per reading
     * @param blockTimeoutMs Blocking waiting timeout (ms), 0 means waiting indefinitely
     * @param processor      Message Processor
     * @return true If you're dealing with the message, case, if you're out of time,
     */
    public boolean streamConsumeMessages(
            String streamKey,
            String groupName,
            String consumerName,
            int count,
            long blockTimeoutMs,
            StreamMessageProcessor processor) {
        return streamConsumeMessages(
            streamKey,
            groupName,
            consumerName,
            count,
            blockTimeoutMs,
            0L,
            processor
        );
    }

    /**
     * Consumption Streat message (priority recovery of timeout Pending, further block reading of new messages)
     *
     * @param streamKey            Stream Key
     * @param groupName            Consumer group name
     * @param consumerName         Consumer name
     * @param count                Number of readings per reading
     * @param blockTimeoutMs       Blocking waiting timeout (ms), 0 means waiting indefinitely
     * @param pendingIdleTimeoutMs Sending messages beyond that idle can be recycled by the current consumer
     * @param processor            Message Processor
     * @return true If you're dealing with the message, case, if you're out of time,
     */
    public boolean streamConsumeMessages(
            String streamKey,
            String groupName,
            String consumerName,
            int count,
            long blockTimeoutMs,
            long pendingIdleTimeoutMs,
            StreamMessageProcessor processor) {
        return streamConsumeMessages(
            streamKey,
            groupName,
            consumerName,
            count,
            blockTimeoutMs,
            pendingIdleTimeoutMs,
            count,
            processor
        );
    }

    /**
     * Consumption Streat message (priority recovery of timeout Pending, further block reading of new messages)
     *
     * @param streamKey              Stream Key
     * @param groupName              Consumer group name
     * @param consumerName           Consumer name
     * @param count                  Number of new messages per reading
     * @param blockTimeoutMs         Blocking waiting timeout (ms), 0 means waiting indefinitely
     * @param pendingIdleTimeoutMs   Sending messages beyond that idle can be recycled by the current consumer
     * @param pendingClaimBatchSize  Maximum number of Pending messages per round
     * @param processor              Message Processor
     * @return true If you're dealing with the message, case, if you're out of time,
     */
    public boolean streamConsumeMessages(
            String streamKey,
            String groupName,
            String consumerName,
            int count,
            long blockTimeoutMs,
            long pendingIdleTimeoutMs,
            int pendingClaimBatchSize,
            StreamMessageProcessor processor) {

        RStream<String, String> stream = redissonClient.getStream(streamKey, StringCodec.INSTANCE);
        Map<StreamMessageId, Map<String, String>> messages = reclaimPendingMessages(
            stream,
            streamKey,
            groupName,
            consumerName,
            pendingClaimBatchSize,
            pendingIdleTimeoutMs
        );
        if (processMessages(messages, processor)) {
            return true;
        }

        // Use block to read, keep the Redis server waiting for messages
        try {
            messages = stream.readGroup(
                groupName,
                consumerName,
                StreamReadGroupArgs.neverDelivered()
                    .count(count)
                    .timeout(Duration.ofMillis(blockTimeoutMs))
            );
        } catch (ClassCastException e) {
            // Redisson 4.0.0 bug: Return EmptyList when no message is available instead of empty Map, failed to make a strong internal turn.
            // The price is "No news this time," so just go back quietly.
            log.debug("Redisson 4.0.0 Internal type conversion anomaly (triggered at empty result) equal to no information in this instalment: pream={}, group={}",
                streamKey, groupName);
            return false;
        }

        if (messages == null || messages.isEmpty()) {
            return false;
        }

        return processMessages(messages, processor);
    }

    private Map<StreamMessageId, Map<String, String>> reclaimPendingMessages(
            RStream<String, String> stream,
            String streamKey,
            String groupName,
            String consumerName,
            int count,
            long pendingIdleTimeoutMs) {
        if (pendingIdleTimeoutMs <= 0 || count <= 0) {
            return Map.of();
        }

        String cursorKey = streamKey + ":" + groupName;
        StreamMessageId startId = streamReclaimCursors.getOrDefault(cursorKey, StreamMessageId.MIN);
        AutoClaimResult<String, String> result;
        try {
            result = stream.autoClaim(
                groupName,
                consumerName,
                pendingIdleTimeoutMs,
                TimeUnit.MILLISECONDS,
                startId,
                count
            );
        } catch (ClassCastException e) {
            // The result of the empty Redisson 4.0.0 may trigger internal type conversion anomalies, the equivalent of which is not recovered from the current round.
            log.debug("Redisson 4.0.0 Internal type conversion anomaly (no recovery message):{}, group={}",
                streamKey, groupName);
            return Map.of();
        }

        StreamMessageId nextId = result.getNextId();
        if (nextId == null || StreamMessageId.MIN.equals(nextId)) {
            streamReclaimCursors.remove(cursorKey);
        } else {
            streamReclaimCursors.put(cursorKey, nextId);
        }

        List<StreamMessageId> deletedIds = result.getDeletedIds();
        if (deletedIds != null && !deletedIds.isEmpty()) {
            log.warn("Stream pending messages were trimmed before reclaim: stream={}, group={}, ids={}",
                streamKey, groupName, deletedIds);
        }

        Map<StreamMessageId, Map<String, String>> messages = result.getMessages();
        if (messages != null && !messages.isEmpty()) {
            log.info("Reclaimed Redis Stream pending messages: stream={}, group={}, consumer={}, count={}",
                streamKey, groupName, consumerName, messages.size());
        }
        return messages == null ? Map.of() : messages;
    }

    private boolean processMessages(
            Map<StreamMessageId, Map<String, String>> messages,
            StreamMessageProcessor processor) {
        if (messages == null || messages.isEmpty()) {
            return false;
        }
        for (Map.Entry<StreamMessageId, Map<String, String>> entry : messages.entrySet()) {
            processor.process(entry.getKey(), entry.getValue());
        }

        return true;
    }

    /**
     * Create Consumer Group (if not available)
     */
    public void createStreamGroup(String streamKey, String groupName) {
        RStream<String, String> stream = redissonClient.getStream(streamKey, StringCodec.INSTANCE);
        try {
            stream.createGroup(StreamCreateGroupArgs.name(groupName).makeStream());
            log.info("Create Stream Consumer Group: stream={}, group={}", streamKey, groupName);
        } catch (Exception e) {
            // Group exists. Ignore
            if (e instanceof org.redisson.client.RedisException
                    && e.getMessage() != null
                    && e.getMessage().contains("BUSYGROUP")) {
                return;
            }
            log.warn("Failed to create consumer group: stream={}, group={}, error={}", streamKey, groupName, e.getMessage());
        }
    }

    /**
     * Send Message to Stream
     */
    public String streamAdd(String streamKey, Map<String, String> message) {
        return streamAdd(streamKey, message, 0);
    }

    /**
     * Send Message to Stream (with Length Limit)
     *
     * @param streamKey Stream Key
     * @param message   Message Contents
     * @param maxLen    Maximum length, autocut old messages over time, 0 means unlimited
     * @return Message ID
     */
    public String streamAdd(String streamKey, Map<String, String> message, int maxLen) {
        RStream<String, String> stream = redissonClient.getStream(streamKey, StringCodec.INSTANCE);
        StreamAddArgs<String, String> args = StreamAddArgs.entries(message);
        if (maxLen > 0) {
            args.trimNonStrict().maxLen(maxLen);
        }
        StreamMessageId messageId = stream.add(args);
        log.debug("Send Stream message: stream={}, messageId={}, maxLen={}", streamKey, messageId, maxLen);
        return messageId.toString();
    }

    /**
     * Read Message from Stream (Consumer Group Mode)
     */
    public Map<StreamMessageId, Map<String, String>> streamReadGroup(
            String streamKey, String groupName, String consumerName, int count) {
        RStream<String, String> stream = redissonClient.getStream(streamKey, StringCodec.INSTANCE);
        return stream.readGroup(groupName, consumerName,
            StreamReadGroupArgs.neverDelivered().count(count));
    }

    /**
     * Confirming message processed
     */
    public void streamAck(String streamKey, String groupName, StreamMessageId... ids) {
        RStream<String, String> stream = redissonClient.getStream(streamKey, StringCodec.INSTANCE);
        stream.ack(groupName, ids);
    }

    /**
     * Get Stream Length
     */
    public long streamLen(String streamKey) {
        RStream<String, String> stream = redissonClient.getStream(streamKey, StringCodec.INSTANCE);
        return stream.size();
    }

    // == sync, corrected by elderman == ====================

    /**
     * Get the atomic counter.
     */
    public RAtomicLong getAtomicLong(String key) {
        return redissonClient.getAtomicLong(key);
    }

    /**
     * & Self-increment
     */
    public long increment(String key) {
        return redissonClient.getAtomicLong(key).incrementAndGet();
    }

    /**
     * Shrink and return
     */
    public long decrement(String key) {
        return redissonClient.getAtomicLong(key).decrementAndGet();
    }

    // == sync, corrected by elderman == ====================

    /**
     * Add elements from the right of the list
     */
    public <T> void listRightPush(String key, T value) {
        RList<T> list = redissonClient.getList(key);
        list.add(value);
    }

    /**
     * Get all elements of the list
     */
    public <T> List<T> listGetAll(String key) {
        RList<T> list = redissonClient.getList(key);
        return list.readAll();
    }

    // == sync, corrected by elderman == @elder_man ====================

    /**
     * Get RedissonClitt (for advanced operations)
     */
    public RedissonClient getClient() {
        return redissonClient;
    }

    /**
     * Press Mode to Delete Key
     */
    public long deleteByPattern(String pattern) {
        RKeys keys = redissonClient.getKeys();
        return keys.deleteByPattern(pattern);
    }

    /**
     * Click Mode to Find Keys
     */
    public Iterable<String> findKeysByPattern(String pattern) {
        RKeys keys = redissonClient.getKeys();
        return keys.getKeys(KeysScanOptions.defaults().pattern(pattern));
    }
}
