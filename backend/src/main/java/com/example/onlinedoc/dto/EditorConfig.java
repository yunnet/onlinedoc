package com.example.onlinedoc.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EditorConfig {

    private String documentServerUrl;
    private String documentType;  // "word", "cell", or "slide"
    private Document document;
    private EditorConfigInner editorConfig;
    private String token;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Document {
        private String fileType;
        private String key;
        private String title;
        private String url;
        private Permissions permissions;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Permissions {
        private boolean comment;
        private boolean chat;
        private boolean download;
        private boolean edit;
        private boolean print;
        private boolean review;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EditorConfigInner {
        private String callbackUrl;
        private String lang;
        private String mode;
        private User user;
        private Customization customization;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class User {
        private String id;
        private String name;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Customization {
        private boolean autosave;
        private boolean chat;
        private boolean comments;
        private boolean compactHeader;
        private boolean compactToolbar;
        private boolean feedback;
        private boolean forcesave;
        private boolean help;
        private boolean hideRightMenu;
        private boolean hideRulers;
        private boolean toolbarNoTabs;
        private Review review;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Review {
        private boolean trackChanges;
        private String reviewDisplay;  // "original" | "markup" | "final"
    }
}
