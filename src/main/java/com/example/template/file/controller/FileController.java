package com.example.template.file.controller;

import com.example.template.file.service.FileDownloadResult;
import com.example.template.file.service.FileStorageService;
import com.example.template.file.service.FileUploadResult;
import com.example.template.response.RestResult;
import com.example.template.response.RestResultUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;

/**
 * 通用文件上传下载接口。上传发放文件专属令牌，下载将编号和令牌交给存储服务校验。
 */
@RestController
@Tag(name = "文件上传下载示例接口", description = "演示通用文件上传/下载能力")
public class FileController {

    private static final String DOWNLOAD_TOKEN_HEADER = "X-File-Download-Token";

    private final FileStorageService fileStorageService;

    public FileController(FileStorageService fileStorageService) {
        this.fileStorageService = fileStorageService;
    }

    /**
     * 接收并保存 multipart 文件，通过禁止缓存的响应发放文件编号和下载令牌。
     *
     * @param file 字段名为 file 的 multipart 文件，缺失和空文件由存储服务统一拒绝
     * @return 包含文件编号及明文下载令牌的统一成功响应
     */
    @PostMapping(value = "/api/files/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "上传文件", description = "保存文件并返回文件编号和仅本次发放的下载令牌")
    public ResponseEntity<RestResult<FileUploadResponse>> upload(
        @Parameter(description = "待上传的文件", required = true)
        @RequestParam(name = "file", required = false) MultipartFile file) {
        FileUploadResult saved = fileStorageService.upload(file);
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(RestResultUtils.success(
                new FileUploadResponse(saved.id(), saved.originalName(), saved.size(), saved.downloadToken())));
    }

    /**
     * 把记录编号和令牌交给存储服务校验，通过后以禁止嗅探的二进制附件返回。
     *
     * @param id 文件记录主键id
     * @param downloadToken 上传发放的文件专属令牌，缺省时由服务统一拒绝
     * @return 文件二进制内容，响应头携带清理后的文件名
     */
    @GetMapping("/api/files/{id}/download")
    @Operation(summary = "下载文件", description = "按文件编号和专属令牌下载，缺少令牌或文件无权访问时返回 404")
    public ResponseEntity<Resource> download(
        @Parameter(description = "文件记录主键编号", required = true) @PathVariable Long id,
        @Parameter(description = "上传时返回的文件专属下载令牌", required = true)
        @RequestHeader(name = DOWNLOAD_TOKEN_HEADER, required = false) String downloadToken) {
        FileDownloadResult result = fileStorageService.prepareDownload(id, downloadToken);
        ContentDisposition contentDisposition = ContentDisposition.attachment()
            .filename(result.originalName(), StandardCharsets.UTF_8)
            .build();
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .contentType(MediaType.APPLICATION_OCTET_STREAM)
            .header("X-Content-Type-Options", "nosniff")
            .header(HttpHeaders.CONTENT_DISPOSITION, contentDisposition.toString())
            .body(result.resource());
    }
}
