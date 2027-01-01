-- RAG: one row per chunk of a document, each with its own embedding and its original text.
CREATE TABLE file_chunks (
    id UUID PRIMARY KEY,
    file_id UUID NOT NULL REFERENCES files(id),
    user_id UUID NOT NULL,
    chunk_index INT NOT NULL,
    content TEXT NOT NULL,
    embedding vector(1536) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_file_chunks_file_index UNIQUE (file_id, chunk_index)
);

CREATE INDEX idx_file_chunks_file_id ON file_chunks (file_id);
CREATE INDEX idx_file_chunks_user_id ON file_chunks (user_id);

-- HNSW works on an empty table and needs no training step (ivfflat does), available in pgvector 0.5+.
CREATE INDEX idx_file_chunks_vector ON file_chunks
    USING hnsw (embedding vector_cosine_ops);
