package com.example.template.file.service;

import org.springframework.web.multipart.MultipartFile;

/**
 * 通用文件上传下载服务，负责文件落盘、元数据持久化，以及授权后的下载资源读取。
 */
public interface FileStorageService {

    /**
     * 保存一次上传，将文件和元信息持久化后向调用方发放下载令牌。
     *
     * @param file 调用方提交的multipart文件，不能为空
     * @return 下载所需的记录编号和明文令牌，以及展示用文件元信息
     */
    FileUploadResult upload(MultipartFile file);

    /**
     * 对指定记录核对下载令牌和文件状态，再准备根目录内的下载资源。
     *
     * @param id 文件记录主键id
     * @param downloadToken 上传成功时发放给该文件的令牌
     * @return 下载资源与清理后的展示名
     */
    FileDownloadResult prepareDownload(Long id, String downloadToken);
}
