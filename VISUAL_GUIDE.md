# Visual Diagrams & Flowcharts

## 1. Cache Key Generation Process (Visual)

```
INPUT:
┌─────────────────────────────────────┐
│ Prompt: "  WRITE an email  "        │
│ Model: "gemini-1.5-flash"           │
│ Temperature: 0.1                     │
└─────────────────────────────────────┘
            │
            ▼
┌─────────────────────────────────────┐
│ Step 1: NORMALIZE PROMPT            │
│ ─────────────────────────────────   │
│ "  WRITE an email  "                │
│       ↓ normalizeSpace()            │
│ "WRITE an email"                    │
│       ↓ toLowerCase()               │
│ "write an email"                    │
│       ↓ trim()                      │
│ "write an email"                    │
└─────────────────────────────────────┘
            │
            ▼
┌─────────────────────────────────────┐
│ Step 2: COMBINE WITH SEPARATORS     │
│ ─────────────────────────────────   │
│ "write an email|gemini-1.5-flash|0.1"
└─────────────────────────────────────┘
            │
            ▼
┌─────────────────────────────────────┐
│ Step 3: SHA-256 HASH                │
│ ─────────────────────────────────   │
│ Input: String bytes                 │
│ Output: 32 bytes (256 bits)         │
│ Raw: [0xAB, 0xCD, 0xEF, 0x12, ...]  │
└─────────────────────────────────────┘
            │
            ▼
┌─────────────────────────────────────┐
│ Step 4: HEX CONVERSION              │
│ ─────────────────────────────────   │
│ 0xAB → "ab"                         │
│ 0xCD → "cd"                         │
│ 0xEF → "ef"                         │
│ 0x12 → "12"                         │
│ ... (64 hex chars total)            │
└─────────────────────────────────────┘
            │
            ▼
┌─────────────────────────────────────┐
│ Step 5: ADD PREFIX                  │
│ ─────────────────────────────────   │
│ "abcdef123456..." (64 chars)        │
│       ↓ Add prefix                  │
│ "llm:abcdef123456..."               │
└─────────────────────────────────────┘
            │
            ▼
OUTPUT:
┌─────────────────────────────────────┐
│ "llm:abcdef1234567890abcd..."       │
│ (Total: 72 characters)              │
└─────────────────────────────────────┘
```

---

## 2. generateEmail() Flow - Decision Tree

```
                        START
                          │
                          ▼
                  ┌────────────────┐
                  │ Record Time T1 │
                  │ t1 = now()     │
                  └────────────────┘
                          │
                          ▼
                  ┌────────────────┐
                  │ Build Prompt   │
                  │ from request   │
                  └────────────────┘
                          │
                          ▼
              ┌──────────────────────────┐
              │ Generate Cache Key using │
              │ CacheService             │
              │ key = generateCacheKey() │
              └──────────────────────────┘
                          │
                          ▼
              ┌──────────────────────────┐
              │ getCachedResponse(key)   │
              │ Query Redis              │
              └──────────────────────────┘
                          │
                ┌─────────┴──────────┐
                │                    │
             FOUND              NOT FOUND
                │                    │
                ▼                    ▼
        ┌──────────────┐     ┌──────────────┐
        │ CACHE HIT ✅  │     │ CACHE MISS   │
        │              │     │              │
        │ Log: "HIT"   │     │ Log: "MISS"  │
        │              │     │              │
        │ Prepare      │     │ callLLM()    │
        │ response:    │     │ - Build req  │
        │ - email:     │     │ - POST req   │
        │   cached     │     │ - Parse JSON │
        │ - fromCache: │     │ - Extract    │
        │   true       │     │   text       │
        │ - time:      │     │              │
        │   elapsed    │     │ cacheResponse│
        │              │     │ - Check temp │
        │              │     │ - Store TTL  │
        │              │     │ - Log "stored"
        │              │     │              │
        │              │     │ Prepare      │
        │              │     │ response:    │
        │              │     │ - email:     │
        │              │     │   generated  │
        │              │     │ - fromCache: │
        │              │     │   false      │
        │              │     │ - time:      │
        │              │     │   elapsed    │
        │              │     │              │
        └──────────────┘     └──────────────┘
                │                    │
                └─────────┬──────────┘
                          │
                          ▼
                  ┌───────────────────┐
                  │ Return Response   │
                  │ to Client         │
                  └───────────────────┘
                          │
                          ▼
                        END
```

