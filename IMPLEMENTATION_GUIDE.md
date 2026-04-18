# Email Generation Service & Cache Service - Complete Explanation

## Table of Contents
1. [EmailGenerationService](#emailgenerationservice)
2. [CacheService](#cacheservice)
3. [Integration Flow](#integration-flow)
4. [Real-World Example](#real-world-example)

---

## EmailGenerationService

### Overview
The `EmailGenerationService` is responsible for generating professional emails using Google's Gemini LLM API, with Redis caching integration to improve performance and reduce API costs.

---

### Method 1: Constructor

#### Code
```java
@Autowired
public EmailGenerationService(WebClient.Builder webClientBuilder, ObjectMapper objectMapper, CacheService cacheService) {
    this.webClient = webClientBuilder.baseUrl("https://generativelanguage.googleapis.com").build();
    this.objectMapper = objectMapper;
    this.cacheService = cacheService;
}
```

#### WHAT?
The constructor initializes three dependencies:
1. **WebClient**: For making HTTP requests to Gemini API
2. **ObjectMapper**: For JSON parsing/serialization (Jackson)
3. **CacheService**: For cache operations

#### WHY?
- **Dependency Injection**: Spring manages object lifecycle
- **Separation of Concerns**: Each dependency has a specific role
- **Testability**: Easy to mock dependencies in unit tests
- **Base URL Setup**: Prepares WebClient for Gemini API requests

#### HOW?
```
WebClient.Builder → Configure base URL → Build WebClient instance
```

**Advantages**:
- Builder pattern for flexible configuration
- BaseUrl eliminates repetition in API calls
- JSON processing capability for LLM responses

---

### Method 2: generateEmail

#### Code
```java
public EmailResponse generateEmail(EmailRequest request) {
    long startTime = System.currentTimeMillis();  // ①

    // Generate cache key
    String cacheKey = cacheService.generateCacheKey(  // ②
        buildPrompt(request),
        request.getModel(),
        request.getTemperature()
    );

    // Check cache first
    String cachedResponse = cacheService.getCachedResponse(cacheKey);  // ③
    if (cachedResponse != null) {  // ④ CACHE HIT
        EmailResponse response = new EmailResponse();
        response.setGeneratedEmail(cachedResponse);
        response.setCacheKey(cacheKey);
        response.setFromCache(true);
        response.setProcessingTimeMs(System.currentTimeMillis() - startTime);
        return response;
    }

    // Cache miss - call LLM  // ⑤ CACHE MISS
    String generatedEmail = callLLM(buildPrompt(request), request.getModel());  // ⑥
    cacheService.cacheResponse(cacheKey, generatedEmail, request.getTemperature());  // ⑦

    // Build response  // ⑧
    EmailResponse response = new EmailResponse();
    response.setGeneratedEmail(generatedEmail);
    response.setCacheKey(cacheKey);
    response.setFromCache(false);
    response.setProcessingTimeMs(System.currentTimeMillis() - startTime);

    return response;  // ⑨
}
```

#### WHAT?
The main orchestration method that:
1. Measures execution time
2. Generates a cache key from request parameters
3. Checks if response exists in Redis
4. Returns cached response OR fetches from LLM and caches it

#### WHY?
- **Efficiency**: Avoid redundant LLM calls for identical requests
- **Cost Reduction**: LLM APIs are expensive; caching saves money
- **Performance**: Cached responses return in milliseconds vs seconds for API calls
- **Observability**: Tracks whether response came from cache

#### HOW?

```
Step ① - Measure Time
│
├─ startTime = System.currentTimeMillis()
│  (Records start time for performance tracking)
│
Step ② - Generate Cache Key
│
├─ Calls: cacheService.generateCacheKey(prompt, model, temperature)
│  Returns: "llm:a1b2c3d4..." (deterministic SHA-256 hash)
│  Why: Unique identifier for this specific request
│
Step ③ - Check Cache
│
├─ Calls: cacheService.getCachedResponse(cacheKey)
│  Returns: String response OR null
│  (Queries Redis database)
│
Step ④ - Cache HIT Path
│
├─ If cachedResponse != null
│  ├─ Create response object
│  ├─ Set generatedEmail = cachedResponse
│  ├─ Set fromCache = true
│  ├─ Set processingTimeMs
│  └─ Return immediately (FAST!)
│
Step ⑤ - Cache MISS Path
│
├─ If cachedResponse == null
│  └─ Continue to step ⑥
│
Step ⑥ - Call LLM API
│
├─ Calls: callLLM(prompt, model)
│  ├─ Makes HTTP POST to Gemini API
│  ├─ Waits for response
│  └─ Parses JSON response
│  (Takes 1-3 seconds usually)
│
Step ⑦ - Store in Cache
│
├─ Calls: cacheService.cacheResponse(key, email, temperature)
│  ├─ Checks if temperature ≤ 0.3
│  ├─ If yes: Stores in Redis with 1-hour TTL
│  └─ If no: Skips caching
│
Step ⑧ - Build Response Object
│
├─ Create EmailResponse
├─ Set properties:
│  ├─ generatedEmail (from LLM)
│  ├─ cacheKey (for debugging)
│  ├─ fromCache = false
│  └─ processingTimeMs
│
Step ⑨ - Return Response
│
└─ Return EmailResponse to client
```

#### Key Comparison: Cache HIT vs MISS

| Aspect | Cache HIT | Cache MISS |
|--------|-----------|-----------|
| Time | ~1-5ms | ~2000-3000ms |
| LLM API Call | ❌ No | ✅ Yes |
| Redis Query | ✅ Yes | ✅ Yes |
| Cost | $0 | ~$0.001-0.01 |
| Response Status | `"fromCache": true` | `"fromCache": false` |

---

### Method 3: buildPrompt

#### Code
```java
private String buildPrompt(EmailRequest request) {
    return String.format(
        "You are a professional email writer. Generate a %s email to %s with subject '%s'. " +
        "Context: %s. Make it concise and appropriate for the recipient.",
        request.getTone(),
        request.getRecipient(),
        request.getSubject(),
        request.getContext()
    );
}
```

#### WHAT?
Constructs a detailed prompt for the LLM based on user's email requirements.

#### WHY?
- **Consistency**: All emails generated with same system instruction
- **LLM Guidance**: Clear instructions produce better results
- **User Customization**: Incorporates tone, recipient, subject, context

#### HOW?
```
EmailRequest {
  tone: "professional",
  recipient: "john@example.com",
  subject: "Project Update",
  context: "Q1 deliverables"
}
    ↓
String.format() fills template
    ↓
Prompt: "You are a professional email writer. Generate a professional email 
to john@example.com with subject 'Project Update'. Context: Q1 deliverables. 
Make it concise and appropriate for the recipient."
    ↓
Sent to LLM
```

#### Example Output Prompt
```
You are a professional email writer. Generate a professional email to 
client@acme.com with subject 'Monthly Report'. Context: Sales performance 
increased by 25%. Make it concise and appropriate for the recipient.
```

---

### Method 4: callLLM

#### Code
```java
private String callLLM(String prompt, String model) {
    Map<String, Object> requestBody = Map.of(  // ①
        "contents", List.of(Map.of("parts", List.of(Map.of("text", prompt))))
    );

    String responseJson = webClient.post()  // ②
        .uri("/v1beta/models/" + model + ":generateContent?key=" + apiKey)
        .header("Content-Type", "application/json")
        .bodyValue(requestBody)
        .retrieve()
        .bodyToMono(String.class)
        .block();

    try {  // ③
        JsonNode jsonNode = objectMapper.readTree(responseJson);
        return jsonNode.path("candidates").get(0)  // ④
            .path("content").path("parts").get(0)
            .path("text").asText();
    } catch (Exception e) {  // ⑤
        log.error("Error parsing LLM response", e);
        throw new RuntimeException("Failed to generate email", e);
    }
}
```

#### WHAT?
Makes an actual API call to Google's Gemini LLM and extracts the generated text.

#### WHY?
- **LLM Integration**: Core AI functionality
- **Error Handling**: Catches parsing errors
- **Response Extraction**: Navigates complex JSON structure

#### HOW?

```
Step ① - Build Request Body (JSON Structure)
│
├─ Format for Gemini API:
│  {
│    "contents": [
│      {
│        "parts": [
│          {
│            "text": "Your prompt here..."
│          }
│        ]
│      }
│    ]
│  }
│
├─ Why this structure? Gemini API specification
│
Step ② - Make HTTP POST Request
│
├─ WebClient.post()
│  ├─ URI: "https://generativelanguage.googleapis.com/v1beta/models/gemini-1.5-flash:generateContent?key=YOUR_KEY"
│  ├─ Headers: Content-Type=application/json
│  ├─ Body: requestBody (JSON from Step ①)
│  ├─ .retrieve(): Gets response
│  ├─ .bodyToMono(String.class): Converts to reactive String
│  └─ .block(): Waits for response (synchronous)
│
│  Timeline:
│  ├─ Send request: 10ms
│  ├─ Network latency: 100ms
│  ├─ Gemini processes: 1000-2000ms
│  ├─ Return response: 10ms
│  └─ Total: ~1-3 seconds
│
Step ③ - Try to Parse Response
│
├─ objectMapper.readTree(responseJson)
│  Converts JSON string to JsonNode tree
│
Step ④ - Extract Generated Text
│
├─ Navigate JSON path:
│  responseJson.path("candidates")     // Array of candidates
│    .get(0)                           // First candidate
│    .path("content")                  // Content object
│    .path("parts")                    // Array of parts
│    .get(0)                           // First part
│    .path("text")                     // Text field
│    .asText()                         // Extract as String
│
├─ Example JSON Response:
│  {
│    "candidates": [
│      {
│        "content": {
│          "parts": [
│            {
│              "text": "Dear Sir/Madam,\n\nI am writing..."  ← EXTRACTED
│            }
│          ]
│        }
│      }
│    ]
│  }
│
Step ⑤ - Error Handling
│
├─ If JSON parsing fails:
│  ├─ Log error
│  ├─ Throw RuntimeException
│  └─ Let caller handle
│
└─ Returns: String generated email text
```

---

## CacheService

### Overview
The `CacheService` handles all caching operations using Redis as the underlying storage. It manages cache keys, TTL, and conditional caching based on temperature.

---

### Method 1: generateCacheKey

#### Code
```java
public String generateCacheKey(String prompt, String model, double temperature) {
    String normalizedPrompt = StringUtils.normalizeSpace(prompt)  // ①
        .toLowerCase()
        .trim();
    
    String keyData = normalizedPrompt + "|" + model + "|" + temperature;  // ②

    try {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");  // ③
        byte[] hash = digest.digest(keyData.getBytes());  // ④
        
        StringBuilder hexString = new StringBuilder();  // ⑤
        for (byte b : hash) {
            String hex = Integer.toHexString(0xff & b);
            if (hex.length() == 1) hexString.append('0');
            hexString.append(hex);
        }
        
        return "llm:" + hexString.toString();  // ⑥
    } catch (NoSuchAlgorithmException e) {
        log.error("SHA-256 not available, using fallback", e);
        return "llm:" + keyData.hashCode();  // ⑦
    }
}
```

#### WHAT?
Generates a unique, deterministic cache key from prompt, model, and temperature using SHA-256 hashing.

#### WHY?
- **Deterministic**: Same input always produces same key
- **Collision-free**: SHA-256 minimizes hash collisions
- **Privacy**: Hashed prompts don't reveal actual content
- **Fixed Length**: Always 64 hex characters (consistent)
- **Unique**: Different requests get different keys

#### HOW?

```
Input: 
  prompt = "Write a professional email to client@example.com about sales"
  model = "gemini-1.5-flash"
  temperature = 0.1

Step ① - Normalize Prompt
│
├─ Original: "Write a professional email...
│ (might have extra spaces)"
│
├─ normalizeSpace(): Removes extra spaces
│  "Write a professional email..."
│
├─ toLowerCase(): Convert to lowercase
│  "write a professional email..."
│
├─ trim(): Remove leading/trailing spaces
│  "write a professional email..."
│
├─ WHY normalize?
│  → "Write a...email" vs "write a...email" should be SAME cache key
│  → Two equivalent requests get same cache hit
│
Step ② - Combine Data
│
├─ normalizedPrompt|model|temperature
│  "write a professional email...|gemini-1.5-flash|0.1"
│
├─ Why | separator?
│  → Prevents collision: "abc" + "def" = "abcdef" vs "ab" + "cdef" = "abcdef"
│  → With separator: "abc|def" vs "ab|cdef" (different)
│
Step ③ - Create SHA-256 Hasher
│
├─ MessageDigest.getInstance("SHA-256")
│  Returns: SHA-256 algorithm instance
│
Step ④ - Hash the Key Data
│
├─ digest.digest(keyData.getBytes())
│  Input string → Byte array → SHA-256 hash
│  Returns: 32 bytes (256 bits)
│
├─ Example output:
│  Byte array: [0xAB, 0xCD, 0xEF, 0x12, ...]
│
Step ⑤ - Convert Bytes to Hexadecimal String
│
├─ Loop through each byte
│  byte b = 0xAB (171 in decimal)
│  
│  Integer.toHexString(0xff & b)
│  ├─ 0xff & b: Ensure positive value
│  ├─ toHexString(): Convert to hex string
│  ├─ Result: "ab"
│
├─ Padding with zeros (if hex.length() == 1)
│  ├─ 0x05 → "05" (not "5")
│  ├─ Ensures consistent formatting
│
├─ Result: "abcdef12ef34..." (64 hex characters)
│
Step ⑥ - Add Prefix and Return
│
├─ Prepend "llm:" to identify type
│  "llm:abcdef12ef34..."
│
├─ WHY prefix?
│  → Easy filtering in Redis
│  → Avoid conflicts with other cache keys
│  → Better monitoring/debugging
│
Step ⑦ - Fallback (if SHA-256 unavailable)
│
├─ Unlikely in modern Java, but safe fallback
│  keyData.hashCode()
│  "llm:" + hashCode
│
└─ Example Final Key: "llm:a1b2c3d4e5f6..."
```

#### Determinism Example
```
Same Request 1:
  Prompt: "Generate professional email"
  Model: "gemini-1.5-flash"
  Temperature: 0.1
  → Cache Key: "llm:a1b2c3..."

Same Request 2 (identical):
  Prompt: "Generate professional email"
  Model: "gemini-1.5-flash"
  Temperature: 0.1
  → Cache Key: "llm:a1b2c3..." ✅ SAME!

Different Request:
  Prompt: "Generate casual email"  ← Different
  Model: "gemini-1.5-flash"
  Temperature: 0.1
  → Cache Key: "llm:d4e5f6..." ✅ DIFFERENT!
```

---

### Method 2: getCachedResponse

#### Code
```java
public String getCachedResponse(String cacheKey) {
    if (!cacheEnabled) {  // ①
        log.debug("Cache disabled, skipping cache lookup for key: {}", cacheKey);
        return null;
    }

    String cached = redisTemplate.opsForValue().get(cacheKey);  // ②
    
    if (cached != null) {  // ③
        log.info("Cache HIT for key: {}", cacheKey);
    } else {
        log.info("Cache MISS for key: {}", cacheKey);
    }
    
    return cached;  // ④
}
```

#### WHAT?
Retrieves a cached response from Redis if it exists. Logs whether it's a HIT or MISS.

#### WHY?
- **Query Cache First**: Before making expensive LLM call
- **Conditional**: Can be disabled via config
- **Observable**: Logs provide visibility into cache performance
- **Fast**: Redis is in-memory, returns in milliseconds

#### HOW?

```
Step ① - Check if Caching is Enabled
│
├─ if (!cacheEnabled) return null
│  ├─ Config: cache.enabled=false
│  ├─ Useful for:
│  │  ├─ Development/debugging
│  │  ├─ Temporary cache bypass
│  │  └─ Testing without Redis
│  └─ Return: null (no cache)
│
Step ② - Query Redis
│
├─ redisTemplate.opsForValue().get(cacheKey)
│  ├─ Redis command: GET llm:a1b2c3...
│  ├─ Returns:
│  │  ├─ String (cached email) if key exists
│  │  └─ null if key doesn't exist or expired
│  ├─ Execution time: ~1-5ms
│  └─ Connection: Already pooled by Spring
│
│  Example Redis Store:
│  KEY                    VALUE
│  ────────────────────────────────────────
│  llm:a1b2c3d4e5...  "Dear Client,..."
│  llm:f6g7h8i9j0...  "Hi Boss,..."
│  llm:k1l2m3n4o5...  "Hello Team,..."
│
Step ③ - Log Result
│
├─ if (cached != null)
│  └─ Log: "Cache HIT for key: llm:a1b2c3..."
│     ├─ Indicates: Response found in cache
│     └─ Used for monitoring/analytics
│
├─ else
│  └─ Log: "Cache MISS for key: llm:a1b2c3..."
│     ├─ Indicates: Response NOT found in cache
│     └─ Next step: Call LLM API
│
Step ④ - Return Result
│
└─ Return: cached (String or null)
   ├─ Not null: Use this cached response
   └─ null: Proceed to call LLM
```

#### Logging for Monitoring
```
Timeline of Logs:
├─ Request 1: Cache MISS → Call LLM → Cache stored
│  INFO: Cache MISS for key: llm:a1b2c3...
│  (LLM processes for ~2 seconds)
│  INFO: Cached response for key: llm:a1b2c3... with TTL: 1 hours
│
├─ Request 2 (same): Cache HIT
│  INFO: Cache HIT for key: llm:a1b2c3...
│  (Returns in ~1ms)
│
├─ Request 3 (after 1 hour): Cache MISS (expired)
│  INFO: Cache MISS for key: llm:a1b2c3...
│  (Cache expired, calls LLM again)
```

---

### Method 3: cacheResponse

#### Code
```java
public void cacheResponse(String cacheKey, String response, double temperature) {
    if (!cacheEnabled) {  // ①
        log.debug("Cache disabled, skipping cache storage for key: {}", cacheKey);
        return;
    }

    if (temperature > maxTemperatureForCaching) {  // ②
        log.debug("Temperature {} > {}, skipping cache for key: {}", 
            temperature, maxTemperatureForCaching, cacheKey);
        return;
    }

    redisTemplate.opsForValue().set(cacheKey, response, Duration.ofHours(ttlHours));  // ③
    log.info("Cached response for key: {} with TTL: {} hours", cacheKey, ttlHours);  // ④
}
```

#### WHAT?
Stores a response in Redis cache with TTL, but only if conditions are met.

#### WHY?
- **Selective Caching**: Only cache deterministic responses (low temperature)
- **Cost Effective**: Don't cache high-variance responses
- **Automatic Expiration**: TTL prevents stale data
- **Conditional**: Can be disabled or limited by temperature

#### HOW?

```
Input:
  cacheKey = "llm:a1b2c3d4..."
  response = "Dear Client, Thank you for contacting us..."
  temperature = 0.1

Step ① - Check if Caching Enabled
│
├─ if (!cacheEnabled) return
│  ├─ Config: cache.enabled=false
│  ├─ Exits immediately without storing
│  └─ Useful for: Disabling cache in production issues
│
Step ② - Check Temperature Threshold
│
├─ Config: cache.max-temperature=0.3
│  ├─ Only cache if: temperature ≤ 0.3
│  ├─ Skip if: temperature > 0.3
│
├─ WHY this rule?
│  ├─ Temperature = LLM randomness/creativity
│  ├─ temperature = 0.0: Deterministic (always same output)
│  ├─ temperature = 1.0: Creative/random
│
├─ Examples:
│  ├─ temperature = 0.1: Professional emails ✅ CACHE
│  │  Same input → Same output → Worth caching
│  │
│  ├─ temperature = 0.5: Semi-creative emails ⚠️ MAYBE
│  │  Same input → Different outputs → Less valuable
│  │
│  └─ temperature = 1.0: Creative writing ❌ DON'T CACHE
│     Same input → Many different outputs → Not worth caching
│
├─ Decision: temperature=0.1 ≤ 0.3 → CACHE
│
Step ③ - Store in Redis
│
├─ redisTemplate.opsForValue().set(key, value, TTL)
│  ├─ Redis Command: SET llm:a1b2c3... "Dear Client..." EX 3600
│  │  (EX = expire in 3600 seconds = 1 hour)
│
├─ Storage Structure:
│  ┌─────────────────────────────────────────┐
│  │ KEY: llm:a1b2c3d4e5f6...               │
│  │ VALUE: "Dear Client, Thank you for...  │
│  │ TTL: 3600 seconds (1 hour)             │
│  │ Expires: 2026-04-18 15:30:00 +05:30    │
│  └─────────────────────────────────────────┘
│
├─ Memory Usage:
│  ├─ Key size: ~44 bytes ("llm:" + 64 hex chars)
│  ├─ Value size: ~500-2000 bytes (email text)
│  └─ Total per entry: ~1KB
│
├─ TTL (Time To Live):
│  ├─ Config: cache.ttl-hours=1
│  ├─ After 1 hour: Redis automatically deletes key
│  ├─ Next request: Cache MISS → Call LLM again
│
Step ④ - Log Success
│
├─ Log: "Cached response for key: llm:a1b2c3... with TTL: 1 hours"
│  ├─ Confirms storage succeeded
│  ├─ Useful for monitoring
│  └─ Helps debug cache issues
│
└─ Return: void (operation complete)
```

#### Real-World Timeline
```
Time 00:00 - Request 1
├─ Cache Key: llm:abc123...
├─ Cache MISS
├─ Call LLM API (takes 2 seconds)
├─ Response: "Dear Client,..."
├─ Store in Redis: TTL = 1 hour
└─ Expires at: 01:00

Time 00:15 - Request 2 (identical)
├─ Cache Key: llm:abc123... (same)
├─ Cache HIT ✅
├─ Return instantly
└─ TTL reset: Expires at 01:15

Time 00:45 - Request 3 (same)
├─ Cache Key: llm:abc123... (same)
├─ Cache HIT ✅
├─ Return instantly
└─ TTL reset: Expires at 01:45

Time 01:50 - Request 4 (same)
├─ Cache Key: llm:abc123... (same)
├─ Previous cache expired at 01:45
├─ Cache MISS ❌
├─ Call LLM API again (2 seconds)
└─ Store new response

Cost Savings:
├─ 3 cache HITs saved ~6 seconds
├─ 3 LLM calls avoided
└─ ~$0.003-0.03 saved
```

---

### Method 4: invalidateCache

#### Code
```java
public void invalidateCache(String cacheKey) {
    Boolean deleted = redisTemplate.delete(cacheKey);  // ①
    log.info("Cache invalidation for key: {}, deleted: {}", cacheKey, deleted);  // ②
}
```

#### WHAT?
Manually removes a cached entry from Redis.

#### WHY?
- **Manual Control**: Admin endpoint to clear specific cache entries
- **Data Freshness**: Force refresh when LLM data changes
- **Bug Recovery**: Clear corrupted cache entries
- **Testing**: Manually trigger cache updates

#### HOW?

```
Input: cacheKey = "llm:a1b2c3d4..."

Step ① - Delete from Redis
│
├─ redisTemplate.delete(cacheKey)
│  ├─ Redis Command: DEL llm:a1b2c3...
│  ├─ Returns: true if key existed and was deleted
│  └─ Returns: false if key didn't exist
│
├─ Before:
│  KEY                    VALUE
│  ────────────────────────────────────────
│  llm:a1b2c3d4e5...  "Dear Client,..."  ← TO DELETE
│  llm:f6g7h8i9j0...  "Hi Boss,..."
│
├─ After:
│  KEY                    VALUE
│  ────────────────────────────────────────
│  llm:f6g7h8i9j0...  "Hi Boss,..."
│  (llm:a1b2c3d4e5... removed)
│
Step ② - Log Result
│
├─ deleted = true: Successfully deleted
│  └─ Log: "Cache invalidation for key: llm:a1b2c3..., deleted: true"
│
└─ deleted = false: Key didn't exist
   └─ Log: "Cache invalidation for key: llm:a1b2c3..., deleted: false"
```

#### Use Cases
```
1. Admin Force Refresh
   DELETE /api/ai/cache/llm:a1b2c3...
   └─ Next request: Cache MISS → Fresh LLM call

2. Bug Fix
   - LLM response contained error
   - Fix deployed
   - Invalidate cache
   - Users get fresh, correct response

3. Data Update
   - Email template changed
   - Invalidate related caches
   - Force regeneration
```

---

## Integration Flow

### Complete End-to-End Flow Diagram

```
┌─────────────────────────────────────────────────────────────────────┐
│ CLIENT REQUEST                                                      │
│ POST /api/ai/generate-email                                         │
│ Body: {recipient, subject, context, tone, temperature}            │
└────────────────────┬────────────────────────────────────────────────┘
                     │
                     ▼
┌─────────────────────────────────────────────────────────────────────┐
│ AIController.generateEmail()                                        │
│ Receives request, calls EmailGenerationService                      │
└────────────────────┬────────────────────────────────────────────────┘
                     │
                     ▼
┌─────────────────────────────────────────────────────────────────────┐
│ EmailGenerationService.generateEmail()                              │
│ ① Record start time                                                 │
│ ② Build prompt from request                                         │
│ ③ Call CacheService.generateCacheKey()                             │
└────────────────────┬────────────────────────────────────────────────┘
                     │
                     ▼
┌─────────────────────────────────────────────────────────────────────┐
│ CacheService.generateCacheKey()                                     │
│ - Normalize prompt (trim, lowercase)                               │
│ - Combine: prompt|model|temperature                                │
│ - SHA-256 hash                                                      │
│ - Return: "llm:a1b2c3d4..."                                        │
└────────────────────┬────────────────────────────────────────────────┘
                     │
                     ▼
┌─────────────────────────────────────────────────────────────────────┐
│ EmailGenerationService (continuing)                                 │
│ ④ Call CacheService.getCachedResponse(cacheKey)                    │
└────────────────────┬────────────────────────────────────────────────┘
                     │
        ┌────────────┴────────────┐
        │                         │
        ▼ CACHE HIT               ▼ CACHE MISS
┌────────────────────┐   ┌────────────────────────────┐
│ Return cached      │   │ ⑤ Call LLM API            │
│ response           │   │ ⑥ Parse response          │
│ from Redis         │   │ ⑦ Store in Redis cache    │
└────────────────────┘   │ ⑧ Build response object   │
        │                │ ⑨ Return to client        │
        │                └────────────────────────────┘
        │                         │
        │                         │
        └────────────┬────────────┘
                     │
                     ▼
┌─────────────────────────────────────────────────────────────────────┐
│ AIController (returns response)                                     │
│ {                                                                   │
│   "generatedEmail": "Dear Client...",                              │
│   "cacheKey": "llm:a1b2c3d4...",                                   │
│   "fromCache": true/false,                                          │
│   "processingTimeMs": 5/2500                                        │
│ }                                                                   │
└──────────────────────────────────────────────────────────────────────┘
```

---

## Real-World Example

### Scenario
Three identical requests for a professional email.

### Request 1 (Time: 09:00:00)
```json
POST /api/ai/generate-email
{
  "recipient": "boss@company.com",
  "subject": "Q1 Report",
  "context": "Sales up 20%",
  "tone": "professional",
  "temperature": 0.1
}
```

### Processing Request 1
```
Execution Steps:
├─ 00ms: Receive request
├─ 01ms: Build prompt
├─ 02ms: Generate cache key
│         "write a professional email to boss@company.com with subject 'q1 report'..."
│         → SHA-256 → "llm:f2a8b3c5..."
├─ 03ms: Check Redis cache
│         GET llm:f2a8b3c5... → (null)
│         Log: "Cache MISS for key: llm:f2a8b3c5..."
├─ 05ms: Call Gemini API
├─ 100ms: Network to Google (latency)
├─ 1500ms: LLM processes (generates email)
├─ 100ms: Network back from Google
├─ 1605ms: Parse JSON response
├─ 1606ms: Store in Redis
│           SET llm:f2a8b3c5... "Dear Boss,..." EX 3600
│           Log: "Cached response for key: llm:f2a8b3c5... with TTL: 1 hours"
├─ 1607ms: Build response object
└─ 1608ms: Return to client
   ├─ fromCache: false
   └─ processingTimeMs: 1608
```

### Response 1
```json
{
  "generatedEmail": "Dear Boss,\n\nI wanted to inform you about our Q1 performance. Sales have increased by 20%...",
  "cacheKey": "llm:f2a8b3c5...",
  "fromCache": false,
  "processingTimeMs": 1608
}
```

### Request 2 (Time: 09:05:00) - IDENTICAL to Request 1
```json
POST /api/ai/generate-email
{
  "recipient": "boss@company.com",
  "subject": "Q1 Report",
  "context": "Sales up 20%",
  "tone": "professional",
  "temperature": 0.1
}
```

### Processing Request 2
```
Execution Steps:
├─ 00ms: Receive request
├─ 01ms: Build prompt (same as Request 1)
├─ 02ms: Generate cache key
│         → Same prompt, same model, same temperature
│         → SHA-256 → "llm:f2a8b3c5..." (SAME KEY!)
├─ 03ms: Check Redis cache
│         GET llm:f2a8b3c5...
│         → Found in cache!
│         Log: "Cache HIT for key: llm:f2a8b3c5..."
├─ 04ms: Build response from cached data
│         generatedEmail = (from cache)
│         fromCache = true
│         processingTimeMs = 4
└─ 05ms: Return to client
```

### Response 2
```json
{
  "generatedEmail": "Dear Boss,\n\nI wanted to inform you about our Q1 performance. Sales have increased by 20%...",
  "cacheKey": "llm:f2a8b3c5...",
  "fromCache": true,
  "processingTimeMs": 4
}
```

### Request 3 (Time: 09:10:00) - Different parameters
```json
POST /api/ai/generate-email
{
  "recipient": "client@external.com",  ← DIFFERENT
  "subject": "Project Proposal",        ← DIFFERENT
  "context": "New engagement",          ← DIFFERENT
  "tone": "professional",
  "temperature": 0.1
}
```

### Processing Request 3
```
Execution Steps:
├─ 00ms: Receive request
├─ 01ms: Build prompt (DIFFERENT from Request 1)
├─ 02ms: Generate cache key
│         Different prompt, different recipient/subject
│         → SHA-256 → "llm:a7b2c9d1..." (DIFFERENT KEY!)
├─ 03ms: Check Redis cache
│         GET llm:a7b2c9d1...
│         → Not found in cache!
│         Log: "Cache MISS for key: llm:a7b2c9d1..."
├─ 05ms: Call Gemini API (2nd call ever)
├─ 1605ms: Receive response
├─ 1606ms: Store in Redis (new cache entry)
│           SET llm:a7b2c9d1... "Dear Client,..." EX 3600
└─ 1608ms: Return to client
   ├─ fromCache: false
   └─ processingTimeMs: 1608
```

### Response 3
```json
{
  "generatedEmail": "Dear Client,\n\nThank you for considering our services. We are excited to present...",
  "cacheKey": "llm:a7b2c9d1...",
  "fromCache": false,
  "processingTimeMs": 1608
}
```

### Summary & Metrics
```
Total Requests: 3
├─ Request 1: 1608ms, 1 LLM call, Cache MISS
├─ Request 2: 4ms, 0 LLM calls, Cache HIT ✅
└─ Request 3: 1608ms, 1 LLM call, Cache MISS

Performance Summary:
├─ Total time: 3220ms
├─ Without cache: 3 × 1608 = 4824ms
├─ Time saved: 4824 - 3220 = 1604ms
├─ Improvement: 33% faster

Cost Summary:
├─ LLM API calls: 2 (instead of 3)
├─ Cost saved: ~$0.001-0.01
├─ Cache memory: ~2KB

Redis State at 09:10:
KEY                    VALUE                          TTL
─────────────────────────────────────────────────────────────
llm:f2a8b3c5...   "Dear Boss,..."                 1 hour 50min
llm:a7b2c9d1...   "Dear Client,..."               1 hour (fresh)
```

---

## Key Takeaways

### EmailGenerationService
| Method | Purpose | Key Logic |
|--------|---------|-----------|
| Constructor | Initialize dependencies | Inject WebClient, ObjectMapper, CacheService |
| generateEmail | Main orchestrator | Check cache → if MISS: call LLM → store cache |
| buildPrompt | Format LLM instruction | Combine tone, recipient, subject, context |
| callLLM | API integration | POST to Gemini → Parse JSON response |

### CacheService
| Method | Purpose | Key Logic |
|--------|---------|-----------|
| generateCacheKey | Create unique key | Normalize prompt → SHA-256 hash |
| getCachedResponse | Retrieve from Redis | Query cache → Log HIT/MISS |
| cacheResponse | Store in Redis | Check conditions → Set TTL → Log storage |
| invalidateCache | Manual delete | Remove specific cache entry |

### Benefits
1. **Performance**: Cache HIT ~1-5ms vs MISS ~1-3 seconds
2. **Cost**: Reduce LLM API calls by 66-90%
3. **Scalability**: Support more users with same LLM quota
4. **Observability**: Detailed logging for monitoring
5. **Flexibility**: Configurable TTL, temperature thresholds, enable/disable


