package com.smartslot.chatbot.service;

import com.smartslot.chatbot.dto.ReindexResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.markdown.MarkdownDocumentReader;
import org.springframework.ai.reader.markdown.config.MarkdownDocumentReaderConfig;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Loads USER_HELP_GUIDE.md, splits it into semantic chunks via Spring AI MarkdownDocumentReader
 * + TokenTextSplitter, generates 768-dim Gemini embeddings, and stores both chunks and vectors
 * inside PostgreSQL's pgvector table (vector_store).
 */
@Service
@ConditionalOnProperty(name = "app.chatbot.enabled", havingValue = "true")
public class KnowledgeBaseIndexerService {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeBaseIndexerService.class);
    public static final String DOC_SOURCE_NAME = "USER_HELP_GUIDE.md";

    private final VectorStore vectorStore;
    private final JdbcTemplate jdbcTemplate;
    private final String docPath;

    public KnowledgeBaseIndexerService(VectorStore vectorStore,
                                       JdbcTemplate jdbcTemplate,
                                       @Value("${app.chatbot.doc-path:../USER_HELP_GUIDE.md}") String docPath) {
        this.vectorStore = vectorStore;
        this.jdbcTemplate = jdbcTemplate;
        this.docPath = docPath;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void indexOnStartupIfEmpty() {
        try {
            long count = getIndexedChunkCount();
            if (count > 0) {
                log.info("SmartSlot RAG vector_store already has {} indexed chunks; skipping auto-index", count);
                return;
            }
            log.info("SmartSlot RAG vector_store is empty — indexing {} with Gemini embeddings...", DOC_SOURCE_NAME);
            ReindexResponse result = reindex();
            log.info("Successfully indexed {} chunks into pgvector from {}", result.chunksIndexed(), result.source());
        } catch (Exception ex) {
            log.error("Automatic RAG indexing failed on startup (you can retry via POST /api/admin/chat/reindex): {}",
                    ex.getMessage());
        }
    }

    public ReindexResponse reindex() {
        Resource resource = resolveHelpGuideResource();

        MarkdownDocumentReaderConfig config = MarkdownDocumentReaderConfig.builder()
                .withHorizontalRuleCreateDocument(false)
                .withIncludeCodeBlock(true)
                .withIncludeBlockquote(true)
                .withAdditionalMetadata("source", DOC_SOURCE_NAME)
                .build();

        MarkdownDocumentReader reader = new MarkdownDocumentReader(resource, config);
        List<Document> rawSections = reader.get();

        TokenTextSplitter splitter = TokenTextSplitter.builder()
                .withChunkSize(450)
                .withMinChunkSizeChars(120)
                .withMinChunkLengthToEmbed(20)
                .withMaxNumChunks(200)
                .withKeepSeparator(true)
                .build();

        List<Document> splitDocs = splitter.apply(rawSections);
        List<Document> enriched = new ArrayList<>(splitDocs.size());
        for (int i = 0; i < splitDocs.size(); i++) {
            Document doc = splitDocs.get(i);
            String text = doc.getText();
            if (text == null || text.isBlank()) {
                continue;
            }
            Map<String, Object> metadata = new HashMap<>(doc.getMetadata());
            metadata.put("source", DOC_SOURCE_NAME);
            metadata.put("chunkIndex", i);
            metadata.putIfAbsent("section", extractSectionHeading(metadata, text));
            enriched.add(new Document(text, metadata));
        }

        // Replace previous chunks for this doc cleanly before inserting fresh embeddings
        jdbcTemplate.update("DELETE FROM vector_store WHERE metadata->>'source' = ?", DOC_SOURCE_NAME);

        // Batch embed & persist in small groups to stay well within API rate/payload limits
        int batchSize = 20;
        for (int i = 0; i < enriched.size(); i += batchSize) {
            List<Document> batch = enriched.subList(i, Math.min(i + batchSize, enriched.size()));
            vectorStore.add(batch);
        }

        return new ReindexResponse(enriched.size(), DOC_SOURCE_NAME);
    }

    public long getIndexedChunkCount() {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM vector_store", Long.class);
        return count != null ? count : 0L;
    }

    private Resource resolveHelpGuideResource() {
        if (docPath != null && !docPath.isBlank()) {
            Path external = Path.of(docPath);
            if (Files.exists(external) && Files.isRegularFile(external)) {
                log.info("Loading help guide from filesystem: {}", external.toAbsolutePath());
                return new FileSystemResource(external);
            }
        }
        ClassPathResource bundled = new ClassPathResource("docs/" + DOC_SOURCE_NAME);
        if (bundled.exists()) {
            log.info("Loading bundled help guide from classpath: docs/{}", DOC_SOURCE_NAME);
            return bundled;
        }
        throw new IllegalStateException("Could not find " + DOC_SOURCE_NAME + " on disk or classpath");
    }

    private String extractSectionHeading(Map<String, Object> metadata, String text) {
        Object title = metadata.get("title");
        if (title != null && !title.toString().isBlank()) {
            return title.toString().trim();
        }
        for (String line : text.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("#")) {
                return trimmed.replaceFirst("^#+\\s*", "").trim();
            }
        }
        return "SmartSlot Help Guide";
    }
}