---

## 3. Cache HIT vs MISS Timeline

```
TIMELINE: Single Day

09:00:00 ┌─ Request 1 (boss@company.com, Q1 Report)
         │  └─ Cache MISS
         │  └─ Call LLM (2 seconds)
         │  └─ Response: 2050ms
         │  └─ Store in Redis (TTL = 1 hour)
         │  └─ Expires: 10:00:00
         │
         │  ┌──────────────────────────────┐
         │  │ REDIS CACHE STATE            │
         │  │ llm:f2a8b3... → "Dear Boss..." │
         │  │ TTL: 1 hour                  │
         │  └──────────────────────────────┘
         │
09:15:00 ├─ Request 2 (boss@company.com, Q1 Report) ← IDENTICAL
         │  └─ Cache HIT ✅
         │  └─ No LLM call
         │  └─ Response: 4ms
         │  └─ TIME SAVED: 2046ms
         │
09:45:00 ├─ Request 3 (client@external.com, Proposal) ← DIFFERENT
         │  └─ Cache MISS (different key)
         │  └─ Call LLM (2 seconds)
         │  └─ Response: 2050ms
         │  └─ Store in Redis (TTL = 1 hour)
         │  └─ Expires: 10:45:00
         │
         │  ┌──────────────────────────────┐
         │  │ REDIS CACHE STATE (Updated)  │
         │  │ llm:f2a8b3... → "Dear Boss..." │
         │  │ TTL: 15 minutes (before exp) │
         │  │                              │
         │  │ llm:a7b2c9... → "Dear Client..."│
         │  │ TTL: 1 hour                  │
         │  └──────────────────────────────┘
         │
10:30:00 ├─ Request 4 (boss@company.com, Q1 Report) ← SAME AS 1 & 2
         │  └─ Cache MISS (key expired at 10:00:00)
         │  └─ Call LLM (2 seconds)
         │  └─ Response: 2050ms
         │  └─ Store in Redis (new TTL = 1 hour)
         │
10:45:00 ├─ Redis auto-deletes llm:a7b2c9... (TTL expired)
         │
         │  ┌──────────────────────────────┐
         │  │ REDIS CACHE STATE (Updated)  │
         │  │ llm:f2a8b3... → "Dear Boss..." │
         │  │ TTL: 30 minutes              │
         │  │                              │
         │  │ llm:a7b2c9... → DELETED      │
         │  └──────────────────────────────┘


COST ANALYSIS
─────────────────────────────────────
Total Requests: 4
LLM Calls: 3 (req 1, 3, 4)
Cache HITs: 1 (req 2)

Cost Breakdown:
├─ Without Cache: 4 × $0.001 = $0.004
├─ With Cache: 3 × $0.001 = $0.003
└─ Savings: $0.001 (25%)

Time Analysis:
├─ Without Cache: 4 × 2050ms = 8200ms
├─ With Cache: 2050 + 4 + 2050 + 2050 = 6154ms
└─ Improvement: 2046ms faster (25%)
```

---

## 4. Temperature-Based Caching Decision

