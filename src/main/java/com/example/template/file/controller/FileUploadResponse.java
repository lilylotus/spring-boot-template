package com.example.template.file.controller;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 文件上传响应，携带文件记录编号和本次上传发放的专属下载令牌。
 *
 * @param id           文件记录主键id，下载接口据此定位文件
 * @param originalName 清理后的展示文件名
 * @param size         文件大小(字节)
 * @param downloadToken 下载时在请求头中提交的文件专属令牌
 */
@Schema(description = "文件上传响应")
public record FileUploadResponse(
    @Schema(description = "文件记录主键id，下载时使用", example = "1")
    Long id,
    @Schema(description = "清理后的展示文件名", example = "report.pdf")
    String originalName,
    @Schema(description = "文件大小(字节)", example = "10240")
    long size,
    @Schema(description = "仅本次返回的下载令牌，下载时通过 X-File-Download-Token 请求头发送")
    String downloadToken) {

    /**
     * 输出文件元信息，避免对象被打印时泄露下载令牌。
     */
    @Override
    public String toString() {
        return "FileUploadResponse[id=" + id + ", originalName=" + originalName + ", size=" + size + "]";
    }
}
