-- Atomic single-dimension rate limiting over a sliding time window.
-- The aspect invokes this script once per dimension.

-- KEYS[1]: rate-limit dimension key
-- ARGV[1]: current epoch time in milliseconds
-- ARGV[2]: requested token count
-- ARGV[3]: window size in milliseconds
-- ARGV[4]: maximum tokens allowed in the window
-- ARGV[5]: unique request identifier

local key = KEYS[1]
local now_ms = tonumber(ARGV[1])
local permits = tonumber(ARGV[2])
local interval = tonumber(ARGV[3])
local max_tokens = tonumber(ARGV[4])
local request_id = ARGV[5]

local value_key = key .. ":value"
local permits_key = key .. ":permits"

-- Start with the configured capacity when the bucket does not exist.
local current_val = tonumber(redis.call("get", value_key)) or max_tokens

-- Reclaim tokens whose window has expired.
local expired_values = redis.call("zrangebyscore", permits_key, 0, now_ms - interval)
if #expired_values > 0 then
    local expired_count = 0
    for _, v in ipairs(expired_values) do
        local p = tonumber(string.match(v, ":(%d+)$"))
        if p then
            expired_count = expired_count + p
        end
    end

    redis.call("zremrangebyscore", permits_key, 0, now_ms - interval)

    if expired_count > 0 then
        current_val = math.min(max_tokens, current_val + expired_count)
    end
end

-- Reject requests that exceed the remaining capacity.
if current_val < permits then
    return 0
end

-- Record the accepted request and consume its tokens.
local permit_record = request_id .. ":" .. permits
redis.call("zadd", permits_key, now_ms, permit_record)
redis.call("set", value_key, current_val - permits)

-- Keep the key for two windows, with a minimum TTL of one second.
local expire_time = math.ceil(interval * 2 / 1000)
if expire_time < 1 then expire_time = 1 end
redis.call("expire", value_key, expire_time)
redis.call("expire", permits_key, expire_time)

return 1
