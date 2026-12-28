"""RAG service: chunk a resume/JD, embed it, and retrieve the parts relevant to a turn."""
import os
import uuid
from contextlib import asynccontextmanager
from functools import lru_cache

import psycopg
from fastapi import FastAPI
from pydantic import BaseModel, Field

from chunking import chunk

DIM = 384  # BAAI/bge-small-en-v1.5
DB_URL = os.getenv("DATABASE_URL", "postgresql://postgres:postgres@localhost:5432/postgres")

SCHEMA = f"""
CREATE EXTENSION IF NOT EXISTS vector;
CREATE TABLE IF NOT EXISTS chunks (
  id bigserial PRIMARY KEY,
  context_id uuid NOT NULL,
  source text NOT NULL,
  content text NOT NULL,
  embedding vector({DIM}) NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS chunks_context_idx ON chunks (context_id);
"""


@lru_cache
def model():
    from fastembed import TextEmbedding
    return TextEmbedding("BAAI/bge-small-en-v1.5")


def embed(texts):
    return [str([float(x) for x in v]) for v in model().embed(texts)]


@asynccontextmanager
async def lifespan(_):
    with psycopg.connect(DB_URL) as db:
        db.execute(SCHEMA)
    yield


app = FastAPI(title="Interview Coach RAG", lifespan=lifespan)


class Documents(BaseModel):
    resume: str = Field("", max_length=20000)
    job_description: str = Field("", max_length=20000)


class Query(BaseModel):
    context_id: uuid.UUID
    query: str = Field(min_length=1, max_length=8000)
    k: int = Field(4, ge=1, le=8)


@app.get("/health")
def health():
    return {"status": "ok"}


@app.post("/documents")
def add_documents(doc: Documents):
    context_id = uuid.uuid4()
    rows = [(src, text) for src, body in (("resume", doc.resume), ("job_description", doc.job_description))
            for text in chunk(body)]
    vectors = embed([t for _, t in rows]) if rows else []
    with psycopg.connect(DB_URL) as db:
        # Resumes are personal data, so keep them for one day only.
        db.execute("DELETE FROM chunks WHERE created_at < now() - interval '1 day'")
        db.cursor().executemany(
            "INSERT INTO chunks (context_id, source, content, embedding) VALUES (%s, %s, %s, %s::vector)",
            [(context_id, s, t, v) for (s, t), v in zip(rows, vectors)])
    return {"context_id": str(context_id), "chunks": len(rows)}


@app.post("/retrieve")
def retrieve(q: Query):
    vector = embed([q.query])[0]
    with psycopg.connect(DB_URL) as db:
        rows = db.execute(
            "SELECT source, content FROM chunks WHERE context_id = %s "
            "ORDER BY embedding <=> %s::vector LIMIT %s",
            (q.context_id, vector, q.k)).fetchall()
    return {"chunks": [{"source": s, "content": c} for s, c in rows]}
