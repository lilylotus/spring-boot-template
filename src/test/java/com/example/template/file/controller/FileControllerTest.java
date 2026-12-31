package com.example.template.file.controller;

import com.example.template.exception.GlobalExceptionHandler;
import com.example.template.file.exception.FileStorageException;
import com.example.template.file.service.FileDownloadResult;
import com.example.template.file.service.FileStorageService;
import com.example.template.file.service.FileUploadResult;
import com.example.template.log4j2.TraceIdFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link FileController} 的Spring MVC层测试，用{@link MockitoBean}把{@link FileStorageService}
 * 换成可控行为的mock，不依赖真实磁盘或数据库，只验证Controller与全局异常处理器的协作行为。
 */
@WebMvcTest(controllers = FileController.class)
@ContextConfiguration(classes = {
    FileController.class,
    GlobalExceptionHandler.class,
    TraceIdFilter.class
})
class FileControllerTest {

    private static final String TOKEN_HEADER = "X-File-Download-Token";
    private static final String TOKEN = "fixture-token";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FileStorageService fileStorageService;

    /** 上传响应包含原有元信息和新令牌，并禁止缓存。 */
    @Test
    void shouldReturnFileIdAfterSuccessfulUpload() throws Exception {
        FileUploadResult saved = new FileUploadResult(1L, "report.pdf", 4L, TOKEN);
        when(fileStorageService.upload(any())).thenReturn(saved);

        MockMultipartFile file = new MockMultipartFile(
            "file", "report.pdf", "application/pdf", "内容".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/files/upload").file(file))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
            .andExpect(jsonPath("$.code").value(0))
            .andExpect(jsonPath("$.data.id").value(1))
            .andExpect(jsonPath("$.data.originalName").value("report.pdf"))
            .andExpect(jsonPath("$.data.size").value(4))
            .andExpect(jsonPath("$.data.downloadToken").value(TOKEN));
    }

    @Test
    void shouldRejectUploadWhenServiceThrowsFileStorageException() throws Exception {
        when(fileStorageService.upload(any()))
            .thenThrow(new FileStorageException(HttpStatus.BAD_REQUEST, "上传文件不能为空"));
        MockMultipartFile file = new MockMultipartFile("file", "empty.txt", "text/plain", new byte[0]);

        mockMvc.perform(multipart("/api/files/upload").file(file))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(400))
            .andExpect(jsonPath("$.message").value("上传文件不能为空"));
    }

    /** 下载时传递文件令牌，并将内容作为禁止缓存和嗅探的二进制附件返回。 */
    @Test
    void shouldDownloadFileWithOriginalNameInContentDisposition() throws Exception {
        FileDownloadResult result = new FileDownloadResult(
            new ByteArrayResource("文件内容".getBytes(StandardCharsets.UTF_8)), "report.pdf");
        when(fileStorageService.prepareDownload(1L, TOKEN)).thenReturn(result);

        mockMvc.perform(get("/api/files/{id}/download", 1L).header(TOKEN_HEADER, TOKEN))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                org.hamcrest.Matchers.allOf(org.hamcrest.Matchers.startsWith("attachment"),
                    org.hamcrest.Matchers.containsString("report.pdf"))))
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
            .andExpect(header().string("X-Content-Type-Options", "nosniff"))
            .andExpect(content().contentType(MediaType.APPLICATION_OCTET_STREAM))
            .andExpect(content().bytes("文件内容".getBytes(StandardCharsets.UTF_8)));
    }

    /** 缺少下载令牌时，控制器透传空值并保留服务返回的统一 404。 */
    @Test
    void shouldReturnNotFoundWhenDownloadTokenIsMissing() throws Exception {
        when(fileStorageService.prepareDownload(eq(1L), isNull()))
            .thenThrow(new FileStorageException(HttpStatus.NOT_FOUND, "文件不存在"));
        mockMvc.perform(get("/api/files/{id}/download", 1L))
            .andExpect(status().isNotFound())
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
            .andExpect(jsonPath("$.message").value("文件不存在"));
    }

    /** 缺少上传文件字段时，同样由存储服务返回统一 400 错误。 */
    @Test
    void shouldRejectUploadWhenFilePartIsMissing() throws Exception {
        when(fileStorageService.upload(isNull()))
            .thenThrow(new FileStorageException(HttpStatus.BAD_REQUEST, "上传文件不能为空"));
        mockMvc.perform(multipart("/api/files/upload"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("上传文件不能为空"));
    }

    /** 记录不存在时保留统一 404 响应。 */
    @Test
    void shouldReturnNotFoundWhenRecordMissing() throws Exception {
        when(fileStorageService.prepareDownload(99L, TOKEN))
            .thenThrow(new FileStorageException(HttpStatus.NOT_FOUND, "文件不存在"));

        mockMvc.perform(get("/api/files/{id}/download", 99L).header(TOKEN_HEADER, TOKEN))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value(404))
            .andExpect(jsonPath("$.message").value("文件不存在"));
    }

    /** 授权后的失效记录保留原有的 410 响应。 */
    @Test
    void shouldReturnGoneWhenFileDisabled() throws Exception {
        when(fileStorageService.prepareDownload(2L, TOKEN))
            .thenThrow(new FileStorageException(HttpStatus.GONE, "文件已失效，无法下载"));

        mockMvc.perform(get("/api/files/{id}/download", 2L).header(TOKEN_HEADER, TOKEN))
            .andExpect(status().isGone())
            .andExpect(jsonPath("$.code").value(410))
            .andExpect(jsonPath("$.message").value("文件已失效，无法下载"));
    }
}
