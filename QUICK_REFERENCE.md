# Quick Reference Guide - Method Explanations

## EmailGenerationService Methods

### 1️⃣ Constructor
```java
@Autowired
public EmailGenerationService(WebClient.Builder webClientBuilder, 
                             ObjectMapper objectMapper, 
                             CacheService cacheService)
```
**WHAT**: Initialize service with dependencies
**WHY**: Enable HTTP calls to LLM, JSON parsing, and caching
**HOW**: Spring DI injects three beans

| Component | Purpose |
|-----------|---------|
| WebClient | Make HTTP requests to Gemini API |
| ObjectMapper | Parse/serialize JSON |
| CacheService | Handle all cache operations |

---

### 2️⃣ generateEmail() - Main Flow
```
User Request 
  → Generate Cache Key 
  → Check Cache 
  → HIT: Return cached 
  → MISS: Call LLM → Cache → Return
```

**WHAT**: Main orchestration method
**WHY**: 
- Avoid redundant LLM calls
- Improve performance
- Reduce costs
- Track cache hits/misses

**HOW**:
1. Measure start time
2. Generate unique cache key
3. Query Redis cache
4. If found: return immediately ✅
5. If not found: call LLM ➡️ cache result ➡️ return

**Metrics**:
- Cache HIT: ~1-5ms
- Cache MISS: ~2-3 seconds

---

### 3️⃣ buildPrompt()
```
EmailRequest → String.format() → LLM Prompt
```

**WHAT**: Construct LLM instruction
**WHY**: Format user requirements into actionable prompt
**HOW**: Template + user parameters

```
Template:
"You are a professional email writer. Generate a {tone} email 
to {recipient} with subject '{subject}'. Context: {context}. 
Make it concise and appropriate for the recipient."

Example:
Input: tone="professional", recipient="boss@company.com", 
       subject="Q1 Report", context="Sales up 20%"

Output: "You are a professional email writer. Generate a 
professional email to boss@company.com with subject 'Q1 Report'. 
Context: Sales up 20%. Make it concise and appropriate for 
the recipient."
```

---

### 4️⃣ callLLM()
```
Build JSON → POST /v1beta/models/{model}:generateContent
  → Parse Response → Extract Text
```

**WHAT**: Make actual API call to Gemini
**WHY**: Generate AI content
**HOW**:
1. Format request body (Gemini API structure)
2. Send POST request with prompt
3. Wait for response (1-3 seconds)
4. Parse JSON response
5. Extract generated email text

**Request Format**:
```json
{
  "contents": [{
    "parts": [{
      "text": "Your prompt..."
    }]
  }]
}
```

**Response Format**:
```json
{
  "candidates": [{
    "content": {
      "parts": [{
        "text": "Generated email..."
      }]
    }
  }]
}
```

---

## CacheService Methods

### 1️⃣ generateCacheKey()
```
Input (prompt, model, temperature)
  → Normalize (trim, lowercase)
  → Combine with separators
  → SHA-256 hash
  → Add prefix
  → Output: "llm:a1b2c3..."
```

**WHAT**: Generate unique, deterministic cache key
**WHY**: 
- Same request = Same key
- Different request = Different key
- Collision-free hashing

**HOW**:
```
Step 1: Normalize prompt
  "  WRITE an email  " → "write an email"
  
Step 2: Combine
  "write an email|gemini-1.5-flash|0.1"
  
Step 3: SHA-256 hash
  Input bytes → 32 bytes (256-bit) hash
  
Step 4: Convert to hex
  32 bytes → 64 hex characters
  
Step 5: Add prefix
  "llm:" + hex string = "llm:a1b2c3d4..."
```

**Why Deterministic**:
```
Input A: "write email to client"
         Temperature: 0.1
         Model: "gemini-1.5-flash"
         → Cache Key: "llm:aabbccdd..."

Input B: "write email to client"  ← Same
         Temperature: 0.1          ← Same
         Model: "gemini-1.5-flash" ← Same
         → Cache Key: "llm:aabbccdd..." ✅ SAME

Input C: "write email to boss"   ← Different
         Temperature: 0.1         ← Same
         Model: "gemini-1.5-flash" ← Same
         → Cache Key: "llm:eeff0011..." ✅ DIFFERENT
```

---

### 2️⃣ getCachedResponse()
```
Check if enabled? 
  → Query Redis (key)
  → Found? Log HIT
  → Not found? Log MISS
  → Return result (or null)
```

**WHAT**: Retrieve cached response from Redis
**WHY**: Check before making expensive API call
**HOW**:
1. Check if caching enabled (config)
2. Query Redis database
3. Log result (HIT/MISS)
4. Return response or null

**Logging**:
```
Cache HIT:  INFO: Cache HIT for key: llm:a1b2c3...
Cache MISS: INFO: Cache MISS for key: llm:a1b2c3...
```

**Performance**:
- Redis lookup: ~1-5ms
- vs LLM call: ~2000-3000ms
- Speedup: 400-3000x faster

---

### 3️⃣ cacheResponse()
```
Check enabled?
  → Check temperature?
  → Set in Redis with TTL
  → Log completion
```

**WHAT**: Store response in Redis with TTL
**WHY**: 
- Reuse for identical requests
- Automatic expiration
- Reduce costs

**HOW**:
1. Check if caching enabled
2. Check if temperature ≤ 0.3 (max threshold)
3. Store in Redis: SET key value EX 3600
4. Log success

**Temperature Logic**:
```
temperature = 0.0 → Deterministic ✅ CACHE
temperature = 0.1 → Professional ✅ CACHE
temperature = 0.3 → Threshold ✅ CACHE
temperature = 0.5 → Creative ❌ SKIP
temperature = 1.0 → Random ❌ SKIP

WHY: Low temp = same output always
     High temp = different output each time
     Caching high-temp responses is wasteful
```

