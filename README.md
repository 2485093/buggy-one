# BuggyCode.in — AI Code Reviewer (Spring Boot + Gemini)

A production-ready Spring Boot service that takes a code snippet or uploaded
source file and returns an intelligent code review powered by Google's Gemini
API. The agent looks for bugs, security flaws, performance issues, code
smells, and style violations, then returns a structured JSON review with
severity-ranked findings and actionable suggestions.

## Tech Stack

- Java 17+
- Spring Boot 3.3.x (Web + WebFlux + Validation)
- Google Gemini API (`gemini-1.5-flash` by default; `gemini-1.5-pro` supported)
- WebFlux `WebClient` for HTTP calls
- Jackson for JSON parsing
- Lombok + SLF4J/Logback

## Project Structure

```
code-review-agent/
├── pom.xml
├── .env.example
├── README.md
└── src/main/java/com/example/codereview/
    ├── CodeReviewAgentApplication.java
    ├── config/GeminiConfig.java
    ├── controller/CodeReviewController.java
    ├── service/
    │   ├── GeminiService.java
    │   ├── CodeReviewService.java
    │   └── PromptBuilderService.java
    ├── model/
    │   ├── dto/{CodeReviewRequest, CodeReviewResponse, ReviewIssue, ApiResponse}.java
    │   └── gemini/{GeminiRequest, GeminiResponse}.java
    ├── exception/{GlobalExceptionHandler, GeminiApiException}.java
    └── util/LanguageDetector.java
```

## Setup

### 1. Get a Gemini API key

1. Visit https://aistudio.google.com/app/apikey
2. Sign in with your Google account.
3. Click **Create API key** and copy the value.

### 2. Configure the environment

Copy `.env.example` to `.env` (or just export the variables in your shell):

```bash
cp .env.example .env
# then edit .env and paste your key
```

Required:
- `GEMINI_API_KEY` — your Gemini API key

Optional:
- `GEMINI_MODEL` — defaults to `gemini-1.5-flash`. Use `gemini-1.5-pro` for deeper reviews.
- `GEMINI_TIMEOUT_SECONDS` — defaults to `30`
- `SERVER_PORT` — defaults to `8080`

### 3. Run

PowerShell:

```powershell
$env:GEMINI_API_KEY = "your-key-here"
mvn spring-boot:run
```

Bash:

```bash
export GEMINI_API_KEY=your-key-here
mvn spring-boot:run
```

Or build a jar:

```bash
mvn clean package
java -jar target/code-review-agent-0.0.1-SNAPSHOT.jar
```

## REST API

### `GET /api/v1/health`

Health probe.

```bash
curl http://localhost:8080/api/v1/health
```

### `POST /api/v1/review/snippet`

Review a code snippet sent as JSON.

```bash
curl -X POST http://localhost:8080/api/v1/review/snippet \
  -H "Content-Type: application/json" \
  -d '{
    "code": "public class Foo { public static void main(String[] a) { String s = null; System.out.println(s.length()); } }",
    "language": "Java",
    "reviewFocus": ["bugs", "security", "best-practices"]
  }'
```

PowerShell equivalent:

```powershell
$body = @{
  code = "public class Foo { public static void main(String[] a) { String s = null; System.out.println(s.length()); } }"
  language = "Java"
  reviewFocus = @("bugs", "security", "best-practices")
} | ConvertTo-Json

Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/v1/review/snippet `
  -ContentType "application/json" -Body $body
```

### `POST /api/v1/review/file`

Review an uploaded source file (multipart).

```bash
curl -X POST http://localhost:8080/api/v1/review/file \
  -F "file=@./src/main/java/com/example/Foo.java" \
  -F "language=Java" \
  -F "reviewFocus=security,performance"
```

PowerShell:

```powershell
curl.exe -X POST http://localhost:8080/api/v1/review/file `
  -F "file=@./Foo.java" `
  -F "language=Java" `
  -F "reviewFocus=security,performance"
```

## Example Request / Response

Request:

```json
{
  "code": "def divide(a, b):\n    return a / b\n",
  "language": "Python",
  "reviewFocus": ["bugs", "best-practices"]
}
```

Response:

```json
{
  "success": true,
  "message": "Review completed",
  "data": {
    "summary": "Simple divide function that does not guard against division by zero or non-numeric input.",
    "overallScore": 5,
    "issues": [
      {
        "severity": "HIGH",
        "category": "Bug",
        "lineNumber": 2,
        "description": "No guard against b == 0 — will raise ZeroDivisionError at runtime.",
        "suggestion": "Validate b before dividing or wrap in try/except and return a meaningful error."
      },
      {
        "severity": "LOW",
        "category": "Best Practices",
        "lineNumber": 1,
        "description": "Missing type hints and docstring.",
        "suggestion": "Add type hints (a: float, b: float) -> float and a short docstring."
      }
    ],
    "positiveAspects": ["Concise and readable"],
    "suggestions": ["Add unit tests covering zero and negative inputs"],
    "language": "Python"
  },
  "timestamp": "2026-05-11T12:34:56.789Z"
}
```

## Configuration Reference (`application.yml`)

```yaml
gemini:
  api:
    key: ${GEMINI_API_KEY:}
    base-url: https://generativelanguage.googleapis.com/v1beta
  model: ${GEMINI_MODEL:gemini-1.5-flash}
  timeout-seconds: ${GEMINI_TIMEOUT_SECONDS:30}
```

## Tests

```bash
mvn test
```

Includes:
- Unit test for `PromptBuilderService`
- Integration test stub for `CodeReviewController` (uses `@MockBean` to mock the
  review service, so it does not hit the real Gemini API).

## Notes

- Maximum code size is 80 000 characters per request.
- Multipart upload limit is 2 MB (tunable in `application.yml`).
- The service logs request length and detected language but never logs the
  request body to avoid leaking source code into logs.
- Gemini is asked to respond with `application/json` so parsing is robust;
  the service additionally strips ```` ```json ```` fences as a fallback.
