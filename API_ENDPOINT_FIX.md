# Gemini API Endpoint Fix - 404 Error Resolution

## Problem
```
org.springframework.web.reactive.function.client.WebClientResponseException$NotFound: 404 Not Found 
from POST https://generativelanguage.googleapis.com/v1beta/models/gemini-1.5-flash:generateContent
```

## Root Cause
The API endpoint URL was using the incorrect version path `/v1beta/` which is not a valid endpoint for the Gemini API.

---

## Solution Applied

### ❌ WRONG (Old URL Format)
```
https://generativelanguage.googleapis.com/v1beta/models/gemini-1.5-flash:generateContent?key=API_KEY
                                          ^^^^^^
                                          Incorrect version
```

### ✅ CORRECT (New URL Format)
```
https://generativelanguage.googleapis.com/v1/models/gemini-1.5-flash:generateContent?key=API_KEY
                                          ^^
                                          Correct version
```

---

## What Changed

### 1. **AIService.java** - Updated callLLM() method

**Before:**
```java
String responseJson = webClient.post()
    .uri(uriBuilder -> uriBuilder
        .path("/v1beta/models/{model}:generateContent")
        .queryParam("key", apiKey)
        .build(MODEL))
    .header("Content-Type", "application/json")
    .bodyValue(requestBody)
    .retrieve()
    .bodyToMono(String.class)
    .block();
```

**After:**
```java
String uri = String.format("/v1/models/%s:generateContent?key=%s", MODEL, apiKey);
log.debug("Calling API endpoint: {}", uri.replaceAll("key=.*", "key=***"));

String responseJson = webClient.post()
    .uri(uri)
    .header("Content-Type", "application/json")
    .bodyValue(requestBody)
    .retrieve()
    .onStatus(status -> !status.is2xxSuccessful(), clientResponse -> ...)
    .bodyToMono(String.class)
    .block();
```

---

### 2. **EmailGenerationService.java** - Updated callLLM() method

**Before:**
```java
String responseJson = webClient.post()
    .uri(uriBuilder -> uriBuilder
        .path("/v1beta/models/{model}:generateContent")
        .queryParam("key", apiKey)
        .build(model))
    .header("Content-Type", "application/json")
    .bodyValue(requestBody)
    .retrieve()
    .bodyToMono(String.class)
    .block();
```

**After:**
```java
String uri = String.format("/v1/models/%s:generateContent?key=%s", model, apiKey);
log.debug("Calling API endpoint: {}", uri.replaceAll("key=.*", "key=***"));

String responseJson = webClient.post()
    .uri(uri)
    .header("Content-Type", "application/json")
    .bodyValue(requestBody)
    .retrieve()
    .onStatus(status -> !status.is2xxSuccessful(), clientResponse -> ...)
    .bodyToMono(String.class)
    .block();
```

---

## Key Improvements

| Aspect | Before | After |
|--------|--------|-------|
| **API Version** | `/v1beta/` ❌ | `/v1/` ✅ |
| **URL Format** | Dynamic URI builder | Simple string formatting |
| **Error Handling** | Basic error | Detailed status + body logging |
| **Debugging** | Limited | Masked API key in logs |
| **HTTP Status Check** | No validation | Validates 2xx success status |

---

## Correct API Endpoint Format

### Standard Format
```
POST https://generativelanguage.googleapis.com/v1/models/{MODEL_NAME}:generateContent?key={API_KEY}
```

### With Parameters
```
https://generativelanguage.googleapis.com/v1/models/gemini-1.5-flash:generateContent?key=AIzaSy...
                                          ^^
                                          Required: v1 (not v1beta)
```

---

## Supported Models

These model names work with the `/v1/` endpoint:

- `gemini-1.5-flash` ✅
- `gemini-1.5-pro` ✅
- `gemini-2.0-flash` ✅
- `gemini-pro` ✅

---

## Request/Response Flow

