# Study Guide: EmailGenerationService & CacheService

## 📖 How to Use This Documentation

This guide helps you understand the caching implementation through a progressive learning path.

---

## 🎯 Learning Path

### Level 1: 5-Minute Overview
**Start here to get the big picture**

**File**: Check **README.md** for:
- Project features overview
- Architecture summary
- Quick setup instructions

**Key Points**:
1. EmailGenerationService = Email generator with caching
2. CacheService = Caching layer using Redis
3. Cache HIT = Fast return (~4ms)
4. Cache MISS = LLM call (~2500ms)

---

### Level 2: 15-Minute Quick Reference
**Understand what each method does**

**File**: Check **QUICK_REFERENCE.md** for:
- Method summaries in tables
- Side-by-side comparisons
- Configuration reference
- Common scenarios

**Focus on**:
1. What does each method do?
2. Why do we need it?
3. How does it work?
4. What are the benefits?

**Key Methods**:
- `generateEmail()` - Main entry point
- `generateCacheKey()` - Create unique key
- `getCachedResponse()` - Retrieve from cache
- `cacheResponse()` - Store in cache

---

### Level 3: 30-Minute Deep Dive
**Learn the complete implementation details**

**File**: Check **IMPLEMENTATION_GUIDE.md** for:
- Detailed WHAT, WHY, HOW explanations
- Step-by-step code flows
- Real-world examples
- Edge cases and error handling

**Study**:
1. Email Generation Service methods (1-4)
2. Cache Service methods (1-4)
3. Integration flow
4. Real-world scenarios

---

### Level 4: Visual Understanding
**See the processes visually**

**File**: Check **VISUAL_GUIDE.md** for:
- ASCII diagrams
- Flow charts
- Decision trees
- Timeline graphs
- Architecture diagrams

**Visualize**:
1. Cache key generation process
2. generateEmail() decision tree
3. Timeline of cache hits/misses
4. Redis storage structure
5. Service dependencies

---

## 📚 Study Questions

Use these questions to test your understanding:

### EmailGenerationService

#### generateEmail()
1. Q: What happens if a request is in the cache?
   A: Returns immediately with cached response (~4ms)

2. Q: What happens if a request is NOT in the cache?
   A: Calls LLM API, caches result, returns (~2500ms)

3. Q: Why do we measure time?
   A: Track performance and report in response

4. Q: What data is returned to the client?
   A: generatedEmail, cacheKey, fromCache flag, processingTimeMs

#### generateCacheKey()
1. Q: Why normalize the prompt?
   A: "Write email" and "write email" should produce same key

2. Q: Why use SHA-256?
   A: Deterministic, collision-resistant, produces fixed-length key

3. Q: What is the format of the key?
   A: "llm:" + 64-character hex string

4. Q: Why add the "llm:" prefix?
   A: Easy filtering in Redis, prevents naming conflicts

#### buildPrompt()
1. Q: What is the purpose of this method?
   A: Format user requirements into actionable LLM instruction

2. Q: Where are the parameters used?
   A: In the template string (tone, recipient, subject, context)

#### callLLM()
1. Q: How long does an LLM call take?
   A: 1-3 seconds (network + processing)

2. Q: What is the request format?
   A: JSON with "contents" → "parts" → "text" structure

3. Q: How is the response parsed?
   A: Jackson ObjectMapper reads JSON, navigate path to extract text

### CacheService

#### generateCacheKey()
1. Q: What inputs determine the cache key?
   A: Prompt (normalized), model, temperature

2. Q: Why are these three inputs important?
   A: They uniquely identify the request

3. Q: What makes the key deterministic?
   A: Same inputs always produce same output

#### getCachedResponse()
1. Q: What does Redis return if key doesn't exist?
   A: null

2. Q: What logging occurs?
   A: Either "Cache HIT" or "Cache MISS"

3. Q: Can caching be disabled?
   A: Yes, via cache.enabled configuration

#### cacheResponse()
1. Q: When is a response NOT cached?
   A: When temperature > 0.3 (too creative/random)

2. Q: How long is the cache TTL?
   A: 1 hour (configurable)

3. Q: Can caching be disabled?
   A: Yes, via cache.enabled=false

