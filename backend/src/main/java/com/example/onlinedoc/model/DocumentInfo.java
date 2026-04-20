package com.example.onlinedoc.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentInfo {

    private String id;
    private String fileName;
    private String originalFileName;
    private String contentType;
    private Long fileSize;
    private String filePath;
    private String fileUrl;
    private String documentType;  // word, cell, slide, pdf
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private String createdBy;

    public static String getDocumentType(String fileName) {
        if (fileName == null) {
            return "unknown";
        }
        String lowerName = fileName.toLowerCase();
        if (lowerName.endsWith(".doc") || lowerName.endsWith(".docx") || lowerName.endsWith(".odt") || lowerName.endsWith(".rtf")) {
            return "word";
        } else if (lowerName.endsWith(".xls") || lowerName.endsWith(".xlsx") || lowerName.endsWith(".ods") || lowerName.endsWith(".csv")) {
            return "cell";
        } else if (lowerName.endsWith(".ppt") || lowerName.endsWith(".pptx") || lowerName.endsWith(".odp")) {
            return "slide";
        } else if (lowerName.endsWith(".pdf")) {
            return "pdf";
        }
        return "unknown";
    }
}
