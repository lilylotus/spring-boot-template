package com.example.template.file.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 通用文件上传记录表对应的实体，一次成功上传对应一条记录；下载接口按{@link #id}查询本记录，
 * 核对下载令牌摘要与状态后，再用{@link #storedName}定位磁盘文件。
 */
@TableName("file_upload")
public class FileUpload {

    /** 主键沿用全局配置的id-type: auto(见application.yml的mybatis-plus.global-config)。 */
    @TableId
    private Long id;

    /** 清理后的展示名称，下载时写入附件文件名。 */
    private String originalName;

    /** 磁盘存储文件名(随机字符串+原始后缀)，实际物理路径=存储根目录+本字段，与originalName解耦。 */
    private String storedName;

    /** 文件大小(字节)。 */
    private Long fileSize;

    /** 历史媒体类型字段，下载响应不使用该值。 */
    private String contentType;

    /** 文件专属下载令牌的 SHA-256 摘要；旧记录可为空。 */
    private byte[] downloadTokenHash;

    /** {@link FileStatus} 中的一个取值。 */
    private String status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getOriginalName() {
        return originalName;
    }

    public void setOriginalName(String originalName) {
        this.originalName = originalName;
    }

    public String getStoredName() {
        return storedName;
    }

    public void setStoredName(String storedName) {
        this.storedName = storedName;
    }

    public Long getFileSize() {
        return fileSize;
    }

    public void setFileSize(Long fileSize) {
        this.fileSize = fileSize;
    }

    public String getContentType() {
        return contentType;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }

    /** 返回持久化的令牌摘要，供下载授权校验。 */
    public byte[] getDownloadTokenHash() {
        return downloadTokenHash;
    }

    /** 设置待持久化的摘要，明文令牌只在上传响应中返回。 */
    public void setDownloadTokenHash(byte[] downloadTokenHash) {
        this.downloadTokenHash = downloadTokenHash;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    public LocalDateTime getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(LocalDateTime updateTime) {
        this.updateTime = updateTime;
    }
}