#### invalidateCache()
1. Q: What does this method do?
   A: Manually deletes a cache entry from Redis

2. Q: When would you use this?
   A: To force refresh or fix corrupted cache

---

## 🧪 Practice Scenarios

### Scenario 1: Two Identical Requests
```
Request 1: recipient=boss, subject="Q1", temp=0.1
→ Cache MISS
→ Call LLM (2s)
→ Store in cache

Request 2: recipient=boss, subject="Q1", temp=0.1
→ Cache HIT (same key!)
→ Return immediately (4ms)

Question: Why are both requests identical in terms of cache?
Answer: Same prompt + same model + same temperature = same cache key
```

### Scenario 2: Different Temperature
```
Request 1: recipient=boss, subject="Q1", temp=0.1
→ Cache MISS
→ Call LLM
→ STORE in cache (temp ≤ 0.3)

Request 2: recipient=boss, subject="Q1", temp=0.5
→ Cache MISS (different key: different temperature)
→ Call LLM
→ DO NOT STORE (temp > 0.3)

Question: Why isn't request 2 cached?
Answer: temperature=0.5 is too high (creative), results would be random
```

### Scenario 3: After 1 Hour
```
Request 1 at 09:00: recipient=boss, subject="Q1", temp=0.1
→ Cache MISS
→ Store with TTL = 1 hour
→ Expires at 10:00

Request 2 at 09:30:
→ Cache HIT (still valid)

Request 3 at 10:05:
→ Cache MISS (expired at 10:00)
→ Redis auto-deleted the entry

Question: Why does the cache expire?
Answer: TTL prevents stale data; users get fresh response after 1 hour
```

### Scenario 4: Admin Invalidation
```
Original state:
├─ Cache: llm:abc123 → "Dear Boss,..."

Admin calls:
└─ DELETE /api/ai/cache/llm:abc123

Result:
├─ Redis deletes the key
├─ Next request: Cache MISS
├─ Calls LLM again
└─ Gets fresh response

Question: When would you do this?
Answer: Bug fix, data update, or corrupted response
```

---

## 🔍 Code Walkthrough

### Follow the Request

**User makes request:**
```
POST /api/ai/generate-email
{
  "recipient": "boss@company.com",
  "subject": "Q1 Report",
  "context": "Sales up 20%",
  "tone": "professional",
  "temperature": 0.1
}
```

**Step 1: AIController receives it**
```java
@PostMapping("/generate-email")
public ResponseEntity<EmailResponse> generateEmail(@RequestBody EmailRequest request) {
    EmailResponse response = emailGenerationService.generateEmail(request);
    return ResponseEntity.ok(response);
}
```

**Step 2: EmailGenerationService.generateEmail() starts**
```java
public EmailResponse generateEmail(EmailRequest request) {
    long startTime = System.currentTimeMillis();  // Start timer
    
    // Build prompt: "You are a professional email writer..."
    String prompt = buildPrompt(request);
    
    // Generate key: "llm:a1b2c3..."
    String cacheKey = cacheService.generateCacheKey(
        prompt,
        request.getModel(),
        request.getTemperature()
    );
    
    // Check cache
    String cachedResponse = cacheService.getCachedResponse(cacheKey);
    if (cachedResponse != null) {  // CACHE HIT
        // Return immediately
    }
    
    // CACHE MISS - Call LLM
    String generatedEmail = callLLM(prompt, request.getModel());
    
    // Store in cache (if temp ≤ 0.3)
    cacheService.cacheResponse(cacheKey, generatedEmail, request.getTemperature());
    
    // Build response
    EmailResponse response = new EmailResponse();
    response.setGeneratedEmail(generatedEmail);
    response.setFromCache(false);
    response.setProcessingTimeMs(System.currentTimeMillis() - startTime);
    
    return response;
}
```

**Step 3: First time through → CACHE MISS**
- `getCachedResponse()` returns null
- `callLLM()` makes HTTP POST to Gemini (takes 2-3 seconds)
- `cacheResponse()` stores in Redis with 1-hour TTL
- Returns response with `fromCache=false, processingTimeMs=2500`

**Step 4: Same request again (within 1 hour)**
- `getCachedResponse()` returns cached email
- No LLM call
- Returns response with `fromCache=true, processingTimeMs=4`

