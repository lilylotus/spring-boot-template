package com.example.template.file.service;

import com.example.template.file.config.FileStorageProperties;
import com.example.template.file.entity.FileStatus;
import com.example.template.file.entity.FileUpload;
import com.example.template.file.exception.FileStorageException;
import com.example.template.file.mapper.FileUploadMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 使用临时存储目录与模拟 Mapper 验证上传、文件级授权和下载目录边界。
 */
class LocalFileStorageServiceTest {

    private static final String STORED_NAME = "0123456789abcdef0123456789abcdef.pdf";
    private static final String DOWNLOAD_TOKEN = "A".repeat(43);
    private static final String OTHER_DOWNLOAD_TOKEN = "A".repeat(42) + "E";

    @TempDir
    Path tempDir;

    /** 验证文件实际落盘，上传响应返回令牌，数据库保存的是摘要和服务端媒体类型。 */
    @Test
    void shouldUploadFileAndPersistRecord() throws Exception {
        FileUploadMapper mapper = mockMapperThatAssignsId(1L);
        LocalFileStorageService service = createService(mapper);

        FileUploadResult result = service.upload(testFile("report.pdf"));
        ArgumentCaptor<FileUpload> inserted = ArgumentCaptor.forClass(FileUpload.class);
        verify(mapper).insert(inserted.capture());
        FileUpload record = inserted.getValue();
        assertEquals(1L, result.id());
        assertEquals("report.pdf", result.originalName());
        assertNotEquals("report.pdf", record.getStoredName());
        assertTrue(record.getStoredName().endsWith(".pdf"));
        assertEquals(FileStatus.NORMAL, record.getStatus());
        assertEquals(MediaType.APPLICATION_OCTET_STREAM_VALUE, record.getContentType());
        assertEquals("文件内容", Files.readString(tempDir.resolve(record.getStoredName())));
        assertEquals(32, Base64.getUrlDecoder().decode(result.downloadToken()).length);
        assertArrayEquals(testTokenHash(result.downloadToken()), record.getDownloadTokenHash());
        assertFalse(result.toString().contains(result.downloadToken()));
        assertNotEquals(result.downloadToken(), service.upload(testFile("report.pdf")).downloadToken());
    }

    /** 无后缀文件仍可上传，存储名称保留为无后缀的随机值。 */
    @Test
    void shouldGenerateStoredNameWithoutExtensionWhenOriginalNameHasNone() {
        FileUploadMapper mapper = mockMapperThatAssignsId(2L);
        LocalFileStorageService service = createService(mapper);

        service.upload(testFile("README"));
        ArgumentCaptor<FileUpload> inserted = ArgumentCaptor.forClass(FileUpload.class);
        verify(mapper).insert(inserted.capture());
        assertFalse(inserted.getValue().getStoredName().contains("."));
    }

    /** 上传字段缺失或内容为空都在写入磁盘前被拒绝。 */
    @Test
    void shouldRejectEmptyFile() {
        FileUploadMapper mapper = mock(FileUploadMapper.class);
        LocalFileStorageService service = createService(mapper);
        MultipartFile emptyFile = new MockMultipartFile("file", "empty.txt", "text/plain", new byte[0]);
        assertEquals(HttpStatus.BAD_REQUEST,
            assertThrows(FileStorageException.class, () -> service.upload(emptyFile)).getHttpStatus());
        assertEquals(HttpStatus.BAD_REQUEST,
            assertThrows(FileStorageException.class, () -> service.upload(null)).getHttpStatus());
        verifyNoInteractions(mapper);
    }

    /** 数据库拒绝写入时，删除已成功写入的文件。 */
    @Test
    void shouldDeleteWrittenFileWhenDatabaseInsertFails() throws IOException {
        FileUploadMapper mapper = mock(FileUploadMapper.class);
        when(mapper.insert(any(FileUpload.class))).thenThrow(new IllegalStateException("模拟数据库写入失败"));
        LocalFileStorageService service = createService(mapper);

        assertThrows(IllegalStateException.class, () -> service.upload(testFile("report.pdf")));
        try (Stream<Path> files = Files.list(tempDir)) {
            assertEquals(0, files.count());
        }
    }

    /** 文件创建后读取上传流失败时，仅清理本次创建的文件。 */
    @Test
    void shouldCleanUpPartialUploadWhenReadingFails() throws Exception {
        FileUploadMapper mapper = mock(FileUploadMapper.class);
        LocalFileStorageService service = createService(mapper);
        Path retained = Files.writeString(tempDir.resolve("fixture.txt"), "原有文件");
        MultipartFile file = mock(MultipartFile.class);
        when(file.getOriginalFilename()).thenReturn("report.pdf");
        InputStream input = mock(InputStream.class);
        when(file.getInputStream()).thenReturn(input);
        when(input.transferTo(any())).thenThrow(new IOException("模拟上传流读取失败"));

        assertThrows(UncheckedIOException.class, () -> service.upload(file));
        try (Stream<Path> files = Files.list(tempDir)) {
            assertEquals(1, files.count());
        }
        assertEquals("原有文件", Files.readString(retained));
        verifyNoInteractions(mapper);
    }

