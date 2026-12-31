package com.example.template.file.service;

import com.example.template.file.exception.FileStorageException;
import org.springframework.core.io.AbstractResource;
import org.springframework.http.HttpStatus;

import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.Channels;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.SecureDirectoryStream;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributeView;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Set;

/**
 * 只提供经过文件名校验的存储资源。读取内容或长度时都重新检查目录和目标，并以不跟随链接的方式打开。
 */
final class StoredFileResource extends AbstractResource {

    private static final Set<OpenOption> READ_OPTIONS = Set.of(StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS);

    private final Path root;
    private final Object rootKey;
    private final Path fileName;

    /**
     * 接收启动时解析的真实根目录和服务层已验证的单文件名。
     */
    StoredFileResource(Path root, Object rootKey, String storedName) {
        this.root = root;
        this.rootKey = rootKey;
        this.fileName = root.getFileSystem().getPath(storedName);
    }

    /**
     * 提供不含物理路径及令牌的资源描述。
     */
    @Override
    public String getDescription() {
        return "存储文件资源";
    }

    /**
     * 交给 Spring 的响应转换器读取和关闭。每次打开都重新验证目标。
     */
    @Override
    public InputStream getInputStream() throws IOException {
        return Channels.newInputStream(openChannel());
    }

    /**
     * 通过同一套安全打开逻辑读取文件长度，读取完成后立即关闭文件句柄。
     */
    @Override
    public long contentLength() throws IOException {
        try (SeekableByteChannel channel = openChannel()) {
            return channel.size();
        }
    }

    /**
     * 确认存储路径仍是启动时解析的真实目录；文件系统提供标识时同时检查目录未被替换。
     */
    static void checkRoot(Path root, Object rootKey) throws IOException {
        BasicFileAttributes attributes =
            Files.readAttributes(root, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        if (!attributes.isDirectory() || !root.toRealPath().equals(root)
            || (rootKey != null && !rootKey.equals(attributes.fileKey()))) {
            throw new IOException("存储根目录发生变化");
        }
    }

    /**
     * 校验存储根目录和目标真实路径，并尽量相对已打开的目录句柄读取。
     * 不支持安全目录句柄的系统依赖存储目录的访问权限，文件打开时仍禁止跟随末端链接。
     */
    private SeekableByteChannel openChannel() throws IOException {
        checkRoot(root, rootKey);
        Path target = root.resolve(fileName);
        if (!Files.readAttributes(target, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS).isRegularFile()
            || !root.equals(target.toRealPath().getParent())) {
            throw new FileStorageException(HttpStatus.NOT_FOUND, "文件不存在");
        }

        SeekableByteChannel channel = null;
        try (DirectoryStream<Path> directory = Files.newDirectoryStream(root)) {
            if (directory instanceof SecureDirectoryStream<Path> secureDirectory) {
                if (rootKey != null && !rootKey.equals(secureDirectory
                    .getFileAttributeView(BasicFileAttributeView.class).readAttributes().fileKey())) {
                    throw new IOException("存储根目录发生变化");
                }
                // 相对目录句柄再次确认文件类型，防止打开另一个路径下的同名目标。
                BasicFileAttributes attributes = secureDirectory
                    .getFileAttributeView(fileName, BasicFileAttributeView.class, LinkOption.NOFOLLOW_LINKS)
                    .readAttributes();
                if (!attributes.isRegularFile()) {
                    throw new FileStorageException(HttpStatus.NOT_FOUND, "文件不存在");
                }
                channel = secureDirectory.newByteChannel(fileName, READ_OPTIONS);
            }
        } catch (IOException | RuntimeException exception) {
            // 目录关闭异常时，还未把已打开的文件句柄交给调用方。
            if (channel != null) {
                try {
                    channel.close();
                } catch (IOException closeFailure) {
                    exception.addSuppressed(closeFailure);
                }
            }
            throw exception;
        }
        if (channel != null) {
            return channel;
        }
        checkRoot(root, rootKey);
        return Files.newByteChannel(target, READ_OPTIONS);
    }
}
