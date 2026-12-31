package com.example.template.file.service;

import org.springframework.core.io.Resource;

/**
 * 携带控制器生成下载响应所需的安全资源和展示名。
 *
 * @param resource 打开时再次校验存储目录边界的文件资源
 * @param originalName 清理后的展示文件名，用于 Content-Disposition
 */
public record FileDownloadResult(Resource resource, String originalName) {
}
