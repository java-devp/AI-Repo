# 🧪 API Testing Guide

## Quick Start

### Prerequisites
1. ✅ Redis running: `redis-server`
2. ✅ Spring Boot app running: `./mvnw spring-boot:run`
3. ✅ App accessible at: `http://localhost:8080`

---

## 📁 Testing Files Available

### 1. **api-tests.http** (Recommended for IntelliJ/VS Code)
Location: `API-prompt/api-tests.http`

**How to use:**
- Open file in IntelliJ IDEA or VS Code with REST Client extension
- Click "Send Request" button above each request
- View response in side panel

**Installation:**
- IntelliJ: Built-in (no install needed)
- VS Code: Install "REST Client" extension

---

### 2. **AI-Prompt-API.postman_collection.json** (For Postman)
Location: `AI-prompt/AI-Prompt-API.postman_collection.json`

**How to use:**
1. Open Postman
2. Click "Import"
3. Select this file
4. Collection appears in sidebar
5. Click each request to execute

---

## 🧪 Testing Scenarios

### Scenario 1: Cache HIT vs MISS Performance

**Step 1: First Request (Cache MISS - ~2500ms)**
```json
POST /api/ai/generate-email
{
  "recipient": "boss@company.com",
  "subject": "Q1 Performance Report",
  "context": "Sales increased by 25% this quarter",
  "tone": "professional",
  "temperature": 0.1
}
```

**Expected Response:**
```json
{
  "generatedEmail": "Dear Boss,\n\nI am pleased to inform you...",
  "cacheKey": "llm:a1b2c3d4e5f6g7h8i9j0k1l2m3n4o5p6...",
  "fromCache": false,
  "processingTimeMs": 2050
}
```

**Step 2: Same Request Again (Cache HIT - ~4ms)**
- **Exact same parameters** as Step 1
- **Result**: Same email, but much faster!

**Expected Response:**
```json
{
  "generatedEmail": "Dear Boss,\n\nI am pleased to inform you...",
  "cacheKey": "llm:a1b2c3d4e5f6g7h8i9j0k1l2m3n4o5p6...",
  "fromCache": true,
  "processingTimeMs": 4
}
```

**Performance Comparison:**
```
First Request:  2050ms ❌ Slow (API call)
Second Request:    4ms ✅ Super fast (Cache)
Speedup:         512x ⚡ FASTER!
```

---

### Scenario 2: Different Parameters = Different Cache Key

**Request 1:**
```json
{
  "recipient": "boss@company.com",
  "subject": "Q1 Report",
  "tone": "professional",
  "temperature": 0.1
}
```
**Result**: Cache key = `llm:abc123...`, MISS, 2050ms

**Request 2: Different recipient**
```json
{
  "recipient": "client@external.com",
  "subject": "Q1 Report",
  "tone": "professional",
  "temperature": 0.1
}
```
**Result**: Cache key = `llm:xyz789...`, MISS, 2050ms

**Why?** Different recipient = different prompt = different cache key!

---

### Scenario 3: Temperature Threshold

#### ✅ Temperature ≤ 0.3 (WILL BE CACHED)

```json
{
  "temperature": 0.0,  // Deterministic ✅
  "tone": "professional"
}
```
→ **Cached!** Repeated requests: Cache HIT (~4ms)

#### ❌ Temperature > 0.3 (WON'T BE CACHED)

```json
{
  "temperature": 0.7,  // Creative ❌
  "tone": "casual"
}
```
→ **NOT cached!** Repeated requests: Cache MISS (~2500ms every time)

---

## 📊 What to Observe

### Performance Metrics

| Metric | Expected | What It Means |
|--------|----------|---------------|
| `processingTimeMs` (HIT) | ~4ms | Redis lookup only |
| `processingTimeMs` (MISS) | ~2500ms | LLM API call |
| `fromCache` | true/false | Whether response came from cache |

### Cache Key

```
Format: "llm:" + 64 hex characters (SHA-256)
Example: "llm:a1b2c3d4e5f6g7h8i9j0k1l2m3n4o5p6f7g8h9i0j1k2l3m4n5o6p7..."
```

### Console Logs (In application terminal)

**Cache HIT:**
```
INFO  - Cache HIT for key: llm:a1b2c3...
```

**Cache MISS:**
```
INFO  - Cache MISS for key: llm:a1b2c3...
INFO  - Cached response for key: llm:a1b2c3... with TTL: 1 hours
```

---

## 🔄 Complete Test Flow

### Test Flow 1: Verify Caching Works

```
1. Generate Email (recipient: boss, temp: 0.1)
   → Cache MISS
   → fromCache: false
   → processingTimeMs: ~2500

2. Generate SAME Email
   → Cache HIT
   → fromCache: true
   → processingTimeMs: ~4
   ✅ CACHING WORKS!

3. Wait 1 hour (or manually invalidate)
   
4. Generate Same Email Again
   → Cache MISS (TTL expired)
   → fromCache: false
   → processingTimeMs: ~2500
   ✅ TTL WORKS!
```

