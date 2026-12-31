# 文件存储安全加固设计

## 背景

控制器将文件上传和按编号下载委托给 `LocalFileStorageService`。存储表具有自增主键、文件名和状态字段，仓库没有经过认证的用户主体或文件归属字段。应用当前使用 Flyway 维护表结构，存储目录默认是 JVM 工作目录下的 `upload`。

## 设计决策

### 下载授权

- 上传成功后通过原响应额外返回 `downloadToken`。每个文件由 Java `SecureRandom` 生成独立的 32 字节随机值，采用无填充的 Base64 URL 安全编码。Flyway 新增可空的 `download_token_hash`，只持久化令牌的 SHA-256 摘要。
- 下载保留原 URL，读取 `X-File-Download-Token`。服务限制令牌长度、验证编码，按编号查找记录后使用 `MessageDigest.isEqual` 核对摘要。编号不存在、令牌缺失或无效、存量记录未配置摘要时统一返回 404。授权前不暴露记录状态及磁盘文件信息。
- 已通过授权的失效记录保留 410；状态异常时拒绝。令牌仅在上传成功响应中发放，禁止放入 URL、异常文本和日志，上传成功响应及文件下载响应使用 `Cache-Control: no-store`。令牌持有人可下载对应文件，接口维持原有的通用文件存储模式。

### 下载路径边界

- 用配置目录的真实路径作为存储根目录。读取数据库中的 `stored_name` 时，只接受当前上传命名生成器产生的单文件名格式，也就是 32 位小写十六进制字符及可选的 1 至 20 位小写字母数字后缀。查找目标时校验真实路径与根目录关系，并确认是普通文件。
- 内容流打开时仍使用不跟随符号链接的选项。支持时通过 `SecureDirectoryStream` 相对已打开的目录句柄访问；不支持时使用受操作系统权限保护的存储根目录，在打开时拒绝跟随末端链接。保留响应框架负责读取和关闭流的行为，避免只在生成 `Resource` 时检查，稍后又以默认方式重新打开。
- 将非法名称、非普通文件或越界目标统一映射为不可下载，避免在响应中暴露磁盘路径。已授权记录缺少磁盘文件时保留现有的存储错误语义。

### 上传与下载响应

- 磁盘文件名继续由服务端生成，原始名称只影响安全后缀和展示用文件名。清除路径部分和控制字符，限制展示名长度，空值使用安全的默认名称；旧记录下载时应用同样的展示名规则。
- 在存储目录中使用 `CREATE_NEW` 写入文件，确保现有文件或链接不会被覆盖。仅在本次确实创建文件后才执行失败清理，覆盖内容写入失败及数据库插入失败两种路径。保留 multipart 大小限制。
- 该模块允许上传通用二进制内容，不解析或执行文件。上传方的 MIME 类型不用于服务端类型判断或下载响应。下载使用 `application/octet-stream`、`Content-Disposition: attachment` 和 `X-Content-Type-Options: nosniff`。

## 迁移与运行约束

- 先应用新增的 Flyway 迁移，再启用新接口实现。旧记录及磁盘文件保留原样，摘要为空的记录一律不能按原编号直接下载。需要重新开放时，由有权访问原文件的操作者重新上传并妥善交付新令牌。
- 存储根目录及其上级目录应由可信账号管理，上传目录应保持在 Web 静态访问范围之外。终端系统不支持安全目录句柄时，这些权限用于防止其他本地进程替换目录或注入硬链接。

## 参考资料

- [OWASP 路径穿越防护](https://cheatsheetseries.owasp.org/cheatsheets/Path_Traversal_Prevention_Cheat_Sheet.html)
- [OWASP 对象级授权防护](https://cheatsheetseries.owasp.org/cheatsheets/Insecure_Direct_Object_Reference_Prevention_Cheat_Sheet.html)
- [OWASP 文件下载响应头](https://cheatsheetseries.owasp.org/cheatsheets/HTTP_Headers_Cheat_Sheet.html#secure-file-download-headers)
- [Java 21 安全目录操作](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/SecureDirectoryStream.html)
