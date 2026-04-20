package com.example.onlinedoc.service;

import com.example.onlinedoc.config.OnlyOfficeConfig;
import com.example.onlinedoc.dto.EditorConfig;
import com.example.onlinedoc.model.DocumentInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class OnlyOfficeService {

    private final OnlyOfficeConfig onlyOfficeConfig;
    private final DocumentService documentService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public EditorConfig generateEditorConfig(String documentId, String userId, String userName) throws Exception {
        DocumentInfo doc = documentService.getDocument(documentId);
        if (doc == null) {
            throw new RuntimeException("Document not found: " + documentId);
        }

        // Use backend proxy URL instead of direct MinIO URL to avoid OnlyOffice JWT header conflict
        // ONLYOFFICE_BACKEND_URL: Docker 用 http://backend:8080，本地用 http://localhost:8080
        String fileUrl = onlyOfficeConfig.getBackendUrl() + "/api/documents/" + documentId + "/content";
        String fileType = getFileType(doc.getOriginalFileName());
        String documentType = doc.getDocumentType();

        // Build document config - use document updatedAt for stable key (reuses cache for same document version)
        long updatedAtMillis = doc.getUpdatedAt().atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        String documentKey = documentId + "_" + updatedAtMillis;
        EditorConfig.Document document = EditorConfig.Document.builder()
                .fileType(fileType)
                .key(documentKey)
                .title(doc.getOriginalFileName())
                .url(fileUrl)
                .permissions(EditorConfig.Permissions.builder()
                        .comment(true)
                        .chat(true)
                        .download(true)
                        .edit(!"pdf".equals(documentType))
                        .print(true)
                        .review(true)
                        .build())
                .build();

        // Build editor config
        EditorConfig.EditorConfigInner editorConfigInner = EditorConfig.EditorConfigInner.builder()
                .callbackUrl(onlyOfficeConfig.getCallbackUrl() + "?documentId=" + documentId)
                .lang("zh-CN")
                .mode("pdf".equals(documentType) ? "view" : "edit")
                .user(EditorConfig.User.builder()
                        .id(userId)
                        .name(userName)
                        .build())
                .customization(EditorConfig.Customization.builder()
                        .autosave(true)
                        .chat(false)
                        .comments(true)
                        .compactHeader(false)
                        .compactToolbar(false)
                        .feedback(false)
                        .forcesave(true)
                        .help(false)
                        .hideRightMenu(false)
                        .hideRulers(false)
                        .toolbarNoTabs(false)
                        .review(EditorConfig.Review.builder()
                                .trackChanges(true)
                                .reviewDisplay("markup")
                                .build())
                        .build())
                .build();

        // Build complete config
        EditorConfig config = EditorConfig.builder()
                .documentServerUrl(onlyOfficeConfig.getDocumentServerUrl())
                .documentType(getOnlyOfficeDocumentType(documentType))
                .document(document)
                .editorConfig(editorConfigInner)
                .build();

        // Generate JWT token for OnlyOffice
        String token = generateJwtToken(config);
        config.setToken(token);

        return config;
    }

    /**
     * 为 setRequestedDocument 生成 JWT token，payload 为 { c, fileType, url }
     */
    public String generateRevisedFileToken(String fileType, String url) {
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("c", "compare");
            payload.put("fileType", fileType);
            payload.put("url", url);

            SecretKey key = Keys.hmacShaKeyFor(
                    onlyOfficeConfig.getJwtSecret().getBytes(StandardCharsets.UTF_8)
            );

            return Jwts.builder()
                    .claims(payload)
                    .signWith(key)
                    .compact();
        } catch (Exception e) {
            log.error("Failed to generate revised file JWT token", e);
            return null;
        }
    }

    private String generateJwtToken(EditorConfig config) {
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("document", config.getDocument());
            payload.put("documentType", config.getDocumentType());
            payload.put("editorConfig", config.getEditorConfig());

            SecretKey key = Keys.hmacShaKeyFor(
                    onlyOfficeConfig.getJwtSecret().getBytes(StandardCharsets.UTF_8)
            );

            return Jwts.builder()
                    .claims(payload)
                    .signWith(key)
                    .compact();
        } catch (Exception e) {
            log.error("Failed to generate JWT token for OnlyOffice", e);
            return null;
        }
    }

    private String getFileType(String fileName) {
        if (fileName == null || !fileName.contains(".")) {
            return "";
        }
        return fileName.substring(fileName.lastIndexOf(".") + 1).toLowerCase();
    }

    private String getOnlyOfficeDocumentType(String documentType) {
        if (documentType == null) {
            return "word";
        }
        return switch (documentType.toLowerCase()) {
            case "word", "doc", "docx" -> "word";
            case "cell", "excel", "xls", "xlsx" -> "cell";
            case "slide", "powerpoint", "ppt", "pptx" -> "slide";
            case "pdf" -> "word";  // PDF is viewed in word processor
            default -> "word";
        };
    }

    public void handleCallback(String documentId, Map<String, Object> callbackData) throws Exception {
        int status = (int) callbackData.get("status");
        log.info("OnlyOffice callback - documentId: {}, status: {}", documentId, status);

        // Status codes:
        // 0 - no document with the key identifier
        // 1 - document is being edited
        // 2 - document is ready for saving
        // 3 - document saving error
        // 4 - document is closed with no changes
        // 6 - document is being edited, but the current document state is saved
        // 7 - error has occurred while force saving the document

        if (status == 2 || status == 6) {
            // Document is ready for saving or force saved
            String downloadUrl = (String) callbackData.get("url");
            if (downloadUrl != null) {
                saveDocument(documentId, downloadUrl);
            }
        }
    }

    private void saveDocument(String documentId, String downloadUrl) {
        try {
            log.info("Saving document {} from URL: {}", documentId, downloadUrl);

            java.net.URL url = new java.net.URL(downloadUrl);
            java.net.HttpURLConnection connection = (java.net.HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");

            try (java.io.InputStream inputStream = connection.getInputStream()) {
                long contentLength = connection.getContentLengthLong();
                documentService.updateDocumentContent(documentId, inputStream, contentLength);
            }

            log.info("Document saved successfully: {}", documentId);
        } catch (Exception e) {
            log.error("Failed to save document: {}", documentId, e);
        }
    }
}