    /** 随机名发生冲突时，独占创建失败并保留原有内容。 */
    @Test
    void shouldNotOverwriteExistingFile() throws IOException {
        FileUploadMapper mapper = mock(FileUploadMapper.class);
        LocalFileStorageService service = createService(mapper);
        UUID fixedId = UUID.fromString("01234567-89ab-cdef-0123-456789abcdef");
        Path retained = Files.writeString(tempDir.resolve(STORED_NAME), "原有文件");

        try (MockedStatic<UUID> uuidMock = mockStatic(UUID.class)) {
            uuidMock.when(UUID::randomUUID).thenReturn(fixedId);
            assertThrows(UncheckedIOException.class, () -> service.upload(testFile("report.pdf")));
        }
        assertEquals("原有文件", Files.readString(retained));
        verifyNoInteractions(mapper);
    }

    /** 通过有效令牌读取普通文件，同时清理旧记录显示名中的路径和控制字符。 */
    @Test
    void shouldDownloadNormalStatusFile() throws Exception {
        FileUploadMapper mapper = mock(FileUploadMapper.class);
        Files.writeString(tempDir.resolve(STORED_NAME), "文件内容");
        when(mapper.selectById(10L)).thenReturn(normalRecord(10L, "目录\\report\r\n.pdf", STORED_NAME));
        LocalFileStorageService service = createService(mapper);

        FileDownloadResult result = service.prepareDownload(10L, DOWNLOAD_TOKEN);
        assertEquals("report.pdf", result.originalName());
        try (InputStream input = result.resource().getInputStream()) {
            assertEquals("文件内容", new String(input.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    /** 记录不存在时返回不可访问错误。 */
    @Test
    void shouldRejectDownloadForMissingRecord() {
        assertDownloadNotFound(createService(mock(FileUploadMapper.class)), 99L, DOWNLOAD_TOKEN);
    }

    /** 已授权但失效的记录继续返回 410。 */
    @Test
    void shouldRejectDownloadForDisabledStatus() throws Exception {
        FileUploadMapper mapper = mock(FileUploadMapper.class);
        FileUpload record = normalRecord(11L, "report.pdf", STORED_NAME);
        record.setStatus(FileStatus.DISABLED);
        when(mapper.selectById(11L)).thenReturn(record);

        FileStorageException exception = assertThrows(FileStorageException.class,
            () -> createService(mapper).prepareDownload(11L, DOWNLOAD_TOKEN));
        assertEquals(HttpStatus.GONE, exception.getHttpStatus());
    }

    /** 缺少磁盘文件的有效记录继续返回存储错误。 */
    @Test
    void shouldRejectDownloadWhenDiskFileMissing() throws Exception {
        FileUploadMapper mapper = mock(FileUploadMapper.class);
        when(mapper.selectById(12L)).thenReturn(normalRecord(12L, "report.pdf", STORED_NAME));

        FileStorageException exception = assertThrows(FileStorageException.class,
            () -> createService(mapper).prepareDownload(12L, DOWNLOAD_TOKEN));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, exception.getHttpStatus());
    }

    /** 格式非法或缺失的令牌不触发数据库查询。 */
    @Test
    void shouldRejectMissingOrMalformedTokenBeforeLookup() {
        FileUploadMapper mapper = mock(FileUploadMapper.class);
        LocalFileStorageService service = createService(mapper);

        assertDownloadNotFound(service, 10L, null);
        assertDownloadNotFound(service, 10L, "invalid-token");
        verifyNoInteractions(mapper);
    }

    /** 其他文件的合法格式令牌和未设置摘要的历史记录都不能通过授权。 */
    @Test
    void shouldRejectOtherFilesTokenAndLegacyRecord() throws Exception {
        FileUploadMapper mapper = mock(FileUploadMapper.class);
        LocalFileStorageService service = createService(mapper);
        FileUpload restricted = normalRecord(10L, "report.pdf", STORED_NAME);
        restricted.setStatus(FileStatus.DISABLED);
        FileUpload legacy = normalRecord(11L, "report.pdf", STORED_NAME);
        legacy.setDownloadTokenHash(null);
        when(mapper.selectById(10L)).thenReturn(restricted);
        when(mapper.selectById(11L)).thenReturn(legacy);

        assertDownloadNotFound(service, 10L, OTHER_DOWNLOAD_TOKEN);
        assertDownloadNotFound(service, 11L, DOWNLOAD_TOKEN);
    }

    /** 状态未知的记录即使已授权也不能读取文件。 */
    @Test
    void shouldRejectUnknownStatus() throws Exception {
        FileUploadMapper mapper = mock(FileUploadMapper.class);
        FileUpload record = normalRecord(10L, "report.pdf", STORED_NAME);
        record.setStatus("UNKNOWN");
        when(mapper.selectById(10L)).thenReturn(record);

        assertDownloadNotFound(createService(mapper), 10L, DOWNLOAD_TOKEN);
    }

    /** 拒绝绝对路径、包含目录的名称以及名称合法但实际为目录的目标。 */
    @Test
    void shouldRejectUnsafeStoredNamesAndDirectories() throws Exception {
        FileUploadMapper mapper = mock(FileUploadMapper.class);
        Path storage = Files.createDirectory(tempDir.resolve("storage"));
        Path outsideFile = Files.writeString(tempDir.resolve("fixture.txt"), "临时测试数据");
        LocalFileStorageService service = createService(mapper, storage);
        Files.createDirectory(storage.resolve(STORED_NAME));
        for (String name : new String[]{outsideFile.toString(), storage.relativize(outsideFile).toString(),
            "目录/" + STORED_NAME, STORED_NAME}) {
            when(mapper.selectById(10L)).thenReturn(normalRecord(10L, "report.pdf", name));
            assertDownloadNotFound(service, 10L, DOWNLOAD_TOKEN);
        }
    }

    /** 资源准备后更换目标时，实际打开内容仍拒绝符号链接。 */
    @Test
    void shouldRejectSymbolicLinkBeforeAndAfterPreparingDownload() throws Exception {
        FileUploadMapper mapper = mock(FileUploadMapper.class);
        Path storage = Files.createDirectory(tempDir.resolve("storage"));
        Path fixture = Files.writeString(tempDir.resolve("fixture.txt"), "临时测试数据");
        Path target = Files.writeString(storage.resolve(STORED_NAME), "存储文件");
        Path probe = storage.resolve("probe-link");
        try {
            Files.createSymbolicLink(probe, fixture);
        } catch (IOException | UnsupportedOperationException e) {
            assumeTrue(false, "当前文件系统无法创建符号链接测试夹具");
        }
        Files.delete(probe);
        when(mapper.selectById(10L)).thenReturn(normalRecord(10L, "report.pdf", STORED_NAME));
        LocalFileStorageService service = createService(mapper, storage);
        FileDownloadResult prepared = service.prepareDownload(10L, DOWNLOAD_TOKEN);

        Files.delete(target);
        Files.createSymbolicLink(target, fixture);
        assertDownloadNotFound(service, 10L, DOWNLOAD_TOKEN);
        assertThrows(FileStorageException.class, () -> prepared.resource().getInputStream());
    }

    /** 检查拒绝响应没有泄露文件状态或物理路径。 */
    private void assertDownloadNotFound(LocalFileStorageService service, long id, String token) {
        FileStorageException exception = assertThrows(FileStorageException.class,
            () -> service.prepareDownload(id, token));
        assertEquals(HttpStatus.NOT_FOUND, exception.getHttpStatus());
        assertEquals("文件不存在", exception.getMessage());
    }

    /** 构造带有不可信客户端媒体类型的测试上传。 */
    private MockMultipartFile testFile(String name) {
        return new MockMultipartFile("file", name, "text/html", "文件内容".getBytes(StandardCharsets.UTF_8));
    }

    /** 将测试服务的文件操作限定在临时存储目录中。 */
    private LocalFileStorageService createService(FileUploadMapper mapper) {
        return createService(mapper, tempDir);
    }

    /** 使用给定的临时存储根目录，允许在目录外建立不含敏感数据的测试夹具。 */
    private LocalFileStorageService createService(FileUploadMapper mapper, Path storage) {
        FileStorageProperties properties = new FileStorageProperties();
        properties.setBaseDir(storage.toString());
        return new LocalFileStorageService(mapper, properties);
    }

    /** 模拟插入成功并回填数据库生成的编号。 */
    private FileUploadMapper mockMapperThatAssignsId(long id) {
        FileUploadMapper mapper = mock(FileUploadMapper.class);
        when(mapper.insert(any(FileUpload.class))).thenAnswer(invocation -> {
            FileUpload argument = invocation.getArgument(0);
            argument.setId(id);
            return 1;
        });
        return mapper;
    }

    /** 创建仅接受本测试固定令牌的正常记录。 */
    private FileUpload normalRecord(Long id, String originalName, String storedName) throws NoSuchAlgorithmException {
        FileUpload record = new FileUpload();
        record.setId(id);
        record.setOriginalName(originalName);
        record.setStoredName(storedName);
        record.setStatus(FileStatus.NORMAL);
        record.setDownloadTokenHash(testTokenHash(DOWNLOAD_TOKEN));
        return record;
    }

    /** 使用协议约定的编码计算测试令牌应持久化的摘要。 */
    private byte[] testTokenHash(String token) throws NoSuchAlgorithmException {
        return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
    }
}