**TTL Expiration**:
```
Config: cache.ttl-hours=1

Time 09:00 - Store: SET key value EX 3600
           Expires: 10:00

Time 09:30 - Query: Cache HIT ✅

Time 10:05 - Query: Cache MISS ❌ (expired)
           (Automatic deletion by Redis)
```

---

### 4️⃣ invalidateCache()
```
Delete key from Redis
  → Log if deleted (true/false)
```

**WHAT**: Manually remove cache entry
**WHY**: 
- Force refresh
- Fix corrupted cache
- Update stale data

**HOW**:
1. Call Redis DELETE command
2. Log result

**Use Cases**:
```
1. Admin invalidates cache
   DELETE /api/ai/cache/llm:a1b2c3...
   → Next request gets fresh response

2. Bug fix applied
   Invalidate → Users get new version

3. Data updated
   Email templates changed → Invalidate → Regenerate
```

---

## Side-by-Side Comparison

### Cache HIT vs MISS

| Aspect | HIT | MISS |
|--------|-----|------|
| **Speed** | 1-5ms | 2-3 seconds |
| **LLM Call** | ❌ No | ✅ Yes |
| **Network** | Redis (~1ms) | Gemini (~100ms each way) |
| **Processing** | None | Gemini processes (1-2s) |
| **Cost** | $0 | ~$0.001-0.01 |
| **freshCache** | Yes (already stored) | Yes (just generated) |
| **Logs** | "Cache HIT" | "Cache MISS" → "Cached response" |

---

## Configuration Reference

```yaml
cache:
  enabled: true              # Enable/disable caching
  ttl-hours: 1              # Cache expiration time
  max-temperature: 0.3      # Max temp for caching

api:
  key: YOUR_GEMINI_KEY      # Gemini API key
```

---

## Example Request Flow

### Request 1 (09:00:00)
```
POST /api/ai/generate-email
{
  "recipient": "boss@company.com",
  "subject": "Report",
  "context": "Q1 results",
  "tone": "professional",
  "temperature": 0.1
}

LOGS:
  Cache MISS → Build prompt → Call LLM (2s) → Parse → Cache
  Cached response for key: llm:f2a8...
  
RESPONSE:
  processingTimeMs: 2050
  fromCache: false
```

### Request 2 (09:05:00) - IDENTICAL
```
POST /api/ai/generate-email
{
  "recipient": "boss@company.com",
  "subject": "Report",
  "context": "Q1 results",
  "tone": "professional",
  "temperature": 0.1
}

LOGS:
  Cache HIT for key: llm:f2a8...
  
RESPONSE:
  processingTimeMs: 4
  fromCache: true
```

### Cost & Time Savings
```
2 Requests:
├─ Without cache: 2 × 2000ms = 4000ms, 2 LLM calls
├─ With cache: 2000ms + 4ms = 2004ms, 1 LLM call
├─ Time saved: 1996ms (50%)
└─ Cost saved: 1 LLM call (~$0.001)
```

---

## Common Scenarios

### ✅ When Cache Helps
- Multiple users making same request
- Repetitive email templates
- Report generation
- Low-temperature requests
- High-frequency queries

### ❌ When Cache Doesn't Help
- High-temperature requests (0.5+)
- Every request is unique
- Real-time personalization
- Creative writing
- Test/debugging phase

### ⚠️ Cache Invalidation
```
Problems:
├─ LLM behavior changes → Old cache wrong
├─ Email template updated → Cached outdated
└─ Bug discovered → Need fresh generation

Solutions:
├─ Manual DELETE endpoint
├─ TTL expiration (1 hour)
└─ Disable caching temporarily
```

---

## Monitoring & Debugging

### Log Patterns
```
Healthy Cache:
├─ Mix of HIT and MISS logs
├─ MISS followed by "Cached response..."
└─ Regular HIT logs after MISS

Problem Indicators:
├─ Always MISS → Cache not working
├─ Never MISS → Cache too large/broad
├─ Temperature warnings → Wrong config
└─ Connection errors → Redis down
```

### Metrics to Track
```
cache_hit_ratio = HIT_COUNT / (HIT_COUNT + MISS_COUNT)
  Healthy: 60-80%
  Low: Check if cache.enabled=true
  
avg_response_time (HIT) = ~5ms
avg_response_time (MISS) = ~2500ms

cache_size = number of keys in Redis
  Monitor: don't exceed Redis memory limit
```

---

## Key Formulas

### Cache Key Generation
```
Key = "llm:" + SHA256(
  trim(lowercase(prompt)) + 
  "|" + 
  model + 
  "|" + 
  temperature
)
```

### Performance Gain
```
Time_Saved = (HIT_Count × Response_Time_MISS) - 
             (HIT_Count × Response_Time_HIT)
           = (HIT_Count × 2495ms)

Cost_Saved = (HIT_Count - MISS_Count × 0.001)
```

### TTL Duration
```
Entry_Expires_At = Now + TTL_Hours
                 = Now + 1 hour
                 = Auto-deleted after 1 hour
```

---

## Summary

**EmailGenerationService**: Orchestrates email generation with caching
- `generateEmail()`: Main entry point (checks cache, calls LLM)
- `buildPrompt()`: Formats LLM instruction
- `callLLM()`: Makes actual API call

**CacheService**: Manages all caching operations
- `generateCacheKey()`: Creates unique key from request
- `getCachedResponse()`: Retrieves from Redis
- `cacheResponse()`: Stores in Redis with TTL
- `invalidateCache()`: Manual cleanup

**Result**: 50-90% faster responses, 50-90% fewer LLM API calls! 🚀