---

## 📊 Performance Metrics

### Single Request
```
Without Cache:
├─ generateEmail() call: 0.1ms
├─ buildPrompt(): 0.5ms
├─ generateCacheKey(): 1ms
├─ getCachedResponse(): 5ms (null)
├─ callLLM(): 2500ms ← Slowest!
├─ cacheResponse(): 10ms
└─ Total: ~2516ms

With Cache (1st): ~2516ms (same as above)

With Cache (2nd+): 
├─ generateEmail() call: 0.1ms
├─ buildPrompt(): 0.5ms
├─ generateCacheKey(): 1ms
├─ getCachedResponse(): 4ms ← Much faster!
└─ Total: ~6ms
```

### 100 Requests
```
Without Cache:
├─ 100 × 2500ms = 250 seconds

With Cache (50% hit rate):
├─ 50 MISS × 2500ms = 125 seconds
├─ 50 HIT × 5ms = 0.25 seconds
└─ Total: ~125 seconds (50% improvement)

With Cache (80% hit rate):
├─ 20 MISS × 2500ms = 50 seconds
├─ 80 HIT × 5ms = 0.4 seconds
└─ Total: ~50 seconds (80% improvement)
```

---

## 🐛 Debugging Tips

### Problem: Cache never hits
**Solution**: 
- Check: `cache.enabled=true` in config
- Check: Cache keys are identical (normalize!)
- Check: Redis is running
- Check: Temperature ≤ 0.3

### Problem: Cache grows too large
**Solution**:
- Reduce `cache.ttl-hours`
- Increase `cache.max-temperature` threshold
- Monitor Redis memory usage
- Use `invalidateCache()` for stale entries

### Problem: Wrong response returned
**Solution**:
- Manually invalidate: `DELETE /api/ai/cache/{key}`
- Check logs for "Cache HIT"
- Verify cache key generation

### Problem: Slow response even with cache
**Solution**:
- Check: Response is in cache (fromCache=true)
- Check: Redis connection is not slow
- Check: processingTimeMs value
- Possible: Redis network latency

---

## ✅ Checklist: Understanding Verification

- [ ] I understand what a cache is
- [ ] I understand why we cache LLM responses
- [ ] I understand cache keys and why they must be deterministic
- [ ] I understand cache HIT vs MISS
- [ ] I understand TTL and automatic expiration
- [ ] I understand why we don't cache high-temperature requests
- [ ] I understand the generateEmail() flow
- [ ] I understand the Redis integration
- [ ] I can explain the 4 methods of EmailGenerationService
- [ ] I can explain the 4 methods of CacheService
- [ ] I can trace a request from client to response
- [ ] I can calculate performance improvements
- [ ] I can debug cache-related issues
- [ ] I can optimize cache configuration

---

## 🎓 Certification: Test Your Knowledge

### Question 1
What is the output of `generateCacheKey()` for:
- prompt = "write an email"
- model = "gemini-1.5-flash"
- temperature = 0.1

**Expected Answer**: "llm:" followed by 64 hex characters (deterministic)

### Question 2
Request 1 happens at 09:00 and is cached. At what time does it expire?

**Expected Answer**: 10:00 (1 hour TTL)

### Question 3
Why doesn't generateEmail() cache a response with temperature=0.5?

**Expected Answer**: Because temperature > max-temperature (0.3), so the response is too creative/random to cache

### Question 4
Describe what happens when the same request is made twice within the cache TTL.

**Expected Answer**: 
- First time: Cache MISS → calls LLM → stores result → returns in ~2500ms
- Second time: Cache HIT → returns from Redis → returns in ~4ms

### Question 5
How does the caching layer reduce API costs?

**Expected Answer**: By avoiding redundant LLM calls for identical requests, reducing the number of billable API calls by 50-90%

---

## 📝 Notes Template

Use this to take notes while studying:

```
EmailGenerationService.generateEmail()
─────────────────────────────────────
WHAT: 

WHY: 

HOW: 

Key Code Lines:

Performance Impact:

Common Issues:

Related Methods:
```

---

Done! You now have a complete learning path from overview to deep expertise! 🎉


