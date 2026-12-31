-- 旧记录保留，其令牌摘要为空，升级后不能直接下载。
ALTER TABLE file_upload ADD COLUMN download_token_hash BINARY(32) NULL;
