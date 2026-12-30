# big-integer-multiplication Specification

## Purpose

对可能超出 Java 基本整数类型范围的十进制整数执行精确乘法，在输入和输出中保留全部有效数字，并统一处理符号及格式校验。

## Requirements

### Requirement: 精确计算有符号十进制乘积

系统 SHALL 接受两个十进制整数字符串，返回精确乘积的十进制字符串。输入允许可选的前置 `+` 或 `-`、至少一个 ASCII 数字及前导零。输出只有负数带 `-`，不包含多余的前导零。

#### Scenario: 超出基本整数类型范围

- **WHEN** 两个输入是有效的十进制整数，且一个操作数或乘积超出 `long` 的取值范围
- **THEN** 返回全部有效数字，逐位进位结果与精确十进制乘积一致

#### Scenario: 符号与前导零

- **WHEN** 输入为 `-00012` 和 `+003`，或输入为 `-00012` 和 `-003`
- **THEN** 分别返回 `-36` 和 `36`

#### Scenario: 零值规范化

- **WHEN** 任一有效操作数数值为零，包括带符号或前导零的零
- **THEN** 返回 `0`

### Requirement: 拒绝无效输入

系统 SHALL 校验两个操作数的输入格式。

#### Scenario: 缺失或格式错误的操作数

- **WHEN** 任一输入为 `null`、空字符串、仅有符号，或含有空白及其他非数字字符
- **THEN** `null` 输入抛出 `NullPointerException`，其余格式错误抛出 `IllegalArgumentException`

#### Scenario: 与零相乘时校验两个操作数

- **WHEN** 一个输入为有效的零，另一个输入为格式错误的字符串
- **THEN** 抛出 `IllegalArgumentException`
