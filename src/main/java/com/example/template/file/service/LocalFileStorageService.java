package com.example.template.file.service;

import com.example.template.file.config.FileStorageProperties;
import com.example.template.file.entity.FileStatus;
import com.example.template.file.entity.FileUpload;
import com.example.template.file.exception.FileStorageException;
import com.example.template.file.mapper.FileUploadMapper;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 将文件限制在配置的本地存储目录中，通过记录编号和文件专属令牌校验下载权限。
 */
@Service
public class LocalFileStorageService implements FileStorageService {

    private static final Logger LOGGER = LogManager.getLogger(LocalFileStorageService.class);

    /** 磁盘存储文件名的后缀只允许字母数字、且不超过20个字符，防止调用方提交的原始文件名污染物理路径。 */
    private static final Pattern SAFE_EXTENSION_PATTERN = Pattern.compile("[A-Za-z0-9]{1,20}");
    private static final Pattern STORED_NAME_PATTERN = Pattern.compile("[0-9a-f]{32}(?:\\.[a-z0-9]{1,20})?");
    /** 32 字节的无填充 Base64 URL 编码长 43 位，最后一位的低两位必须为零。 */
    private static final Pattern DOWNLOAD_TOKEN_PATTERN = Pattern.compile("[A-Za-z0-9_-]{42}[AEIMQUYcgkosw048]");
    private static final Pattern UNSAFE_FILENAME_CHARACTERS = Pattern.compile("[\\p{Cc}\\p{Cf}]");
    private static final int MAX_DISPLAY_NAME_LENGTH = 255;
    private static final SecureRandom TOKEN_RANDOM = new SecureRandom();

    private final FileUploadMapper fileUploadMapper;
    private final Path baseDir;
    private final Object baseDirKey;

    /**
     * 创建存储目录并在启动时固定其真实路径和文件系统标识，后续下载以此为边界。
     *
     * @param fileUploadMapper 文件记录表的Mapper
     * @param properties       文件存储配置
     */
    public LocalFileStorageService(FileUploadMapper fileUploadMapper, FileStorageProperties properties) {
        this.fileUploadMapper = fileUploadMapper;
        Path configuredDir = Paths.get(properties.getBaseDir()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(configuredDir);
            this.baseDir = configuredDir.toRealPath();
            this.baseDirKey = Files.readAttributes(baseDir, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS)
                .fileKey();
        } catch (IOException e) {
            throw new UncheckedIOException("无法初始化文件存储目录", e);
        }
    }

