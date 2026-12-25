# 添加 GoF 23 种设计模式示例

## Why

为维护者提供可直接运行、逐个阅读的设计模式示例。读者可从具体问题入手，结合类注释、协作代码和测试，判断模式适用的场景与引入的复杂度。

## What Changes

- 在 `org.example.simple.design` 下按创建型、结构型、行为型组织 5、7、11 种模式。
- 每种模式只占一个顶层类和一个源文件。辅助类均为该类的静态嵌套类。
- 单例模式在同一文件中对比五种线程安全实现，说明初始化时机和同步方式。
- 为每个示例提供独立入口和详细中文说明，覆盖设计目的、解决的问题、角色职责、方法约定和关键业务步骤。
- 使用 JUnit 5 验证每种模式特有的行为及代码组织。

## Capabilities

### New Capabilities

- `gof-design-patterns` 提供三类经典设计模式的独立 Java 示例及维护说明。

### Modified Capabilities

无。

## Impact

仅新增 `src/main/java/org/example/simple/design` 及对应测试目录下的代码。沿用 Java 21、现有 Gradle 包装器和 JUnit 5，生产示例只依赖 JDK。
