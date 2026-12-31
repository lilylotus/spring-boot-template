package com.example.template.file.service;

/**
 * 上传成功后返回给控制器的文件元信息，明文令牌仅用于构造本次上传响应。
 *
 * @param id 数据库生成的记录编号
 * @param originalName 清理后的展示文件名
 * @param size 实际写入的字节数
 * @param downloadToken 下载此文件所需的独立令牌
 */
public record FileUploadResult(Long id, String originalName, long size, String downloadToken) {

    /**
     * 输出文件元信息，避免记录完整对象时把授权令牌写入日志。
     */
    @Override
    public String toString() {
        return "FileUploadResult[id=" + id + ", originalName=" + originalName + ", size=" + size + "]";
    }
}
