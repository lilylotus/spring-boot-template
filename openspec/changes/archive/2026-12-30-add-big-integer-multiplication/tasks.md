# 实施任务

## 1. 实现与专项测试

- [x] 1.1 在 `org.example.simple.algorithm` 新增 `BigIntegerMultiplication`，实现输入校验、逐位乘法和结果规范化，添加中文类、方法和关键进位逻辑注释。
- [x] 1.2 新增同包 JUnit 5 测试，覆盖超出 `long` 范围的乘积、连续进位、不同长度、正负号、前导零、非法输入和零乘非法输入，并用固定种子的随机用例与 `BigInteger.multiply` 对照。

## 2. 集成验证

- [x] 2.1 使用 Java 21 和 Gradle 包装器运行专项测试及全量测试，通过 `git diff` 核对生产代码、测试和 OpenSpec 的修改范围。
