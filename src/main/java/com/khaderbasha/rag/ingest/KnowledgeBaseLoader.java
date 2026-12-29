package com.khaderbasha.rag.ingest;

import org.springframework.ai.document.Document;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the bundled markdown knowledge base and turns each paragraph into a
 * chunk with stable metadata: docId, title and chunk number. The docId is the
 * unit the eval set asserts against.
 */
@Component
public class KnowledgeBaseLoader {

    private static final Pattern FILE_NAME = Pattern.compile("^(\\d+)-(.+)\\.md$");
    private static final int MIN_CHUNK_CHARS = 20;

    private final ResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();

    public List<Document> load() {
        List<Document> documents = new ArrayList<>();
        try {
            Resource[] resources = resolver.getResources("classpath:kb/*.md");
            Arrays.sort(resources, Comparator.comparing(resource -> String.valueOf(resource.getFilename())));
            for (Resource resource : resources) {
                String fileName = resource.getFilename();
                if (fileName == null) {
                    continue;
                }
                Matcher matcher = FILE_NAME.matcher(fileName);
                if (!matcher.matches()) {
                    continue;
                }
                documents.addAll(chunk(matcher.group(2), resource.getContentAsString(StandardCharsets.UTF_8)));
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Unable to read the knowledge base", e);
        }
        return documents;
    }

    private List<Document> chunk(String docId, String content) {
        String title = docId;
        StringBuilder body = new StringBuilder();
        for (String line : content.split("\\R")) {
            if (line.startsWith("# ")) {
                title = line.substring(2).trim();
            } else {
                body.append(line).append('\n');
            }
        }

        List<Document> chunks = new ArrayList<>();
        int chunkNumber = 0;
        for (String paragraph : body.toString().split("\\R\\s*\\R")) {
            String text = paragraph.trim().replaceAll("\\s+", " ");
            if (text.length() < MIN_CHUNK_CHARS) {
                continue;
            }
            chunks.add(Document.builder()
                    .id(docId + "#" + chunkNumber)
                    .text(text)
                    .metadata(Map.of("docId", docId, "title", title, "chunk", chunkNumber))
                    .build());
            chunkNumber++;
        }
        return chunks;
    }
}