```
                    Request with Temperature
                            │
                            ▼
                 Is caching enabled?
                  (cache.enabled=true)
                    │           │
                   YES          NO
                    │           │
                    ▼           ▼
           Is temperature ≤   Skip
           max-temp (0.3)?    Caching
                │
          ┌─────┴──────┐
          │            │
         YES           NO
          │            │
          ▼            ▼
        CACHE      DO NOT
        Response   CACHE
          │        Response
          │            │
          ▼            ▼
      STORE in    CONTINUE
      REDIS       WITHOUT
      WITH TTL    CACHING
          │
          ▼
      Response to
      Client

EXAMPLES BY TEMPERATURE
────────────────────────────────────
temperature = 0.0
├─ Deterministic ✅
├─ Same input → Same output always
├─ Decision: CACHE ✅
└─ Use case: Professional emails

temperature = 0.1
├─ Professional ✅
├─ Mostly consistent with minor variations
├─ Decision: CACHE ✅
└─ Use case: Business correspondence

temperature = 0.3
├─ Threshold ✅
├─ Boundary between deterministic/creative
├─ Decision: CACHE ✅ (at boundary)
└─ Use case: Semi-formal writing

temperature = 0.5
├─ Creative ⚠️
├─ Moderate randomness
├─ Decision: DO NOT CACHE ❌
└─ Use case: Blog posts, creative writing

temperature = 0.8
├─ Very creative ❌
├─ High randomness
├─ Decision: DO NOT CACHE ❌
└─ Use case: Brainstorming, new ideas

temperature = 1.0
├─ Maximum randomness ❌
├─ Each call likely different
├─ Decision: DO NOT CACHE ❌
└─ Use case: Random generation
```

---

## 5. Redis Storage Structure

```
REDIS DATABASE
───────────────────────────────────────────────────────────

┌─ KEY SPACE ────────────────────────────────────┐
│                                                │
│ Keys stored with pattern: "llm:*"              │
│                                                │
│ ┌─────────────────────────────────────────┐   │
│ │ KEY: llm:a1b2c3d4e5f6g7h8...           │   │
│ │ TYPE: String                            │   │
│ │ VALUE: "Dear Client,\n\nThank you..."  │   │
│ │ SIZE: ~500-2000 bytes                   │   │
│ │ TTL: 3600 seconds (1 hour)              │   │
│ │ CREATED: 2026-04-18 09:00:00            │   │
│ │ EXPIRES: 2026-04-18 10:00:00            │   │
│ └─────────────────────────────────────────┘   │
│                                                │
│ ┌─────────────────────────────────────────┐   │
│ │ KEY: llm:i9j0k1l2m3n4o5p6...           │   │
│ │ TYPE: String                            │   │
│ │ VALUE: "Hi Boss,\n\nPlease find..."    │   │
│ │ SIZE: ~400-1500 bytes                   │   │
│ │ TTL: 1200 seconds (20 minutes)          │   │
│ │ CREATED: 2026-04-18 09:40:00            │   │
│ │ EXPIRES: 2026-04-18 10:00:00            │   │
│ └─────────────────────────────────────────┘   │
│                                                │
│ ┌─────────────────────────────────────────┐   │
│ │ KEY: llm:q7r8s9t0u1v2w3x4...           │   │
│ │ TYPE: String                            │   │
│ │ VALUE: "Dear Sir or Madam,\n\nI..."    │   │
│ │ SIZE: ~600-2500 bytes                   │   │
│ │ TTL: 3520 seconds (58 min 40 sec)       │   │
│ │ CREATED: 2026-04-18 09:01:00            │   │
│ │ EXPIRES: 2026-04-18 10:00:00            │   │
│ └─────────────────────────────────────────┘   │
│                                                │
└────────────────────────────────────────────────┘

OPERATIONS
──────────────────────────────────────────────────────────

SET (Store):
┌──────────────────────────┐
│ Command:                 │
│ SET llm:a1b2c3... VALUE  │
│ EX 3600 (1 hour)         │
│                          │
│ Result: OK               │
└──────────────────────────┘

GET (Retrieve):
┌──────────────────────────┐
│ Command:                 │
│ GET llm:a1b2c3...       │
│                          │
│ Result:                  │
│ "Dear Client,..."        │
│ (or nil if not found)    │
└──────────────────────────┘

DEL (Delete):
┌──────────────────────────┐
│ Command:                 │
│ DEL llm:a1b2c3...       │
│                          │
│ Result:                  │
│ 1 (deleted)              │
│ 0 (not found)            │
└──────────────────────────┘

TTL EXPIRATION:
┌──────────────────────────┐
│ At expiration time:      │
│ ├─ Redis detects TTL=0   │
│ ├─ Automatically deletes  │
│ │  the key               │
│ └─ GET returns nil       │
└──────────────────────────┘

MEMORY USAGE
──────────────────────────────────────────────────────────

Per Entry:
├─ Key overhead: ~60 bytes
├─ Value average: ~1000 bytes
├─ Metadata (TTL, type): ~50 bytes
└─ Total per entry: ~1110 bytes

Example Cache Size:
├─ 100 entries: ~111 KB
├─ 1000 entries: ~1.1 MB
├─ 10000 entries: ~11 MB
└─ 100000 entries: ~111 MB
```

