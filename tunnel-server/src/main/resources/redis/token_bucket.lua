-- Atomic distributed Token Bucket rate limiter for NapTunnel
-- KEYS[1] = bucket key (e.g. rl:proxy:ip:myapp:1.2.3.4)
-- ARGV[1] = capacity (burst)
-- ARGV[2] = refill_rate_per_sec (float)
-- ARGV[3] = requested_tokens (usually 1)
-- Returns {allowed (0|1), remaining_tokens, reset_epoch_sec, retry_after_sec}

local now = redis.call('TIME')
local now_ms = tonumber(now[1]) * 1000 + math.floor(tonumber(now[2]) / 1000)

local capacity = tonumber(ARGV[1])
local rate = tonumber(ARGV[2])
local requested = tonumber(ARGV[3])

local data = redis.call('HMGET', KEYS[1], 'tokens', 'ts')
local tokens = tonumber(data[1])
local last_ts = tonumber(data[2])

if tokens == nil or last_ts == nil then
    tokens = capacity
    last_ts = now_ms
else
    local elapsed_sec = math.max(0, (now_ms - last_ts) / 1000.0)
    tokens = math.min(capacity, tokens + (elapsed_sec * rate))
    last_ts = now_ms
end

local allowed = 0
local retry_after = 0
if tokens >= requested then
    tokens = tokens - requested
    allowed = 1
else
    local deficit = requested - tokens
    retry_after = math.max(1, math.ceil(deficit / rate))
end

local fill_time_sec = math.ceil((capacity - tokens) / rate)
local reset_epoch = math.floor(now_ms / 1000) + fill_time_sec
local ttl_ms = math.max(60000, math.ceil((capacity / rate) * 2000))

redis.call('HSET', KEYS[1], 'tokens', tostring(tokens), 'ts', tostring(last_ts))
redis.call('PEXPIRE', KEYS[1], ttl_ms)

return {allowed, math.floor(tokens), reset_epoch, retry_after}
