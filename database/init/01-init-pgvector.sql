-- Enables pgvector for future embedding similarity search and semantic deduplication.
-- Runs automatically on first PostgreSQL container initialization.
CREATE EXTENSION IF NOT EXISTS vector;
