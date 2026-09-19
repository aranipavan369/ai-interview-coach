# AI Interview Coach

Practice technical interviews with an AI interviewer (openai/gpt-oss-120b on Groq). Pick a topic and difficulty, answer five questions in a live chat where the interviewer's reply streams in token by token, then get a scored report.

| Layer | Stack | Local URL |
|-------|-------|-----------|
| Frontend | Next.js 14, React 18, TypeScript, Tailwind | http://localhost:3000 |
| Backend | Java 21, Spring Boot 3.3, Resilience4j, Micrometer | http://localhost:8080 |

## What the backend does

- `POST /api/interview/stream`: Server-Sent Events; the interviewer's reply streams as `token` events, then a `done` event carries `is_complete`.
- `POST /api/interview/next`: same as above but non-streaming (the contract of the original FastAPI version).
- `POST /api/report/generate`: returns `score`, `strengths`, `weaknesses`, `revision_areas`, `verdict`, `recommendation` (`Pass`/`Fail`).
- Resilience: timeouts, retries (429/5xx/network) and a circuit breaker around every Groq call (Resilience4j).
- Observability: Micrometer metrics at `/actuator/prometheus`, including `llm_request_duration_seconds` (by operation and outcome) and `llm_tokens_total`.
- Abuse protection: per-IP token-bucket rate limit on `POST /api/**`, strict request validation, CORS limited to your frontend origin.
- Health: `/actuator/health`.

## Project layout

```
ai-interview-coach/
├── backend/            Spring Boot app (Maven), Dockerfile, unit tests
│   └── src/main/java/com/interviewcoach/
│       ├── config/     properties, CORS, rate limiter
│       ├── dto/        request/response records
│       ├── llm/        LlmClient interface + GroqClient (HTTP, SSE, retry, breaker, metrics)
│       ├── service/    PromptFactory, InterviewService, ReportService, MarkerFilter
│       └── web/        controllers, rate-limit interceptor, error handler
├── frontend/           Next.js app (setup -> interview -> report)
├── render.yaml         Render Blueprint (both services)
└── .github/workflows/ci.yml
```

## Run locally

Prerequisites: JDK 21, Maven 3.9+, Node 18+, a free [Groq API key](https://console.groq.com/).

**Backend** (terminal 1):

```bash
cd backend
cp .env.example .env        # then put your real GROQ_API_KEY in .env
mvn spring-boot:run
curl http://localhost:8080/actuator/health    # {"status":"UP",...}
```

**Frontend** (terminal 2):

```bash
cd frontend
cp .env.example .env.local  # NEXT_PUBLIC_BACKEND_URL=http://localhost:8080
npm install
npm run dev
```

Open http://localhost:3000.

**Tests:** `cd backend && mvn test`

Quick API check:

```bash
curl -N -X POST http://localhost:8080/api/interview/stream \
  -H 'Content-Type: application/json' \
  -d '{"topic":"Java & Spring Boot","difficulty":"Medium","conversation_history":[]}'
```

## Deploy on Render

1. Push this folder to your own GitHub repo (`.env` is git-ignored; never commit a key).
2. Render dashboard: **New + > Blueprint**, select the repo. It reads `render.yaml` and creates two services.
3. Deploy once. When prompted (or afterwards under **Environment**), set:
   - `interview-coach-api`: `GROQ_API_KEY`, and `CORS_ALLOWED_ORIGINS` = the frontend URL (for example `https://interview-coach-web.onrender.com`, no trailing slash).
   - `interview-coach-web`: `NEXT_PUBLIC_BACKEND_URL` = the backend URL. This is baked in at build time, so **redeploy the frontend after changing it**.
4. If Render gives your services different names/URLs than the ones above, use the URLs it shows you.

Notes:
- Free instances sleep after ~15 minutes idle; the first request can take a minute. Use the cheapest paid instance for a demo link you send to recruiters.
- Free instances have 512 MB RAM. The Dockerfile caps the heap accordingly.
- The frontend can also live on Vercel; set `NEXT_PUBLIC_BACKEND_URL` there and add the Vercel URL to `CORS_ALLOWED_ORIGINS`.
- Rate limiting is in-memory per instance, which is fine for a single instance.

## Configuration

| Variable | Where | Purpose |
|----------|-------|---------|
| `GROQ_API_KEY` | backend | Groq credentials (required) |
| `CORS_ALLOWED_ORIGINS` | backend | Comma-separated allowed browser origins |
| `PORT` | backend | Set by Render; defaults to 8080 |
| `NEXT_PUBLIC_BACKEND_URL` | frontend | Backend base URL |

Model, timeout and rate limit live in `backend/src/main/resources/application.yml`.

## Ideas for next steps

- Persist sessions and transcripts (Postgres or Redis) so interviews survive a refresh, and back the rate limiter with Redis for multi-instance deploys.
- Export traces with OpenTelemetry alongside the Prometheus metrics.
- Auth and per-user history.