---

## 6. Complete Request-Response Cycle

```
┏━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┓
┃ CLIENT (Browser/API Client)                      ┃
┗━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┛
                    │
                    │ (1) HTTP POST
                    │ /api/ai/generate-email
                    │ {recipient, subject, ...}
                    ▼
┏━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┓
┃ SPRING BOOT SERVER (Port 8080)                   ┃
┃                                                   ┃
┃ ┌────────────────────────────────────────┐      ┃
┃ │ AIController.generateEmail()           │      ┃
┃ │ (2) Parse request                      │      ┃
┃ │ (3) Call EmailGenerationService        │      ┃
┃ └────────────────────────────────────────┘      ┃
┃     │                                             ┃
┃     ▼                                             ┃
┃ ┌────────────────────────────────────────┐      ┃
┃ │ EmailGenerationService.generateEmail() │      ┃
┃ │                                        │      ┃
┃ │ (4) Build prompt                       │      ┃
┃ │ (5) Call CacheService.generateKey()    │      ┃
┃ │ (6) Call CacheService.getCachedResp()  │      ┃
┃ └────────────────────────────────────────┘      ┃
┃     │                                             ┃
┃     ├─────────────────────────────────────┐      ┃
┃     │                                     │      ┃
┃     ▼ (CACHE HIT)                ▼ (CACHE MISS)  ┃
┃ ┌───────────────┐         ┌──────────────────┐  ┃
┃ │ Return cached │         │ Call LLM API     │  ┃
┃ │ from Redis    │         │ (needs to be)    │  ┃
┃ │ (4ms)         │         │                  │  ┃
┃ └───────────────┘         └──────────────────┘  ┃
┃                                   │              ┃
┃     (fromCache=true)             ▼              ┃
┃                           (7) Cache response    ┃
┃                           (8) Return response   ┃
┃                                (2500ms)         ┃
┃     (fromCache=false)                           ┃
┃                                                  ┃
└━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┛
                    │ (9) HTTP 200 Response
                    │ {generatedEmail, cacheKey,
                    │  fromCache, processingTimeMs}
                    ▼
┏━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┓
┃ CLIENT (Receives Response)                       ┃
┗━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┛
```

---

## 7. Service Dependencies Diagram

```
┌─────────────────────────────────────────────────┐
│ EmailGenerationService                          │
│ ──────────────────────────────────────────────  │
│ Responsibilities:                               │
│ • Orchestrate email generation                  │
│ • Cache-aware request handling                  │
│ • LLM integration                               │
└─────────────────────────────────────────────────┘
        │                 │                 │
        ▼                 ▼                 ▼
┌──────────────────┐  ┌──────────────────┐  ┌──────────────┐
│ WebClient        │  │ ObjectMapper     │  │ CacheService │
│ ──────────────   │  │ ──────────────   │  │ ──────────── │
│ Dependencies:    │  │ Dependencies:    │  │ Dependencies:│
│ • Netty/Reactor  │  │ • Jackson        │  │ • Redis      │
│ • HTTP protocol  │  │ • JSON parsing   │  │ • MessageDg  │
│ • SSL/TLS        │  │                  │  │ • Config     │
│                  │  │                  │  │              │
│ Provides:        │  │ Provides:        │  │ Provides:    │
│ • POST requests  │  │ • JSON→Object    │  │ • Cache key  │
│ • Response body  │  │ • Object→JSON    │  │ • Cache ops  │
│ • Error handling │  │                  │  │ • TTL mgmt   │
└──────────────────┘  └──────────────────┘  └──────────────┘
        │                                            │
        │                                            ▼
        │                                  ┌─────────────────┐
        │                                  │ Redis Database  │
        │                                  │ ─────────────   │
        │                                  │ In-memory store │
        │                                  │ Key-value pairs │
        │                                  │ With TTL        │
        │                                  └─────────────────┘
        │
        ▼
┌──────────────────────────────────┐
│ Gemini LLM API                   │
│ ───────────────────────────────  │
│ https://generativelanguage...   │
│ • Generate content               │
│ • Response in JSON format        │
└──────────────────────────────────┘
```