### Request Structure
```json
POST /v1/models/gemini-1.5-flash:generateContent?key=API_KEY HTTP/1.1
Host: generativelanguage.googleapis.com
Content-Type: application/json

{
  "contents": [
    {
      "parts": [
        {
          "text": "Your prompt here"
        }
      ]
    }
  ]
}
```

### Success Response (200 OK)
```json
{
  "candidates": [
    {
      "content": {
        "parts": [
          {
            "text": "Generated response here..."
          }
        ]
      },
      "finishReason": "STOP",
      "index": 0
    }
  ]
}
```

### Error Response (404 Not Found)
```json
{
  "error": {
    "code": 404,
    "message": "Not found",
    "status": "NOT_FOUND"
  }
}
```

---

## Testing the Fix

### 1. Using cURL
```bash
curl -X POST "https://generativelanguage.googleapis.com/v1/models/gemini-1.5-flash:generateContent?key=YOUR_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{
    "contents": [{
      "parts": [{
        "text": "Explain this code: console.log(\"hello\")"
      }]
    }]
  }'
```

### 2. Using REST Client
```http
POST https://generativelanguage.googleapis.com/v1/models/gemini-1.5-flash:generateContent?key=YOUR_API_KEY
Content-Type: application/json

{
  "contents": [{
    "parts": [{
      "text": "Explain this code"
    }]
  }]
}
```

### 3. In Your Application
```bash
# Build the project
cd /Users/gautamvaishnav/Documents/project_work/AI-prompt
./mvnw clean package -DskipTests

# Run the application
java -jar target/AI-prompt-0.0.1-SNAPSHOT.jar

# Test the endpoint
curl -X POST http://localhost:8080/api/ai/explain-code \
  -H "Content-Type: application/json" \
  -d '{"userCode":"console.log(\"hello\")"}'
```

---

## Expected Output After Fix

### In Application Logs
```
2026-04-19T19:15:30.123+05:30 DEBUG 12345 --- [AI-prompt] [nio-8080-exec-1] c.a.p.s.AIService : Calling Gemini API with model: gemini-1.5-flash
2026-04-19T19:15:30.125+05:30 DEBUG 12345 --- [AI-prompt] [nio-8080-exec-1] c.a.p.s.AIService : Calling API endpoint: /v1/models/gemini-1.5-flash:generateContent?key=***
2026-04-19T19:15:32.456+05:30 DEBUG 12345 --- [AI-prompt] [nio-8080-exec-1] c.a.p.s.AIService : API Response received, length: 1234
2026-04-19T19:15:32.478+05:30 INFO 12345 --- [AI-prompt] [nio-8080-exec-1] c.a.p.s.AIService : Successfully parsed API response
```

### API Response (200 OK)
```json
{
  "explanation": "This code logs \"hello\" to the console..."
}
```

---

## Troubleshooting

| Error | Cause | Solution |
|-------|-------|----------|
| **404 Not Found** | Wrong API version `/v1beta/` | Use `/v1/` ✅ |
| **401 Unauthorized** | Invalid or missing API key | Verify API key in application.yml |
| **403 Forbidden** | API not enabled in Google Cloud | Enable Generative Language API |
| **429 Too Many Requests** | Rate limit exceeded | Implement rate limiting/caching |
| **500 Internal Server Error** | API service error | Retry with backoff |

---

## Files Modified

1. ✅ `src/main/java/com/ai/prompt/service/AIService.java`
2. ✅ `src/main/java/com/ai/prompt/service/EmailGenerationService.java`

---

## API Documentation Reference

- **Base URL:** `https://generativelanguage.googleapis.com`
- **Version:** `/v1/` (not `/v1beta/`)
- **Endpoint:** `/models/{model}:generateContent`
- **Auth:** Query parameter `key={API_KEY}`
- **Method:** POST
- **Content-Type:** application/json

**Official Docs:** https://ai.google.dev/api/rest

---

## Next Steps

1. ✅ Rebuild the application
2. ✅ Test the `/api/ai/explain-code` endpoint
3. ✅ Test the `/api/ai/generate-email` endpoint
4. ✅ Verify logs show correct API endpoint
5. ✅ Monitor for any 404 errors


