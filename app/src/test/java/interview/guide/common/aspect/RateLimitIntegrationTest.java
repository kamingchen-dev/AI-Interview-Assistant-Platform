package interview.guide.common.aspect;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.redisson.Redisson;
import org.redisson.api.RScript;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.redisson.config.Config;
import org.springframework.core.io.ClassPathResource;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;


@DisplayName("限流功能集成测试（需要 Redis）")
@Disabled
class RateLimitIntegrationTest {

    private static final String REDIS_ADDRESS = "redis://localhost:6379";

    private RedissonClient redissonClient;
    private String luaScript;
    private String luaScriptSha;

    @BeforeEach
    void setUp() throws Exception {
        ClassPathResource resource = new ClassPathResource("scripts/rate_limit_single.lua");
        luaScript = new String(resource.getContentAsByteArray(), StandardCharsets.UTF_8);

        Config config = new Config();
        config.useSingleServer()
                .setAddress(REDIS_ADDRESS)
                .setDatabase(1)
                .setConnectionPoolSize(5)
                .setConnectionMinimumIdleSize(1);

        redissonClient = Redisson.create(config);
        redissonClient.getKeys().deleteByPattern("ratelimit:test*");

        luaScriptSha = redissonClient.getScript(StringCodec.INSTANCE).scriptLoad(luaScript);
    }

    @Test
    @DisplayName("验证限流：令牌充足时允许，耗尽时拒绝")
    void testRateLimit() {
        String key = "ratelimit:test:basic";
        long maxCount = 2;

        redissonClient.getBucket(key + ":value", StringCodec.INSTANCE).set(String.valueOf(maxCount));

        assertEquals(1L, executeLuaScript(key, maxCount));
        assertEquals(1L, executeLuaScript(key, maxCount));

        assertEquals(0L, executeLuaScript(key, maxCount));
    }

    @Test
    @DisplayName("验证多规则限流：逐条检查，任一规则不足即拒绝")
    void testMultiRule() {
        String globalKey = "ratelimit:test:multi:global";
        String ipKey = "ratelimit:test:multi:ip";
        long globalMax = 10;
        long ipMax = 1;

        redissonClient.getBucket(globalKey + ":value", StringCodec.INSTANCE).set("10");
        redissonClient.getBucket(ipKey + ":value", StringCodec.INSTANCE).set("1");

        assertEquals(1L, executeLuaScript(globalKey, globalMax));
        assertEquals(1L, executeLuaScript(ipKey, ipMax));

        assertEquals(1L, executeLuaScript(globalKey, globalMax));
        assertEquals(0L, executeLuaScript(ipKey, ipMax));
    }

    @Test
    @DisplayName("验证独立计数：不同维度拥有独立的令牌池")
    void testIndependentCountPerDimension() {
        String globalKey = "ratelimit:test:independent:global";
        String ipKey = "ratelimit:test:independent:ip";

        redissonClient.getBucket(globalKey + ":value", StringCodec.INSTANCE).set("2");
        redissonClient.getBucket(ipKey + ":value", StringCodec.INSTANCE).set("5");

        assertEquals(1L, executeLuaScript(globalKey, 2));
        assertEquals(1L, executeLuaScript(globalKey, 2));
        assertEquals(0L, executeLuaScript(globalKey, 2));

        assertEquals(1L, executeLuaScript(ipKey, 5));
    }

    private long executeLuaScript(String key, long maxCount) {
        RScript script = redissonClient.getScript(StringCodec.INSTANCE);

        Object[] args = {
                String.valueOf(System.currentTimeMillis()),
                String.valueOf(1),
                String.valueOf(1000),
                String.valueOf(maxCount),
                UUID.randomUUID().toString()
        };

        List<Object> keysList = Collections.singletonList(key);

        Object result = script.evalSha(
                RScript.Mode.READ_WRITE,
                luaScriptSha,
                RScript.ReturnType.VALUE,
                keysList,
                args
        );

        if (result instanceof Number) {
            return ((Number) result).longValue();
        } else if (result instanceof String) {
            return Long.parseLong((String) result);
        }
        throw new AssertionError("Unexpected result type: " + result);
    }

    @AfterEach
    void tearDown() {
        if (redissonClient != null) {
            redissonClient.getKeys().deleteByPattern("ratelimit:test*");
            redissonClient.shutdown();
        }
    }
}
