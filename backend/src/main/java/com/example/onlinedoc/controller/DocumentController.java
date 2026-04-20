package com.example.onlinedoc.controller;

import com.example.onlinedoc.config.OnlyOfficeConfig;
import com.example.onlinedoc.dto.ApiResponse;
import com.example.onlinedoc.dto.EditorConfig;
import com.example.onlinedoc.model.DocumentInfo;
import com.example.onlinedoc.service.DocumentService;
import com.example.onlinedoc.service.OnlyOfficeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.IOUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/documents")
@RequiredArgsConstructor
public class DocumentController {

    private final DocumentService documentService;
    private final OnlyOfficeService onlyOfficeService;
    private final OnlyOfficeConfig onlyOfficeConfig;

    private static final List<String> ALLOWED_EXTENSIONS = List.of(
            "doc", "docx", "xls", "xlsx", "ppt", "pptx", "pdf", "odt", "ods", "odp", "rtf", "csv"
    );

    @PostMapping("/upload")
    public ApiResponse<DocumentInfo> uploadDocument(
            @RequestParam("file") MultipartFile file,
            Authentication authentication
    ) {
        try {
            String originalFilename = file.getOriginalFilename();
            if (originalFilename == null || originalFilename.isEmpty()) {
                return ApiResponse.error(400, "文件名不能为空");
            }

            String extension = getFileExtension(originalFilename).toLowerCase();
            if (!ALLOWED_EXTENSIONS.contains(extension)) {
                return ApiResponse.error(400, "不支持的文件类型: " + extension);
            }

            String username = authentication.getName();
            DocumentInfo documentInfo = documentService.uploadDocument(file, username);

            return ApiResponse.success("上传成功", documentInfo);
        } catch (Exception e) {
            log.error("Failed to upload document", e);
            return ApiResponse.error("上传失败: " + e.getMessage());
        }
    }

    @GetMapping
    public ApiResponse<List<DocumentInfo>> listDocuments(Authentication authentication) {
        try {
            List<DocumentInfo> documents = documentService.getAllDocuments();
            return ApiResponse.success(documents);
        } catch (Exception e) {
            log.error("Failed to list documents", e);
            return ApiResponse.error("获取文档列表失败: " + e.getMessage());
        }
    }

    @GetMapping("/{id}")
    public ApiResponse<DocumentInfo> getDocument(@PathVariable String id) {
        try {
            DocumentInfo document = documentService.getDocument(id);
            if (document == null) {
                return ApiResponse.error(404, "文档不存在");
            }
            return ApiResponse.success(document);
        } catch (Exception e) {
            log.error("Failed to get document", e);
            return ApiResponse.error("获取文档失败: " + e.getMessage());
        }
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> downloadDocument(@PathVariable String id) {
        try {
            DocumentInfo document = documentService.getDocument(id);
            if (document == null) {
                return ResponseEntity.notFound().build();
            }

            InputStream inputStream = documentService.downloadDocument(id);
            byte[] content = IOUtils.toByteArray(inputStream);
            inputStream.close();

            String encodedFilename = URLEncoder.encode(document.getOriginalFileName(), StandardCharsets.UTF_8)
                    .replace("+", "%20");

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encodedFilename)
                    .contentType(MediaType.parseMediaType(document.getContentType()))
                    .contentLength(content.length)
                    .body(content);
        } catch (Exception e) {
            log.error("Failed to download document", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping("/{id}/content")
    public ResponseEntity<byte[]> getDocumentContent(@PathVariable String id) {
        try {
            DocumentInfo document = documentService.getDocument(id);
            if (document == null) {
                return ResponseEntity.notFound().build();
            }

            InputStream inputStream = documentService.downloadDocument(id);
            byte[] content = IOUtils.toByteArray(inputStream);
            inputStream.close();

            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(document.getContentType()))
                    .contentLength(content.length)
                    .body(content);
        } catch (Exception e) {
            log.error("Failed to get document content", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    @DeleteMapping("/{id}")
    public ApiResponse<String> deleteDocument(@PathVariable String id, Authentication authentication) {
        try {
            DocumentInfo document = documentService.getDocument(id);
            if (document == null) {
                return ApiResponse.error(404, "文档不存在");
            }

            documentService.deleteDocument(id);
            return ApiResponse.success("删除成功");
        } catch (Exception e) {
            log.error("Failed to delete document", e);
            return ApiResponse.error("删除失败: " + e.getMessage());
        }
    }

    @GetMapping("/{id}/revised-file")
    public ApiResponse<Map<String, String>> getRevisedFile(@PathVariable String id) {
        try {
            DocumentInfo document = documentService.getDocument(id);
            if (document == null) {
                return ApiResponse.error(404, "文档不存在");
            }
            // 使用后端代理 URL（OnlyOffice 访问此地址下载文件）
            // ONLYOFFICE_BACKEND_URL: Docker 用 http://backend:8080，本地用 http://localhost:8080
            String url = onlyOfficeConfig.getBackendUrl() + "/api/documents/" + id + "/content";
            String fileType = getFileExtension(document.getOriginalFileName());
            String token = onlyOfficeService.generateRevisedFileToken(fileType, url);
            return ApiResponse.success(Map.of("url", url, "fileType", fileType, "token", token));
        } catch (Exception e) {
            log.error("Failed to get revised file info", e);
            return ApiResponse.error("获取文档比较信息失败: " + e.getMessage());
        }
    }

    @GetMapping("/{id}/editor-config")
    public ApiResponse<EditorConfig> getEditorConfig(
            @PathVariable String id,
            Authentication authentication
    ) {
        try {
            String userId = authentication.getName();
            String userName = authentication.getName();

            EditorConfig config = onlyOfficeService.generateEditorConfig(id, userId, userName);
            return ApiResponse.success(config);
        } catch (Exception e) {
            log.error("Failed to generate editor config", e);
            return ApiResponse.error("获取编辑器配置失败: " + e.getMessage());
        }
    }

    private String getFileExtension(String fileName) {
        if (fileName == null || !fileName.contains(".")) {
            return "";
        }
        return fileName.substring(fileName.lastIndexOf(".") + 1);
    }
}