    /**
     * 独占创建存储文件，完成写入及元信息持久化后返回文件令牌。
     * 保存失败时只清理本次已创建的文件。
     *
     * @param file 调用方提交的multipart文件
     * @return 文件编号、展示名、实际写入大小及本次上传发放的令牌
     */
    @Override
    public FileUploadResult upload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new FileStorageException(HttpStatus.BAD_REQUEST, "上传文件不能为空");
        }

        String originalName = safeDisplayName(StringUtils.hasText(file.getOriginalFilename())
            ? file.getOriginalFilename() : file.getName());
        String storedName = generateStoredName(originalName);
        Path target = baseDir.resolve(storedName);

        byte[] randomBytes = new byte[32];
        TOKEN_RANDOM.nextBytes(randomBytes);
        String downloadToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
        LocalDateTime now = LocalDateTime.now();
        FileUpload record = new FileUpload();
        record.setOriginalName(originalName);
        record.setStoredName(storedName);
        record.setContentType(MediaType.APPLICATION_OCTET_STREAM_VALUE);
        record.setDownloadTokenHash(hashToken(downloadToken));
        record.setStatus(FileStatus.NORMAL);
        record.setCreateTime(now);
        record.setUpdateTime(now);
        boolean created = false;
        boolean saved = false;
        try {
            StoredFileResource.checkRoot(baseDir, baseDirKey);
            try (InputStream input = file.getInputStream();
                 OutputStream output = Files.newOutputStream(
                     target, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                // 独占创建成功之后才允许清理，目标已存在时不能触碰该文件。
                created = true;
                record.setFileSize(input.transferTo(output));
            }
            if (fileUploadMapper.insert(record) != 1) {
                throw new IllegalStateException("文件记录保存失败");
            }
            saved = true;
            return new FileUploadResult(record.getId(), originalName, record.getFileSize(), downloadToken);
        } catch (IOException e) {
            throw new UncheckedIOException("文件保存失败", e);
        } finally {
            if (created && !saved) {
                deleteQuietly(target);
            }
        }
    }

    /**
     * 先校验令牌与记录是否匹配，再判断文件状态，最后确认根目录内的文件可以安全打开。
     *
     * @param id 文件记录主键id
     * @param downloadToken 上传时返回的文件专属令牌
     * @return 下载所需的安全资源与清理后的展示名
     */
    @Override
    public FileDownloadResult prepareDownload(Long id, String downloadToken) {
        if (downloadToken == null || !DOWNLOAD_TOKEN_PATTERN.matcher(downloadToken).matches()) {
            throw new FileStorageException(HttpStatus.NOT_FOUND, "文件不存在");
        }
        FileUpload record = fileUploadMapper.selectById(id);
        if (record == null || record.getDownloadTokenHash() == null
            || !MessageDigest.isEqual(hashToken(downloadToken), record.getDownloadTokenHash())) {
            throw new FileStorageException(HttpStatus.NOT_FOUND, "文件不存在");
        }
        if (FileStatus.DISABLED.equals(record.getStatus())) {
            throw new FileStorageException(HttpStatus.GONE, "文件已失效，无法下载");
        }

        String storedName = record.getStoredName();
        if (!FileStatus.NORMAL.equals(record.getStatus())
            || storedName == null || !STORED_NAME_PATTERN.matcher(storedName).matches()) {
            throw new FileStorageException(HttpStatus.NOT_FOUND, "文件不存在");
        }

        StoredFileResource resource = new StoredFileResource(baseDir, baseDirKey, storedName);
        try {
            // 响应前完成一次校验，后续获取长度或读取正文时仍由资源重新校验并安全打开。
            resource.contentLength();
        } catch (NoSuchFileException e) {
            LOGGER.error("文件记录存在但磁盘文件缺失，id={}", id);
            throw new FileStorageException(HttpStatus.INTERNAL_SERVER_ERROR, "文件不存在于存储介质");
        } catch (IOException e) {
            LOGGER.warn("无法安全读取存储文件，id={}", id, e);
            throw new FileStorageException(HttpStatus.NOT_FOUND, "文件不存在");
        }
        return new FileDownloadResult(resource, safeDisplayName(record.getOriginalName()));
    }

    /**
     * 为高熵的下载令牌计算固定长度摘要，数据库只保存摘要。
     */
    private static byte[] hashToken(String downloadToken) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(downloadToken.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("运行环境不支持下载令牌摘要", e);
        }
    }

    /**
     * 仅保留展示名的最后一段，移除控制字符和格式控制字符，并按 Unicode 码点限制长度。
     * 空名称和目录名称回退为默认文件名，避免把路径信息写入响应头。
     */
    private static String safeDisplayName(String originalName) {
        if (originalName == null) {
            return "下载文件";
        }
        int separator = Math.max(originalName.lastIndexOf('/'), originalName.lastIndexOf('\\'));
        String displayName = UNSAFE_FILENAME_CHARACTERS.matcher(originalName.substring(separator + 1))
            .replaceAll("").strip();
        if (displayName.isEmpty() || ".".equals(displayName) || "..".equals(displayName)) {
            return "下载文件";
        }
        if (displayName.codePointCount(0, displayName.length()) > MAX_DISPLAY_NAME_LENGTH) {
            return displayName.substring(0, displayName.offsetByCodePoints(0, MAX_DISPLAY_NAME_LENGTH));
        }
        return displayName;
    }

    /**
     * 生成磁盘存储文件名：随机字符串(UUID去掉短横线) + 原始文件名中提取出的合法后缀(可能为空)。
     *
     * @param originalName 原始文件名
     * @return 磁盘存储文件名
     */
    private String generateStoredName(String originalName) {
        String extension = extractSafeExtension(originalName);
        String random = UUID.randomUUID().toString().replace("-", "");
        return extension.isEmpty() ? random : random + "." + extension;
    }

    /**
     * 从已清理的展示名中提取后缀。后缀只允许有限长度的字母数字，其余名称按无后缀处理。
     *
     * @param originalName 原始文件名
     * @return 合法后缀(不含'.')，没有则返回空字符串
     */
    private String extractSafeExtension(String originalName) {
        int dotIndex = originalName.lastIndexOf('.');
        if (dotIndex < 0 || dotIndex == originalName.length() - 1) {
            return "";
        }
        String extension = originalName.substring(dotIndex + 1);
        return SAFE_EXTENSION_PATTERN.matcher(extension).matches()
            ? extension.toLowerCase(Locale.ROOT) : "";
    }

    /**
     * 尽力删除孤儿文件，删除失败只记录警告日志，不影响调用方原本要抛出的异常。
     *
     * @param target 待删除的磁盘文件路径
     */
    private void deleteQuietly(Path target) {
        try {
            StoredFileResource.checkRoot(baseDir, baseDirKey);
            Files.deleteIfExists(target);
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("清理孤儿文件失败: {}", target, e);
        }
    }
}
