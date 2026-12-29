-- Enable pgvector extension for Spring AI RAG embeddings
CREATE EXTENSION IF NOT EXISTS vector;

-- Default Spring AI PgVectorStore table matching gemini-embedding-001 (outputDimensionality = 768)
CREATE TABLE IF NOT EXISTS vector_store (
    id        UUID DEFAULT gen_random_uuid() PRIMARY KEY,
    content   TEXT,
    metadata  JSONB,
    embedding vector(768)
);

-- HNSW cosine similarity index for fast approximate nearest-neighbor retrieval
CREATE INDEX IF NOT EXISTS idx_vector_store_embedding_hnsw
    ON vector_store USING hnsw (embedding vector_cosine_ops);
