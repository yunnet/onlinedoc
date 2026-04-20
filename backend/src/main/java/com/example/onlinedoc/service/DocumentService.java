package com.example.onlinedoc.service;

import com.example.onlinedoc.model.DocumentInfo;
import io.minio.messages.Item;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentService {

    private final MinioService minioService;

    // In-memory storage for document metadata (in production, use a database)
    private final Map<String, DocumentInfo> documentStore = new ConcurrentHashMap<>();

    @PostConstruct
    public void init() {
        try {
            scanAndRestoreDocuments();
        } catch (Exception e) {
            log.error("Failed to scan and restore documents from MinIO", e);
        }
    }

    private void scanAndRestoreDocuments() throws Exception {
        log.info("Scanning MinIO for existing documents...");
        List<Item> items = minioService.listDocuments();
        int restored = 0;

        for (Item item : items) {
            try {
                // Parse path: store/documents/{id}/{filename}
                String objectName = item.objectName();
                String basePath = minioService.getBasePath();

                // Remove base path prefix
                String relativePath = objectName;
                if (objectName.startsWith(basePath)) {
                    relativePath = objectName.substring(basePath.length());
                }

                // Parse: documents/{id}/{filename}
                String[] parts = relativePath.split("/");
                if (parts.length >= 3 && "documents".equals(parts[0])) {
                    String id = parts[1];
                    String encodedFileName = parts[parts.length - 1];
                    String originalFileName = URLDecoder.decode(encodedFileName, StandardCharsets.UTF_8);

                    // Skip if already exists
                    if (documentStore.containsKey(id)) {
                        continue;
                    }

                    // Build document info from MinIO metadata
                    LocalDateTime lastModified = item.lastModified() != null
                            ? item.lastModified().toLocalDateTime()
                            : LocalDateTime.now();

                    DocumentInfo documentInfo = DocumentInfo.builder()
                            .id(id)
                            .fileName(relativePath)
                            .originalFileName(originalFileName)
                            .contentType(getContentType(originalFileName))
                            .fileSize(item.size())
                            .filePath(objectName)
                            .fileUrl(minioService.getPublicUrl(relativePath))
                            .documentType(DocumentInfo.getDocumentType(originalFileName))
                            .createdAt(lastModified)
                            .updatedAt(lastModified)
                            .createdBy("system")
                            .build();

                    documentStore.put(id, documentInfo);
                    restored++;
                }
            } catch (Exception e) {
                log.warn("Failed to restore document from: {}", item.objectName(), e);
            }
        }

        log.info("Restored {} documents from MinIO", restored);
    }

    private String getContentType(String fileName) {
        if (fileName == null) return "application/octet-stream";
        String lower = fileName.toLowerCase();
        if (lower.endsWith(".docx")) return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        if (lower.endsWith(".doc")) return "application/msword";
        if (lower.endsWith(".xlsx")) return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
        if (lower.endsWith(".xls")) return "application/vnd.ms-excel";
        if (lower.endsWith(".pptx")) return "application/vnd.openxmlformats-officedocument.presentationml.presentation";
        if (lower.endsWith(".ppt")) return "application/vnd.ms-powerpoint";
        if (lower.endsWith(".pdf")) return "application/pdf";
        if (lower.endsWith(".txt")) return "text/plain";
        return "application/octet-stream";
    }

    public DocumentInfo uploadDocument(MultipartFile file, String username) throws Exception {
        String id = UUID.randomUUID().toString();
        String originalFileName = file.getOriginalFilename();
        String extension = getFileExtension(originalFileName);
        String objectName = "documents/" + id + "/" + originalFileName;

        // Upload to MinIO
        String filePath = minioService.uploadFile(file, objectName);
        String fileUrl = minioService.getPublicUrl(objectName);

        // Create document info
        DocumentInfo documentInfo = DocumentInfo.builder()
                .id(id)
                .fileName(objectName)
                .originalFileName(originalFileName)
                .contentType(file.getContentType())
                .fileSize(file.getSize())
                .filePath(filePath)
                .fileUrl(fileUrl)
                .documentType(DocumentInfo.getDocumentType(originalFileName))
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .createdBy(username)
                .build();

        // Store metadata
        documentStore.put(id, documentInfo);

        log.info("Document uploaded: {} by user: {}", originalFileName, username);
        return documentInfo;
    }

    public DocumentInfo getDocument(String id) {
        return documentStore.get(id);
    }

    public List<DocumentInfo> getAllDocuments() {
        return documentStore.values().stream()
                .sorted((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()))
                .collect(Collectors.toList());
    }

    public List<DocumentInfo> getDocumentsByUser(String username) {
        return documentStore.values().stream()
                .filter(doc -> doc.getCreatedBy().equals(username))
                .sorted((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()))
                .collect(Collectors.toList());
    }

    public InputStream downloadDocument(String id) throws Exception {
        DocumentInfo documentInfo = documentStore.get(id);
        if (documentInfo == null) {
            throw new RuntimeException("Document not found: " + id);
        }
        return minioService.downloadFile(documentInfo.getFileName());
    }

    public void deleteDocument(String id) throws Exception {
        DocumentInfo documentInfo = documentStore.get(id);
        if (documentInfo == null) {
            throw new RuntimeException("Document not found: " + id);
        }

        // Delete from MinIO
        minioService.deleteFile(documentInfo.getFileName());

        // Remove from store
        documentStore.remove(id);

        log.info("Document deleted: {}", id);
    }

    public void updateDocumentContent(String id, InputStream content, long size) throws Exception {
        DocumentInfo documentInfo = documentStore.get(id);
        if (documentInfo == null) {
            throw new RuntimeException("Document not found: " + id);
        }

        // Upload new content
        minioService.uploadFile(content, documentInfo.getFileName(), documentInfo.getContentType(), size);

        // Update metadata
        documentInfo.setUpdatedAt(LocalDateTime.now());
        documentInfo.setFileSize(size);

        log.info("Document content updated: {}", id);
    }

    public String getDocumentUrl(String id) throws Exception {
        DocumentInfo documentInfo = documentStore.get(id);
        if (documentInfo == null) {
            throw new RuntimeException("Document not found: " + id);
        }
        return minioService.getFileUrl(documentInfo.getFileName());
    }

    private String getFileExtension(String fileName) {
        if (fileName == null || !fileName.contains(".")) {
            return "";
        }
        return fileName.substring(fileName.lastIndexOf(".") + 1).toLowerCase();
    }
}
