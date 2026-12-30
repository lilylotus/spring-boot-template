# 新增大整数乘法算法

## 背景

`org.example.simple.algorithm` 缺少大整数乘法实现。新增十进制字符串乘法，使调用方可计算超出 Java 基本整数类型取值范围的精确乘积。

## 变更内容

- 提供 `BigIntegerMultiplication.multiply(String, String)`，按十进制竖式逐位相乘并处理进位。
- 支持正负号、零和前导零，返回规范化的十进制字符串，并明确非法输入的异常契约。
- 使用 JUnit 5 验证符号、连续进位和输入校验，并与 JDK `BigInteger` 的乘积对照。

## 能力

### 新增能力

- `big-integer-multiplication`。提供有符号十进制字符串的精确乘法。

### 修改能力

无。

## 影响范围

涉及 `org.example.simple.algorithm` 下新增的算法类、同包测试及对应 OpenSpec 变更。生产实现使用 JDK 基础类型和数组。