---

## 8. Error Handling Flow

```
generateEmail(request)
    │
    ├─ Try to build prompt
    │  ├─ Success → Continue
    │  └─ Error → NullPointerException
    │
    ├─ Try to generate cache key
    │  ├─ Success → Continue
    │  └─ Error → SHA-256 unavailable
    │          └─ Fallback to hashCode()
    │
    ├─ Try to get cached response
    │  ├─ Success (found) → Return cached
    │  ├─ Success (not found) → Continue
    │  └─ Error (Redis down) → Exception
    │
    ├─ Try to call LLM
    │  ├─ Success → Continue
    │  └─ Error:
    │     ├─ Network timeout → Retry 2x
    │     ├─ Auth error → Throw
    │     └─ Parse error → Exception
    │
    ├─ Try to cache response
    │  ├─ Success → Continue
    │  ├─ Temperature too high → Skip
    │  └─ Error (Redis down) → Log warning
    │
    └─ Return response to client
       (Success or error message)
```

---

## 9. Configuration Properties

```
application.yml
─────────────────────────────────────────────────

spring:
  data:
    redis:
      host: localhost          ← Redis server hostname
      port: 6379              ← Redis server port
      timeout: 2000ms         ← Connection timeout
      # password: secret      ← Optional auth

cache:
  enabled: true               ← Toggle caching on/off
  ttl-hours: 1               ← Cache expiration (hours)
  max-temperature: 0.3       ← Max temp for caching

api:
  key: YOUR_GEMINI_API_KEY   ← Gemini API key

ENVIRONMENT OVERRIDES
──────────────────────────────────────────────────
export SPRING_DATA_REDIS_HOST=redis.prod.com
export SPRING_DATA_REDIS_PORT=6380
export CACHE_ENABLED=true
export CACHE_TTL_HOURS=24
export API_KEY=${GEMINI_KEY}
```

---

## 10. Performance Metrics Graph

```
RESPONSE TIME DISTRIBUTION
───────────────────────────────────────────

         │
   3000ms├─ ✖ ✖ ✖  (Cache MISS)
         │  ✖ ✖ ✖ ✖ ✖
   2500ms├─ ✖ ✖ ✖
         │  ✖ ✖ ✖ ✖
   2000ms├─ ✖ ✖
         │
   1500ms├─ ✖
         │
   1000ms├
         │
    500ms├
         │
      5ms├ ● ● ● ● ●  (Cache HIT)
         │ ● ● ● ● ●
      1ms├ ● ● ●
         ├─────────────────────────────
         │ Request #


CACHE HIT RATIO OVER TIME
─────────────────────────────────────────────

100%├
    │               ╱─────────────────
 80%├          ╱───
    │     ╱───
 60%├ ───
    │
 40%├
    │
 20%├
    │
  0%├─────────────────────────────────
    0h   2h   4h   6h   8h   10h   12h
            Time

Description:
├─ Initial requests: All MISS (0%)
├─ After 30min: Mixed HIT/MISS (~50%)
├─ After 1-2 hours: High HIT ratio (~80%)
└─ Plateau: Stable ratio based on request pattern
```

---

This visual guide complements the detailed explanations in the other documents!