### Test Flow 2: Verify Temperature Threshold

```
1. Test Temperature = 0.1
   → CACHED ✅
   → Repeated request: Cache HIT

2. Test Temperature = 0.7
   → NOT CACHED ❌
   → Repeated request: Cache MISS

✅ TEMPERATURE THRESHOLD WORKS!
```

### Test Flow 3: Verify Cache Key Generation

```
1. Request A: recipient=boss, subject=report, temp=0.1
   → Cache Key: llm:abc123...

2. Request B: recipient=boss, subject=report, temp=0.1
   → Cache Key: llm:abc123... (SAME!)
   → Cache HIT

3. Request C: recipient=client, subject=report, temp=0.1
   → Cache Key: llm:xyz789... (DIFFERENT!)
   → Cache MISS

✅ CACHE KEY GENERATION WORKS!
```

---

## 🐛 Debugging

### If Cache HIT is slow (not ~4ms)

**Possible causes:**
1. Redis not running: `redis-cli ping` should return PONG
2. Redis connection timeout: Check Redis logs
3. Network latency: Check Redis connection speed

**Fix:**
```bash
# Restart Redis
redis-server

# Check Redis connection
redis-cli ping
# Should return: PONG
```

### If All Requests are Cache MISS

**Possible causes:**
1. Cache disabled: Check `application.yml` → `cache.enabled=true`
2. Temperature > 0.3: Only low temps are cached
3. Different parameters: Each unique request = different key
4. Redis down: Check Redis is running

**Fix:**
```bash
# Check cache is enabled
grep "cache:" src/main/resources/application.yml

# Check Redis is running
redis-cli ping
```

### If Cache Key is Different Each Time

**Possible causes:**
1. Prompt not being normalized: Should trim and lowercase
2. Random extra spaces: Should be normalized
3. Different model or temperature: Check parameters

**Fix:**
Check if prompt has extra spaces:
```
"context": " Sales increased "  ❌ Extra spaces
"context": "Sales increased"    ✅ Normalized
```

---

## 📈 Performance Test Results Expected

### Single Request
```
Without Cache:
├─ Build prompt: 0.5ms
├─ Generate key: 1ms
├─ Cache lookup: 5ms (miss)
├─ Call LLM: 2500ms
└─ Total: ~2507ms

With Cache (HIT):
├─ Build prompt: 0.5ms
├─ Generate key: 1ms
├─ Cache lookup: 4ms (hit!)
└─ Total: ~5.5ms

Speedup: 456x faster! ⚡
```

### 10 Identical Requests
```
Without Cache: 10 × 2500ms = 25 seconds

With Cache (50% hit ratio):
├─ 5 MISS × 2500ms = 12.5 seconds
├─ 5 HIT × 4ms = 0.02 seconds
└─ Total: ~12.5 seconds

Improvement: 50% faster! 🚀
```

---

## 📝 Checklist

Use this checklist to verify everything works:

- [ ] Redis is running (`redis-cli ping` returns PONG)
- [ ] Spring Boot app is running on port 8080
- [ ] Can access: http://localhost:8080/swagger-ui.html
- [ ] Generate first email → Cache MISS (~2500ms)
- [ ] Generate same email → Cache HIT (~4ms)
- [ ] Generate different email → Cache MISS (~2500ms)
- [ ] High temperature email → Not cached (repeated = MISS)
- [ ] Check console logs for "Cache HIT" and "Cache MISS"
- [ ] Invalidate cache endpoint works
- [ ] Swagger UI shows all endpoints

---

## 🎯 Key Observations

### ✅ Cache is Working Correctly If:

1. **Second identical request is ~4ms** (not ~2500ms)
2. **fromCache flag switches from false → true**
3. **cacheKey is identical** for same parameters
4. **Console logs show "Cache HIT"**
5. **High temperature requests aren't cached**

### ❌ Cache is NOT Working If:

1. **All requests take ~2500ms** (always MISS)
2. **fromCache is always false**
3. **Different cacheKeys for same parameters**
4. **No "Cache HIT" in logs**

---

## 📞 API Endpoints Summary

| Endpoint | Method | Purpose |
|----------|--------|---------|
| `/api/ai/generate-email` | POST | Generate email with caching |
| `/api/ai/analyze-log` | POST | Analyze logs with AI |
| `/api/ai/explain-code` | POST | Explain code snippets |
| `/api/ai/cache/{cacheKey}` | DELETE | Invalidate cache manually |

---

## 🚀 Next Steps

1. **Run app**: `./mvnw spring-boot:run`
2. **Open test file**: `api-tests.http` in IntelliJ or Postman
3. **Execute tests**: Start with Test 1 and 2 to verify caching
4. **Monitor logs**: Watch console for cache events
5. **Check performance**: Compare processingTimeMs values

**Happy Testing!** 🎉


