package com.example.onlinedoc.service;

import com.example.onlinedoc.config.MinioConfig;
import io.minio.*;
import io.minio.http.Method;
import io.minio.messages.Item;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import jakarta.annotation.PostConstruct;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class MinioService {

    private final MinioClient minioClient;
    private final MinioConfig minioConfig;

    @PostConstruct
    public void init() {
        try {
            boolean bucketExists = minioClient.bucketExists(
                    BucketExistsArgs.builder()
                            .bucket(minioConfig.getBucketName())
                            .build()
            );
            if (!bucketExists) {
                minioClient.makeBucket(
                        MakeBucketArgs.builder()
                                .bucket(minioConfig.getBucketName())
                                .build()
                );
                log.info("Bucket '{}' created successfully", minioConfig.getBucketName());
            }
        } catch (Exception e) {
            log.error("Failed to initialize MinIO bucket", e);
        }
    }

    public String uploadFile(MultipartFile file, String objectName) throws Exception {
        String fullPath = minioConfig.getBasePath() + objectName;

        minioClient.putObject(
                PutObjectArgs.builder()
                        .bucket(minioConfig.getBucketName())
                        .object(fullPath)
                        .stream(file.getInputStream(), file.getSize(), -1)
                        .contentType(file.getContentType())
                        .build()
        );

        log.info("File uploaded successfully: {}", fullPath);
        return fullPath;
    }

    public String uploadFile(InputStream inputStream, String objectName, String contentType, long size) throws Exception {
        String fullPath = minioConfig.getBasePath() + objectName;

        minioClient.putObject(
                PutObjectArgs.builder()
                        .bucket(minioConfig.getBucketName())
                        .object(fullPath)
                        .stream(inputStream, size, -1)
                        .contentType(contentType)
                        .build()
        );

        log.info("File uploaded successfully: {}", fullPath);
        return fullPath;
    }

    public InputStream downloadFile(String objectName) throws Exception {
        String fullPath = minioConfig.getBasePath() + objectName;
        return minioClient.getObject(
                GetObjectArgs.builder()
                        .bucket(minioConfig.getBucketName())
                        .object(fullPath)
                        .build()
        );
    }

    public void deleteFile(String objectName) throws Exception {
        String fullPath = minioConfig.getBasePath() + objectName;
        minioClient.removeObject(
                RemoveObjectArgs.builder()
                        .bucket(minioConfig.getBucketName())
                        .object(fullPath)
                        .build()
        );
        log.info("File deleted successfully: {}", fullPath);
    }

    public String getFileUrl(String objectName) throws Exception {
        String fullPath = minioConfig.getBasePath() + objectName;
        return minioClient.getPresignedObjectUrl(
                GetPresignedObjectUrlArgs.builder()
                        .method(Method.GET)
                        .bucket(minioConfig.getBucketName())
                        .object(fullPath)
                        .expiry(7, TimeUnit.DAYS)
                        .build()
        );
    }

    public String getPublicUrl(String objectName) {
        String fullPath = minioConfig.getBasePath() + objectName;
        return minioConfig.getEndpoint() + "/" + minioConfig.getBucketName() + "/" + fullPath;
    }

    public List<String> listFiles(String prefix) throws Exception {
        String fullPrefix = minioConfig.getBasePath() + prefix;
        List<String> fileNames = new ArrayList<>();

        Iterable<Result<Item>> results = minioClient.listObjects(
                ListObjectsArgs.builder()
                        .bucket(minioConfig.getBucketName())
                        .prefix(fullPrefix)
                        .recursive(true)
                        .build()
        );

        for (Result<Item> result : results) {
            Item item = result.get();
            String objectName = item.objectName();
            if (objectName.startsWith(minioConfig.getBasePath())) {
                objectName = objectName.substring(minioConfig.getBasePath().length());
            }
            fileNames.add(objectName);
        }

        return fileNames;
    }

    public boolean fileExists(String objectName) {
        try {
            String fullPath = minioConfig.getBasePath() + objectName;
            minioClient.statObject(
                    StatObjectArgs.builder()
                            .bucket(minioConfig.getBucketName())
                            .object(fullPath)
                            .build()
            );
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public StatObjectResponse getFileInfo(String objectName) throws Exception {
        String fullPath = minioConfig.getBasePath() + objectName;
        return minioClient.statObject(
                StatObjectArgs.builder()
                        .bucket(minioConfig.getBucketName())
                        .object(fullPath)
                        .build()
        );
    }

    public List<Item> listDocuments() throws Exception {
        String fullPrefix = minioConfig.getBasePath() + "documents/";
        List<Item> items = new ArrayList<>();

        Iterable<Result<Item>> results = minioClient.listObjects(
                ListObjectsArgs.builder()
                        .bucket(minioConfig.getBucketName())
                        .prefix(fullPrefix)
                        .recursive(true)
                        .build()
        );

        for (Result<Item> result : results) {
            Item item = result.get();
            // Only add actual files, not directories
            if (!item.isDir() && item.size() > 0) {
                items.add(item);
            }
        }

        return items;
    }

    public String getBasePath() {
        return minioConfig.getBasePath();
    }
}
