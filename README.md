# AI-Repo
# AI-Powered API with Redis Caching

A production-ready Spring Boot application implementing AI-powered services with Redis-based caching for LLM responses.

## Features Implemented

### 1. Redis Caching Layer
- **Cache Key Generation**: Uses SHA-256 hash of normalized prompt, model name, and temperature
- **TTL**: 1 hour default (configurable)
- **Conditional Caching**: Only caches responses when temperature ≤ 0.3
- **Prompt Normalization**: Trims and converts to lowercase before caching
- **Logging**: Logs cache HIT/MISS with key information

### 2. Clean Architecture
- **Controller Layer**: REST endpoints
- **Service Layer**: Business logic with caching integration
- **Cache Service**: Dedicated caching abstraction
- **Configuration**: Spring Boot configuration via `application.yml`

### 3. APIs Implemented
- `POST /api/ai/explain-code` - Code explanation with AI
- `POST /api/ai/analyze-log` - Log analysis with AI
- `POST /api/ai/generate-email` - Email generation with caching
- `DELETE /api/ai/cache/{cacheKey}` - Manual cache invalidation

### 4. Configuration
```yaml
spring:
  data:
    redis:
      host: localhost
      port: 6379

cache:
  enabled: true
  ttl-hours: 1
  max-temperature: 0.3

api:
  key: YOUR_GEMINI_API_KEY
```

## How Caching Works

### Cache Key Generation
```java
String normalizedPrompt = prompt.trim().toLowerCase();
String keyData = normalizedPrompt + "|" + model + "|" + temperature;
String cacheKey = "llm:" + sha256(keyData);
```

### Caching Flow
1. Generate cache key from request parameters
2. Check Redis for existing response
3. If HIT: Return cached response
4. If MISS: Call LLM API, cache response, return result

### Cache Conditions
- Only caches when `temperature <= 0.3`
- TTL of 1 hour
- Can be disabled via `cache.enabled=false`

## Running the Application

### Prerequisites
- Java 17+
- Redis server running on localhost:6379
- Gemini API key

### Steps
1. Clone the repository
2. Update `application.yml` with your Gemini API key
3. Start Redis: `redis-server`
4. Run: `./mvnw spring-boot:run`
5. Access Swagger UI: `http://localhost:8080/swagger-ui.html`

## API Examples

### Generate Email (with caching)
```bash
curl -X POST http://localhost:8080/api/ai/generate-email \
  -H "Content-Type: application/json" \
  -d '{
    "recipient": "john.doe@example.com",
    "subject": "Project Update",
    "context": "Update on the Q1 project deliverables",
    "tone": "professional",
    "temperature": 0.1
  }'
```

Response includes:
- `generatedEmail`: The AI-generated email
- `cacheKey`: The cache key used
- `fromCache`: Whether response came from cache
- `processingTimeMs`: Time taken to process

## Architecture Decisions

### Why Redis?
- Fast in-memory storage
- TTL support
- Scalable for distributed systems
- Persistence options available

### Why SHA-256 for Keys?
- Deterministic and unique
- Fixed length
- Collision-resistant
- URL-safe

### Why Conditional Caching?
- High temperature = more creative/varied responses
- Low temperature = more deterministic responses
- Only cache predictable responses

## Monitoring & Debugging

### Logs
- Cache HIT/MISS events
- Cache key generation
- Processing times
- Error handling

### Cache Management
- Manual invalidation via API
- Configurable TTL
- Cache enable/disable flag

## Future Enhancements

- Distributed caching with Redis Cluster
- Cache warming strategies
- Metrics and monitoring
- Circuit breaker for LLM calls
- Batch processing for multiple requests

## Security Considerations

- API key stored in configuration (use environment variables in production)
- Input validation and size limits
- Rate limiting (can be added with Bucket4j or similar)
- HTTPS in production

This implementation provides a solid foundation for AI-powered APIs with efficient caching, ready for production use.</content>
<parameter name="filePath">/Users/gautamvaishnav/Documents/project_work/AI-prompt/README.md

